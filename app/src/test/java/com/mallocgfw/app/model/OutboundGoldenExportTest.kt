package com.mallocgfw.app.model

import java.io.File
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Captures what the app hands to Xray for one node, as golden files for the Go
 * port's diff test (`go-core/outbound_test.go`).
 *
 * Skipped unless NODEPICK_GOLDEN=1 is set, so an ordinary test run never
 * rewrites the fixtures: only an intended change to the assembler updates
 * them, and the Go test then has to be made to match on purpose.
 *
 *   NODEPICK_GOLDEN=1 ./gradlew :app:testDebugUnitTest \
 *       --tests "com.mallocgfw.app.model.OutboundGoldenExportTest"
 */
class OutboundGoldenExportTest {
    private val uuid = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11"
    private val pin = "0f".repeat(32)

    private fun base(protocol: LocalNodeProtocol) = LocalNodeDraft(
        protocol = protocol,
        nodeName = "golden",
        address = "example.com",
        port = "443",
        userId = uuid,
        password = "pa55word",
        username = "alice",
    )

    private fun cases(): List<Pair<String, LocalNodeDraft>> {
        val vless = base(LocalNodeProtocol.VLESS)
        val vmess = base(LocalNodeProtocol.VMESS)
        val trojan = base(LocalNodeProtocol.TROJAN)
        val ss = base(LocalNodeProtocol.SHADOWSOCKS)
        val socks = base(LocalNodeProtocol.SOCKS)
        val http = base(LocalNodeProtocol.HTTP)
        val hysteria = base(LocalNodeProtocol.HYSTERIA)
        val wireguard = base(LocalNodeProtocol.WIREGUARD)
        return listOf(
            "vless-tcp-none" to vless.copy(transport = LocalNodeTransport.TCP, security = LocalNodeSecurity.NONE),
            "vless-tcp-flow" to vless.copy(
                transport = LocalNodeTransport.TCP,
                security = LocalNodeSecurity.TLS,
                serverName = "cdn.example.com",
                vlessFlow = "xtls-rprx-vision",
            ),
            "vless-ws-tls" to vless.copy(
                transport = LocalNodeTransport.WS,
                security = LocalNodeSecurity.TLS,
                host = "cdn.example.com",
                path = "/ws?ed=2048",
                serverName = "cdn.example.com",
            ),
            "vless-ws-tls-alpn" to vless.copy(
                transport = LocalNodeTransport.WS,
                security = LocalNodeSecurity.TLS,
                host = "cdn.example.com",
                path = "/ws",
                serverName = "cdn.example.com",
                alpn = "h2, http/1.1",
                fingerprint = "chrome",
            ),
            "vless-grpc-tls" to vless.copy(
                transport = LocalNodeTransport.GRPC,
                security = LocalNodeSecurity.TLS,
                serviceName = "grpcsvc",
                serverName = "cdn.example.com",
            ),
            "vless-grpc-tls-authority" to vless.copy(
                transport = LocalNodeTransport.GRPC,
                security = LocalNodeSecurity.TLS,
                serviceName = "grpcsvc",
                host = "authority.example.com",
                serverName = "cdn.example.com",
            ),
            "vless-reality-tcp" to vless.copy(
                transport = LocalNodeTransport.TCP,
                security = LocalNodeSecurity.REALITY,
                serverName = "www.microsoft.com",
                fingerprint = "chrome",
                realityPublicKey = "jNXHt1yRo0vDuchQlIP6Z0ZvjT3KtzVI-T4E7RoLJS0",
                realityShortId = "0123abcd",
                realitySpiderX = "/",
            ),
            "vless-reality-grpc" to vless.copy(
                transport = LocalNodeTransport.GRPC,
                security = LocalNodeSecurity.REALITY,
                serviceName = "grpcsvc",
                serverName = "www.microsoft.com",
                fingerprint = "chrome",
                realityPublicKey = "jNXHt1yRo0vDuchQlIP6Z0ZvjT3KtzVI-T4E7RoLJS0",
            ),
            "vless-xhttp-tls" to vless.copy(
                transport = LocalNodeTransport.XHTTP,
                security = LocalNodeSecurity.TLS,
                host = "cdn.example.com",
                path = "/x",
                serverName = "cdn.example.com",
            ),
            "vless-httpupgrade-tls" to vless.copy(
                transport = LocalNodeTransport.HTTP_UPGRADE,
                security = LocalNodeSecurity.TLS,
                host = "cdn.example.com",
                path = "/hu",
                serverName = "cdn.example.com",
            ),
            "vless-kcp" to vless.copy(
                transport = LocalNodeTransport.KCP,
                security = LocalNodeSecurity.NONE,
                kcpHeaderType = "srtp",
                kcpSeed = "seed-value",
            ),
            "vless-tcp-tls-pin" to vless.copy(
                transport = LocalNodeTransport.TCP,
                security = LocalNodeSecurity.TLS,
                serverName = "cdn.example.com",
                pinnedPeerCertSha256 = pin,
            ),
            "vless-ws-tls-verify-by-name" to vless.copy(
                transport = LocalNodeTransport.WS,
                security = LocalNodeSecurity.TLS,
                host = "cdn.example.com",
                path = "/ws",
                serverName = "cdn.example.com",
                verifyPeerCertByName = "a.example.com, b.example.com",
            ),
            "vless-tcp-tls-insecure" to vless.copy(
                transport = LocalNodeTransport.TCP,
                security = LocalNodeSecurity.TLS,
                serverName = "cdn.example.com",
                allowInsecure = true,
            ),
            "vmess-tcp-none" to vmess.copy(transport = LocalNodeTransport.TCP, security = LocalNodeSecurity.NONE),
            "vmess-ws-tls" to vmess.copy(
                transport = LocalNodeTransport.WS,
                security = LocalNodeSecurity.TLS,
                host = "cdn.example.com",
                path = "/vm",
                serverName = "cdn.example.com",
                vmessSecurity = "chacha20-poly1305",
            ),
            "vmess-grpc-tls" to vmess.copy(
                transport = LocalNodeTransport.GRPC,
                security = LocalNodeSecurity.TLS,
                serviceName = "vmgrpc",
                serverName = "cdn.example.com",
            ),
            "trojan-tcp-tls" to trojan.copy(transport = LocalNodeTransport.TCP, security = LocalNodeSecurity.TLS, serverName = "cdn.example.com"),
            "trojan-ws-tls" to trojan.copy(
                transport = LocalNodeTransport.WS,
                security = LocalNodeSecurity.TLS,
                host = "cdn.example.com",
                path = "/tj",
                serverName = "cdn.example.com",
            ),
            "trojan-grpc-tls" to trojan.copy(
                transport = LocalNodeTransport.GRPC,
                security = LocalNodeSecurity.TLS,
                serviceName = "tjgrpc",
                serverName = "cdn.example.com",
            ),
            "ss-tcp-none" to ss.copy(
                transport = LocalNodeTransport.TCP,
                security = LocalNodeSecurity.NONE,
                shadowsocksMethod = LocalNodeShadowsocksMethod.CHACHA20_POLY1305,
            ),
            "ss-2022" to ss.copy(
                transport = LocalNodeTransport.TCP,
                security = LocalNodeSecurity.NONE,
                shadowsocksMethod = LocalNodeShadowsocksMethod.SS2022_AES_256,
                password = "0f".repeat(16),
            ),
            "socks-none" to socks.copy(transport = LocalNodeTransport.TCP, security = LocalNodeSecurity.NONE),
            "socks-tls" to socks.copy(transport = LocalNodeTransport.TCP, security = LocalNodeSecurity.TLS, serverName = "cdn.example.com"),
            "http-none" to http.copy(transport = LocalNodeTransport.TCP, security = LocalNodeSecurity.NONE),
            "http-tls" to http.copy(
                transport = LocalNodeTransport.TCP,
                security = LocalNodeSecurity.TLS,
                serverName = "cdn.example.com",
                httpHeaders = "X-Test: 1\nX-Other: two",
            ),
            "hysteria2-tls" to hysteria.copy(
                transport = LocalNodeTransport.TCP,
                security = LocalNodeSecurity.TLS,
                serverName = "cdn.example.com",
                hysteriaAuth = "hy2-pass",
                hysteriaUdpIdleTimeout = "60",
            ),
            "hysteria2-salamander" to hysteria.copy(
                transport = LocalNodeTransport.TCP,
                security = LocalNodeSecurity.TLS,
                serverName = "cdn.example.com",
                hysteriaAuth = "hy2-pass",
                hysteriaUdpIdleTimeout = "30",
                hysteriaObfsPassword = "obfs-pass",
            ),
            "hysteria2-pin" to hysteria.copy(
                transport = LocalNodeTransport.TCP,
                security = LocalNodeSecurity.TLS,
                serverName = "cdn.example.com",
                hysteriaAuth = "hy2-pass",
                hysteriaUdpIdleTimeout = "",
                pinnedPeerCertSha256 = pin,
                fingerprint = "chrome",
            ),
            "wireguard-basic" to wireguard.copy(
                transport = LocalNodeTransport.TCP,
                security = LocalNodeSecurity.NONE,
                wireGuardSecretKey = "OPz6V1bHKn76OwInVErwGmrq02dNVXMdoqiGI+xMznE=",
                wireGuardPublicKey = "dISu35KfHMytnTSzpdc9Wm86l+oJQS+zh6QsiAJ8hHc=",
                wireGuardLocalAddresses = "10.66.0.2",
                wireGuardAllowedIps = "0.0.0.0/0",
            ),
            "wireguard-full" to wireguard.copy(
                transport = LocalNodeTransport.TCP,
                security = LocalNodeSecurity.NONE,
                wireGuardSecretKey = "OPz6V1bHKn76OwInVErwGmrq02dNVXMdoqiGI+xMznE=",
                wireGuardPublicKey = "dISu35KfHMytnTSzpdc9Wm86l+oJQS+zh6QsiAJ8hHc=",
                wireGuardPreSharedKey = "c2VjcmV0LXByZS1zaGFyZWQta2V5LTAwMDAwMDAwMDA=",
                wireGuardLocalAddresses = "10.66.0.2, fd00::2",
                wireGuardAllowedIps = "0.0.0.0/0, ::/0",
                wireGuardReserved = "1,2,3",
                wireGuardMtu = "1280",
                wireGuardWorkers = "4",
                wireGuardKeepAlive = "25",
                wireGuardDomainStrategy = LocalNodeWireGuardDomainStrategy.FORCE_IPV4,
                wireGuardNoKernelTun = true,
            ),
        )
    }

