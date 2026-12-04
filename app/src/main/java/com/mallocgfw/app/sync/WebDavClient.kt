package com.mallocgfw.app.sync

import com.mallocgfw.app.model.tr
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Minimal WebDAV client on plain [HttpURLConnection]: the app has no OkHttp
 * dependency (see ResourceFetchClient) and PROPFIND / PUT / MKCOL with Basic
 * auth all work on it, so no new dependency is needed for this.
 *
 * FlClash parity (lib/common/webdav.dart, v0.9.5): OPTIONS ping, MKCOL the
 * backup directory (405 = already there), PUT the backup file, GET it back,
 * PROPFIND to list. Auth is Basic, sent pre-emptively, with a Digest-MD5
 * retry when the server answers 401 with a Digest challenge. Redirects are
 * followed by hand (max 5, so a PUT stays a PUT) and credentials are never
 * forwarded to another origin. Two deliberate extensions over FlClash (C8):
 * a second 401 carrying a fresh nonce is re-challenged once (a stale nonce
 * is not a wrong password), and a server demanding a non-MD5 Digest
 * algorithm surfaces as an unsupported-auth error instead of "wrong
 * password" (see [WebDavException.unsupportedAuth]).
 *
 * Nothing here ever puts a credential into an error message or a log line:
 * failures carry only the method and the HTTP status.
 */
