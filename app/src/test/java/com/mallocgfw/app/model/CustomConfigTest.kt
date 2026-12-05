package com.mallocgfw.app.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomConfigTest {
    private fun state(settings: AppSettings) = PersistedAppState(
        serverGroups = emptyList(),
        servers = emptyList(),
        subscriptions = emptyList(),
        ruleSources = emptyList(),
        recentImports = emptyList(),
        protectedApps = emptyList(),
        selectedServerId = "",
        proxyMode = ProxyMode.Smart,
        settings = settings,
    )

    private fun roundTrip(settings: AppSettings) =
        AppStateStore.parseState(AppStateStore.serializeState(state(settings))).settings

    private fun validConfig() = """
        {
          "log": {"loglevel": "warning"},
          "inbounds": [
            {"tag": "tun-in", "protocol": "tun", "settings": {"name": "xray0", "MTU": 1400}},
            {"tag": "app-socks-in", "protocol": "socks", "listen": "127.0.0.1", "port": 10808},
            {"tag": "speedtest-http-in", "protocol": "http", "listen": "127.0.0.1", "port": 10809}
          ],
          "outbounds": [
            {"tag": "proxy", "protocol": "vless", "settings": {}},
            {"tag": "direct", "protocol": "freedom"},
            {"tag": "block", "protocol": "blackhole"}
          ],
          "routing": {"domainStrategy": "AsIs", "rules": [{"type": "field", "outboundTag": "proxy"}]}
        }
    """.trimIndent()

    @Test
    fun validConfigIsAcceptedWithCounts() {
        assertEquals(
            CustomConfig.Check.Valid(inbounds = 3, outbounds = 3),
            CustomConfig.validate(validConfig()),
        )
    }

    @Test
    fun malformedJsonIsRefused() {
        val check = CustomConfig.validate("{ not json")
        assertTrue(check is CustomConfig.Check.Invalid)
    }

    @Test
    fun emptyTextIsRefused() {
        assertTrue(CustomConfig.validate("  \n ") is CustomConfig.Check.Invalid)
    }

    @Test
    fun configWithoutOutboundsIsRefused() {
        val noOutbounds = JSONObject(validConfig()).apply { remove("outbounds") }.toString()
        assertTrue(CustomConfig.validate(noOutbounds) is CustomConfig.Check.Invalid)
        val emptyOutbounds = JSONObject(validConfig()).apply { put("outbounds", org.json.JSONArray()) }.toString()
        assertTrue(CustomConfig.validate(emptyOutbounds) is CustomConfig.Check.Invalid)
    }

    @Test
    fun outboundWithoutTagOrProtocolIsRefused() {
        val noTag = JSONObject(validConfig())
        noTag.getJSONArray("outbounds").getJSONObject(0).remove("tag")
        assertTrue(CustomConfig.validate(noTag.toString()) is CustomConfig.Check.Invalid)
        val noProtocol = JSONObject(validConfig())
        noProtocol.getJSONArray("outbounds").getJSONObject(0).remove("protocol")
        assertTrue(CustomConfig.validate(noProtocol.toString()) is CustomConfig.Check.Invalid)
    }

    @Test
    fun configWithoutInboundsIsRefused() {
        val noInbounds = JSONObject(validConfig()).apply { remove("inbounds") }.toString()
        assertTrue(CustomConfig.validate(noInbounds) is CustomConfig.Check.Invalid)
    }

    @Test
    fun configWithoutTunInboundIsRefused() {
        // A VPN config with no tun inbound would connect and carry nothing.
        val noTun = JSONObject(validConfig())
        val inbounds = noTun.getJSONArray("inbounds")
        val kept = org.json.JSONArray()
        for (i in 0 until inbounds.length()) {
            val inbound = inbounds.getJSONObject(i)
            if (inbound.optString("protocol") != "tun") kept.put(inbound)
        }
        noTun.put("inbounds", kept)
        assertTrue(CustomConfig.validate(noTun.toString()) is CustomConfig.Check.Invalid)
    }

    @Test
    fun malformedRoutingIsRefused() {
        val routingNotObject = JSONObject(validConfig()).apply { put("routing", "proxy") }.toString()
        assertTrue(CustomConfig.validate(routingNotObject) is CustomConfig.Check.Invalid)
        val rulesNotArray = JSONObject(validConfig())
        rulesNotArray.getJSONObject("routing").put("rules", "proxy")
        assertTrue(CustomConfig.validate(rulesNotArray.toString()) is CustomConfig.Check.Invalid)
    }

    @Test
    fun overlongTextIsRefused() {
        val tooLong = " ".repeat(CustomConfig.MAX_TEXT_CHARS + 1)
        assertTrue(CustomConfig.validate(tooLong) is CustomConfig.Check.Invalid)
    }

    @Test
    fun resolveUsesGeneratedWhenCustomIsOff() {
        val settings = AppStateStore.defaultSettings().copy(
            customConfigEnabled = false,
            customConfigText = validConfig(),
        )
        val effective = CustomConfig.resolve(settings, "generated")
        assertEquals("generated", effective.json)
        assertEquals(ConfigSource.Generated, effective.source)
        assertNull(effective.note)
    }

    @Test
    fun resolveUsesCustomTextWhenEnabledAndValid() {
        val settings = AppStateStore.defaultSettings().copy(
            customConfigEnabled = true,
            customConfigText = validConfig(),
        )
        val effective = CustomConfig.resolve(settings, "generated")
        assertEquals(ConfigSource.Custom, effective.source)
        assertEquals("generated", effective.generatedJson)
        assertNull(effective.note)
        // The applied text is the same config, pretty-printed.
        assertEquals(JSONObject(validConfig()).toString(2), effective.json)
    }

    @Test
    fun resolveFallsBackToGeneratedForInvalidCustomText() {
        val settings = AppStateStore.defaultSettings().copy(
            customConfigEnabled = true,
            customConfigText = "{ broken",
        )
        val effective = CustomConfig.resolve(settings, "generated")
        assertEquals("generated", effective.json)
        assertEquals(ConfigSource.Generated, effective.source)
        assertNotNull(effective.note)
    }

    @Test
    fun resolveFallsBackToGeneratedForEmptyCustomText() {
        val settings = AppStateStore.defaultSettings().copy(
            customConfigEnabled = true,
            customConfigText = "   ",
        )
        val effective = CustomConfig.resolve(settings, "generated")
        assertEquals("generated", effective.json)
        assertEquals(ConfigSource.Generated, effective.source)
        assertNotNull(effective.note)
    }

    @Test
    fun prettyPrintFallsBackToRawText() {
        assertEquals("{ broken", CustomConfig.prettyPrint("{ broken"))
        assertEquals(JSONObject(validConfig()).toString(2), CustomConfig.prettyPrint(validConfig()))
    }

    @Test
    fun customConfigSurvivesSaveAndLoad() {
        val saved = roundTrip(
            AppStateStore.defaultSettings().copy(
                customConfigEnabled = true,
                customConfigText = validConfig(),
            ),
        )
        assertEquals(true, saved.customConfigEnabled)
        assertEquals(validConfig(), saved.customConfigText)
    }

    @Test
    fun settingsSavedBeforeCustomConfigDefaultToOff() {
        val json = AppStateStore.serializeState(state(AppStateStore.defaultSettings()))
        json.getJSONObject("settings").apply {
            remove("customConfigEnabled")
            remove("customConfigText")
        }
        val loaded = AppStateStore.parseState(json).settings
        assertEquals(false, loaded.customConfigEnabled)
        assertEquals("", loaded.customConfigText)
    }
}