    private fun spec(draft: LocalNodeDraft): JSONObject = JSONObject().apply {
        put("protocol", draft.protocol.name)
        put("address", draft.address.trim())
        put("port", draft.port.trim().toInt())
        put("userId", draft.userId)
        put("password", draft.password)
        put("username", draft.username)
        put("vlessEncryption", draft.vlessEncryption)
        put("vlessFlow", draft.vlessFlow)
        put("vmessSecurity", draft.vmessSecurity)
        put("transport", draft.transport.name)
        put("security", draft.security.name)
        put("host", draft.host)
        put("path", draft.path)
        put("serviceName", draft.serviceName)
        put("serverName", draft.serverName)
        put("fingerprint", draft.fingerprint)
        put("alpn", draft.alpn)
        put("allowInsecure", draft.allowInsecure)
        put("pinnedPeerCertSha256", draft.pinnedPeerCertSha256)
        put("verifyPeerCertByName", draft.verifyPeerCertByName)
        put("realityPublicKey", draft.realityPublicKey)
        put("realityShortId", draft.realityShortId)
        put("realitySpiderX", draft.realitySpiderX)
        put("kcpHeaderType", draft.kcpHeaderType)
        put("kcpSeed", draft.kcpSeed)
        put("shadowsocksMethod", draft.shadowsocksMethod.wireValue)
        put("httpHeaders", draft.httpHeaders)
        put("hysteriaAuth", draft.hysteriaAuth)
        put("hysteriaUdpIdleTimeout", draft.hysteriaUdpIdleTimeout)
        put("hysteriaObfsPassword", draft.hysteriaObfsPassword)
        put("wireGuardSecretKey", draft.wireGuardSecretKey)
        put("wireGuardPublicKey", draft.wireGuardPublicKey)
        put("wireGuardPreSharedKey", draft.wireGuardPreSharedKey)
        put("wireGuardLocalAddresses", draft.wireGuardLocalAddresses)
        put("wireGuardAllowedIps", draft.wireGuardAllowedIps)
        put("wireGuardReserved", draft.wireGuardReserved)
        put("wireGuardMtu", draft.wireGuardMtu)
        put("wireGuardWorkers", draft.wireGuardWorkers)
        put("wireGuardKeepAlive", draft.wireGuardKeepAlive)
        put("wireGuardDomainStrategy", draft.wireGuardDomainStrategy.wireValue)
        put("wireGuardNoKernelTun", draft.wireGuardNoKernelTun)
    }

    @Test
    fun exportGoldenFiles() {
        assumeTrue("set NODEPICK_GOLDEN=1 to rewrite the fixtures", System.getenv("NODEPICK_GOLDEN") == "1")
        val dir = File(System.getProperty("nodepick.goldenDir") ?: "../go-core/testdata")
        dir.mkdirs()
        var written = 0
        cases().forEach { (name, draft) ->
            val expected = ManualNodeFactory.buildOutboundConfig(
                draft,
                draft.address.trim(),
                draft.port.trim().toInt(),
            )
            val golden = JSONObject()
                .put("name", name)
                .put("node", spec(draft))
                .put("expected", expected)
            File(dir, "$name.json").writeText(golden.toString(2) + "\n")
            written++
        }
        // A stale fixture would hide a real difference: remove files no case produces.
        val keep = cases().map { "${it.first}.json" }.toSet()
        dir.listFiles()?.filter { it.name.endsWith(".json") && it.name !in keep }?.forEach { it.delete() }
        println("wrote $written golden files to ${dir.absolutePath}")
        check(written == keep.size)
    }
}