class WebDavClient(
    serverUrl: String,
    private val username: String,
    private val password: String,
) {
    /** The backup directory, without a trailing slash. */
    private val base = serverUrl.trim().trimEnd('/')

    /** Host shown in the UI; never the full URL (it could carry a path). */
    val displayHost: String
        get() = runCatching { URI(base).host }.getOrNull().orEmpty()

    /** OPTIONS on the directory; falls back to a depth-0 PROPFIND when a server doesn't answer OPTIONS. */
    fun ping() {
        try {
            request("OPTIONS", base, accept = setOf(200, 204))
        } catch (error: WebDavException) {
            request("PROPFIND", base, extraHeaders = mapOf("Depth" to "0"), accept = setOf(200, 207))
        }
    }

    /** Names of the files in the backup directory (PROPFIND, Depth 1). */
    fun list(): List<String> {
        val response = request("PROPFIND", base, extraHeaders = mapOf("Depth" to "1"), accept = setOf(200, 207))
        return parsePropfindHrefs(response.body.toString(Charsets.UTF_8))
    }

    /** Creates the directory when needed (a failure here is not fatal: the PUT below reports it) and uploads the file. */
    fun upload(fileName: String, bytes: ByteArray) {
        require(fileName.isNotBlank() && '/' !in fileName && fileName != "..") { "bad file name" }
        runCatching { request("MKCOL", base, accept = setOf(200, 201, 204, 405)) }
        request("PUT", "$base/$fileName", body = bytes, contentType = "application/json", accept = setOf(200, 201, 204))
    }

    fun download(fileName: String): ByteArray {
        require(fileName.isNotBlank() && '/' !in fileName && fileName != "..") { "bad file name" }
        return request("GET", "$base/$fileName", accept = setOf(200, 206)).body
    }

    private data class DavResponse(val code: Int, val headers: Map<String, List<String>>, val body: ByteArray)

    private fun request(
        method: String,
        url: String,
        body: ByteArray? = null,
        contentType: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
        accept: Set<Int>,
    ): DavResponse {
        var currentUrl = url
        var currentMethod = method
        var currentBody = body
        var digest: DigestChallenge? = null
        var nonceCount = 0
        val origin = originOf(url)
        repeat(MAX_REDIRECTS + 1) { attempt ->
            val response = runCatching {
                executeOnce(currentMethod, currentUrl, currentBody, contentType, extraHeaders, digest, nonceCount, origin)
            }.getOrElse { error ->
                throw IllegalStateException(
                    tr("WebDAV 服务器连接失败，请检查服务器地址与网络。", "Couldn't reach the WebDAV server. Check the server address and your network.", "Не удалось соединиться с сервером WebDAV. Проверьте адрес сервера и сеть."),
                    error,
                )
            }
            if (response.code in accept) return response
            if (response.code == 401) {
                // C8: a fresh Digest challenge is adopted even after a
                // Digest attempt — a server answers a stale nonce with a
                // new one (stale=true), and treating that second 401 as
                // "wrong password" misdiagnoses an expired nonce. The
                // same nonce twice means the credentials really failed.
                // The repeat cap above still bounds the total attempts.
                val challenge = response.headers.entries.firstNotNullOfOrNull { (name, values) ->
                    if (name.equals("www-authenticate", ignoreCase = true)) values.firstNotNullOfOrNull(::parseDigestChallenge) else null
                }
                if (challenge != null && challenge.nonce != digest?.nonce) {
                    digest = challenge
                    nonceCount = 0
                    return@repeat
                }
                if (digest == null) {
                    // No usable Digest challenge on the first 401: Basic
                    // was already sent pre-emptively and rejected, so
                    // check whether the server demanded a Digest
                    // algorithm this client doesn't implement — that is
                    // an unsupported auth scheme, not a wrong password.
                    val unsupported = response.headers.entries.firstNotNullOfOrNull { (name, values) ->
                        if (name.equals("www-authenticate", ignoreCase = true)) values.firstNotNullOfOrNull(::digestChallengeAlgorithm) else null
                    }
                    throw WebDavException(currentMethod, 401, unsupportedAuth = unsupported)
                }
                throw WebDavException(currentMethod, 401)
            }
            if (response.code in REDIRECT_CODES && attempt < MAX_REDIRECTS) {
                val location = response.headers.entries.firstNotNullOfOrNull { (name, values) ->
                    if (name.equals("location", ignoreCase = true)) values.firstOrNull() else null
                }
                if (!location.isNullOrBlank()) {
                    currentUrl = URL(URL(currentUrl), location).toString()
                    if (response.code == 303) {
                        currentMethod = "GET"
                        currentBody = null
                    }
                    return@repeat
                }
            }
            throw WebDavException(currentMethod, response.code)
        }
        throw WebDavException(method, -1)
    }

    private fun executeOnce(
        method: String,
        url: String,
        body: ByteArray?,
        contentType: String?,
        extraHeaders: Map<String, String>,
        digest: DigestChallenge?,
        nonceCount: Int,
        origin: String,
    ): DavResponse {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", USER_AGENT)
            extraHeaders.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (contentType != null) connection.setRequestProperty("Content-Type", contentType)
            // Credentials only go to the origin the user configured.
            if (originOf(url) == origin) {
                if (digest != null) {
                    connection.setRequestProperty(
                        "Authorization",
                        digestAuthHeader(digest, username, password, method, requestTargetOf(url), nonceCount + 1),
                    )
                } else if (username.isNotEmpty() || password.isNotEmpty()) {
                    connection.setRequestProperty("Authorization", basicAuthHeader(username, password))
                }
            }
            if (body != null) {
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            // The null key is the status line, not a header.
            val headers = connection.headerFields.filterKeys { it != null }.mapKeys { it.key!! }
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            val responseBody = stream?.use { readBounded(it) } ?: ByteArray(0)
            return DavResponse(code, headers, responseBody)
        } finally {
            connection.disconnect()
        }
    }

    private fun readBounded(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return output.toByteArray()
            if (output.size() + read > MAX_RESPONSE_BYTES) {
                throw IllegalStateException(
                    tr("WebDAV 上的文件过大，不是有效的备份。", "The file on the WebDAV server is too large to be a backup.", "Файл на сервере WebDAV слишком велик для резервной копии."),
                )
            }
            output.write(buffer, 0, read)
        }
    }

    private companion object {
        const val USER_AGENT = "Hopoint"
        const val CONNECT_TIMEOUT_MS = 8_000
        const val READ_TIMEOUT_MS = 60_000
        const val MAX_REDIRECTS = 5
        const val MAX_RESPONSE_BYTES = 32 * 1024 * 1024
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}

/** An HTTP failure: only the method and status, never a URL or credential. [unsupportedAuth] names a Digest algorithm the server demanded that this client doesn't implement (C8) — it is not a wrong password. */
class WebDavException(val method: String, val statusCode: Int, val unsupportedAuth: String? = null) :
    IOException("WebDAV $method failed: HTTP $statusCode")

/** http(s) only, with a host, and no userinfo in the URL (credentials go in their own fields). */
fun isValidWebDavServerUrl(raw: String): Boolean {
    val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
    if (uri.userInfo != null) return false
    if (uri.scheme != "http" && uri.scheme != "https") return false
    return !uri.host.isNullOrBlank()
}

internal fun basicAuthHeader(username: String, password: String): String {
    val raw = "$username:$password".toByteArray(Charsets.UTF_8)
    return "Basic " + java.util.Base64.getEncoder().encodeToString(raw)
}

