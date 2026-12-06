package com.mallocgfw.app.model

import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.mallocgfw.app.xray.ResourceFetchClient
import com.mallocgfw.app.xray.XrayConfigFactory
import org.json.JSONArray
import org.json.JSONObject
import org.yaml.snakeyaml.Yaml

object ImportParser {
    private const val SUBSCRIPTION_CONNECT_TIMEOUT_MS = 10_000
    private const val SUBSCRIPTION_READ_TIMEOUT_MS = 20_000

    /** C9: the largest file the file picker will read — a subscription file is text; anything bigger is a wrong pick (a video, a backup archive). */
    const val MAX_IMPORT_FILE_BYTES = 2 * 1024 * 1024

    /**
     * C9: file bytes to text. Strips a UTF-8 BOM and decodes strict
     * UTF-8: a GBK (or other non-UTF-8) file used to decode with the
     * platform default charset into mojibake that the parser then
     * misread silently. Malformed input is an explicit error, not a
     * mis-parse.
     */
    fun decodeImportFileText(bytes: ByteArray): String {
        val withoutBom = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            bytes.copyOfRange(3, bytes.size)
        } else {
            bytes
        }
        return runCatching {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(withoutBom)).toString()
        }.getOrElse {
            error(tr("文件不是 UTF-8 编码，请另存为 UTF-8 后再导入。", "The file is not UTF-8 encoded. Save it as UTF-8 and try again.", "Файл не в кодировке UTF-8. Сохраните его как UTF-8 и попробуйте снова."))
        }
    }

    suspend fun buildPreview(input: String): ImportPreview {
        val trimmed = input.trim()
        require(trimmed.isNotBlank()) { tr("请输入订阅链接或节点 URL。", "Enter a subscription link or node URL.", "Введите ссылку подписки или URL узла.") }

        return when {
            // Several links (or a pasted subscription / Clash body) at once: parse it as content.
            trimmed.lines().count { it.isNotBlank() } > 1 -> buildPastedPreview(trimmed)
            // A bare http(s) node link is a single HTTP proxy node, not a
            // subscription — see looksLikeHttpProxyShareLink.
            looksLikeHttpProxyShareLink(trimmed) -> buildLocalPreview(trimmed)
            // Fetch-first (C1/C2; FlClash parity — its shareLinkSchemes has
            // no http/https, so an http(s) URL is always downloaded as a
            // profile, never parsed as a share link): an http(s) URL is
            // always fetched as a subscription first, even with userInfo or
            // a fragment (Basic-Auth / anchored subscription links). A
            // fetch failure is an error, never a silent single HTTP node —
            // that silent misroute was the 2026-12-04 "1 node" bug.
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> buildSubscriptionPreview(trimmed)
            ManualNodeFactory.supportsShareLink(trimmed) || ProxyFormats.handlesShareLink(trimmed) -> buildLocalPreview(trimmed)
            else -> runCatching { buildPastedPreview(trimmed) }.getOrElse {
                error(tr("当前仅支持 http(s) 订阅，以及 VLESS / VMess / Trojan / Shadowsocks / SSR / SOCKS / HTTP / Hysteria2 单节点导入。", "Only http(s) subscriptions and single VLESS / VMess / Trojan / Shadowsocks / SSR / SOCKS / HTTP / Hysteria2 nodes can be imported.", "Поддерживаются только подписки http(s) и отдельные узлы VLESS / VMess / Trojan / Shadowsocks / SSR / SOCKS / HTTP / Hysteria2."))
            }
        }
    }

    /**
     * Pasted text holding several nodes; they go to the Local group next to single imports.
     *
     * Fetch-first per line (C1/C2; FlClash parity — http(s) is never a share
     * link): a bare http(s) line is fetched as a subscription and its nodes
     * merged in; a fetch failure never silently turns the URL into a single
     * HTTP node — and (T3-3) it no longer fails the whole preview either:
     * the failed URL is reported in the summary and the good nodes still
     * import. The remaining lines are parsed as node content exactly as
     * before (including http:// proxy-node lines inside a pasted
     * subscription body).
     *
     * Exception: a line shaped like a single HTTP proxy node
     * (looksLikeHttpProxyShareLink — bare host:port, no path) is NOT
     * fetched; it stays in the content part and parses as a node. Pure
     * fetch-first broke paste-import of HTTP nodes: the fetch hung on the
     * read timeout and failed the whole preview.
     *
     * Merged subscription nodes land in Local without auto-update (the
     * import box's batch path is what creates real subscriptions); the
     * summary says so.
     */
    private suspend fun buildPastedPreview(content: String): ImportPreview {
        val lines = content.lines().map { it.trim() }.filter { it.isNotBlank() }
        val urlLines = lines.filter { (it.startsWith("http://") || it.startsWith("https://")) && !looksLikeHttpProxyShareLink(it) }
        if (urlLines.isEmpty()) {
            return buildGroupPreview(
                sourceValue = "pasted",
                groupName = "Local",
                groupType = ServerGroupType.Local,
                autoUpdate = false,
                content = content,
            )
        }
        // T3-3: fetch each URL on its own — one bad URL used to fail the
        // whole paste and discard the good nodes with it.
        val (fetched, fetchFailures) = fetchSubscriptionPreviews(urlLines)
        val fetchedVisibleCount = fetched.sumOf { preview -> preview.nodes.count { !it.hiddenUnsupported } }
        val restLines = lines.filterNot { it in urlLines.toSet() }
        val restResult = restLines.takeIf { it.isNotEmpty() }?.let { rest ->
            runCatching {
                buildGroupPreview(
                    sourceValue = "pasted",
                    groupName = "Local",
                    groupType = ServerGroupType.Local,
                    autoUpdate = false,
                    content = rest.joinToString("\n"),
                )
            }
        }
        return mergeFetchedNodes(
            sourceValue = "pasted",
            group = restResult?.getOrNull()?.group
                ?: ServerGroup(id = LOCAL_GROUP_ID, name = "Local", type = ServerGroupType.Local, updatedAt = "刚刚"),
            autoUpdate = false,
            fetchedNodes = fetched.flatMap { it.nodes },
            fetchedNote = tr(
                "其中 $fetchedVisibleCount 个节点来自 ${fetched.size} 个订阅链接（已合并为本地节点，不会自动更新）。",
                "Including $fetchedVisibleCount nodes from ${fetched.size} subscription links (merged as local nodes, no auto-update).",
                "В том числе $fetchedVisibleCount узлов из ${fetched.size} ссылок подписок (объединены как локальные узлы, без автообновления).",
            ),
            restPreview = restResult?.getOrNull(),
            restError = restResult?.exceptionOrNull()?.message,
            subscription = restResult?.getOrNull()?.subscription,
            fetchError = subscriptionFetchFailureNote(fetchFailures),
        )
    }

    /**
     * One preview from nodes fetched off http(s) URL lines plus an optional
     * content-parsed preview. Fetched nodes are remapped into [group] (they
     * lose their subscription identity and auto-update — callers say so in
     * [fetchedNote]); ids are de-duplicated across the two parts, and the
     * summary is recomputed from the combined node list so the counts stay
     * honest. A content part that failed to parse does not sink fetched
     * nodes; its error rides in the summary instead.
     */
    private fun mergeFetchedNodes(
        sourceValue: String,
        group: ServerGroup,
        autoUpdate: Boolean,
        fetchedNodes: List<ServerNode>,
        fetchedNote: String? = null,
        restPreview: ImportPreview? = null,
        restError: String? = null,
        subscription: SubscriptionItem? = null,
        // T3-3: subscription URLs that failed to fetch. They ride in the
        // summary (and in the all-failed error) instead of sinking the
        // whole import — one bad URL must not discard the good nodes.
        fetchError: String? = null,
    ): ImportPreview {
        val restNodes = restPreview?.nodes.orEmpty()
        require(fetchedNodes.isNotEmpty() || restNodes.isNotEmpty()) {
            fetchError ?: restError ?: tr("没有从导入内容中解析出可用节点。", "No usable nodes were found in the imported content.", "В импортированных данных не найдено рабочих узлов.")
        }
        val nodes = withUniqueIdsByPart(
            listOf(
                fetchedNodes.map { it.copy(groupId = group.id) },
                restNodes,
            ),
        )
        val visibleNodeCount = nodes.count { !it.hiddenUnsupported }
        val hiddenUnsupportedNodeCount = nodes.count { it.hiddenUnsupported }
        // The rest preview's own summary, minus its recomputable head, keeps
        // its skipped-type / provider / chain footnotes verbatim.
        val restSuffix = restPreview?.let { preview ->
            val head = buildImportSummary(
                nodeCount = restNodes.count { !it.hiddenUnsupported },
                autoUpdate = autoUpdate,
                sourceValue = sourceValue,
                hiddenUnsupportedNodeCount = restNodes.count { it.hiddenUnsupported },
                hiddenReason = firstHiddenReason(restNodes),
            )
            preview.summary.removePrefix(head)
        }.orEmpty()
        val summary = buildString {
            append(
                buildImportSummary(
                    nodeCount = visibleNodeCount,
                    autoUpdate = autoUpdate,
                    sourceValue = sourceValue,
                    hiddenUnsupportedNodeCount = hiddenUnsupportedNodeCount,
                    hiddenReason = firstHiddenReason(nodes),
                ),
            )
            fetchedNote?.takeIf { fetchedNodes.isNotEmpty() }?.let { append(" $it") }
            append(restSuffix)
            restError?.let {
                append(tr("其余内容未能解析：$it", "The rest of the content could not be parsed: $it", "Остальное содержимое не удалось разобрать: $it"))
            }
            fetchError?.let { append(" $it") }
        }
        return ImportPreview(
            input = sourceValue,
            group = group,
            nodes = nodes,
            subscription = subscription?.copy(nodes = visibleNodeCount),
            summary = summary,
            hiddenUnsupportedNodeCount = hiddenUnsupportedNodeCount,
        )
    }

    /** Nodes downloaded from a Clash proxy-provider, with that provider's filters. */
    data class ProviderContent(
        val content: String,
        val filter: ProviderFilter = ProviderFilter(),
        val override: ProviderOverride = ProviderOverride(),
        /** The provider's key under proxy-providers, for groups that use it (`use:`). */
        val name: String = "",
    )

    /** Clash provider `override`: renames and fields forced onto every proxy. */
    data class ProviderOverride(
        val prefix: String = "",
        val suffix: String = "",
        val renames: List<Pair<Regex, String>> = emptyList(),
        val fields: Map<String, Any?> = emptyMap(),
    ) {
        fun rename(name: String): String =
            prefix + renames.fold(name) { acc, (regex, target) -> regex.replace(acc, target) } + suffix

        /** Forced fields on a Clash proxy map (names are handled by [rename]). */
        fun apply(map: Map<*, *>): Map<*, *> {
            if (fields.isEmpty()) return map
            return LinkedHashMap<Any?, Any?>(map).apply { putAll(fields) }
        }

        companion object {
            private val FIELD_KEYS = setOf("skip-cert-verify", "udp", "udp-over-tcp", "up", "down", "tfo", "mptcp", "dialer-proxy")

            fun from(provider: Map<*, *>): ProviderOverride {
                val override = provider["override"] as? Map<*, *> ?: return ProviderOverride()
                return ProviderOverride(
                    prefix = override["additional-prefix"]?.toString().orEmpty(),
                    suffix = override["additional-suffix"]?.toString().orEmpty(),
                    renames = (override["proxy-name"] as? List<*>).orEmpty().mapNotNull { entry ->
                        val rule = entry as? Map<*, *> ?: return@mapNotNull null
                        val regex = runCatching { Regex(rule["pattern"]?.toString().orEmpty()) }.getOrNull() ?: return@mapNotNull null
                        regex to rule["target"]?.toString().orEmpty().replace(Regex("\\$\\{?(\\d+)}?"), "\\$$1")
                    },
                    fields = override.entries.mapNotNull { (k, v) -> k?.toString()?.takeIf { it in FIELD_KEYS }?.let { it to v } }.toMap(),
                )
            }
        }
    }

    /** A Clash document with a `proxies:` list ([overriddenContent] can apply an override to it). */
    private fun isClashProxyDocument(content: String): Boolean =
        runCatching { (Yaml().load<Any?>(content) as? Map<*, *>)?.get("proxies") is List<*> }.getOrDefault(false)

    /** Provider content with [override] fields applied to its Clash proxies (re-emitted as JSON). */
    private fun overriddenContent(content: String, override: ProviderOverride): String {
        if (override.fields.isEmpty()) return content
        val root = runCatching { Yaml().load<Any?>(content) as? Map<*, *> }.getOrNull() ?: return content
        val proxies = root["proxies"] as? List<*> ?: return content
        val json = JSONArray()
        proxies.forEach { item -> (item as? Map<*, *>)?.let { json.put(ProxyFormats.jsonOf(override.apply(it))) } }
        return JSONObject().put("proxies", json).toString()
    }

    /** Clash `filter` / `exclude-filter` (regexes, "`"-separated) and `exclude-type` ("|"-separated). */
    data class ProviderFilter(
        val include: List<Regex> = emptyList(),
        val exclude: List<Regex> = emptyList(),
        val excludeTypes: Set<String> = emptySet(),
    ) {
        fun keeps(node: ServerNode): Boolean = keeps(node.name, clashType(node))

        /** A provider proxy as a Clash map, [name] being the name it is listed under. */
        fun keeps(name: String, map: Map<*, *>): Boolean =
            keeps(name, map["type"]?.toString()?.let { ProxyFormats.normalizedType(it) ?: it.lowercase(Locale.ROOT) }.orEmpty())

        private fun keeps(name: String, type: String): Boolean {
            if (include.isNotEmpty() && include.none { it.containsMatchIn(name) }) return false
            if (exclude.any { it.containsMatchIn(name) }) return false
            return type !in excludeTypes
        }

        companion object {
            fun from(provider: Map<*, *>): ProviderFilter = ProviderFilter(
                include = regexes(provider["filter"]),
                exclude = regexes(provider["exclude-filter"]),
                excludeTypes = provider["exclude-type"]?.toString().orEmpty().split('|')
                    .map { it.trim().lowercase(Locale.ROOT) }.filter(String::isNotBlank)
                    .map { ProxyFormats.normalizedType(it) ?: it }.toSet(),
            )

            private fun regexes(raw: Any?): List<Regex> = raw?.toString().orEmpty().split('`')
                .filter(String::isNotBlank).mapNotNull { runCatching { Regex(it) }.getOrNull() }

            /** The Clash type name of [node] (ss, vless, hysteria2 …), as exclude-type spells it. */
            fun clashType(node: ServerNode): String {
                node.mihomoProxyJson.takeIf { it.isNotBlank() }?.let { raw ->
                    runCatching { JSONObject(raw).optString("type") }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
                }
                return when (val p = node.protocol.uppercase(Locale.ROOT)) {
                    "SHADOWSOCKS" -> "ss"
                    "SHADOWSOCKSR", "SSR" -> "ssr"
                    "SOCKS", "SOCKS5" -> "socks5"
                    "HTTP", "HTTP PROXY" -> "http"
                    else -> p.lowercase(Locale.ROOT)
                }
            }
        }
    }

    fun buildFilePreview(fileName: String, content: String, providerContents: List<ProviderContent> = emptyList()): ImportPreview {
        val cleanName = fileName.substringBeforeLast(".").ifBlank { "导入文件" }
        return buildGroupPreview(
            sourceValue = fileName,
            groupName = cleanName,
            groupType = ServerGroupType.Subscription,
            autoUpdate = false,
            content = content,
            providerContents = providerContents,
        )
    }

    /** [buildFilePreview] that also downloads the config's Clash proxy-providers. */
    suspend fun buildFilePreviewWithProviders(fileName: String, content: String): ImportPreview {
        val lines = content.lines().map { it.trim() }.filter { it.isNotBlank() }
        val allUrls = lines.isNotEmpty() &&
            lines.all { (it.startsWith("http://") || it.startsWith("https://")) && !looksLikeHttpProxyShareLink(it) }
        if (!allUrls) {
            return buildFilePreview(fileName, content, fetchProviderContents(content))
        }
        // A file that lists nothing but subscription URLs: fetch each one
        // (fetch-first, same rule as pasted lines) instead of parsing the
        // URLs as single HTTP nodes. Mixed files are subscription bodies,
        // where an http(s) line is a proxy node — those keep the old parsing.
        val cleanName = fileName.substringBeforeLast(".").ifBlank { "导入文件" }
        val groupId = stableGroupId(fileName)
        // T3-3: fetch each URL on its own — one bad URL used to fail the
        // whole file import and discard the good nodes with it.
        val (fetched, fetchFailures) = fetchSubscriptionPreviews(lines)
        return mergeFetchedNodes(
            sourceValue = fileName,
            group = ServerGroup(
                id = groupId,
                name = cleanName,
                type = ServerGroupType.Subscription,
                sourceUrl = fileName,
                updatedAt = "刚刚",
            ),
            autoUpdate = false,
            fetchedNodes = fetched.flatMap { it.nodes },
            subscription = SubscriptionItem(
                id = groupId,
                name = cleanName,
                type = "订阅",
                nodes = 0,
                updatedAt = "刚刚",
                updatedAtMs = System.currentTimeMillis(),
                nextSync = "文件导入",
                status = "已导入",
                autoUpdate = false,
                sourceUrl = null,
            ),
            fetchError = subscriptionFetchFailureNote(fetchFailures),
        )
    }

    fun buildSeedSubscriptionPreview(sourceUrl: String, nodeUrl: String): ImportPreview {
        val groupId = stableGroupId(sourceUrl)
        val groupName = sourceUrl.toHostLabel()
        val group = ServerGroup(
            id = groupId,
            name = groupName,
            type = ServerGroupType.Subscription,
            sourceUrl = sourceUrl,
            updatedAt = "刚刚",
        )
        val nodes = listOf(
            parseNodeLine(nodeUrl, groupId = groupId, sourceLabel = groupName, index = 1)
                ?.let(::markHiddenIfUnsupported)
                ?: error(tr("种子订阅中的单节点链接无法解析。", "Couldn't parse the single-node link in the seed subscription.", "Не удалось разобрать ссылку на узел в исходной подписке.")),
        )
        val visibleNodeCount = nodes.count { !it.hiddenUnsupported }
        val hiddenUnsupportedNodeCount = nodes.count { it.hiddenUnsupported }
        return ImportPreview(
            input = sourceUrl,
            group = group,
            nodes = nodes,
            subscription = SubscriptionItem(
                id = groupId,
                name = groupName,
                type = "订阅",
                nodes = visibleNodeCount,
                updatedAt = "刚刚",
                updatedAtMs = System.currentTimeMillis(),
                nextSync = "手动",
                status = "已导入",
                autoUpdate = true,
                sourceUrl = sourceUrl,
            ),
            summary = buildImportSummary(
                nodeCount = visibleNodeCount,
                autoUpdate = true,
                sourceValue = sourceUrl,
                hiddenUnsupportedNodeCount = hiddenUnsupportedNodeCount,
                hiddenReason = firstHiddenReason(nodes),
            ),
            hiddenUnsupportedNodeCount = hiddenUnsupportedNodeCount,
        )
    }

    private suspend fun buildSubscriptionPreview(sourceUrl: String): ImportPreview {
        val preview = fetchSubscriptionPreview(sourceUrl)
        // Plain-HTTP subscriptions work, but their content (node passwords)
        // crosses the network unencrypted: say so on the confirmation screen.
        return if (sourceUrl.trim().startsWith("http://", ignoreCase = true)) {
            preview.copy(summary = preview.summary + PLAIN_HTTP_NOTE)
        } else {
            preview
        }
    }

    /**
     * Shows [preview] as [name]: the subscription group, its entry and the
     * label on its nodes. Unchanged for a blank name or a single node.
     */
    fun withDisplayName(preview: ImportPreview, name: String?): ImportPreview {
        val label = name?.trim()?.takeIf { it.isNotEmpty() } ?: return preview
        if (preview.group.type != ServerGroupType.Subscription) return preview
        return preview.copy(
            group = preview.group.copy(name = label),
            subscription = preview.subscription?.copy(name = label),
            nodes = preview.nodes.map { it.copy(subscription = label) },
        )
    }

    /** The name the app gives a subscription it has no other name for (see [withProviderProfile]). */
    fun defaultSubscriptionName(sourceUrl: String): String = sourceUrl.toHostLabel()

    private fun withProviderProfile(preview: ImportPreview, profile: ProviderProfile): ImportPreview {
        val named = withDisplayName(preview, profile.title)
        val site = profile.webPageUrl ?: return named
        return named.copy(subscription = named.subscription?.copy(webPageUrl = site))
    }

    const val PLAIN_HTTP_NOTE = " 此订阅使用未加密的 HTTP 链接，节点信息在传输中可能被他人看到或篡改，建议向服务商索取 https 链接。"

    /**
     * T3-3 (2026-12-05): fetch each subscription URL on its own, so one
     * bad URL cannot sink the whole paste / file import. Returns the
     * previews that fetched fine and, for each URL that failed, the URL
     * with its reason — the caller merges the good nodes and reports the
     * failures in the summary instead of throwing. (The batch path in
     * MallocGfwApp.importBatchSubscriptions already does per-URL
     * runCatching; this is the same rule for the mixed-paste and
     * all-URL-file paths.)
     */
    private suspend fun fetchSubscriptionPreviews(
        urls: List<String>,
    ): Pair<List<ImportPreview>, List<Pair<String, String>>> {
        val results = urls.distinct().map { url ->
            url to runCatching { fetchSubscriptionPreview(url) }
        }
        val succeeded = results.mapNotNull { it.second.getOrNull() }
        val failed = results.mapNotNull { (url, result) ->
            result.exceptionOrNull()?.let { url to (it.message ?: tr("拉取失败", "Fetch failed", "Не удалось загрузить")) }
        }
        return succeeded to failed
    }

    /**
     * T3-3: the summary note for subscription URLs that failed to fetch.
     * Null when nothing failed.
     */
    private fun subscriptionFetchFailureNote(failures: List<Pair<String, String>>): String? {
        if (failures.isEmpty()) return null
        val detail = failures.joinToString("；") { (url, reason) -> "$url（$reason）" }
        return tr(
            "以下订阅链接拉取失败，已跳过：$detail",
            "These subscription links failed to fetch and were skipped: $detail",
            "Не удалось загрузить следующие ссылки подписок, они пропущены: $detail",
        )
    }

    private suspend fun fetchSubscriptionPreview(sourceUrl: String): ImportPreview {
        val requestProfile = selectSubscriptionRequestProfile(sourceUrl)
        val autoUpdate = shouldAutoRefreshSubscription(sourceUrl)
        suspend fun fetch(profile: ResourceFetchClient.RequestProfile) = withContext(Dispatchers.IO) {
            ResourceFetchClient.fetchTextWithHeaders(
                url = sourceUrl,
                connectTimeoutMs = SUBSCRIPTION_CONNECT_TIMEOUT_MS,
                readTimeoutMs = SUBSCRIPTION_READ_TIMEOUT_MS,
                label = "订阅链接",
                requestProfile = profile,
            )
        }
        suspend fun preview(content: String) = buildGroupPreview(
            sourceValue = sourceUrl,
            groupName = sourceUrl.toHostLabel(),
            groupType = ServerGroupType.Subscription,
            autoUpdate = autoUpdate,
            content = content,
            providerContents = fetchProviderContents(content),
        )
        // Traffic and expiry, from whichever response carried them: panels send
        // the header to the clients they know, so one of the two may lack it.
        var reportedUsage: SubscriptionUsage? = null
        // The provider's own name and website, the same way.
        var reportedProfile: ProviderProfile? = null
        fun withUsage(preview: ImportPreview): ImportPreview {
            val withProfile = reportedProfile?.let { withProviderProfile(preview, it) } ?: preview
            val usage = reportedUsage ?: return withProfile
            val subscription = withProfile.subscription ?: return withProfile
            return if (subscription.usage != null) withProfile else withProfile.copy(subscription = subscription.copy(usage = usage))
        }
        suspend fun attempt(profile: ResourceFetchClient.RequestProfile) = runCatching {
            val response = fetch(profile)
            val usage = SubscriptionUsage.parse(response.headers["subscription-userinfo"])
            if (usage != null && reportedUsage == null) reportedUsage = usage
            if (reportedProfile == null) reportedProfile = ProviderProfile.parse(response.headers)
            if (looksLikeWebPage(response.text)) error(WEB_PAGE_ERROR)
            preview(response.text).let { built ->
                built.copy(subscription = built.subscription?.copy(usage = usage))
            }
        }
        val first = attempt(requestProfile)
        if (requestProfile != ResourceFetchClient.RequestProfile.DEFAULT) return withUsage(first.getOrThrow())
        // One-time (signed snapshot) links can't be fetched twice.
        if (!autoUpdate && first.isSuccess) return withUsage(first.getOrThrow())
        // Panels pick the format from the User-Agent: unknown clients often get a
        // reduced base64 list (no TUIC, AnyTLS…), a web page or an error, while
        // Clash Meta clients get the full list. Ask both ways, keep the fuller one.
        val second = attempt(ResourceFetchClient.RequestProfile.CLASH_META_SUBSCRIPTION)
        fun usable(result: Result<ImportPreview>) = result.getOrNull()?.nodes?.count { !it.hiddenUnsupported } ?: -1
        return when {
            usable(second) > usable(first) -> withUsage(second.getOrThrow())
            first.isSuccess -> withUsage(first.getOrThrow())
            else -> throw first.exceptionOrNull()!!
        }
    }

    private const val WEB_PAGE_ERROR = "订阅地址返回的是网页而不是节点列表，请确认复制的是订阅链接（而不是订阅页面地址）。"

    private fun looksLikeWebPage(content: String): Boolean {
        val head = content.trimStart().take(64).lowercase(Locale.ROOT)
        return head.startsWith("<!doctype html") || head.startsWith("<html")
    }

    private fun buildLocalPreview(nodeUrl: String): ImportPreview {
        val node = parseNodeLine(
            raw = nodeUrl,
            groupId = LOCAL_GROUP_ID,
            sourceLabel = "Local",
            index = 1,
        )?.let(::markHiddenIfUnsupported)
            ?: error(tr("当前仅支持可解析的 VLESS / VMess / Trojan / Shadowsocks / SSR / SOCKS / HTTP / Hysteria2 单节点。", "Only valid single VLESS / VMess / Trojan / Shadowsocks / SSR / SOCKS / HTTP / Hysteria2 nodes are supported.", "Поддерживаются только корректные отдельные узлы VLESS / VMess / Trojan / Shadowsocks / SSR / SOCKS / HTTP / Hysteria2."))
        return ImportPreview(
            input = nodeUrl,
            group = ServerGroup(
                id = LOCAL_GROUP_ID,
                name = "Local",
                type = ServerGroupType.Local,
                updatedAt = "刚刚",
            ),
            nodes = listOf(node),
            summary = buildImportSummary(
                nodeCount = if (node.hiddenUnsupported) 0 else 1,
                autoUpdate = true,
                sourceValue = nodeUrl,
                hiddenUnsupportedNodeCount = if (node.hiddenUnsupported) 1 else 0,
                hiddenReason = firstHiddenReason(listOf(node)),
            ),
            hiddenUnsupportedNodeCount = if (node.hiddenUnsupported) 1 else 0,
        )
    }

    private fun buildGroupPreview(
        sourceValue: String,
        groupName: String,
        groupType: ServerGroupType,
        autoUpdate: Boolean,
        content: String,
        providerContents: List<ProviderContent> = emptyList(),
    ): ImportPreview {
        val sourceId = if (groupType == ServerGroupType.Local) LOCAL_GROUP_ID else stableGroupId(sourceValue)
        val group = ServerGroup(
            id = sourceId,
            name = groupName,
            type = groupType,
            sourceUrl = if (groupType == ServerGroupType.Subscription) sourceValue else null,
            updatedAt = "刚刚",
        )
        skippedTypes.get().clear()
        skippedProviders.get().clear()
        refusedChains.get().clear()
        ignoredFeatures.get().clear()
        // One list per part: links (pre-proxy, fallback) only point inside their own part.
        val parsedParts = (listOf(ProviderContent(content)) + providerContents).map { part ->
            runCatching {
                parseSubscriptionNodes(overriddenContent(part.content, part.override), groupId = sourceId, sourceLabel = groupName)
            }
                .getOrElse { if (part.content === content) throw it else emptyList() }
                .map { node -> part.override.rename(node.name).let { if (it == node.name) node else node.copy(name = it) } }
                .filter(part.filter::keeps)
        }
        val uniqueNodes = withUniqueIdsByPart(parsedParts)
        val skipped = skippedTypes.get().toList()
        val unreadableProviders = skippedProviders.get().toList()
        // Fronts can be hidden (unsupported), filtered out or dropped as
        // decorative: nodes dialing through them are left out, not run direct.
        val nodes = withoutBrokenChains(uniqueNodes.filterNot(::isDecorativeNode).map(::markHiddenIfUnsupported))
        val brokenChains = refusedChains.get().toList()
        val visibleNodeCount = nodes.count { !it.hiddenUnsupported }
        val hiddenUnsupportedNodeCount = nodes.count { it.hiddenUnsupported }
        // A provider that has cut the subscription off often still answers, with
        // notice "nodes" ("订阅已失效…", 127.0.0.1). Taking them would replace the
        // nodes that still work, so a list of nothing else fails like an error.
        val noticeName = noticeOnlyName(uniqueNodes, nodes)
        if (nodes.isNotEmpty()) require(noticeName == null) { noticeOnlyMessage(noticeName.orEmpty()) }

        require(nodes.isNotEmpty()) {
            if (brokenChains.isNotEmpty()) {
                return@require "没有可用节点：${brokenChains.size} 个节点的前置代理链无法使用（${brokenChains.distinct().take(2).joinToString("；")}）。"
            }
            if (skipped.isNotEmpty()) {
                return@require "没有可用节点：${skipped.size} 个节点的协议暂不支持（${skipped.distinct().take(3).joinToString("、")}）。"
            }
            if (groupType == ServerGroupType.Subscription && shouldAutoRefreshSubscription(sourceValue).not()) {
                when {
                    containsRegularClientBlock(content) -> {
                        tr("当前设备上的订阅请求仍被服务端识别为非 Shadowrocket 客户端，未返回真实节点。", "The server still treats this device's request as a non-Shadowrocket client and returned no real nodes.", "Сервер по-прежнему считает запрос с этого устройства не клиентом Shadowrocket и не вернул настоящие узлы.")
                    }
                    containsExpiredSnapshotNotice(content) -> {
                        tr("订阅链接已过期或已失效。该链接只支持一次性使用，请重新打开提供订阅的页面获取最新链接。", "The subscription link has expired. It works only once: open the page that provides the subscription again to get a new link.", "Срок действия ссылки подписки истёк. Она одноразовая: откройте страницу подписки снова и получите новую ссылку.")
                    }
                    noticeName != null -> noticeOnlyMessage(noticeName)
                    else -> {
                        tr("订阅链接未返回可用节点。该链接是一次性快照链接，当前返回内容与 Shadowrocket 实际收到的数据不一致。", "The subscription link returned no usable nodes. It is a one-time snapshot link, and what it returns differs from what Shadowrocket receives.", "Ссылка подписки не вернула рабочих узлов. Это одноразовая ссылка-снимок, и её содержимое отличается от того, что получает Shadowrocket.")
                    }
                }
            } else {
                noticeName?.let(::noticeOnlyMessage)
                    ?: tr("没有从导入内容中解析出可用节点。", "No usable nodes were found in the imported content.", "В импортированных данных не найдено рабочих узлов.")
            }
        }

        return ImportPreview(
            input = sourceValue,
            group = group,
            nodes = nodes,
            subscription = if (groupType == ServerGroupType.Subscription) {
                SubscriptionItem(
                    id = sourceId,
                    name = groupName,
                    type = "订阅",
                    nodes = visibleNodeCount,
                    updatedAt = "刚刚",
                    updatedAtMs = System.currentTimeMillis(),
                    nextSync = if (autoUpdate) "手动" else "文件导入",
                    status = "已导入",
                    autoUpdate = autoUpdate,
                    sourceUrl = if (sourceValue.startsWith("http")) sourceValue else null,
                )
            } else {
                null
            },
            summary = buildImportSummary(
                nodeCount = visibleNodeCount,
                autoUpdate = autoUpdate,
                sourceValue = sourceValue,
                hiddenUnsupportedNodeCount = hiddenUnsupportedNodeCount,
                hiddenReason = firstHiddenReason(nodes),
            ) + skippedSummary(skipped) + ignoredSummary(ignoredFeatures.get().toList()) +
                providerSummary(unreadableProviders) + chainSummary(brokenChains),
            hiddenUnsupportedNodeCount = hiddenUnsupportedNodeCount,
        )
    }

    /** Proxy entries of a type no bundled core runs, collected while parsing. */
    private val skippedTypes: ThreadLocal<MutableList<String>> = ThreadLocal.withInitial { mutableListOf() }

    /**
     * Clash-only settings that were dropped on import (port hopping, a
     * dialer-proxy front that only exists inside the file). Reported in the
     * summary: the node still runs, but not exactly as the file said.
     */
    private val ignoredFeatures: ThreadLocal<MutableList<String>> = ThreadLocal.withInitial { mutableListOf() }

    private val skippedProviders: ThreadLocal<MutableList<String>> = ThreadLocal.withInitial { mutableListOf() }

    /**
     * A freedom outbound that only goes direct. Every key, on the outbound, in
     * its settings and in its streamSettings / sockopt, must be absent or
     * written as Xray's own default, which behaves the same as leaving it out
     * (see [FREEDOM_DEFAULTS]). Anything else (redirect, proxyProtocol 1/2,
     * finalRules, fragment, another domain strategy, a mark, an interface,
     * Fast Open forced on or off, a dialer of its own, a sendThrough address …)
     * changes how it connects.
     */
    private fun isPlainFreedom(outbound: JSONObject): Boolean = isDefault(outbound, FREEDOM_DEFAULTS)

    /** A default: what an explicitly written value must be to change nothing. */
    private sealed interface XrayDefault
    private object AnyValue : XrayDefault // changes nothing on the wire (tag, protocol, user level)
    private object Empty : XrayDefault // absent, null, "", {} or []
    private class OneOf(vararg val values: Any) : XrayDefault
    private class Nested(val keys: Map<String, XrayDefault>) : XrayDefault

    private val FREEDOM_SOCKOPT = Nested(
        mapOf(
            "domainStrategy" to OneOf("AsIs"),
            "dialerProxy" to Empty,
            "mark" to OneOf(0),
            // 0 keeps the system's setting (as leaving it out); false forces it off.
            "tcpFastOpen" to OneOf(0),
            "tproxy" to OneOf("off"),
            "tcpMptcp" to OneOf(false),
            "interface" to Empty,
            "tcpCongestion" to Empty,
            "addressPortStrategy" to OneOf("none"),
        ),
    )

    private val FREEDOM_DEFAULTS = Nested(
        mapOf(
            "tag" to AnyValue,
            "protocol" to AnyValue,
            // Xray treats 0.0.0.0 as no source binding. It binds explicitly to ::.
            "sendThrough" to OneOf("0.0.0.0"),
            // The outbound's own target strategy (newer Xray) and the settings' older one.
            "targetStrategy" to OneOf("AsIs"),
            "settings" to Nested(
                mapOf(
                    "userLevel" to AnyValue,
                    "targetStrategy" to OneOf("AsIs"),
                    "domainStrategy" to OneOf("AsIs"),
                    "redirect" to Empty,
                    "noises" to Empty,
                    "finalRules" to Empty,
                    "proxyProtocol" to OneOf(0),
                ),
            ),
            "streamSettings" to Nested(
                mapOf(
                    "network" to OneOf("tcp", "raw"),
                    "security" to OneOf("none"),
                    "sockopt" to FREEDOM_SOCKOPT,
                ),
            ),
            "mux" to Nested(mapOf("enabled" to OneOf(false), "concurrency" to AnyValue, "xudpConcurrency" to AnyValue, "xudpProxyUDP443" to AnyValue)),
        ),
    )

    private fun isEmptyValue(value: Any?) = value == null || value == JSONObject.NULL ||
        (value is JSONObject && value.length() == 0) || (value is JSONArray && value.length() == 0) ||
        (value is String && value.isBlank())

    private fun isDefault(value: Any?, default: XrayDefault): Boolean = when (default) {
        AnyValue -> true
        Empty -> isEmptyValue(value)
        is OneOf -> isEmptyValue(value) || default.values.any { expected ->
            when (expected) {
                is Number -> (value as? Number)?.toDouble() == expected.toDouble() || value?.toString()?.trim() == expected.toString()
                is Boolean -> value == expected || value?.toString()?.trim()?.equals(expected.toString(), ignoreCase = true) == true
                else -> value?.toString()?.trim()?.equals(expected.toString(), ignoreCase = true) == true
            }
        }
        is Nested -> isEmptyValue(value) || (value is JSONObject && value.keys().asSequence().all { key ->
            default.keys[key]?.let { isDefault(value.opt(key), it) } == true
        })
    }

    /**
     * [nodes] without the visible ones whose pre-proxy chain can't run now
     * that hidden and filtered nodes are known (a front that is hidden, or
     * not in the list), noted in [refusedChains]. Repeated, since leaving one
     * out breaks the chains that go through it.
     */
    private fun withoutBrokenChains(nodes: List<ServerNode>): List<ServerNode> {
        var kept = nodes
        while (true) {
            val broken = kept.filter { !it.hiddenUnsupported && it.preProxyNodeId.isNotBlank() }
                .mapNotNull { node -> XrayConfigFactory.preProxyChain(node, kept).problem?.let { node to it } }
            if (broken.isEmpty()) return kept
            broken.forEach { (node, problem) -> refusedChains.get().add("${node.name}：$problem") }
            val ids = broken.map { it.first.id }.toSet()
            kept = kept.filterNot { it.id in ids }
        }
    }

    /** Nodes left out because their pre-proxy chain can't run (a loop, too long). */
    private val refusedChains: ThreadLocal<MutableList<String>> = ThreadLocal.withInitial { mutableListOf() }

    private fun chainSummary(reasons: List<String>): String {
        if (reasons.isEmpty()) return ""
        return " 另有 ${reasons.size} 个节点的前置代理链无法使用，未导入（${reasons.distinct().take(2).joinToString("；")}）。"
    }

    private fun providerSummary(names: List<String>): String {
        if (names.isEmpty()) return ""
        return " 另有 ${names.size} 个本地文件提供者无法读取（${names.distinct().take(3).joinToString("、")}）。"
    }

    private fun skippedSummary(types: List<String>): String {
        if (types.isEmpty()) return ""
        return " 另有 ${types.size} 个节点的协议暂不支持（${types.distinct().take(3).joinToString("、")}）。"
    }

    /** Clash-only settings that were left out, said out loud instead of silently dropped. */
    private fun ignoredSummary(features: List<String>): String {
        if (features.isEmpty()) return ""
        return " ${features.size} 个节点的 Clash 专属设置已忽略（${features.distinct().take(3).joinToString("、")}），这些设置 Xray 无法表达。"
    }

    /** Downloads the HTTP proxy-providers a Clash config points at (inline ones are parsed directly). */
    private suspend fun fetchProviderContents(content: String): List<ProviderContent> {
        if (!Regex("(?m)^proxy-providers\\s*:").containsMatchIn(content)) return emptyList()
        val providers = runCatching { (Yaml().load<Any?>(content) as? Map<*, *>)?.get("proxy-providers") as? Map<*, *> }
            .getOrNull() ?: return emptyList()
        val targets = providers.mapNotNull { (name, provider) ->
            val map = provider as? Map<*, *> ?: return@mapNotNull null
            val url = map["url"]?.toString()?.takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: return@mapNotNull null
            ProviderTarget(name.toString(), url, ProviderFilter.from(map), ProviderOverride.from(map))
        }
        // Providers sharing a link share one download, each keeping its own
        // name, filters and override.
        val urls = targets.map { it.url }.distinct().take(MAX_PROVIDERS)
        val downloads = withContext(Dispatchers.IO) {
            urls.associateWith { url ->
                runCatching {
                    ResourceFetchClient.fetchText(
                        url = url,
                        connectTimeoutMs = SUBSCRIPTION_CONNECT_TIMEOUT_MS,
                        readTimeoutMs = SUBSCRIPTION_READ_TIMEOUT_MS,
                        label = tr("订阅提供者", "Subscription provider", "Провайдер подписки"),
                        requestProfile = ResourceFetchClient.RequestProfile.DEFAULT,
                    )
                }.getOrNull()
            }
        }
        return targets.mapNotNull { target ->
            downloads[target.url]?.let { ProviderContent(it, target.filter, target.override, target.name) }
        }
    }

    private data class ProviderTarget(val name: String, val url: String, val filter: ProviderFilter, val override: ProviderOverride)

    private const val MAX_PROVIDERS = 20

    private fun buildImportSummary(
        nodeCount: Int,
        autoUpdate: Boolean,
        sourceValue: String,
        hiddenUnsupportedNodeCount: Int,
        hiddenReason: String? = null,
    ): String {
        val base = buildString {
            append("解析完成，共检测到 $nodeCount 个可用节点。")
            if (hiddenUnsupportedNodeCount > 0) {
                append(" 已隐藏 $hiddenUnsupportedNodeCount 个当前内核无法使用的节点")
                append(hiddenReason?.let { "（$it）。" } ?: "。")
            }
        }
        if (!sourceValue.startsWith("http", ignoreCase = true) || autoUpdate) {
            return base
        }
        return "$base 该链接包含时效签名，已按静态快照导入，不参与后续刷新。"
    }

    private fun markHiddenIfUnsupported(node: ServerNode): ServerNode {
        return node.copy(hiddenUnsupported = NodeCompatibility.coreIncompatibility(node) != null)
    }

    private fun firstHiddenReason(nodes: List<ServerNode>): String? {
        return nodes.asSequence().filter { it.hiddenUnsupported }
            .mapNotNull(NodeCompatibility::coreIncompatibility).firstOrNull()
    }

    private fun shouldAutoRefreshSubscription(sourceUrl: String): Boolean {
        val uri = runCatching { URI(sourceUrl) }.getOrNull() ?: return true
        val query = parseQuery(uri.rawQuery)
        if (query.isEmpty()) return true
        val listFormat = query["list"]?.firstOrNull()?.lowercase(Locale.ROOT)
        if (listFormat == "shadowrocket") return false
        val signatureKeys = setOf("sig", "sign", "signature", "token", "auth", "key")
        val timeKeys = setOf("t", "ts", "timestamp", "expires", "expire", "exp", "e")
        val hasSignature = query.keys.any { key ->
            val normalized = key.lowercase(Locale.ROOT)
            normalized in signatureKeys || normalized.endsWith("sig") || normalized.endsWith("token")
        }
        val hasExpiry = query.keys.any { key ->
            val normalized = key.lowercase(Locale.ROOT)
            normalized in timeKeys || normalized.contains("expire")
        }
        return !(hasSignature && hasExpiry)
    }

    /**
     * Clash `fingerprint` pins the server certificate by SHA-256,
     * which maps to Xray's pinnedPeerCertSha256. Ignore values that are not
     * a SHA-256 hex digest (some configs misuse it for uTLS fingerprints).
     */
    private fun Map<*, *>.clashCertificatePin(): String {
        val value = string("fingerprint")?.trim().orEmpty().replace(":", "")
        return value.takeIf { it.length == 64 && it.all { ch -> ch.isDigit() || ch.lowercaseChar() in 'a'..'f' } }
            .orEmpty()
    }

    private fun selectSubscriptionRequestProfile(sourceUrl: String): ResourceFetchClient.RequestProfile {
        val uri = runCatching { URI(sourceUrl) }.getOrNull() ?: return ResourceFetchClient.RequestProfile.DEFAULT
        val query = parseQuery(uri.rawQuery)
        val listFormat = query["list"]?.firstOrNull()?.lowercase(Locale.ROOT)
        return when (listFormat) {
            "shadowrocket" -> ResourceFetchClient.RequestProfile.SHADOWROCKET_SUBSCRIPTION
            else -> ResourceFetchClient.RequestProfile.DEFAULT
        }
    }

    private fun parseSubscriptionNodes(
        content: String,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        val payload = normalizeSubscriptionPayload(content)
        parseJsonSubscription(payload, groupId, sourceLabel).takeIf { it.isNotEmpty() }?.let { return it }
        parseYamlSubscription(payload, groupId, sourceLabel).takeIf { it.isNotEmpty() }?.let { return it }
        val wireGuardSections = ProxyFormats.surgeWireGuardSections(payload)
        return decodeLineBasedSubscription(payload)
            .mapIndexedNotNull { index, raw ->
                ProxyFormats.surgeWireGuardLine(raw, wireGuardSections)
                    ?.let { parseClashProxyMap(it, groupId, sourceLabel, index + 1) }
                    ?: parseNodeLine(raw, groupId = groupId, sourceLabel = sourceLabel, index = index + 1)
            }
    }

    private fun normalizeSubscriptionPayload(content: String): String {
        val trimmed = content.trim()
        if (trimmed.isBlank()) return trimmed
        return when {
            looksStructuredPayload(trimmed) -> trimmed
            trimmed.contains("://") -> trimmed
            else -> {
                val cleaned = trimmed.replace("\\s+".toRegex(), "")
                runCatching { decodeBase64Flexible(cleaned, tr("订阅内容", "Subscription content", "Содержимое подписки")) }.getOrElse { error ->
                    // Surge / Loon / Quantumult X configs are plain "name = type, …" lines.
                    val isConf = trimmed.lineSequence().any { ProxyFormats.fromConfLine(it) != null } ||
                        ProxyFormats.surgeWireGuardSections(trimmed).isNotEmpty()
                    if (isConf) trimmed else throw error
                }
            }
        }
    }

    private fun decodeLineBasedSubscription(payload: String): List<String> {
        return payload.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toList()
    }

    private fun looksStructuredPayload(raw: String): Boolean {
        val trimmed = raw.trimStart()
        return trimmed.startsWith("{") ||
            trimmed.startsWith("[") ||
            Regex("(?m)^proxies\\s*:").containsMatchIn(raw) ||
            Regex("(?m)^proxy-providers\\s*:").containsMatchIn(raw) ||
            Regex("(?m)^(outbounds|endpoints)\\s*:").containsMatchIn(raw) ||
            Regex("(?m)^servers\\s*:").containsMatchIn(raw)
    }

    private fun parseNodeLine(
        raw: String,
        groupId: String,
        sourceLabel: String,
        index: Int,
    ): ServerNode? {
        return when {
            // Links for protocols without an Xray equivalent (TUIC, AnyTLS, Hysteria v1, SS plugins).
            ProxyFormats.handlesShareLink(raw) || ProxyFormats.isShadowsocksPluginLink(raw) -> {
                val map = ProxyFormats.fromShareLink(raw) ?: return null
                parseClashProxyMap(map, groupId, sourceLabel, index)?.let { node ->
                    node.copy(id = "${groupId}_${index}_${stableSuffix(raw)}", rawUri = raw.trim())
                }
            }
            raw.startsWith("vmess://", ignoreCase = true) || raw.startsWith("vless://", ignoreCase = true) -> {
                runCatching {
                    // Fails here, at import, for links no core can run (e.g. QUIC transport).
                    ManualNodeFactory.prefillFromShareLink(raw)
                    if (raw.startsWith("vmess://", ignoreCase = true)) {
                        parseVmessNode(raw, groupId, sourceLabel, index)
                    } else {
                        parseVlessNode(raw, groupId, sourceLabel, index)
                    }
                }.getOrElse { skipType(raw.substringBefore("://") + "（" + (it.message ?: "格式错误") + "）"); null }
            }
            ManualNodeFactory.supportsShareLink(raw) -> {
                parseShareLinkNode(raw, groupId, sourceLabel, index)
                    ?: run { skipType(raw.substringBefore("://")); null }
            }
            // Surge / Loon / Quantumult X proxy lines.
            else -> ProxyFormats.fromConfLine(raw)?.let { parseClashProxyMap(it, groupId, sourceLabel, index) }
        }
    }

    private fun parseShareLinkNode(
        raw: String,
        groupId: String,
        sourceLabel: String,
        index: Int,
    ): ServerNode? {
        return runCatching {
            val node = ManualNodeFactory.buildNodeFromShareLink(raw)
            val normalizedName = node.name.ifBlank { "$sourceLabel #$index" }
            node.copy(
                id = "${groupId}_${index}_${stableSuffix(raw)}",
                groupId = groupId,
                name = normalizedName,
                code = buildCode(node.address, index),
                subscription = sourceLabel,
                description = if (groupId == LOCAL_GROUP_ID) "本地导入单节点" else "来自订阅组 $sourceLabel",
                rawUri = raw.trim(),
            )
        }.getOrNull()
    }

    /**
     * Shape test (C1/C2 follow-up): an http(s) URL that is a single HTTP
     * proxy node share link, not a subscription. Pure fetch-first (27a5c89)
     * broke paste-import of HTTP nodes — `http://user:pass@host:port#name`
     * was fetched as a subscription, hung on the read timeout and failed
     * the whole preview (see severalPastedLinksAreImportedTogether).
     *
     * The discriminator is the path: a subscription URL always carries one
     * (`/api`, `/sub`, …), a node link is bare. Within a bare URL, a
     * fragment names the node (`#three`), and an explicit port plus
     * userInfo is a proxy credential — either marks a node. A bare host
     * with neither (`https://user:pass@sub.example.com`,
     * `https://sub.example.com:8443`) stays fetch-first: the first is a
     * Basic-Auth subscription, the second is ambiguous and fetch-first
     * errors honestly instead of silently minting a node.
     */
    internal fun looksLikeHttpProxyShareLink(url: String): Boolean {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        val parsed = runCatching { URI(url) }.getOrNull() ?: return false
        val path = parsed.path.orEmpty()
        if (path.isNotEmpty() && path != "/") return false
        if (!parsed.fragment.isNullOrBlank()) return true
        return parsed.port != -1 && !parsed.userInfo.isNullOrBlank()
    }

    private fun parseJsonSubscription(
        payload: String,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        val trimmed = payload.trimStart()
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return emptyList()
        return runCatching {
            if (trimmed.startsWith("{")) {
                parseJsonRoot(JSONObject(payload), groupId, sourceLabel)
            } else {
                parseJsonArray(JSONArray(payload), groupId, sourceLabel)
            }
        }.getOrDefault(emptyList())
    }

    private fun parseJsonRoot(
        root: JSONObject,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        val nodes = mutableListOf<ServerNode>()
        root.optJSONArray("servers")?.let { nodes += parseSip008Array(it, groupId, sourceLabel) }
        root.optJSONArray("proxies")?.let { proxies ->
            nodes += parseClashProxyArray(proxies, groupId, sourceLabel)
        }
        // Xray / v2rayN full config: one node per proxy outbound, named by "remarks".
        val outbounds = root.optJSONArray("outbounds")
        if (outbounds != null && (0 until outbounds.length()).any { outbounds.optJSONObject(it)?.has("protocol") == true }) {
            val byTag = mutableMapOf<String, ServerNode>()
            val dialers = mutableListOf<Pair<ServerNode, String>>()
            for (i in 0 until outbounds.length()) {
                val outbound = outbounds.optJSONObject(i) ?: continue
                val node = parseXrayOutbound(outbound, root.optString("remarks"), groupId, sourceLabel, i + 1) ?: continue
                nodes += node
                outbound.optString("tag").takeIf { it.isNotBlank() }?.let { byTag[it] = node }
                outbound.optJSONObject("streamSettings")?.optJSONObject("sockopt")?.optString("dialerProxy")
                    ?.takeIf { it.isNotBlank() }?.let { dialers += node to it }
            }
            // sockopt.dialerProxy between two proxy outbounds → the app's pre-proxy chain.
            val outboundByTag = (0 until outbounds.length()).mapNotNull { outbounds.optJSONObject(it) }
                .filter { it.optString("tag").isNotBlank() }
                .associateBy { it.optString("tag") }
            val unreachable = mutableSetOf<String>()
            dialers.forEach { (node, tag) ->
                val front = byTag[tag] ?: run {
                    val target = outboundByTag[tag]
                    val protocol = target?.optString("protocol")?.lowercase(Locale.ROOT)
                    // A freedom outbound with nothing of its own is going direct, as
                    // without a front; redirect, fragment, a domain strategy, its own
                    // stream or dialer … would be lost, so those aren't.
                    if (protocol == "freedom" && isPlainFreedom(target)) return@forEach
                    val reason = when (protocol) {
                        null -> "找不到前置出站 $tag"
                        "freedom" -> "前置出站 $tag 带有额外设置（如 redirect、fragment），无法保留"
                        in setOf("blackhole", "dns", "loopback") -> "前置出站 $tag 是 $protocol 出站，不能作为前置"
                        else -> "前置出站 $tag 无法导入"
                    }
                    // Never run without the front it asks for.
                    refusedChains.get().add("${node.name}：$reason")
                    unreachable += node.id
                    return@forEach
                }
                val index = nodes.indexOfFirst { it.id == node.id }
                // Itself as its front (A → A) is a loop like any other: checked below.
                if (index >= 0) nodes[index] = nodes[index].copy(preProxyNodeId = front.id)
            }
            // A chain that loops (A → B → A) or is too long can't run as the
            // config says: those nodes are left out, with the reason.
            nodes.removeAll { it.id in unreachable }
            // A node whose front was left out would dial directly: left out too, and so on up the chain.
            while (true) {
                val ids = nodes.map { it.id }.toSet()
                val orphans = nodes.filter { it.preProxyNodeId.isNotBlank() && it.preProxyNodeId !in ids }
                if (orphans.isEmpty()) break
                orphans.forEach { refusedChains.get().add("${it.name}：前置节点未导入") }
                val orphanIds = orphans.map { it.id }.toSet()
                nodes.removeAll { it.id in orphanIds }
            }
            val chained = nodes.toList()
            return nodes.filter { node ->
                val problem = XrayConfigFactory.preProxyChain(node, chained).problem ?: return@filter true
                refusedChains.get().add("${node.name}：$problem")
                false
            }
        }
        root.optJSONArray("outbounds")?.let { nodes += parseSingBoxOutboundArray(it, groupId, sourceLabel) }
        // sing-box 1.11+ keeps WireGuard under "endpoints".
        root.optJSONArray("endpoints")?.let { nodes += parseSingBoxOutboundArray(it, groupId, sourceLabel) }
        return nodes
    }

    private fun parseJsonArray(
        array: JSONArray,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        val nodes = mutableListOf<ServerNode>()
        for (i in 0 until array.length()) {
            when (val item = array.opt(i)) {
                is String -> parseNodeLine(item, groupId, sourceLabel, i + 1)?.let(nodes::add)
                is JSONObject -> {
                    // An array of full Xray configs, or of Clash proxy maps.
                    val wrapped = if (item.has("outbounds")) item else JSONObject().put("proxies", JSONArray().put(item))
                    val batch = parseJsonRoot(wrapped, groupId, sourceLabel)
                    val ids = batch.associate { it.id to "${it.id}_$i" }
                    nodes += batch.map { node ->
                        node.copy(id = ids.getValue(node.id), preProxyNodeId = ids[node.preProxyNodeId] ?: node.preProxyNodeId)
                    }
                }
            }
        }
        return nodes
    }

    private fun parseYamlSubscription(
        payload: String,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        if (!Regex("(?m)^(proxies|proxy-providers|outbounds|endpoints|servers)\\s*:").containsMatchIn(payload)) return emptyList()
        return runCatching {
            val root = Yaml().load<Any?>(payload)
            when (root) {
                is Map<*, *> -> parseYamlRoot(root, groupId, sourceLabel)
                is List<*> -> parseYamlList(root, groupId, sourceLabel)
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
    }

    private fun parseYamlRoot(
        root: Map<*, *>,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> = parseYamlRootWithProviders(root, groupId, sourceLabel)

    private fun parseYamlRootWithProviders(
        root: Map<*, *>,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        val nodes = mutableListOf<ServerNode>()
        (root["servers"] as? List<*>)?.let { nodes += parseSip008List(it, groupId, sourceLabel) }
        (root["proxies"] as? List<*>)?.let { proxies ->
            nodes += parseClashProxyList(proxies, groupId, sourceLabel)
        }
        // Providers with an inline payload; HTTP providers are fetched by fetchProviderContents.
        // Their proxies may dial through the main config's proxies (override.dialer-proxy).
        (root["proxy-providers"] as? Map<*, *>)?.forEach { (providerName, provider) ->
            val map = provider as? Map<*, *> ?: return@forEach
            val url = map["url"]?.toString().orEmpty()
            if (map["payload"] == null && !url.startsWith("http://") && !url.startsWith("https://")) {
                // A local file on the machine that wrote the config; not readable here.
                skippedProviders.get().add(providerName.toString())
                return@forEach
            }
            val filter = ProviderFilter.from(map)
            val override = ProviderOverride.from(map)
            (map["payload"] as? List<*>)?.let { payload ->
                val applied = payload.map { (it as? Map<*, *>)?.let(override::apply) ?: it }
                nodes += parseClashProxyList(applied, groupId, sourceLabel)
                    .map { node -> node.copy(name = override.rename(node.name)) }
                    .filter(filter::keeps)
            }
        }
        (root["outbounds"] as? List<*>)?.let { nodes += parseSingBoxOutboundList(it, groupId, sourceLabel) }
        (root["endpoints"] as? List<*>)?.let { nodes += parseSingBoxOutboundList(it, groupId, sourceLabel) }
        return nodes
    }

    private fun parseYamlList(
        entries: List<*>,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        val nodes = mutableListOf<ServerNode>()
        entries.forEachIndexed { index, item ->
            when (item) {
                is String -> parseNodeLine(item, groupId, sourceLabel, index + 1)?.let(nodes::add)
                is Map<*, *> -> parseClashProxyMap(item, groupId, sourceLabel, index + 1)?.let(nodes::add)
            }
        }
        return nodes
    }

    private fun parseSip008Array(
        servers: JSONArray,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        return buildList {
            for (i in 0 until servers.length()) {
                val item = servers.optJSONObject(i) ?: continue
                parseSip008Map(item.toMap(), groupId, sourceLabel, i + 1)?.let(::add)
            }
        }
    }

    private fun parseSip008List(
        servers: List<*>,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        return buildList {
            servers.forEachIndexed { index, item ->
                parseSip008Map(item as? Map<*, *> ?: return@forEachIndexed, groupId, sourceLabel, index + 1)?.let(::add)
            }
        }
    }

    private fun parseSip008Map(
        item: Map<*, *>,
        groupId: String,
        sourceLabel: String,
        index: Int,
    ): ServerNode? {
        val address = item.string("server") ?: return null
        val port = item.intLike("server_port")?.toString() ?: return null
        val method = item.string("method") ?: return null
        val password = item.string("password") ?: return null
        val plugin = item.string("plugin").orEmpty()
        val baseDraft = ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.SHADOWSOCKS).copy(
            nodeName = item.string("remarks").orEmpty(),
            address = address,
            port = port,
            password = password,
            shadowsocksMethod = shadowsocksMethod(method),
        )
        val draft = applyShadowsocksPluginOptions(
            draft = baseDraft,
            plugin = plugin,
            options = parsePluginOptions(item.string("plugin_opts")),
        ) ?: return null
        return buildImportedNode(draft, groupId, sourceLabel, index)
    }

    private fun parseClashProxyArray(
        proxies: JSONArray,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        return buildList {
            for (i in 0 until proxies.length()) {
                parseClashProxyMap(proxies.optJSONObject(i)?.toMap() ?: continue, groupId, sourceLabel, i + 1)?.let(::add)
            }
        }
    }

    private fun parseClashProxyList(
        proxies: List<*>,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        return buildList {
            proxies.forEachIndexed { index, item ->
                parseClashProxyMap(item as? Map<*, *> ?: return@forEachIndexed, groupId, sourceLabel, index + 1)?.let(::add)
            }
        }
    }

    private fun parseClashProxyMap(
        item: Map<*, *>,
        groupId: String,
        sourceLabel: String,
        index: Int,
    ): ServerNode? {
        val type = item.string("type")?.lowercase(Locale.ROOT) ?: return null
        if (type in NON_PROXY_TYPES) return null
        // Clash-only extras that Xray can't express. Port hopping makes the node
        // unreachable (the port is part of the link), so it is refused outright;
        // a dialer-proxy front is reported and the node itself still imported.
        if (!item.string("ports").isNullOrBlank()) {
            skipType("$type（端口跳跃）")
            return null
        }
        if (!item.string("dialer-proxy").isNullOrBlank()) {
            ignoredFeatures.get().add("$type 的前置代理（dialer-proxy）")
        }
        val draft = runCatching { when (type) {
            "ss", "shadowsocks" -> buildClashShadowsocksDraft(item)
            "ssr", "shadowsocksr" -> buildClashShadowsocksRDraft(item)
            "vmess" -> buildClashVmessDraft(item)
            "vless" -> buildClashVlessDraft(item)
            "trojan" -> buildClashTrojanDraft(item)
            "socks5", "socks" -> buildClashSocksDraft(item)
            "http", "https" -> buildClashHttpDraft(item, tls = type == "https")
            "hysteria2", "hy2" -> buildClashHysteria2Draft(item)
            "wireguard" -> buildClashWireGuardDraft(item)
            else -> null
        } }.getOrNull()
        // One core: a node it can't run is reported as a skipped type, not kept
        // half-working. Data saved by an older build is handled by
        // NodeCompatibility, which keeps and explains such nodes instead.
        val node = draft?.let { buildImportedNode(it, groupId, sourceLabel, index) }
        if (node != null && NodeCompatibility.coreIncompatibility(node) == null) return node
        // AnyTLS and Hysteria v1 sit next to runnable Hysteria2 nodes in real
        // subscriptions, and the core's refusal ("unknown config id: anytls",
        // "version!= 2") reads like a broken node. Keep them like legacy
        // nodes — stored, marked hiddenUnsupported with the reason — instead
        // of dropping them with the other unrecognized types.
        if (draft == null && type in KEPT_UNSUPPORTED_TYPES) {
            return buildKeptUnsupportedNode(item, type, groupId, sourceLabel, index)
        }
        skipType(type)
        return null
    }

    /** Types with no Xray outbound that are kept and marked, not skipped: see [parseClashProxyMap]. */
    private val KEPT_UNSUPPORTED_TYPES = setOf("anytls", "hysteria")

    /**
     * A node Xray cannot run, kept in the legacy shape (the Clash map in
     * [ServerNode.mihomoProxyJson], no outbound): [markHiddenIfUnsupported]
     * flags it from [NodeCompatibility.coreIncompatibility], so it is stored
     * and explained but never listed, tested or connected.
     */
    private fun buildKeptUnsupportedNode(
        item: Map<*, *>,
        type: String,
        groupId: String,
        sourceLabel: String,
        index: Int,
    ): ServerNode? {
        val address = item.string("server") ?: return null
        val port = item.intLike("port") ?: return null
        val name = item.string("name")?.takeIf { it.isNotBlank() } ?: "$sourceLabel #$index"
        val mapJson = runCatching { JSONObject(item).toString() }.getOrNull() ?: return null
        return ServerNode(
            id = "${groupId}_${index}_${stableSuffix(name)}",
            groupId = groupId,
            name = name,
            code = buildCode(address, index),
            subscription = sourceLabel,
            region = "",
            latencyMs = 0,
            protocol = ProxyFormats.protocolLabel(type),
            security = "TLS",
            transport = if (type == "hysteria") "QUIC" else "TCP",
            description = if (groupId == LOCAL_GROUP_ID) "本地导入单节点" else "来自订阅组 $sourceLabel",
            address = address,
            port = port.toString(),
            flow = "",
            stable = false,
            favorite = false,
            rawUri = "",
            mihomoProxyJson = mapJson,
        )
    }

    private val NON_PROXY_TYPES = setOf("direct", "reject", "dns", "pass", "compatible", "select", "url-test", "fallback", "load-balance", "relay")

    private fun skipType(type: String) {
        skippedTypes.get().add(type)
    }

    /**
     * Xray's classic `vnext` / `servers` + `users` layout → the flat layout the
     * app writes (address, port and the first user's fields side by side).
     */
    private fun flattenXraySettings(settings: JSONObject): JSONObject {
        if (settings.has("address")) return settings
        val endpoint = settings.optJSONArray("vnext")?.optJSONObject(0)
            ?: settings.optJSONArray("servers")?.optJSONObject(0)
            ?: return settings
        val flat = JSONObject()
        settings.keys().forEach { key -> if (key != "vnext" && key != "servers") flat.put(key, settings.get(key)) }
        endpoint.keys().forEach { key -> if (key != "users") flat.put(key, endpoint.get(key)) }
        endpoint.optJSONArray("users")?.optJSONObject(0)?.let { user ->
            user.keys().forEach { key -> if (!flat.has(key)) flat.put(key, user.get(key)) }
        }
        return flat
    }

    /** One outbound of an Xray / v2rayN JSON config. */
    private fun parseXrayOutbound(
        outbound: JSONObject,
        remarks: String,
        groupId: String,
        sourceLabel: String,
        index: Int,
    ): ServerNode? {
        val protocol = outbound.optString("protocol").lowercase(Locale.ROOT)
        if (protocol in setOf("freedom", "blackhole", "dns", "loopback", "")) return null
        val tag = outbound.optString("tag").takeUnless { it.isBlank() || it in setOf("proxy", "out", "outbound", "agentout") }
        val name = tag ?: remarks.ifBlank { "$sourceLabel #$index" }
        val settings = flattenXraySettings(outbound.optJSONObject("settings") ?: JSONObject())
        val flatOutbound = JSONObject(outbound.toString()).put("settings", settings)
        val endpoint = if (settings.has("address")) settings else
            settings.optJSONArray("vnext")?.optJSONObject(0) ?: settings.optJSONArray("servers")?.optJSONObject(0)
                ?: settings.optJSONArray("peers")?.optJSONObject(0)
        val endpointAddress = endpoint?.optString("address").orEmpty()
            .ifBlank { endpoint?.optString("endpoint").orEmpty().substringBeforeLast(':') }
        val endpointPort = endpoint?.optInt("port")?.takeIf { it > 0 }?.toString()
            ?: endpoint?.optString("endpoint").orEmpty().substringAfterLast(':', "")
        val probe = ServerNode(
            id = "probe", groupId = groupId, name = name, code = "", subscription = sourceLabel, region = "",
            latencyMs = 0, protocol = protocol.uppercase(Locale.ROOT), security = "", transport = "", description = "",
            address = endpointAddress, port = endpointPort, flow = "", stable = false, favorite = false, rawUri = "",
            outboundJson = flatOutbound.toString(),
        )
        // A Hysteria v1 outbound would be silently rebuilt as v2 by the prefill
        // below (the version is not carried into the draft): judge the stored
        // outbound itself and refuse it as v1 instead.
        if (protocol == "hysteria" && NodeCompatibility.coreIncompatibility(probe) != null) {
            skipType(protocol)
            return null
        }
        val xrayNode = runCatching { ManualNodeFactory.prefillFromServerNode(probe) }.getOrNull()
            ?.let { buildImportedNode(it.copy(nodeName = name), groupId, sourceLabel, index) }
        if (xrayNode != null && NodeCompatibility.coreIncompatibility(xrayNode) == null) return xrayNode
        skipType(protocol)
        return null
    }

    private fun parseSingBoxOutboundArray(
        outbounds: JSONArray,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        val items = (0 until outbounds.length()).map { outbounds.optJSONObject(it)?.toMap() }
        return parseSingBoxOutboundList(items, groupId, sourceLabel)
    }

    private fun parseSingBoxOutboundList(
        outbounds: List<*>,
        groupId: String,
        sourceLabel: String,
    ): List<ServerNode> {
        val byTag = outbounds.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            map["tag"]?.toString()?.let { it to map }
        }.toMap()
        return buildList {
            outbounds.forEachIndexed { index, item ->
                parseSingBoxOutboundMap(item as? Map<*, *> ?: return@forEachIndexed, groupId, sourceLabel, index + 1, byTag)?.let(::add)
            }
        }
    }

    private fun parseSingBoxOutboundMap(
        item: Map<*, *>,
        groupId: String,
        sourceLabel: String,
        index: Int,
        byTag: Map<String, Map<*, *>> = emptyMap(),
    ): ServerNode? {
        val type = item.string("type")?.lowercase(Locale.ROOT) ?: return null
        // Shadowsocks over shadow-tls (detour) and plugins: no Xray equivalent.
        val detourType = item.string("detour")?.let(byTag::get)?.string("type")
        val hopping = type == "hysteria2" && (item["server_ports"] as? List<*>)?.isNotEmpty() == true
        if (hopping || (type == "shadowsocks" && (detourType == "shadowtls" || !item.string("plugin").isNullOrBlank()))) {
            return ProxyFormats.fromSingBox(item, byTag)?.let { parseClashProxyMap(it, groupId, sourceLabel, index) }
        }
        val draft = runCatching { when (type) {
            "shadowsocks" -> buildSingBoxShadowsocksDraft(item)
            "vmess" -> buildSingBoxVmessDraft(item)
            "vless" -> buildSingBoxVlessDraft(item)
            "trojan" -> buildSingBoxTrojanDraft(item)
            "socks" -> buildSingBoxSocksDraft(item)
            "http" -> buildSingBoxHttpDraft(item)
            "hysteria2" -> buildSingBoxHysteria2Draft(item)
            "wireguard" -> buildSingBoxWireGuardDraft(item)
            "shadowtls", "direct", "block", "dns", "selector", "urltest" -> return null
            else -> null
        } }.getOrNull() ?: return ProxyFormats.fromSingBox(item, byTag)?.let { parseClashProxyMap(it, groupId, sourceLabel, index) }
            ?: run { skipType(type); null }
        return buildImportedNode(draft, groupId, sourceLabel, index)
    }

    private fun buildImportedNode(
        draft: LocalNodeDraft,
        groupId: String,
        sourceLabel: String,
        index: Int,
    ): ServerNode? {
        return runCatching {
            val node = ManualNodeFactory.buildServerNode(draft)
            val name = node.name.ifBlank { "$sourceLabel #$index" }
            node.copy(
                id = "${groupId}_${index}_${stableSuffix(name)}",
                groupId = groupId,
                name = name,
                code = buildCode(node.address, index),
                subscription = sourceLabel,
                description = if (groupId == LOCAL_GROUP_ID) "本地导入单节点" else "来自订阅组 $sourceLabel",
            )
        }.getOrNull()
    }

    private fun buildClashShadowsocksDraft(item: Map<*, *>): LocalNodeDraft? {
        val baseDraft = ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.SHADOWSOCKS).copy(
            nodeName = item.string("name").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("port")?.toString().orEmpty(),
            password = item.string("password").orEmpty(),
            shadowsocksMethod = shadowsocksMethod(item.string("cipher")),
            shadowsocksUot = item.boolLike("udp-over-tcp") == true,
        )
        return applyShadowsocksPluginOptions(
            draft = baseDraft,
            plugin = item.string("plugin").orEmpty(),
            options = item.map("plugin-opts") ?: emptyMap<String, Any?>(),
        )
    }

    private fun buildClashShadowsocksRDraft(item: Map<*, *>): LocalNodeDraft? {
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.SHADOWSOCKSR).copy(
            nodeName = item.string("name").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("port")?.toString().orEmpty(),
            password = item.string("password").orEmpty(),
            ssrMethod = item.string("cipher").orEmpty().ifBlank { "aes-256-cfb" },
            ssrProtocol = item.string("protocol").orEmpty().ifBlank { "origin" },
            ssrProtocolParam = item.string("protocol-param").orEmpty(),
            ssrObfs = item.string("obfs").orEmpty().ifBlank { "plain" },
            ssrObfsParam = item.string("obfs-param").orEmpty(),
            ssrUdp = item.boolLike("udp") ?: true,
            security = LocalNodeSecurity.NONE,
        )
    }

    private fun buildClashVmessDraft(item: Map<*, *>): LocalNodeDraft? {
        val ws = item.map("ws-opts")
        val grpc = item.map("grpc-opts")
        val http = item.map("http-opts")
        val reality = item.map("reality-opts")
        val transport = clashTransport(item)
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.VMESS).copy(
            nodeName = item.string("name").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("port")?.toString().orEmpty(),
            userId = item.string("uuid").orEmpty(),
            vmessSecurity = item.string("cipher").orEmpty().ifBlank { "auto" },
            transport = transport,
            security = when {
                reality != null -> LocalNodeSecurity.REALITY
                item.boolLike("tls") == true -> LocalNodeSecurity.TLS
                else -> LocalNodeSecurity.NONE
            },
            host = clashTransportHost(item).ifBlank { item.string("servername").orEmpty() },
            path = clashTransportPath(item),
            serviceName = grpc?.string("grpc-service-name").orEmpty(),
            serverName = item.string("servername").orEmpty().ifBlank { item.string("sni").orEmpty() },
            fingerprint = item.string("client-fingerprint").orEmpty(),
            alpn = item.csv("alpn"),
            allowInsecure = item.boolLike("skip-cert-verify") == true,
            pinnedPeerCertSha256 = item.clashCertificatePin(),
            verifyPeerCertByName = item.string("name-cert-verify").orEmpty(),
            realityPublicKey = reality?.string("public-key").orEmpty(),
            realityShortId = reality?.string("short-id").orEmpty(),
        )
    }

    private fun buildClashVlessDraft(item: Map<*, *>): LocalNodeDraft? {
        val ws = item.map("ws-opts")
        val grpc = item.map("grpc-opts")
        val http = item.map("http-opts")
        val reality = item.map("reality-opts")
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.VLESS).copy(
            nodeName = item.string("name").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("port")?.toString().orEmpty(),
            userId = item.string("uuid").orEmpty(),
            vlessFlow = item.string("flow").orEmpty(),
            transport = clashTransport(item),
            security = when {
                reality != null -> LocalNodeSecurity.REALITY
                item.boolLike("tls") == true -> LocalNodeSecurity.TLS
                else -> LocalNodeSecurity.NONE
            },
            host = clashTransportHost(item),
            path = clashTransportPath(item),
            serviceName = grpc?.string("grpc-service-name").orEmpty(),
            serverName = item.string("servername").orEmpty().ifBlank { item.string("sni").orEmpty() },
            fingerprint = item.string("client-fingerprint").orEmpty(),
            alpn = item.csv("alpn"),
            allowInsecure = item.boolLike("skip-cert-verify") == true,
            pinnedPeerCertSha256 = item.clashCertificatePin(),
            verifyPeerCertByName = item.string("name-cert-verify").orEmpty(),
            realityPublicKey = reality?.string("public-key").orEmpty(),
            realityShortId = reality?.string("short-id").orEmpty(),
        )
    }

    /** A Clash proxy's transport; a WebSocket with `v2ray-http-upgrade` is HTTPUpgrade. */
    private fun clashTransport(item: Map<*, *>): LocalNodeTransport {
        val network = item.string("network")
        if (network.equals("ws", ignoreCase = true) && item.map("ws-opts")?.boolLike("v2ray-http-upgrade") == true) {
            return LocalNodeTransport.HTTP_UPGRADE
        }
        return transportFromType(network)
    }

    /** Host header of whichever transport the Clash proxy uses (ws, h2, http, xhttp). */
    private fun clashTransportHost(item: Map<*, *>): String =
        item.map("ws-opts")?.headersHost().orEmpty()
            .ifBlank { item.map("xhttp-opts")?.string("host").orEmpty() }
            .ifBlank { item.map("h2-opts")?.list("host")?.firstOrNull().orEmpty() }
            .ifBlank { item.map("http-opts")?.headersHost().orEmpty() }

    /** Path of whichever transport the Clash proxy uses; h2 / http list theirs. */
    private fun clashTransportPath(item: Map<*, *>): String =
        item.map("ws-opts")?.string("path").orEmpty()
            .ifBlank { item.map("xhttp-opts")?.string("path").orEmpty() }
            .ifBlank { item.map("h2-opts")?.string("path").orEmpty() }
            .ifBlank { item.map("http-opts")?.list("path")?.firstOrNull().orEmpty() }

    private fun buildClashTrojanDraft(item: Map<*, *>): LocalNodeDraft? {
        val ws = item.map("ws-opts")
        val grpc = item.map("grpc-opts")
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.TROJAN).copy(
            nodeName = item.string("name").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("port")?.toString().orEmpty(),
            password = item.string("password").orEmpty(),
            transport = transportFromType(item.string("network")),
            security = LocalNodeSecurity.TLS,
            host = ws?.headersHost().orEmpty(),
            path = ws?.string("path").orEmpty(),
            serviceName = grpc?.string("grpc-service-name").orEmpty(),
            serverName = item.string("servername").orEmpty().ifBlank { item.string("sni").orEmpty() },
            fingerprint = item.string("client-fingerprint").orEmpty(),
            alpn = item.csv("alpn"),
            allowInsecure = item.boolLike("skip-cert-verify") == true,
            pinnedPeerCertSha256 = item.clashCertificatePin(),
            verifyPeerCertByName = item.string("name-cert-verify").orEmpty(),
        )
    }

    /** Clash's socks5 takes no SNI key: with TLS on, the SNI is the server. */
    private fun buildClashSocksDraft(item: Map<*, *>): LocalNodeDraft? {
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.SOCKS).copy(
            nodeName = item.string("name").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("port")?.toString().orEmpty(),
            username = item.string("username").orEmpty(),
            password = item.string("password").orEmpty(),
            security = if (item.boolLike("tls") == true) LocalNodeSecurity.TLS else LocalNodeSecurity.NONE,
            allowInsecure = item.boolLike("skip-cert-verify") == true,
            pinnedPeerCertSha256 = item.clashCertificatePin(),
            verifyPeerCertByName = item.string("name-cert-verify").orEmpty(),
        )
    }

    private fun buildClashHttpDraft(item: Map<*, *>, tls: Boolean): LocalNodeDraft? {
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.HTTP).copy(
            nodeName = item.string("name").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("port")?.toString().orEmpty(),
            username = item.string("username").orEmpty(),
            password = item.string("password").orEmpty(),
            security = if (tls || item.boolLike("tls") == true) LocalNodeSecurity.TLS else LocalNodeSecurity.NONE,
            serverName = item.string("sni").orEmpty().ifBlank { item.string("servername").orEmpty() },
            httpHeaders = item.map("headers").orEmpty().entries
                .mapNotNull { (key, value) -> value?.toString()?.takeIf { key != null && it.isNotBlank() }?.let { "$key: $it" } }
                .joinToString("\n"),
            allowInsecure = item.boolLike("skip-cert-verify") == true,
            pinnedPeerCertSha256 = item.clashCertificatePin(),
            verifyPeerCertByName = item.string("name-cert-verify").orEmpty(),
        )
    }

    private fun buildClashHysteria2Draft(item: Map<*, *>): LocalNodeDraft? {
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.HYSTERIA).copy(
            nodeName = item.string("name").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("port")?.toString().orEmpty(),
            hysteriaAuth = item.string("password").orEmpty().ifBlank { item.string("auth").orEmpty() },
            serverName = item.string("sni").orEmpty(),
            alpn = item.csv("alpn"),
            allowInsecure = item.boolLike("skip-cert-verify") == true,
            pinnedPeerCertSha256 = item.clashCertificatePin(),
            verifyPeerCertByName = item.string("name-cert-verify").orEmpty(),
            hysteriaObfsPassword = item.string("obfs-password").orEmpty()
                .takeIf { item.string("obfs").orEmpty().equals("salamander", ignoreCase = true) }.orEmpty(),
        )
    }

    private fun buildClashWireGuardDraft(item: Map<*, *>): LocalNodeDraft? {
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.WIREGUARD).copy(
            nodeName = item.string("name").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("port")?.toString().orEmpty(),
            wireGuardSecretKey = item.string("private-key").orEmpty(),
            wireGuardPublicKey = item.string("public-key").orEmpty().ifBlank { item.string("peer-public-key").orEmpty() },
            wireGuardLocalAddresses = listOfNotNull(item.string("ip"), item.string("ipv6")).filter { it.isNotBlank() }.joinToString(", "),
            wireGuardAllowedIps = item.list("allowed-ips").joinToString(", "),
            wireGuardReserved = item.list("reserved").joinToString(","),
            wireGuardMtu = item.intLike("mtu")?.toString().orEmpty(),
        )
    }

    private fun buildSingBoxShadowsocksDraft(item: Map<*, *>): LocalNodeDraft? {
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.SHADOWSOCKS).copy(
            nodeName = item.string("tag").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("server_port")?.toString().orEmpty(),
            password = item.string("password").orEmpty(),
            shadowsocksMethod = shadowsocksMethod(item.string("method")),
        )
    }

    private fun buildSingBoxVmessDraft(item: Map<*, *>): LocalNodeDraft? {
        val tls = item.map("tls")
        val transport = item.map("transport")
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.VMESS).copy(
            nodeName = item.string("tag").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("server_port")?.toString().orEmpty(),
            userId = item.string("uuid").orEmpty(),
            vmessSecurity = item.string("security").orEmpty().ifBlank { "auto" },
            transport = transportFromType(transport?.string("type")),
            security = if (tls?.boolLike("enabled") == true) {
                if (tls.map("reality")?.boolLike("enabled") == true) LocalNodeSecurity.REALITY else LocalNodeSecurity.TLS
            } else {
                LocalNodeSecurity.NONE
            },
            host = transport?.string("host").orEmpty().ifBlank { transport?.headersHost().orEmpty() },
            path = transport?.string("path").orEmpty(),
            serviceName = transport?.string("service_name").orEmpty(),
            serverName = tls?.string("server_name").orEmpty(),
            fingerprint = tls?.map("utls")?.string("fingerprint").orEmpty(),
            alpn = tls?.csv("alpn").orEmpty(),
            allowInsecure = tls?.boolLike("insecure") == true,
            realityPublicKey = tls?.map("reality")?.string("public_key").orEmpty(),
            realityShortId = tls?.map("reality")?.string("short_id").orEmpty(),
        )
    }

    private fun buildSingBoxVlessDraft(item: Map<*, *>): LocalNodeDraft? {
        val tls = item.map("tls")
        val transport = item.map("transport")
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.VLESS).copy(
            nodeName = item.string("tag").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("server_port")?.toString().orEmpty(),
            userId = item.string("uuid").orEmpty(),
            vlessFlow = item.string("flow").orEmpty(),
            transport = transportFromType(transport?.string("type")),
            security = if (tls?.boolLike("enabled") == true) {
                if (tls.map("reality")?.boolLike("enabled") == true) LocalNodeSecurity.REALITY else LocalNodeSecurity.TLS
            } else {
                LocalNodeSecurity.NONE
            },
            host = transport?.headersHost().orEmpty().ifBlank { transport?.string("host").orEmpty() },
            path = transport?.string("path").orEmpty(),
            serviceName = transport?.string("service_name").orEmpty(),
            serverName = tls?.string("server_name").orEmpty(),
            fingerprint = tls?.map("utls")?.string("fingerprint").orEmpty(),
            alpn = tls?.csv("alpn").orEmpty(),
            allowInsecure = tls?.boolLike("insecure") == true,
            realityPublicKey = tls?.map("reality")?.string("public_key").orEmpty(),
            realityShortId = tls?.map("reality")?.string("short_id").orEmpty(),
        )
    }

    private fun buildSingBoxTrojanDraft(item: Map<*, *>): LocalNodeDraft? {
        val tls = item.map("tls")
        val transport = item.map("transport")
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.TROJAN).copy(
            nodeName = item.string("tag").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("server_port")?.toString().orEmpty(),
            password = item.string("password").orEmpty(),
            transport = transportFromType(transport?.string("type")),
            security = LocalNodeSecurity.TLS,
            host = transport?.headersHost().orEmpty(),
            path = transport?.string("path").orEmpty(),
            serviceName = transport?.string("service_name").orEmpty(),
            serverName = tls?.string("server_name").orEmpty(),
            fingerprint = tls?.map("utls")?.string("fingerprint").orEmpty(),
            alpn = tls?.csv("alpn").orEmpty(),
            allowInsecure = tls?.boolLike("insecure") == true,
        )
    }

    private fun buildSingBoxSocksDraft(item: Map<*, *>): LocalNodeDraft? {
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.SOCKS).copy(
            nodeName = item.string("tag").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("server_port")?.toString().orEmpty(),
            username = item.string("username").orEmpty(),
            password = item.string("password").orEmpty(),
        )
    }

    private fun buildSingBoxHttpDraft(item: Map<*, *>): LocalNodeDraft? {
        val tls = item.map("tls")
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.HTTP).copy(
            nodeName = item.string("tag").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("server_port")?.toString().orEmpty(),
            username = item.string("username").orEmpty(),
            password = item.string("password").orEmpty(),
            security = if (tls?.boolLike("enabled") == true) LocalNodeSecurity.TLS else LocalNodeSecurity.NONE,
            serverName = tls?.string("server_name").orEmpty(),
            allowInsecure = tls?.boolLike("insecure") == true,
        )
    }

    private fun buildSingBoxHysteria2Draft(item: Map<*, *>): LocalNodeDraft? {
        val tls = item.map("tls")
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.HYSTERIA).copy(
            nodeName = item.string("tag").orEmpty(),
            address = item.string("server").orEmpty(),
            port = item.intLike("server_port")?.toString().orEmpty(),
            hysteriaAuth = item.string("password").orEmpty(),
            serverName = tls?.string("server_name").orEmpty(),
            alpn = tls?.csv("alpn").orEmpty(),
            allowInsecure = tls?.boolLike("insecure") == true,
            hysteriaObfsPassword = item.map("obfs")
                ?.takeIf { it.string("type").orEmpty().equals("salamander", ignoreCase = true) }
                ?.string("password").orEmpty(),
        )
    }

    /**
     * sing-box has three WireGuard layouts: the legacy outbound (server /
     * server_port / peer_public_key at the top level), the legacy multi-peer
     * outbound (peers[].server), and the 1.11+ endpoint (`endpoints`, with
     * address = local addresses and peers[].address / port).
     */
    private fun buildSingBoxWireGuardDraft(item: Map<*, *>): LocalNodeDraft? {
        val peer = item.listMaps("peers").firstOrNull()
        val isEndpoint = item.string("server").isNullOrBlank() && peer?.string("address") != null
        val localAddresses = if (isEndpoint) item.list("address") else item.list("local_address")
        return ManualNodeFactory.applyProtocolDefaults(LocalNodeDraft(), LocalNodeProtocol.WIREGUARD).copy(
            nodeName = item.string("tag").orEmpty(),
            address = item.string("server") ?: peer?.string("server") ?: peer?.string("address").orEmpty(),
            port = (item.intLike("server_port") ?: peer?.intLike("server_port") ?: peer?.intLike("port"))?.toString().orEmpty(),
            wireGuardSecretKey = item.string("private_key").orEmpty(),
            wireGuardPublicKey = item.string("peer_public_key") ?: peer?.string("public_key").orEmpty(),
            wireGuardLocalAddresses = localAddresses.joinToString(", "),
            wireGuardAllowedIps = peer?.list("allowed_ips")?.joinToString(", ").orEmpty(),
            wireGuardReserved = (peer?.list("reserved")?.takeIf { it.isNotEmpty() } ?: item.list("reserved")).joinToString(","),
            wireGuardMtu = item.intLike("mtu")?.toString().orEmpty(),
        )
    }

    private fun applyShadowsocksPluginOptions(
        draft: LocalNodeDraft,
        plugin: String,
        options: Map<*, *>,
    ): LocalNodeDraft? {
        val trimmedPlugin = plugin.trim()
        if (trimmedPlugin.isBlank()) return draft
        if (!trimmedPlugin.equals("v2ray-plugin", ignoreCase = true)) return null
        val mode = options.string("mode").orEmpty().ifBlank { "websocket" }
        if (mode !in listOf("websocket", "ws")) return null
        val tlsEnabled = options.boolLike("tls") == true || options.string("tls")?.equals("true", ignoreCase = true) == true
        return draft.copy(
            transport = LocalNodeTransport.WS,
            security = if (tlsEnabled) LocalNodeSecurity.TLS else LocalNodeSecurity.NONE,
            host = options.string("host").orEmpty(),
            path = options.string("path").orEmpty(),
            serverName = options.string("host").orEmpty(),
        )
    }

    private fun parseVlessNode(
        rawUrl: String,
        groupId: String,
        sourceLabel: String,
        index: Int,
    ): ServerNode {
        val uri = URI(rawUrl)
        val query = parseQuery(uri.rawQuery)
        val address = uri.host.orEmpty()
        val fragmentName = uri.rawFragment?.let { URLDecoder.decode(it, "UTF-8") }?.takeIf { it.isNotBlank() }
        val name = fragmentName ?: "$sourceLabel #$index"

        return ServerNode(
            id = "${groupId}_${index}_${stableSuffix(name)}",
            groupId = groupId,
            name = name,
            code = buildCode(address, index),
            subscription = sourceLabel,
            region = inferRegion(name, address),
            latencyMs = 0,
            protocol = (uri.scheme ?: "vless").uppercase(Locale.ROOT),
            security = query["security"]?.uppercase(Locale.ROOT) ?: "NONE",
            transport = query["type"]?.uppercase(Locale.ROOT) ?: "TCP",
            description = if (groupId == LOCAL_GROUP_ID) "本地导入单节点" else "来自订阅组 $sourceLabel",
            address = address,
            port = if (uri.port == -1) "443" else uri.port.toString(),
            flow = query["flow"].orEmpty(),
            stable = false,
            favorite = false,
            rawUri = rawUrl,
        )
    }

    private fun parseVmessNode(
        rawUrl: String,
        groupId: String,
        sourceLabel: String,
        index: Int,
    ): ServerNode {
        val body = rawUrl.removePrefix("vmess://")
        val authPart = body.substringBefore("?")
        val queryPart = body.substringAfter("?", "")
        val decodedAuth = runCatching {
            Base64.getDecoder().decode(padBase64(authPart)).decodeToString()
        }.getOrDefault(authPart)

        val params = parseQuery(queryPart)
        val decodedJson = decodedAuth.trim()
        // v2rayN-style links keep the name in the JSON "ps" field.
        val jsonName = if (decodedJson.startsWith("{")) {
            runCatching { org.json.JSONObject(decodedJson).optString("ps") }.getOrNull()
        } else {
            null
        }
        val name = params["remark"]?.ifBlank { null }
            ?: params["remarks"]?.ifBlank { null }
            ?: params["ps"]?.ifBlank { null }
            ?: jsonName?.trim()?.ifBlank { null }
            ?: "$sourceLabel #$index"

        return if (decodedJson.startsWith("{")) {
            val server = jsonField(decodedJson, "add").orEmpty()
            val port = jsonField(decodedJson, "port").orEmpty().ifBlank { "443" }
            ServerNode(
                id = "${groupId}_${index}_${stableSuffix(name)}",
                groupId = groupId,
                name = name,
                code = buildCode(server, index),
                subscription = sourceLabel,
                region = inferRegion(name, server),
                latencyMs = 0,
                protocol = "VMESS",
                security = jsonField(decodedJson, "tls")?.uppercase(Locale.ROOT) ?: "AUTO",
                transport = jsonField(decodedJson, "net")?.uppercase(Locale.ROOT) ?: "TCP",
                description = "来自订阅组 $sourceLabel",
                address = server,
                port = port,
                flow = "alterId=${jsonField(decodedJson, "aid") ?: "0"}",
                stable = false,
                favorite = false,
                rawUri = rawUrl,
            )
        } else {
            val hostPort = decodedAuth.substringAfter("@", decodedAuth)
            val server = hostPort.substringBeforeLast(":", hostPort)
            val port = hostPort.substringAfterLast(":", "443")
            val obfs = params["obfs"]?.uppercase(Locale.ROOT) ?: "TCP"
            val tls = if (params["tls"] == "1") "TLS" else "AUTO"
            ServerNode(
                id = "${groupId}_${index}_${stableSuffix(name)}",
                groupId = groupId,
                name = name,
                code = buildCode(server, index),
                subscription = sourceLabel,
                region = inferRegion(name, server),
                latencyMs = 0,
                protocol = "VMESS",
                security = tls,
                transport = obfs,
                description = "来自订阅组 $sourceLabel",
                address = server,
                port = port,
                flow = "alterId=${params["alterId"] ?: "0"}",
                stable = false,
                favorite = false,
                rawUri = rawUrl,
            )
        }
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split("&")
            .mapNotNull { pair ->
                val parts = pair.split("=", limit = 2)
                val key = parts.firstOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val value = parts.getOrNull(1)?.let { URLDecoder.decode(it, "UTF-8") }.orEmpty()
                key to value
            }
            .toMap()
    }

    /**
     * T3-7 (2026-12-05): the canonical form of a subscription URL for
     * de-duplication. Two spellings of the same subscription — a trailing
     * slash, an empty trailing query, a differently-cased scheme or host —
     * must compare equal, or a re-paste builds a second copy of the same
     * subscription. Only the spelling is normalised; the path, query and
     * fragment are left alone, so different subscriptions never collapse
     * into one, and user-info (which may carry a case-sensitive password)
     * is kept verbatim — only the host is folded. Pure — no state, no I/O.
     */
    internal fun normalizeSubscriptionUrl(raw: String): String {
        val trimmed = raw.trim()
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd < 0) return trimmed
        val scheme = trimmed.substring(0, schemeEnd).lowercase(Locale.ROOT)
        val rest = trimmed.substring(schemeEnd + 3)
        val authorityEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }.takeIf { it >= 0 } ?: rest.length
        val authority = rest.substring(0, authorityEnd)
        val atIndex = authority.lastIndexOf('@')
        val hostPort = (if (atIndex >= 0) authority.substring(atIndex + 1) else authority).lowercase(Locale.ROOT)
        val host = if (atIndex >= 0) authority.substring(0, atIndex + 1) + hostPort else hostPort
        var tail = rest.substring(authorityEnd)
        while (tail.endsWith("/") || tail.endsWith("?")) {
            tail = tail.dropLast(1)
        }
        return "$scheme://$host$tail"
    }

    private fun stableGroupId(sourceUrl: String): String = "sub_${stableHash(sourceUrl)}"

    private fun stableHash(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    private fun padBase64(value: String): String = value + "=".repeat((4 - value.length % 4) % 4)

    private fun decodeBase64Flexible(value: String, label: String): String {
        val normalized = padBase64(value.trim())
        return runCatching {
            Base64.getMimeDecoder().decode(normalized).toString(Charsets.UTF_8)
        }.recoverCatching {
            Base64.getUrlDecoder().decode(normalized).toString(Charsets.UTF_8)
        }.getOrElse {
            error(tr("$label 不是可识别的 Base64 编码。", "$label is not valid Base64.", "$label: некорректный Base64."))
        }
    }

    private fun parsePluginOptions(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(';')
            .map(String::trim)
            .filter(String::isNotBlank)
            .associate { entry ->
                val separator = entry.indexOf('=')
                if (separator <= 0) {
                    entry to "true"
                } else {
                    entry.substring(0, separator).trim() to entry.substring(separator + 1).trim()
                }
            }
    }

    private fun shadowsocksMethod(raw: String?): LocalNodeShadowsocksMethod {
        return LocalNodeShadowsocksMethod.entries.firstOrNull {
            it.wireValue.equals(raw?.trim(), ignoreCase = true)
        } ?: LocalNodeShadowsocksMethod.CHACHA20_POLY1305
    }

    private fun transportFromType(raw: String?): LocalNodeTransport {
        return when (val value = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()) {
            "ws", "websocket" -> LocalNodeTransport.WS
            "grpc" -> LocalNodeTransport.GRPC
            "http", "h2" -> LocalNodeTransport.HTTP2
            "httpupgrade" -> LocalNodeTransport.HTTP_UPGRADE
            "xhttp" -> LocalNodeTransport.XHTTP
            "kcp", "mkcp" -> LocalNodeTransport.KCP
            "quic", "h3" -> error(tr("暂不支持 $value 传输方式", "Transport $value isn't supported yet", "Транспорт $value пока не поддерживается"))
            else -> LocalNodeTransport.TCP
        }
    }

    private fun JSONObject.toMap(): Map<String, Any?> {
        return keys().asSequence().associateWith { key ->
            when (val value = opt(key)) {
                JSONObject.NULL -> null
                is JSONObject -> value.toMap()
                is JSONArray -> value.toList()
                else -> value
            }
        }
    }

    private fun JSONArray.toList(): List<Any?> {
        return buildList {
            for (i in 0 until length()) {
                add(
                    when (val value = opt(i)) {
                        JSONObject.NULL -> null
                        is JSONObject -> value.toMap()
                        is JSONArray -> value.toList()
                        else -> value
                    },
                )
            }
        }
    }

    private fun Map<*, *>.string(key: String): String? = this[key]?.toString()?.takeIf { it.isNotBlank() }

    private fun Map<*, *>.intLike(key: String): Int? = when (val value = this[key]) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull()
        else -> null
    }

    private fun Map<*, *>.boolLike(key: String): Boolean? = when (val value = this[key]) {
        is Boolean -> value
        is Number -> value.toInt() != 0
        is String -> when (value.trim().lowercase(Locale.ROOT)) {
            "true", "1", "yes", "on" -> true
            "false", "0", "no", "off" -> false
            else -> null
        }
        else -> null
    }

    private fun Map<*, *>.map(key: String): Map<*, *>? = this[key] as? Map<*, *>

    private fun Map<*, *>.list(key: String): List<String> {
        val value = this[key] ?: return emptyList()
        return when (value) {
            is List<*> -> value.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) }
            is String -> value.split(",").map(String::trim).filter(String::isNotBlank)
            else -> emptyList()
        }
    }

    private fun Map<*, *>.listMaps(key: String): List<Map<*, *>> {
        return (this[key] as? List<*>)?.mapNotNull { it as? Map<*, *> }.orEmpty()
    }

    private fun Map<*, *>.csv(key: String): String {
        return when (val value = this[key]) {
            is List<*> -> value.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) }.joinToString(",")
            is String -> value
            else -> ""
        }
    }

    private fun Map<*, *>.headersHost(): String {
        val headers = map("headers") ?: return ""
        return headers.string("Host").orEmpty().ifBlank { headers.string("host").orEmpty() }
    }

    private fun jsonField(json: String, field: String): String? {
        val regex = Regex("\"$field\"\\s*:\\s*\"([^\"]*)\"")
        return regex.find(json)?.groupValues?.getOrNull(1)
    }

    private fun isDecorativeNode(node: ServerNode): Boolean {
        if (hasPlaceholderAddress(node)) return true
        val source = "${node.name} ${node.address}".lowercase(Locale.ROOT)
        return listOf(
            "剩余流量",
            "距离下次重置",
            "套餐到期",
            "订阅链接已过期",
            "仅支持一次性使用",
            "请刷新页面获取最新链接",
            "关闭自动更新",
            "ednovas cloud",
            "user group",
            "user guide",
            "help.",
            "https://",
            "http://",
            "127.0.0.1",
            "expire@127.0.0.1",
        ).any(source::contains)
    }

    /** Addresses nothing can be reached at: what providers give their notice "nodes". */
    private fun hasPlaceholderAddress(node: ServerNode): Boolean {
        val host = node.address.trim().removePrefix("[").removeSuffix("]").lowercase(Locale.ROOT)
        return host == "0.0.0.0" || host == "::" || host == "::1" || host == "localhost" ||
            host.startsWith("127.") || node.port.trim() == "0"
    }

    private val NOTICE_NAME_KEYWORDS = listOf(
        "失效", "过期", "到期", "重新获取", "重新订阅", "重置订阅", "续费", "停用", "禁用", "封禁",
        "已用完", "流量耗尽", "expired", "invalid", "renew", "suspended", "disabled",
    )

    /** A node whose name reads like an account notice. Only decides when every node does. */
    private fun looksLikeNotice(node: ServerNode): Boolean {
        val name = node.name.lowercase(Locale.ROOT)
        return isDecorativeNode(node) || NOTICE_NAME_KEYWORDS.any(name::contains)
    }

    /**
     * The name of a notice when the provider sent nothing but notices: every
     * kept node in [nodes] reads like one (or none is left) and [parsed] had
     * at least one. Null when there is a real node, or no notice at all.
     */
    internal fun noticeOnlyName(parsed: List<ServerNode>, nodes: List<ServerNode>): String? {
        if (!nodes.all(::looksLikeNotice)) return null
        val notice = nodes.firstOrNull() ?: parsed.firstOrNull { NOTICE_NAME_KEYWORDS.any(it.name.lowercase(Locale.ROOT)::contains) }
            ?: parsed.firstOrNull(::isDecorativeNode)
            ?: return null
        return notice.name.trim().ifBlank { notice.address }.take(40)
    }

    private fun noticeOnlyMessage(name: String): String = tr(
        "订阅可能已失效：服务商只返回了提示信息（“$name”），没有真实节点。请到服务商网站确认账户状态，或重新获取订阅链接。",
        "The subscription may have expired: the provider returned only a notice (“$name”) and no real nodes. Check your account on the provider's site or get a new subscription link.",
        "Подписка, возможно, недействительна: провайдер вернул только уведомление («$name») без настоящих узлов. Проверьте аккаунт на сайте провайдера или получите новую ссылку.",
    )

    private fun containsRegularClientBlock(content: String): Boolean {
        val normalized = content.lowercase(Locale.ROOT)
        return normalized.contains("请使用正规客户端订阅") ||
            normalized.contains("使用正规客户端")
    }

    private fun containsExpiredSnapshotNotice(content: String): Boolean {
        val normalized = content.lowercase(Locale.ROOT)
        return normalized.contains("订阅链接已过期") ||
            normalized.contains("仅支持一次性使用") ||
            normalized.contains("请刷新页面获取最新链接")
    }

    private fun stableSuffix(input: String): String = input
        .lowercase(Locale.ROOT)
        .map { if (it.isLetterOrDigit()) it else '_' }
        .joinToString("")
        .trim('_')
        .take(24)
        .ifBlank { "imported" }

    private fun buildCode(address: String, index: Int): String {
        val prefix = address
            .substringBefore(".")
            .take(3)
            .uppercase(Locale.ROOT)
            .ifBlank { "LOC" }
        return "$prefix-${index.toString().padStart(2, '0')}"
    }

    private fun inferRegion(name: String, address: String): String {
        val source = "$name $address".lowercase(Locale.ROOT)
        return when {
            listOf("jp", "japan", "tokyo", "日本").any(source::contains) -> "日本"
            listOf("hk", "hongkong", "hong kong", "香港").any(source::contains) -> "香港"
            listOf("sg", "singapore", "新加坡").any(source::contains) -> "新加坡"
            listOf("us", "america", "losangeles", "united states", "美国").any(source::contains) -> "北美"
            listOf("uk", "eu", "frankfurt", "london", "sweden", "zurich", "欧洲").any(source::contains) -> "欧洲"
            else -> "未标注"
        }
    }

    private fun String.toHostLabel(): String {
        val url = runCatching { URL(this) }.getOrNull() ?: return "订阅组"
        val host = url.host.orEmpty().ifBlank { "订阅组" }
        val pathToken = url.path
            .split('/')
            .lastOrNull { it.isNotBlank() }
            ?.take(10)
            .orEmpty()
        return if (pathToken.isBlank()) host else "$host · $pathToken"
    }

    const val LOCAL_GROUP_ID = "local_group"

    /**
     * A new id that no node has had before: [base] plus a random suffix. Every
     * node an import or a refresh adds gets one, since a parsed id (group, line,
     * link prefix) can equal that of a deleted node that settings or NODE: rule
     * targets may still name.
     */
    fun freshNodeId(base: String, taken: Set<String>): String {
        while (true) {
            val candidate = base + "_" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)
            if (candidate !in taken) return candidate
        }
    }

    /**
     * Local imports number their nodes from 1 and derive the id from the first
     * characters of the link, so two separate imports from the same provider
     * (same scheme and password) produce the same id. Node ids are used for
     * selection, pre-proxy and fallback links and deletion, so they must be
     * unique: this returns [base] when free, otherwise a variant of it.
     */
    fun uniqueNodeId(base: String, taken: Set<String>): String {
        if (base !in taken) return base
        var attempt = 1
        while (true) {
            val digest = MessageDigest.getInstance("SHA-256").digest("$base#$attempt".toByteArray())
            val candidate = base + "_" + digest.take(4).joinToString("") { "%02x".format(it) }
            if (candidate !in taken) return candidate
            attempt += 1
        }
    }

    /**
     * Gives every node a distinct id. Earlier duplicates keep theirs; later ones
     * are renamed (pre-proxy and fallback links to a duplicated id are kept on
     * the first node, which is the one they resolved to before).
     */
    /**
     * [withUniqueIds] for an import made of several parts (main config and
     * providers), whose parsed ids can collide. A node that gets a new id
     * takes its part's links with it: a pre-proxy or fallback in that part
     * still points at it, not at the other part's node with the old id.
     */
    fun withUniqueIdsByPart(parts: List<List<ServerNode>>): List<ServerNode> {
        val allIds = parts.flatten().map { it.id }.toSet()
        val claimed = mutableSetOf<String>()
        return parts.flatMap { part ->
            // Old id → new id, for ids whose first node in this part was renamed.
            val renamed = mutableMapOf<String, String>()
            val seenInPart = mutableSetOf<String>()
            val withIds = part.map { node ->
                val firstInPart = seenInPart.add(node.id)
                if (claimed.add(node.id)) return@map node
                val id = uniqueNodeId(node.id, allIds + claimed)
                claimed += id
                if (firstInPart) renamed[node.id] = id
                node.copy(id = id)
            }
            if (renamed.isEmpty()) {
                withIds
            } else {
                withIds.map { node ->
                    val preProxy = renamed[node.preProxyNodeId] ?: node.preProxyNodeId
                    val fallback = renamed[node.fallbackNodeId] ?: node.fallbackNodeId
                    if (preProxy == node.preProxyNodeId && fallback == node.fallbackNodeId) node
                    else node.copy(preProxyNodeId = preProxy, fallbackNodeId = fallback)
                }
            }
        }
    }

    fun withUniqueIds(nodes: List<ServerNode>): List<ServerNode> {
        if (nodes.distinctBy { it.id }.size == nodes.size) return nodes
        val taken = nodes.map { it.id }.toMutableSet()
        val seen = mutableSetOf<String>()
        return nodes.map { node ->
            if (seen.add(node.id)) {
                node
            } else {
                // Provider files repeat indexes too; also used when loading saved state.
                val id = uniqueNodeId(node.id, taken)
                taken += id
                seen += id
                node.copy(id = id)
            }
        }
    }
}
