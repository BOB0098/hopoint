package com.mallocgfw.app.model

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object AppStateStore {
    private const val PREFS_NAME = "mallocgfw_state"
    private const val UNREADABLE_STATE_BACKUP_KEY = "persisted_app_state_unreadable_backup"

    /**
     * Before 0.9.0.2 an English interface switched the direct region to the
     * US. English now keeps China direct; anyone left on the US region by
     * that rule (English or System language) is moved back to China once.
     */
    private const val REGION_DEFAULT_MIGRATION = "migration_region_china_default_v1"

    internal fun migrateEnglishRegion(state: PersistedAppState): PersistedAppState {
        val settings = state.settings
        // Only English / System users got the US region automatically; Chinese users chose it.
        val automatic = settings.language == AppLanguage.English || settings.language == AppLanguage.System
        if (settings.geoRoutingRegion != AppGeoRoutingRegion.English || !automatic) return state
        return state.copy(settings = settings.copy(geoRoutingRegion = AppGeoRoutingRegion.China))
    }

    /**
     * E2: dailyAutoUpdate was baked on (no switch) but a phone that stored
     * false keeps false forever — "on by default" was false for those
     * users, with no way to discover or fix it. Move stored false to true
     * once, like the region migration above.
     */
    private const val DAILY_AUTO_UPDATE_MIGRATION = "migration_daily_auto_update_true_v1"

    internal fun migrateDailyAutoUpdate(state: PersistedAppState): PersistedAppState {
        if (state.settings.dailyAutoUpdate) return state
        return state.copy(settings = state.settings.copy(dailyAutoUpdate = true))
    }

    /**
     * Settings subtraction 2026-12-06 (baseline section 7, as revised by
     * the peer supplement section 3): twenty tuning items left the
     * settings UI and became built-in values. Every persisted field/key
     * is KEPT — only the UI went away — so no stored data can break, and
     * this migration only settles the two items whose built-in value
     * CHANGED:
     *   #4  delay-test timeout: 4 s -> 5 s (peers section 3.4)
     *   #21 auto-select check interval: 5 min -> 8 h (peers U8)
     *
     * Per-item strategy. The store materialises defaults on save, so a
     * stored value equal to the old default is indistinguishable from
     * "never touched" and is treated as never touched:
     *  (b) stored == old default -> moved to the new built-in value.
     *      Only #4 and #21 changed value, so only they appear below;
     *      every other removed item's built-in equals its old default
     *      and there is nothing to move.
     *  (a) stored != old default -> the user changed it on purpose: the
     *      value keeps taking effect silently, with no UI left to change
     *      it. This covers #2 auto-reconnect, #4, #5 background monitor
     *      interval, #6 speed-test server, #8 Tailscale control URL,
     *      #9 always-DERP, #12 fallbackDirect, #13 KeepTop, #14 log
     *      level, #15/#16 name keywords, #17 skip-info-nodes, #18 switch
     *      policy, #19 switch tolerances, #20 min switch interval, #21,
     *      #22 speed candidates, #23 speed retest interval. #10/#11
     *      (MCP port / idle timeout) live in McpSettings, whose defaults
     *      did not change, so they are strategy (a) by construction.
     */
    private const val SETTINGS_SUBTRACTION_MIGRATION = "migration_settings_subtraction_v1"
    private const val DELAY_TEST_CALIBER_MIGRATION = "migration_delay_test_caliber_v1"

    /**
     * Latency caliber alignment 2026-12-06: the default delay-test URL
     * changed from the gstatic HTTPS target to the Cloudflare HTTP one
     * (see [PREVIOUS_DEFAULT_DELAY_TEST_URL]). The store materialises
     * defaults on save, so a stored value equal to either historical
     * default (the F2-era https gstatic, or the pre-F2 http gstatic in
     * [LEGACY_DEFAULT_DELAY_TEST_URL]) is indistinguishable from "never
     * touched" and moves to the new default; any other stored value is
     * a deliberate user choice and is kept as-is. parseState applies the
     * same rule on every load; this gated pass exists so the migration
     * is named, one-time and unit-testable like the settings-subtraction
     * one.
     */
    internal fun migrateDelayTestCaliber(state: PersistedAppState): PersistedAppState {
        val url = state.settings.delayTestUrl
        if (url != PREVIOUS_DEFAULT_DELAY_TEST_URL && url != LEGACY_DEFAULT_DELAY_TEST_URL) return state
        return state.copy(settings = state.settings.copy(delayTestUrl = DEFAULT_DELAY_TEST_URL))
    }
    private const val OLD_DELAY_TEST_TIMEOUT_SECONDS = 4
    private const val OLD_AUTO_SELECT_CHECK_INTERVAL_MINUTES = 5

    internal fun migrateSettingsSubtraction(state: PersistedAppState): PersistedAppState {
        val settings = state.settings
        var next = settings
        if (settings.delayTestTimeoutSeconds == OLD_DELAY_TEST_TIMEOUT_SECONDS) {
            next = next.copy(delayTestTimeoutSeconds = defaultSettings().delayTestTimeoutSeconds)
        }
        if (settings.autoSelect.checkIntervalMinutes == OLD_AUTO_SELECT_CHECK_INTERVAL_MINUTES) {
            next = next.copy(
                autoSelect = next.autoSelect.copy(
                    checkIntervalMinutes = AutoSelectSettings().checkIntervalMinutes,
                ),
            )
        }
        return if (next == settings) state else state.copy(settings = next)
    }
    private const val STATE_KEY = "persisted_app_state_v1"
    private val stateLock = Any()

    fun defaultSettings(): AppSettings {
        return AppSettings(
            // Baked on (simplify/settings, research §7b items 2–3): a proxy
            // app that does not restore the last line on launch, reconnect
            // after a drop, or refresh subscriptions on its own is a broken
            // default, not a preference — so there is no switch for these.
            autoConnectOnLaunch = true,
            autoReconnect = true,
            dailyAutoUpdate = true,
            showUpdateNotifications = false,
            lightThemeEnabled = false,
            followSystemTheme = true,
            onboardingCompleted = false,
            dnsMode = AppDnsMode.System,
            customDnsValue = "",
            logLevel = AppLogLevel.Warning,
            lastConnectedServerId = "",
            resumeConnectionOnLaunch = false,
            language = AppLanguage.System,
            geoRoutingRegion = AppGeoRoutingRegion.defaultForLanguage(AppLanguage.System),
            globalProxyEnabled = false,
            streamingRoutingEnabled = false,
            streamingSelections = emptyList(),
            heartbeatIntervalMinutes = 5,
            vpnMtu = DEFAULT_APP_VPN_MTU,
            tailscaleEnabled = false,
            tailscaleAuthKey = "",
            tailscaleControlUrl = DEFAULT_TAILSCALE_CONTROL_URL,
            tailscaleSubnetRoutes = emptyList(),
            tailscaleExitNodeId = "",
            tailscaleAlwaysUseDerp = false,
            proxyQuicEnabled = false,
            fallbackDirect = false,
            delayTestUrl = DEFAULT_DELAY_TEST_URL,
            delayTestTimeoutSeconds = DEFAULT_DELAY_TEST_TIMEOUT_SECONDS,
            webDavServerUrl = "",
            webDavUsername = "",
            webDavPassword = "",
            webDavAutoBackup = false,
            webDavLastBackupMs = 0L,
        )
    }

    fun load(context: Context): PersistedAppState {
        return loadWithStartupCleanup(context).state
    }

    fun loadWithStartupCleanup(context: Context): LoadedAppState {
        return synchronized(stateLock) {
            // getSharedPreferences never returns null on a real device, but a
            // torn-down test context can: bail to defaults instead of NPEing.
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?: return@synchronized LoadedAppState(defaults())
            val raw = prefs.getString(STATE_KEY, null)
            if (raw == null) {
                // A fresh install already has the current defaults: the one-time
                // migration must not undo what this user changes later.
                // NOTE: never chain putX().apply() — a null-returning Editor
                // (e.g. the Paparazzi/Robolectric mock) NPEs on the second call.
                // Write through a named editor and discard putX() results.
                val editor = prefs.edit()
                editor.putBoolean(RuleSourceManager.DIRECT_DEFAULTS_MIGRATION, true)
                editor.putBoolean(REGION_DEFAULT_MIGRATION, true)
                editor.putBoolean(DAILY_AUTO_UPDATE_MIGRATION, true)
                editor.putBoolean(SETTINGS_SUBTRACTION_MIGRATION, true)
                editor.putBoolean(DELAY_TEST_CALIBER_MIGRATION, true)
                editor.apply()
                return@synchronized LoadedAppState(defaults())
            }
            val parsed = runCatching {
                parseState(JSONObject(raw))
            }.getOrElse { error ->
                // Starting over must not silently destroy the user's nodes:
                // keep the unreadable copy so it can be recovered.
                android.util.Log.e("AppStateStore", "Saved state is unreadable; starting from defaults", error)
                val backupEditor = prefs.edit()
                backupEditor.putString(UNREADABLE_STATE_BACKUP_KEY, raw)
                backupEditor.apply()
                defaults()
            }
            var normalized = parsed.normalized()
            if (!prefs.getBoolean(RuleSourceManager.DIRECT_DEFAULTS_MIGRATION, false)) {
                normalized = normalized.copy(ruleSources = RuleSourceManager.enableDirectDefaults(normalized.ruleSources))
                val migrationEditor = prefs.edit()
                migrationEditor.putBoolean(RuleSourceManager.DIRECT_DEFAULTS_MIGRATION, true)
                migrationEditor.apply()
            }
            if (!prefs.getBoolean(REGION_DEFAULT_MIGRATION, false)) {
                normalized = migrateEnglishRegion(normalized).normalized()
                val regionEditor = prefs.edit()
                regionEditor.putBoolean(REGION_DEFAULT_MIGRATION, true)
                regionEditor.apply()
            }
            if (!prefs.getBoolean(DAILY_AUTO_UPDATE_MIGRATION, false)) {
                normalized = migrateDailyAutoUpdate(normalized).normalized()
                val dailyEditor = prefs.edit()
                dailyEditor.putBoolean(DAILY_AUTO_UPDATE_MIGRATION, true)
                dailyEditor.apply()
            }
            if (!prefs.getBoolean(SETTINGS_SUBTRACTION_MIGRATION, false)) {
                normalized = migrateSettingsSubtraction(normalized).normalized()
                val subtractionEditor = prefs.edit()
                subtractionEditor.putBoolean(SETTINGS_SUBTRACTION_MIGRATION, true)
                subtractionEditor.apply()
            }
            if (!prefs.getBoolean(DELAY_TEST_CALIBER_MIGRATION, false)) {
                normalized = migrateDelayTestCaliber(normalized).normalized()
                val caliberEditor = prefs.edit()
                caliberEditor.putBoolean(DELAY_TEST_CALIBER_MIGRATION, true)
                caliberEditor.apply()
            }
            val newlyHiddenUnsupportedNodeCount = normalized.servers.count { normalizedNode ->
                normalizedNode.hiddenUnsupported &&
                    parsed.servers.none { existing ->
                        existing.id == normalizedNode.id && existing.hiddenUnsupported
                    }
            }
            if (normalized != parsed) {
                save(context, normalized)
            }
            LoadedAppState(
                state = normalized,
                newlyHiddenUnsupportedNodeCount = newlyHiddenUnsupportedNodeCount,
            )
        }
    }

    /** The form [save] writes, for comparing states from different sources. */
    fun normalize(state: PersistedAppState): PersistedAppState = state.normalized()

    fun save(context: Context, state: PersistedAppState) {
        synchronized(stateLock) {
            writeState(context, state)
        }
    }

    private fun readState(context: Context): PersistedAppState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?: return defaults()
        val raw = prefs.getString(STATE_KEY, null) ?: return defaults()
        return runCatching {
            parseState(JSONObject(raw)).normalized()
        }.getOrDefault(defaults())
    }

    private fun writeState(context: Context, state: PersistedAppState) {
        // The 500ms debounced save can fire after a test session's context is
        // torn down (getSharedPreferences then returns null). Dropping that
        // save is correct: nothing on a real device ever takes this path.
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?: return
        val editor = prefs.edit()
        editor.putString(STATE_KEY, serializeState(state.normalized()).toString())
        editor.apply()
    }

    private fun defaults(): PersistedAppState {
        return PersistedAppState(
            serverGroups = FakeRepository.serverGroups,
            servers = FakeRepository.servers,
            subscriptions = FakeRepository.subscriptions,
            ruleSources = RuleSourceManager.defaultSources,
            recentImports = FakeRepository.recentImports,
            protectedApps = FakeRepository.protectedApps,
            selectedServerId = FakeRepository.servers.firstOrNull()?.id.orEmpty(),
            proxyMode = ProxyMode.Smart,
            settings = defaultSettings(),
        )
    }

    private fun PersistedAppState.normalized(): PersistedAppState {
        val localGroups = serverGroups.filter { it.type == ServerGroupType.Local }
        val canonicalLocalGroup = (
            localGroups.firstOrNull { it.id == ImportParser.LOCAL_GROUP_ID }
                ?: localGroups.firstOrNull()
                ?: ServerGroup(
                    id = ImportParser.LOCAL_GROUP_ID,
                    name = "Local",
                    type = ServerGroupType.Local,
                    updatedAt = "未导入",
                )
            ).copy(
            id = ImportParser.LOCAL_GROUP_ID,
            name = "Local",
            type = ServerGroupType.Local,
        )
        val localGroupIds = localGroups.map { it.id }.toSet()
        val ensuredGroups = buildList {
            add(canonicalLocalGroup)
            serverGroups
                .filter { it.type != ServerGroupType.Local }
                .distinctBy { it.id }
                .forEach(::add)
        }
        val validGroupIds = ensuredGroups.map { it.id }.toSet()
        val normalizedServers = ImportParser.withUniqueIds(
            servers.map { server ->
                if (server.groupId in localGroupIds) {
                    server.copy(groupId = ImportParser.LOCAL_GROUP_ID, subscription = "Local")
                } else {
                    server
                }
            },
        )
        val filteredServers = normalizedServers
            .filter { server -> server.groupId in validGroupIds }
            .map { server ->
                // Re-evaluated on every load: the bundled core decides what can run
                // (this also re-shows REALITY + gRPC nodes hidden by older versions).
                val hidden = NodeCompatibility.coreIncompatibility(server) != null
                if (server.hiddenUnsupported == hidden) server else server.copy(hiddenUnsupported = hidden)
            }
        val visibleServers = filteredServers.filterNot { it.hiddenUnsupported }
        val visibleServerMap = visibleServers.associateBy { it.id }
        val allServerIds = filteredServers.map { it.id }.toSet()
        val normalizedPreProxyServers = filteredServers.map { server ->
            // A front hidden on this load (no longer supported) keeps its link:
            // the node refuses to connect with the reason instead of going
            // direct, and works again if a later version supports the front.
            val normalizedPreProxyId = server.preProxyNodeId.trim().takeIf { candidateId ->
                candidateId.isNotBlank() &&
                    candidateId != server.id &&
                    candidateId in allServerIds &&
                    ManualNodeFactory.supportsPreProxy(server)
            }.orEmpty()
            val normalizedFallbackId = server.fallbackNodeId.trim().takeIf { candidateId ->
                candidateId.isNotBlank() &&
                    candidateId != server.id &&
                    visibleServerMap[candidateId]?.let(ManualNodeFactory::isRunnable) == true &&
                    ManualNodeFactory.isRunnable(server)
            }.orEmpty()
            if (normalizedPreProxyId == server.preProxyNodeId && normalizedFallbackId == server.fallbackNodeId) {
                server
            } else {
                server.copy(
                    preProxyNodeId = normalizedPreProxyId,
                    fallbackNodeId = normalizedFallbackId,
                )
            }
        }
        val normalizedVisibleServers = normalizedPreProxyServers.filterNot { it.hiddenUnsupported }
        val filteredSubscriptions = subscriptions
            .filter { subscription ->
                ensuredGroups.any { it.id == subscription.id && it.type == ServerGroupType.Subscription }
            }
            .map { subscription ->
                subscription.copy(nodes = normalizedVisibleServers.count { it.groupId == subscription.id })
            }
        val normalizedRuleSources = RuleSourceManager.ensureDefaults(ruleSources, settings.geoRoutingRegion).map { source ->
            if (source.status == RuleSourceStatus.Updating && source.convertedRules == 0) {
                source.copy(status = RuleSourceStatus.Idle, lastError = null)
            } else {
                source
            }
        }
        val normalizedSelectedServerId = selectedServerId.takeIf { id ->
            normalizedVisibleServers.any { it.id == id }
        } ?: normalizedVisibleServers.firstOrNull()?.id.orEmpty()
        val normalizedProtectedApps = normalizeProtectedApps(protectedApps)
        val validServiceIds = StreamingMediaManager.services.map { it.id }.toSet()
        val normalizedStreamingSelections = settings.streamingSelections
            .filter { it.serviceId in validServiceIds }
            .mapNotNull { selection ->
                val normalizedServerId = selection.serverId.trim()
                when {
                    normalizedServerId.isBlank() -> selection.copy(serverId = "")
                    normalizedServerId == StreamingMediaManager.DIRECT -> selection.copy(serverId = normalizedServerId)
                    normalizedVisibleServers.any { it.id == normalizedServerId } -> selection.copy(serverId = normalizedServerId)
                    else -> null
                }
            }
            .distinctBy { it.serviceId }
        return copy(
            serverGroups = ensuredGroups,
            servers = normalizedPreProxyServers,
            subscriptions = filteredSubscriptions,
            ruleSources = normalizedRuleSources,
            recentImports = recentImports.take(5),
            protectedApps = normalizedProtectedApps,
            selectedServerId = normalizedSelectedServerId,
            settings = settings.copy(
                customDnsValue = settings.customDnsValue.trim(),
                lastConnectedServerId = settings.lastConnectedServerId.takeIf { id ->
                    normalizedVisibleServers.any { it.id == id }
                }.orEmpty(),
                streamingSelections = normalizedStreamingSelections,
                tailscaleAuthKey = settings.tailscaleAuthKey.trim(),
                tailscaleControlUrl = settings.tailscaleControlUrl.trim()
                    .ifBlank { DEFAULT_TAILSCALE_CONTROL_URL },
                tailscaleSubnetRoutes = settings.tailscaleSubnetRoutes
                    .map(String::trim)
                    .filter(String::isNotBlank)
                    .distinct(),
                tailscaleExitNodeId = settings.tailscaleExitNodeId.trim(),
            ),
        )
    }

    private fun normalizeProtectedApps(current: List<ProtectedApp>): List<ProtectedApp> {
        if (current.isEmpty()) return FakeRepository.protectedApps
        val byId = current.associateBy { it.id }
        val byName = current.associateBy { it.name.lowercase() }
        return FakeRepository.protectedApps.map { preset ->
            val existing = byId[preset.id]
                ?: byName[preset.name.lowercase()]
                ?: when (preset.name) {
                    "Telegram" -> byId["telegram"]
                    "X" -> byId["x"]
                    "YouTube" -> byId["youtube"]
                    else -> null
                }
            if (existing == null) preset else preset.copy(enabled = existing.enabled, serverId = existing.serverId)
        }
    }

    /** internal for tests (save / load round trip). */
    internal fun parseState(json: JSONObject): PersistedAppState {
        return PersistedAppState(
            serverGroups = json.optJSONArray("serverGroups").toServerGroups(),
            servers = json.optJSONArray("servers").toServerNodes(),
            subscriptions = json.optJSONArray("subscriptions").toSubscriptions(),
            ruleSources = json.optJSONArray("ruleSources").toRuleSources(),
            recentImports = json.optJSONArray("recentImports").toStrings(),
            protectedApps = json.optJSONArray("protectedApps").toProtectedApps(),
            selectedServerId = json.optString("selectedServerId"),
            currentServerGroupId = json.optString("currentServerGroupId"),
            lastRefreshAllAtMs = json.optLong("lastRefreshAllAtMs", 0L).takeIf { it > 0L },
            proxyMode = json.optString("proxyMode").toEnumOrDefault(ProxyMode.Smart),
            settings = json.optJSONObject("settings").toSettings(),
        )
    }

    internal fun serializeState(state: PersistedAppState): JSONObject {
        return JSONObject().apply {
            put("serverGroups", JSONArray().apply {
                state.serverGroups.forEach { group ->
                    put(JSONObject().apply {
                        put("id", group.id)
                        put("name", group.name)
                        put("type", group.type.name)
                        putOpt("sourceUrl", group.sourceUrl)
                        put("updatedAt", group.updatedAt)
                    })
                }
            })
            put("servers", JSONArray().apply {
                state.servers.forEach { server ->
                    put(JSONObject().apply {
                        put("id", server.id)
                        put("groupId", server.groupId)
                        put("name", server.name)
                        put("code", server.code)
                        put("subscription", server.subscription)
                        put("region", server.region)
                        put("latencyMs", server.latencyMs)
                        put("protocol", server.protocol)
                        put("security", server.security)
                        put("transport", server.transport)
                        put("description", server.description)
                        put("address", server.address)
                        put("port", server.port)
                        put("flow", server.flow)
                        put("stable", server.stable)
                        put("favorite", server.favorite)
                        put("rawUri", server.rawUri)
                        put("outboundJson", server.outboundJson)
                        put("mihomoProxyJson", server.mihomoProxyJson)
                        put("hiddenUnsupported", server.hiddenUnsupported)
                        put("preProxyNodeId", server.preProxyNodeId)
                        put("fallbackNodeId", server.fallbackNodeId)
                        put("latencyTestedAtMs", server.latencyTestedAtMs)
                        put("downloadBps", server.downloadBps)
                        put("downloadTestedAtMs", server.downloadTestedAtMs)
                        put("latencyError", server.latencyError)
                        put("qualityHistory", server.qualityHistory.toJson())
                        put("latencyProbeMethod", server.latencyProbeMethod)
                        putOpt("tcpLatencyMs", server.tcpLatencyMs)
                    })
                }
            })
            put("subscriptions", JSONArray().apply {
                state.subscriptions.forEach { subscription ->
                    put(JSONObject().apply {
                        put("id", subscription.id)
                        put("name", subscription.name)
                        put("type", subscription.type)
                        put("nodes", subscription.nodes)
                        put("updatedAt", subscription.updatedAt)
                        putOpt("updatedAtMs", subscription.updatedAtMs)
                        put("nextSync", subscription.nextSync)
                        put("status", subscription.status)
                        put("autoUpdate", subscription.autoUpdate)
                        putOpt("sourceUrl", subscription.sourceUrl)
                        putOpt("webPageUrl", subscription.webPageUrl)
                        putOpt("configOverrideJson", subscription.configOverrideJson.takeIf { it.isNotBlank() })
                        subscription.usage?.let { usage ->
                            put("usage", JSONObject().apply {
                                putOpt("upload", usage.uploadBytes)
                                putOpt("download", usage.downloadBytes)
                                putOpt("total", usage.totalBytes)
                                putOpt("expire", usage.expireAtSec)
                            })
                        }
                    })
                }
            })
            put("ruleSources", JSONArray().apply {
                state.ruleSources.forEach { source ->
                    put(JSONObject().apply {
                        put("id", source.id)
                        put("name", source.name)
                        put("url", source.url)
                        put("type", source.type.name)
                        put("policy", source.policy.name)
                        put("enabled", source.enabled)
                        put("systemDefault", source.systemDefault)
                        put("updatedAt", source.updatedAt)
                        put("status", source.status.name)
                        put("totalRules", source.totalRules)
                        put("convertedRules", source.convertedRules)
                        put("skippedRules", source.skippedRules)
                        putOpt("lastError", source.lastError)
                        put("sourceKind", source.sourceKind.name)
                        put("content", source.content)
                        source.updatedAtMs?.let { put("updatedAtMs", it) }
                    })
                }
            })
            put("recentImports", JSONArray().apply {
                state.recentImports.forEach { put(it) }
            })
            put("protectedApps", JSONArray().apply {
                state.protectedApps.forEach { app ->
                    put(JSONObject().apply {
                        put("id", app.id)
                        put("name", app.name)
                        put("category", app.category)
                        put("enabled", app.enabled)
                        put("serverId", app.serverId)
                    })
                }
            })
            put("selectedServerId", state.selectedServerId)
            put("currentServerGroupId", state.currentServerGroupId)
            put("lastRefreshAllAtMs", state.lastRefreshAllAtMs ?: 0L)
            put("proxyMode", state.proxyMode.name)
            put("settings", JSONObject().apply {
                put("autoConnectOnLaunch", state.settings.autoConnectOnLaunch)
                put("autoReconnect", state.settings.autoReconnect)
                put("dailyAutoUpdate", state.settings.dailyAutoUpdate)
                put("showUpdateNotifications", state.settings.showUpdateNotifications)
                put("lightThemeEnabled", state.settings.lightThemeEnabled)
                put("followSystemTheme", state.settings.followSystemTheme)
                put("subscriptionReminders", state.settings.subscriptionReminders)
                put("bypassAppsEnabled", state.settings.bypassAppsEnabled)
                put("bypassApps", JSONArray(state.settings.bypassApps))
                put("onboardingCompleted", state.settings.onboardingCompleted)
                put("dnsMode", state.settings.dnsMode.name)
                put("customDnsValue", state.settings.customDnsValue)
                put("logLevel", state.settings.logLevel.name)
                put("lastConnectedServerId", state.settings.lastConnectedServerId)
                put("resumeConnectionOnLaunch", state.settings.resumeConnectionOnLaunch)
                put("language", state.settings.language.name)
                put("geoRoutingRegion", state.settings.geoRoutingRegion.name)
                put("globalProxyEnabled", state.settings.globalProxyEnabled)
                put("streamingRoutingEnabled", state.settings.streamingRoutingEnabled)
                put("heartbeatIntervalMinutes", state.settings.heartbeatIntervalMinutes)
                put("vpnMtu", normalizedAppVpnMtu(state.settings.vpnMtu))
                put("tailscaleEnabled", state.settings.tailscaleEnabled)
                put("tailscaleAuthKey", state.settings.tailscaleAuthKey)
                put("tailscaleControlUrl", state.settings.tailscaleControlUrl)
                put("tailscaleSubnetRoutes", JSONArray(state.settings.tailscaleSubnetRoutes))
                put("tailscaleExitNodeId", state.settings.tailscaleExitNodeId)
                put("tailscaleAlwaysUseDerp", state.settings.tailscaleAlwaysUseDerp)
                put("proxyQuicEnabled", state.settings.proxyQuicEnabled)
                put("fallbackDirect", state.settings.fallbackDirect)
                put("speedTestSizeMb", state.settings.speedTestSizeMb)
                put("speedTestScope", state.settings.speedTestScope.name)
                put("speedTestForceRetest", state.settings.speedTestForceRetest)
                put("speedTestServer", state.settings.speedTestServer)
                put("delayTestUrl", state.settings.delayTestUrl)
                put("delayTestTimeoutSeconds", state.settings.delayTestTimeoutSeconds)
                put("monitorIntervalMinutes", state.settings.monitorIntervalMinutes)
                put("keepTopEnabled", state.settings.keepTopEnabled)
                put("keepTopCount", state.settings.keepTopCount)
                put("loadBalanceStrategy", state.settings.loadBalanceStrategy.name)
                put("hideTimeoutProxies", state.settings.hideTimeoutProxies)
                put("customConfigEnabled", state.settings.customConfigEnabled)
                put("customConfigText", state.settings.customConfigText)
                put("webDavServerUrl", state.settings.webDavServerUrl)
                put("webDavUsername", state.settings.webDavUsername)
                put("webDavPassword", state.settings.webDavPassword)
                put("webDavAutoBackup", state.settings.webDavAutoBackup)
                put("webDavLastBackupMs", state.settings.webDavLastBackupMs)
                put("developerMode", state.settings.developerMode)
                put("autoSelect", state.settings.autoSelect.toJson())
                put("streamingSelections", JSONArray().apply {
                    state.settings.streamingSelections.forEach { selection ->
                        put(JSONObject().apply {
                            put("serviceId", selection.serviceId)
                            put("serverId", selection.serverId)
                        })
                    }
                })
            })
        }
    }

    private fun JSONObject?.toSettings(): AppSettings {
        val defaults = defaultSettings()
        if (this == null) return defaults
        val language = optString("language").toEnumOrDefault(defaults.language)
        return AppSettings(
            autoConnectOnLaunch = optBoolean("autoConnectOnLaunch", defaults.autoConnectOnLaunch),
            autoReconnect = optBoolean("autoReconnect", defaults.autoReconnect),
            dailyAutoUpdate = optBoolean("dailyAutoUpdate", defaults.dailyAutoUpdate),
            showUpdateNotifications = optBoolean("showUpdateNotifications", defaults.showUpdateNotifications),
            lightThemeEnabled = optBoolean("lightThemeEnabled", defaults.lightThemeEnabled),
            // Missing: saved before the app followed the system, so the saved theme stands.
            followSystemTheme = optBoolean("followSystemTheme", false),
            subscriptionReminders = optBoolean("subscriptionReminders", defaults.subscriptionReminders),
            bypassAppsEnabled = optBoolean("bypassAppsEnabled", defaults.bypassAppsEnabled),
            bypassApps = optJSONArray("bypassApps")?.let { list -> List(list.length()) { list.optString(it) }.filter(String::isNotBlank).distinct() }.orEmpty(),
            onboardingCompleted = optBoolean("onboardingCompleted", defaults.onboardingCompleted),
            dnsMode = optString("dnsMode").toEnumOrDefault(defaults.dnsMode),
            customDnsValue = optString("customDnsValue", defaults.customDnsValue),
            logLevel = optString("logLevel").toEnumOrDefault(defaults.logLevel),
            lastConnectedServerId = optString("lastConnectedServerId", defaults.lastConnectedServerId),
            resumeConnectionOnLaunch = optBoolean("resumeConnectionOnLaunch", defaults.resumeConnectionOnLaunch),
            language = language,
            geoRoutingRegion = optString("geoRoutingRegion")
                .toEnumOrDefault(AppGeoRoutingRegion.defaultForLanguage(language)),
            globalProxyEnabled = optBoolean("globalProxyEnabled", defaults.globalProxyEnabled),
            streamingRoutingEnabled = optBoolean("streamingRoutingEnabled", defaults.streamingRoutingEnabled),
            streamingSelections = optJSONArray("streamingSelections").toStreamingSelections(),
            heartbeatIntervalMinutes = optInt("heartbeatIntervalMinutes", defaults.heartbeatIntervalMinutes)
                .takeIf { it in setOf(2, 5, 10) } ?: defaults.heartbeatIntervalMinutes,
            vpnMtu = normalizedAppVpnMtu(optInt("vpnMtu", defaults.vpnMtu)),
            tailscaleEnabled = optBoolean("tailscaleEnabled", defaults.tailscaleEnabled),
            tailscaleAuthKey = optString("tailscaleAuthKey", defaults.tailscaleAuthKey),
            tailscaleControlUrl = optString("tailscaleControlUrl", defaults.tailscaleControlUrl),
            tailscaleSubnetRoutes = optJSONArray("tailscaleSubnetRoutes").toStrings(),
            tailscaleExitNodeId = optString("tailscaleExitNodeId", defaults.tailscaleExitNodeId),
            tailscaleAlwaysUseDerp = optBoolean("tailscaleAlwaysUseDerp", defaults.tailscaleAlwaysUseDerp),
            proxyQuicEnabled = optBoolean("proxyQuicEnabled", defaults.proxyQuicEnabled),
            fallbackDirect = optBoolean("fallbackDirect", defaults.fallbackDirect),
            speedTestSizeMb = optInt("speedTestSizeMb", defaults.speedTestSizeMb)
                .takeIf { it in SpeedTestSizeOptionsMb } ?: defaults.speedTestSizeMb,
            speedTestScope = optString("speedTestScope").toEnumOrDefault(defaults.speedTestScope),
            speedTestForceRetest = optBoolean("speedTestForceRetest", defaults.speedTestForceRetest),
            speedTestServer = optString("speedTestServer", defaults.speedTestServer)
                .takeIf { SpeedTestServers.isPreset(it) || SpeedTestServers.isValidCustomUrl(it) } ?: defaults.speedTestServer,
            // F2 + caliber alignment 2026-12-06: a stored value equal to
            // either historical default (pre-F2 http gstatic, F2-era https
            // gstatic) was the default riding along, not a user choice —
            // migrate it to the current default. Any other value is kept.
            delayTestUrl = optString("delayTestUrl", defaults.delayTestUrl)
                .let {
                    if (it == LEGACY_DEFAULT_DELAY_TEST_URL || it == PREVIOUS_DEFAULT_DELAY_TEST_URL) {
                        defaults.delayTestUrl
                    } else {
                        it
                    }
                }
                .takeIf { SpeedTestServers.isValidCustomUrl(it) } ?: defaults.delayTestUrl,
            delayTestTimeoutSeconds = optInt("delayTestTimeoutSeconds", defaults.delayTestTimeoutSeconds)
                .takeIf { it in 1..15 } ?: defaults.delayTestTimeoutSeconds,
            monitorIntervalMinutes = optInt("monitorIntervalMinutes", defaults.monitorIntervalMinutes)
                .takeIf { it in 1..60 } ?: defaults.monitorIntervalMinutes,
            keepTopEnabled = optBoolean("keepTopEnabled", defaults.keepTopEnabled),
            keepTopCount = optInt("keepTopCount", defaults.keepTopCount)
                .takeIf { it in 1..10 } ?: defaults.keepTopCount,
            loadBalanceStrategy = optString("loadBalanceStrategy").toEnumOrDefault(defaults.loadBalanceStrategy),
            hideTimeoutProxies = optBoolean("hideTimeoutProxies", defaults.hideTimeoutProxies),
            customConfigEnabled = optBoolean("customConfigEnabled", defaults.customConfigEnabled),
            customConfigText = optString("customConfigText", defaults.customConfigText),
            webDavServerUrl = optString("webDavServerUrl", defaults.webDavServerUrl),
            webDavUsername = optString("webDavUsername", defaults.webDavUsername),
            webDavPassword = optString("webDavPassword", defaults.webDavPassword),
            webDavAutoBackup = optBoolean("webDavAutoBackup", defaults.webDavAutoBackup),
            webDavLastBackupMs = optLong("webDavLastBackupMs", defaults.webDavLastBackupMs),
            developerMode = optBoolean("developerMode", defaults.developerMode),
            autoSelect = AutoSelectSettings.fromJson(optJSONObject("autoSelect")),
        )
    }

    /**
     * T1-3: parses a JSON array one entry at a time, skipping entries that
     * are unreadable instead of failing the whole list. Before this, a
     * single entry missing its id threw out of the List builder, which the
     * single runCatching in loadWithStartupCleanup turned into "discard
     * the entire saved state to defaults" — one bad node cost the user
     * every node, subscription, rule and setting. An entry is only skipped
     * when it is not an object or has no usable id; every other field
     * falls back to its opt default, so identifiable entries survive even
     * when a newer field is missing. [logSkip] is test-safe: android.util
     * .Log throws "Stub!" under plain JVM unit tests.
     */
    private fun logSkip(kind: String, index: Int, reason: String) {
        runCatching {
            android.util.Log.w("AppStateStore", "Skipping $kind at index $index: $reason")
        }
    }

    private inline fun <T> JSONArray?.parseEntries(kind: String, crossinline build: (item: JSONObject, id: String) -> T): List<T> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { index ->
            val item = optJSONObject(index)
            if (item == null) {
                logSkip(kind, index, "not an object")
                return@mapNotNull null
            }
            val id = item.optString("id")
            if (id.isBlank()) {
                logSkip(kind, index, "missing id")
                return@mapNotNull null
            }
            runCatching { build(item, id) }.onFailure { error ->
                logSkip(kind, index, "unreadable (${error.message})")
            }.getOrNull()
        }
    }

    private fun JSONArray?.toServerGroups(): List<ServerGroup> {
        return parseEntries("server group") { item, id ->
            ServerGroup(
                id = id,
                name = item.optString("name"),
                type = item.optString("type").toEnumOrDefault(ServerGroupType.Local),
                sourceUrl = item.optNullableString("sourceUrl"),
                updatedAt = item.optString("updatedAt", "刚刚"),
            )
        }
    }

    private fun JSONArray?.toServerNodes(): List<ServerNode> {
        return parseEntries("server node") { item, id ->
            ServerNode(
                id = id,
                groupId = item.optString("groupId"),
                name = item.optString("name"),
                code = item.optString("code"),
                subscription = item.optString("subscription"),
                region = item.optString("region", "未知"),
                latencyMs = item.optInt("latencyMs", 0),
                protocol = item.optString("protocol", "vless"),
                security = item.optString("security", "none"),
                transport = item.optString("transport", "tcp"),
                description = item.optString("description", ""),
                address = item.optString("address", ""),
                port = item.optString("port", ""),
                flow = item.optString("flow", "无"),
                stable = item.optBoolean("stable", true),
                favorite = item.optBoolean("favorite", false),
                rawUri = item.optString("rawUri", ""),
                outboundJson = item.optString("outboundJson", ""),
                mihomoProxyJson = item.optString("mihomoProxyJson", ""),
                hiddenUnsupported = item.optBoolean("hiddenUnsupported", false),
                preProxyNodeId = item.optString("preProxyNodeId", ""),
                fallbackNodeId = item.optString("fallbackNodeId", ""),
                latencyTestedAtMs = item.optLong("latencyTestedAtMs", 0L),
                downloadBps = item.optLong("downloadBps", 0L),
                downloadTestedAtMs = item.optLong("downloadTestedAtMs", 0L),
                // Missing on saves from before F3: no failure recorded yet.
                latencyError = item.optString("latencyError", "").takeIf { it.isNotBlank() },
                // Missing on saves from before scoring: nothing learned yet.
                qualityHistory = NodeQualityHistory.fromJson(item.optJSONArray("qualityHistory")),
                // Missing on saves from before F2: no probe method recorded yet.
                latencyProbeMethod = item.optString("latencyProbeMethod", ""),
                tcpLatencyMs = if (item.has("tcpLatencyMs") && !item.isNull("tcpLatencyMs")) item.optInt("tcpLatencyMs") else null,
            )
        }
    }

    private fun JSONArray?.toSubscriptions(): List<SubscriptionItem> {
        return parseEntries("subscription") { item, id ->
            SubscriptionItem(
                id = id,
                name = item.optString("name"),
                type = item.optString("type", "订阅"),
                nodes = item.optInt("nodes", 0),
                updatedAt = item.optString("updatedAt", "刚刚"),
                updatedAtMs = item.takeIf { it.has("updatedAtMs") }?.optLong("updatedAtMs"),
                nextSync = item.optString("nextSync", "未设置"),
                status = item.optString("status", "已导入"),
                autoUpdate = item.optBoolean("autoUpdate", false),
                sourceUrl = item.optNullableString("sourceUrl"),
                usage = item.optJSONObject("usage")?.let { usage ->
                    fun field(name: String) = if (usage.has(name) && !usage.isNull(name)) usage.optLong(name) else null
                    SubscriptionUsage(field("upload"), field("download"), field("total"), field("expire"))
                },
                webPageUrl = item.optNullableString("webPageUrl"),
                // Missing on saves from before a3: no override.
                configOverrideJson = item.optString("configOverrideJson", ""),
            )
        }
    }

    private fun JSONArray?.toProtectedApps(): List<ProtectedApp> {
        return parseEntries("protected app") { item, id ->
            ProtectedApp(
                id = id,
                name = item.optString("name"),
                category = item.optString("category", ""),
                enabled = item.optBoolean("enabled", false),
                serverId = item.optString("serverId", ""),
            )
        }
    }

    private fun JSONArray?.toRuleSources(): List<RuleSourceItem> {
        return parseEntries("rule source") { item, id ->
            RuleSourceItem(
                id = id,
                name = item.optString("name", "规则源"),
                url = item.optString("url", ""),
                type = item.optString("type").toEnumOrDefault(RuleSourceType.Auto),
                policy = item.optString("policy").toEnumOrDefault(RuleTargetPolicy.Proxy),
                enabled = item.optBoolean("enabled", true),
                systemDefault = item.optBoolean("systemDefault", false),
                updatedAt = item.optString("updatedAt", "未更新"),
                status = item.optString("status").toEnumOrDefault(RuleSourceStatus.Idle),
                totalRules = item.optInt("totalRules", 0),
                convertedRules = item.optInt("convertedRules", 0),
                skippedRules = item.optInt("skippedRules", 0),
                lastError = item.optNullableString("lastError"),
                sourceKind = item.optString("sourceKind").toEnumOrDefault(RuleSourceKind.RemoteUrl),
                content = item.optString("content", ""),
                updatedAtMs = item.optLong("updatedAtMs", 0L).takeIf { it > 0L },
            )
        }
    }

    private fun JSONArray?.toStrings(): List<String> {
        if (this == null) return emptyList()
        return List(length()) { index -> optString(index) }.filter { it.isNotBlank() }
    }

    private fun JSONArray?.toStreamingSelections(): List<StreamingRouteSelection> {
        if (this == null) return emptyList()
        // T1-3 (same class): getJSONObject throws on a non-object entry,
        // which used to discard the whole saved state.
        return (0 until length()).mapNotNull { index ->
            val item = optJSONObject(index) ?: run {
                logSkip("streaming selection", index, "not an object")
                return@mapNotNull null
            }
            StreamingRouteSelection(
                serviceId = item.optString("serviceId", ""),
                serverId = item.optString("serverId", ""),
            )
        }.filter { it.serviceId.isNotBlank() }
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeUnless { it.isBlank() }
    }

    private inline fun <reified T : Enum<T>> String.toEnumOrDefault(default: T): T {
        return runCatching { enumValueOf<T>(this) }.getOrDefault(default)
    }
}