internal fun originOf(url: String): String {
    val uri = URI(url)
    val port = if (uri.port > 0) uri.port else if (uri.scheme == "https") 443 else 80
    return "${uri.scheme}://${uri.host}:$port"
}

internal fun requestTargetOf(url: String): String {
    val uri = URI(url)
    val path = uri.rawPath.ifBlank { "/" }
    return if (uri.rawQuery.isNullOrBlank()) path else "$path?${uri.rawQuery}"
}

internal data class DigestChallenge(
    val realm: String,
    val nonce: String,
    val qop: String?,
    val opaque: String?,
    val algorithm: String?,
)

internal fun parseDigestChallenge(header: String): DigestChallenge? {
    val start = header.indexOf("Digest", ignoreCase = true)
    if (start < 0) return null
    val values = mutableMapOf<String, String>()
    val pattern = Regex("""(\w+)\s*=\s*(?:"([^"]*)"|([^\s,]+))""")
    pattern.findAll(header.substring(start + 6)).forEach { match ->
        values[match.groupValues[1].lowercase()] = match.groupValues[2].ifEmpty { match.groupValues[3] }
    }
    val nonce = values["nonce"] ?: return null
    val algorithm = values["algorithm"]
    // Only MD5 is implemented; anything else would produce a wrong hash,
    // and Basic at least has a chance of being accepted.
    if (algorithm != null && !algorithm.equals("MD5", ignoreCase = true)) return null
    val qop = values["qop"]?.split(",")?.map { it.trim().lowercase() }?.let { if ("auth" in it) "auth" else null }
    return DigestChallenge(
        realm = values["realm"].orEmpty(),
        nonce = nonce,
        qop = qop,
        opaque = values["opaque"],
        algorithm = algorithm,
    )
}

/**
 * C8: the Digest algorithm a server demands, when it is one this client
 * doesn't implement. [parseDigestChallenge] returns null for those (and
 * for non-Digest challenges), so the 401 handler can't tell "unsupported
 * auth scheme" from "wrong password" without this.
 */
internal fun digestChallengeAlgorithm(header: String): String? {
    if (!header.contains("Digest", ignoreCase = true)) return null
    val algorithm = Regex("""algorithm\s*=\s*(?:"([^"]*)"|([^\s,]+))""", RegexOption.IGNORE_CASE)
        .find(header)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
        ?.takeIf { it.isNotBlank() } ?: return null
    return algorithm.takeIf { !it.equals("MD5", ignoreCase = true) }
}

internal fun md5Hex(text: String): String {
    val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

internal fun digestAuthHeader(
    challenge: DigestChallenge,
    username: String,
    password: String,
    method: String,
    requestTarget: String,
    nonceCount: Int,
    cnonce: String = SecureRandom().let { random ->
        ByteArray(8).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    },
): String {
    val ha1 = md5Hex("$username:${challenge.realm}:$password")
    val ha2 = md5Hex("$method:$requestTarget")
    val nc = nonceCount.toString(16).padStart(8, '0')
    val response = if (challenge.qop == null) {
        md5Hex("$ha1:${challenge.nonce}:$ha2")
    } else {
        md5Hex("$ha1:${challenge.nonce}:$nc:$cnonce:${challenge.qop}:$ha2")
    }
    val parts = listOfNotNull(
        "username=\"$username\"",
        "realm=\"${challenge.realm}\"",
        "nonce=\"${challenge.nonce}\"",
        "uri=\"$requestTarget\"",
        "response=\"$response\"",
        challenge.algorithm?.let { "algorithm=$it" },
        challenge.opaque?.let { "opaque=\"$it\"" },
        challenge.qop?.let { "qop=$it" },
        challenge.qop?.let { "nc=$nc" },
        challenge.qop?.let { "cnonce=\"$cnonce\"" },
    )
    return "Digest " + parts.joinToString(", ")
}

/** File names from a PROPFIND multistatus body; hrefs ending in '/' are directories (the listed directory itself included) and are skipped. */
internal fun parsePropfindHrefs(xml: String): List<String> {
    val hrefPattern = Regex("""<(?:\w+:)?href>([^<]+)</(?:\w+:)?href>""", RegexOption.IGNORE_CASE)
    return hrefPattern.findAll(xml)
        .map { it.groupValues[1].trim() }
        .filter { !it.endsWith('/') }
        .map { URLDecoder.decode(it, "UTF-8") }
        .map { it.trimEnd('/').substringAfterLast('/') }
        .filter { it.isNotEmpty() && it != "." && it != ".." }
        .distinct()
        .toList()
}
