package com.mallocgfw.app.xray

import com.mallocgfw.app.model.ManualNodeFactory
import com.mallocgfw.app.model.NodeCompatibility
import com.mallocgfw.app.model.SsrEndpoint
import com.mallocgfw.app.model.SsrLinkCodec
import com.mallocgfw.app.model.TlsPinCache
import com.mallocgfw.app.model.TlsPinTarget
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume
import org.junit.Test

/**
 * Exports the outbound JSON produced by the production node pipeline for a
 * matrix of protocols, so the same JSON can be handed to a real Xray binary of
 * the bundled version and connected to a real server.
 *
 * Not a unit test: it asserts nothing and only runs when `XRAY_LAB_DIR` points
 * at a writable directory. The connection check itself lives outside Gradle
 * (see `tools/xray-lab/run.py`), because it needs the actual core binary.
 */
class XrayLabExportTest {

    private data class Case(val id: String, val link: String, val note: String = "")

    @Test
    fun exportOutbounds() {
        val dir = System.getenv("XRAY_LAB_DIR") ?: ""
        Assume.assumeTrue("XRAY_LAB_DIR not set", dir.isNotBlank())
        val outDir = File(dir).apply { mkdirs() }

        // Certificate pins the app would fetch from the endpoint before
        // connecting (InsecureTlsPinner does this on device).
        val pins = File(outDir, "pins.json").takeIf { it.isFile }?.let { file ->
            JSONObject(file.readText()).let { json ->
                json.keys().asSequence().associateWith { json.getString(it) }
            }
        }.orEmpty()
        pins.forEach { (key, hex) ->
            val parts = key.split("|")
            TlsPinCache.put(TlsPinTarget(parts[0], parts[1].toInt(), parts[2]), hex)
        }

        val cases = JSONArray()
        for (case in matrix()) {
            val row = JSONObject().put("id", case.id).put("link", case.link).put("note", case.note)
            try {
                val node = ManualNodeFactory.buildNodeFromShareLink(case.link)
                row.put("parsed_protocol", node.protocol)
                row.put("parsed_transport", node.transport)
                row.put("parsed_security", node.security)
                row.put("address", node.address)
                row.put("port", node.port)
                row.put("incompatibility", NodeCompatibility.coreIncompatibility(node) ?: JSONObject.NULL)
                val outbound = ManualNodeFactory.buildOutboundConfig(node)
                row.put("outbound", outbound ?: JSONObject.NULL)
            } catch (error: Throwable) {
                row.put("build_error", error.message ?: error.javaClass.name)
            }
            cases.put(row)
        }
        File(outDir, "cases.json").writeText(JSONObject().put("cases", cases).toString(2))
        exportChain(outDir)
    }

    /**
     * The whole point of a pre-proxy chain: the exit is reached through the
     * front, not directly. Exported as the outbound array the tunnel would
     * install, so the lab can run both hops as real servers.
     */
    private fun exportChain(outDir: File) {
        val front = ManualNodeFactory.buildNodeFromShareLink(
            vless(type = "ws", security = "none", path = "/ws", host = "cdn.example.com")
        )
        val exit = ManualNodeFactory.buildNodeFromShareLink(
            vless(type = "tcp", security = "none")
        ).copy(preProxyNodeId = front.id)
        val config = JSONObject(
            XrayConfigFactory.build(
                node = exit,
                availableServers = listOf(exit, front),
            )
        )
        File(outDir, "chain.json").writeText(
            JSONObject()
                .put("outbounds", config.getJSONArray("outbounds"))
                .toString(2)
        )
    }

    private fun matrix(): List<Case> = listOf(
        Case("vless-tcp-none", vless(type = "tcp", security = "none")),
        Case("vless-ws-none", vless(type = "ws", security = "none", path = "/ws", host = "cdn.example.com")),
        Case("vless-grpc-none", vless(type = "grpc", security = "none", serviceName = "grpcsvc")),
        Case("vless-httpupgrade-none", vless(type = "httpupgrade", security = "none", path = "/hu", host = "cdn.example.com")),
        Case("vless-xhttp-none", vless(type = "xhttp", security = "none", path = "/x", host = "cdn.example.com")),
        Case("vless-kcp-none", vless(type = "kcp", security = "none", kcpHeader = "wechat-video")),
        Case("vless-tcp-tls", vless(type = "tcp", security = "tls", sni = "localhost", alpn = "h2,http/1.1")),
        Case("vless-ws-tls", vless(type = "ws", security = "tls", sni = "localhost", path = "/ws", host = "localhost")),
        Case("vless-grpc-tls", vless(type = "grpc", security = "tls", sni = "localhost", serviceName = "grpcsvc")),
        Case("vless-tcp-reality", vless(type = "tcp", security = "reality", sni = "www.microsoft.com", publicKey = REALITY_PUBLIC, shortId = REALITY_SHORT_ID, fingerprint = "chrome")),
        Case("vless-tcp-tls-vision", vless(type = "tcp", security = "tls", sni = "localhost", flow = "xtls-rprx-vision")),
        Case("vless-insecure", vless(type = "tcp", security = "tls", sni = "localhost", insecure = "1"), "allowInsecure -> pinned certificate"),
        Case("vmess-tcp-none", vmess("tcp", "none")),
        Case("vmess-ws-none", vmess("ws", "none", path = "/ws", host = "cdn.example.com")),
        Case("vmess-tcp-tls", vmess("tcp", "tls", sni = "localhost")),
        Case("trojan-tcp-tls", trojan("tcp", sni = "localhost")),
        Case("trojan-ws-tls", trojan("ws", sni = "localhost", path = "/ws", host = "localhost")),
        Case("trojan-grpc-tls", trojan("grpc", sni = "localhost", serviceName = "grpcsvc")),
        Case("hysteria2-tls", "hysteria2://lab-hy-pass@127.0.0.1:$PORT_BASE?sni=localhost&alpn=h3#hysteria2-tls"),
        Case("hysteria2-salamander", "hysteria2://lab-hy-pass@127.0.0.1:$PORT_BASE?sni=localhost&alpn=h3&obfs=salamander&obfs-password=lab-obfs-pass#hysteria2-salamander"),
        Case("ss-aes256gcm", "ss://" + b64("aes-256-gcm:lab-password-1") + "@127.0.0.1:$PORT_BASE#ss-aes256gcm"),
        Case("ss-chacha20", "ss://" + b64("chacha20-poly1305:lab-password-2") + "@127.0.0.1:$PORT_BASE#ss-chacha20"),
        Case("ss2022-256", "ss://" + b64("2022-blake3-aes-256-gcm:$SS2022_KEY") + "@127.0.0.1:$PORT_BASE#ss2022-256"),
        Case("ss2022-128", "ss://" + b64("2022-blake3-aes-128-gcm:$SS2022_KEY_128") + "@127.0.0.1:$PORT_BASE#ss2022-128"),
        Case("ss-in-ssr-shell", SsrLinkCodec.encode(
            SsrEndpoint(
                name = "ss-in-ssr-shell",
                server = "127.0.0.1",
                port = PORT_BASE,
                protocol = "none",
                method = "2022-blake3-aes-256-gcm",
                obfs = "plain",
                password = SS2022_KEY,
            ),
        ), "ssr:// shell carrying a Shadowsocks 2022 cipher"),
    )

    private fun vless(
        type: String,
        security: String,
        sni: String = "",
        path: String = "",
        host: String = "",
        serviceName: String = "",
        publicKey: String = "",
        shortId: String = "",
        fingerprint: String = "",
        flow: String = "",
        alpn: String = "",
        insecure: String = "",
        kcpHeader: String = "",
    ): String {
        val query = buildString {
            append("encryption=none&type=").append(type)
            append("&security=").append(security)
            if (sni.isNotBlank()) append("&sni=").append(sni)
            if (path.isNotBlank()) append("&path=").append(java.net.URLEncoder.encode(path, "UTF-8"))
            if (host.isNotBlank()) append("&host=").append(host)
            if (serviceName.isNotBlank()) append("&serviceName=").append(serviceName)
            if (publicKey.isNotBlank()) append("&pbk=").append(publicKey)
            if (shortId.isNotBlank()) append("&sid=").append(shortId)
            if (fingerprint.isNotBlank()) append("&fp=").append(fingerprint)
            if (flow.isNotBlank()) append("&flow=").append(flow)
            if (alpn.isNotBlank()) append("&alpn=").append(java.net.URLEncoder.encode(alpn, "UTF-8"))
            if (insecure.isNotBlank()) append("&allowInsecure=").append(insecure)
            if (kcpHeader.isNotBlank()) append("&headerType=").append(kcpHeader)
        }
        return "vless://$UUID@127.0.0.1:$PORT_BASE?$query#lab-$type-$security"
    }

    private fun vmess(type: String, security: String, path: String = "", host: String = "", sni: String = ""): String {
        val json = JSONObject()
            .put("v", "2")
            .put("ps", "lab-vmess-$type-$security")
            .put("add", "127.0.0.1")
            .put("port", PORT_BASE.toString())
            .put("id", UUID)
            .put("aid", "0")
            .put("scy", "auto")
            .put("net", type)
            .put("type", "none")
            .put("host", host)
            .put("path", path)
            .put("tls", if (security == "tls") "tls" else "")
            .put("sni", sni)
        return "vmess://" + b64(json.toString())
    }

    private fun trojan(type: String, sni: String, path: String = "", host: String = "", serviceName: String = ""): String {
        val query = buildString {
            append("security=tls&type=").append(type)
            if (sni.isNotBlank()) append("&sni=").append(sni)
            if (path.isNotBlank()) append("&path=").append(java.net.URLEncoder.encode(path, "UTF-8"))
            if (host.isNotBlank()) append("&host=").append(host)
            if (serviceName.isNotBlank()) append("&serviceName=").append(serviceName)
        }
        return "trojan://lab-trojan-pass@127.0.0.1:$PORT_BASE?$query#lab-trojan-$type"
    }

    private fun b64(value: String): String =
        java.util.Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))
            .trimEnd('=')
            .replace('+', '-')
            .replace('/', '_')

    private companion object {
        const val PORT_BASE = 24001
        const val UUID = "8f3c1d2e-4a5b-4c6d-8e7f-901122334455"
        const val REALITY_PUBLIC = "PB_4Bh1IFFhZXKXCuOljd_HM8XtCxQOO-xR4Xz8-l20"
        const val REALITY_SHORT_ID = "0123abcd"
        const val SS2022_KEY = "JwQBDxBetG258p6ypVUSUJcVD/5fU4ApZ3qFStZ1jxA="
        const val SS2022_KEY_128 = "MZ+63IPQTYw18e+hMy9qlw=="
    }
}
