package com.mallocgfw.app.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigOverrideTest {
    @Test
    fun blankFragmentIsValidAndClears() {
        val result = ConfigOverride.validate("  \n ")
        assertTrue(result is ConfigOverride.Validation.Valid)
        assertEquals("", (result as ConfigOverride.Validation.Valid).normalizedJson)
    }

    @Test
    fun validRoutingFragmentIsNormalized() {
        val result = ConfigOverride.validate("""{"routing": {"rules": [{"type": "field", "domain": ["domain:example.com"], "outboundTag": "direct"}]}}""")
        assertTrue(result is ConfigOverride.Validation.Valid)
        val normalized = (result as ConfigOverride.Validation.Valid).normalizedJson
        assertTrue(JSONObject(normalized).getJSONObject("routing").getJSONArray("rules").length() == 1)
    }

    @Test
    fun invalidJsonIsRefused() {
        val result = ConfigOverride.validate("""{"routing": """)
        assertTrue(result is ConfigOverride.Validation.Invalid)
        assertTrue((result as ConfigOverride.Validation.Invalid).reason.isNotBlank())
    }

    @Test
    fun nonObjectJsonIsRefused() {
        assertTrue(ConfigOverride.validate("""["routing"]""") is ConfigOverride.Validation.Invalid)
        assertTrue(ConfigOverride.validate("\"routing\"") is ConfigOverride.Validation.Invalid)
    }

    @Test
    fun unknownTopLevelKeyIsRefused() {
        val result = ConfigOverride.validate("""{"inbounds": []}""")
        assertTrue(result is ConfigOverride.Validation.Invalid)
        // A typo'd key must not silently do nothing.
        assertTrue(ConfigOverride.validate("""{"routeing": {}}""") is ConfigOverride.Validation.Invalid)
    }

    @Test
    fun nonArraySectionsAreRefused() {
        // optJSONArray returns null for a wrong-typed value, so these need
        // explicit checks — otherwise the merge would replace the array
        // with a scalar and corrupt the config.
        assertTrue(ConfigOverride.validate("""{"outbounds": "proxy"}""") is ConfigOverride.Validation.Invalid)
        assertTrue(ConfigOverride.validate("""{"routing": {"rules": "x"}}""") is ConfigOverride.Validation.Invalid)
        assertTrue(ConfigOverride.validate("""{"dns": {"servers": "8.8.8.8"}}""") is ConfigOverride.Validation.Invalid)
    }

    @Test
    fun routingRuleWithoutOutboundTagIsRefused() {
        val result = ConfigOverride.validate("""{"routing": {"rules": [{"type": "field", "domain": ["domain:example.com"]}]}}""")
        assertTrue(result is ConfigOverride.Validation.Invalid)
    }

    @Test
    fun routingRuleOutboundTagMustExist() {
        // D3: a typo'd tag used to sail through validation and make Xray
        // reject the whole config at connect time.
        val unknown = ConfigOverride.validate("""{"routing": {"rules": [{"type": "field", "domain": ["domain:example.com"], "outboundTag": "proxxy"}]}}""")
        assertTrue(unknown is ConfigOverride.Validation.Invalid)
        // A tag the same fragment defines in its outbounds is fine.
        val ownTag = ConfigOverride.validate(
            """{"routing": {"rules": [{"type": "field", "domain": ["domain:example.com"], "outboundTag": "extra"}]},
               "outbounds": [{"tag": "extra", "protocol": "freedom"}]}""",
        )
        assertTrue(ownTag is ConfigOverride.Validation.Valid)
        // "tailscale" is a generated outbound when Tailscale routes all traffic.
        val tailscale = ConfigOverride.validate("""{"routing": {"rules": [{"type": "field", "domain": ["domain:example.com"], "outboundTag": "tailscale"}]}}""")
        assertTrue(tailscale is ConfigOverride.Validation.Valid)
    }

    @Test
    fun outboundsAddingOnlyNewTagsNeedsNoBuiltIns() {
        // D3: adding one outbound no longer forces re-copying all three
        // built-ins (merge is by tag; unmentioned ones stay).
        val result = ConfigOverride.validate("""{"outbounds": [{"tag": "extra", "protocol": "freedom"}]}""")
        assertTrue(result is ConfigOverride.Validation.Valid)
        assertTrue((result as ConfigOverride.Validation.Valid).warning == null)
    }

    @Test
    fun replacingABuiltInOutboundWarnsAndStillNeedsAllThree() {
        // D3: swapping a built-in's protocol reroutes traffic silently,
        // so it warns (the editor asks for a second tap); the all-three
        // requirement stays for a partial replacement.
        val partial = ConfigOverride.validate("""{"outbounds": [{"tag": "proxy", "protocol": "freedom"}]}""")
        assertTrue(partial is ConfigOverride.Validation.Invalid)
        val full = ConfigOverride.validate(
            """{"outbounds": [
                {"tag": "proxy", "protocol": "freedom"},
                {"tag": "direct", "protocol": "freedom"},
                {"tag": "block", "protocol": "blackhole"}
            ]}""",
        )
        assertTrue(full is ConfigOverride.Validation.Valid)
        val warning = (full as ConfigOverride.Validation.Valid).warning
        assertTrue(warning != null && warning.contains("proxy"))
    }

    @Test
    fun logLevelMustBeAnXrayLevel() {
        // D3: "bogus" is a string, but Xray rejects it and the whole
        // config with it.
        assertTrue(ConfigOverride.validate("""{"log": {"loglevel": "bogus"}}""") is ConfigOverride.Validation.Invalid)
        assertTrue(ConfigOverride.validate("""{"log": {"loglevel": "debug"}}""") is ConfigOverride.Validation.Valid)
        assertTrue(ConfigOverride.validate("""{"log": {"loglevel": "Warning"}}""") is ConfigOverride.Validation.Valid)
    }

    @Test
    fun outboundsMustKeepProxyDirectAndBlock() {
        val missing = ConfigOverride.validate("""{"outbounds": [{"tag": "proxy", "protocol": "freedom"}]}""")
        assertTrue(missing is ConfigOverride.Validation.Invalid)
        val kept = ConfigOverride.validate(
            """{"outbounds": [
                {"tag": "proxy", "protocol": "freedom"},
                {"tag": "direct", "protocol": "freedom"},
                {"tag": "block", "protocol": "blackhole"}
            ]}""",
        )
        assertTrue(kept is ConfigOverride.Validation.Valid)
    }

    @Test
    fun mergePrependsRoutingRulesAndDeepMergesObjects() {
        val base = JSONObject(
            """{
                "log": {"loglevel": "warning"},
                "dns": {"servers": ["1.1.1.1"]},
                "routing": {"domainStrategy": "AsIs", "rules": [{"outboundTag": "proxy"}]}
            }""",
        )
        val merged = ConfigOverride.applyTo(
            base,
            """{
                "log": {"loglevel": "debug"},
                "dns": {"servers": ["8.8.8.8"], "queryStrategy": "UseIP"},
                "routing": {"rules": [{"type": "field", "domain": ["domain:example.com"], "outboundTag": "direct"}]}
            }""",
        )
        assertEquals("debug", merged.getJSONObject("log").getString("loglevel"))
        // dns.servers is a plain array: replaced, not appended.
        val servers = merged.getJSONObject("dns").getJSONArray("servers")
        assertEquals(1, servers.length())
        assertEquals("8.8.8.8", servers.getString(0))
        assertEquals("UseIP", merged.getJSONObject("dns").getString("queryStrategy"))
        // routing.rules: the fragment's rule goes first, the generated rule stays after it.
        val rules = merged.getJSONObject("routing").getJSONArray("rules")
        assertEquals(2, rules.length())
        assertEquals("direct", rules.getJSONObject(0).getString("outboundTag"))
        assertEquals("proxy", rules.getJSONObject(1).getString("outboundTag"))
        assertEquals("AsIs", merged.getJSONObject("routing").getString("domainStrategy"))
    }

    @Test
    fun mergeOutboundsByTag() {
        val base = JSONObject(
            """{"outbounds": [
                {"tag": "proxy", "protocol": "socks"},
                {"tag": "direct", "protocol": "freedom"},
                {"tag": "block", "protocol": "blackhole"}
            ]}""",
        )
        val merged = ConfigOverride.applyTo(
            base,
            """{"outbounds": [
                {"tag": "direct", "protocol": "freedom", "settings": {"domainStrategy": "AsIs"}},
                {"tag": "extra", "protocol": "freedom"},
                {"tag": "proxy", "protocol": "freedom"},
                {"tag": "block", "protocol": "blackhole"}
            ]}""",
        )
        val outbounds = merged.getJSONArray("outbounds")
        assertEquals(4, outbounds.length())
        // Generated order kept; same-tag entries replaced, the new tag appended.
        assertEquals("proxy", outbounds.getJSONObject(0).getString("tag"))
        assertEquals("freedom", outbounds.getJSONObject(0).getString("protocol"))
        assertEquals("direct", outbounds.getJSONObject(1).getString("tag"))
        assertTrue(outbounds.getJSONObject(1).has("settings"))
        assertEquals("block", outbounds.getJSONObject(2).getString("tag"))
        assertEquals("extra", outbounds.getJSONObject(3).getString("tag"))
    }

    @Test
    fun invalidFragmentLeavesBaseUntouched() {
        val base = JSONObject("""{"log": {"loglevel": "warning"}}""")
        val untouched = ConfigOverride.applyTo(base, """{"routing": {"rules": [{"type": "field"}]}}""")
        assertEquals("warning", untouched.getJSONObject("log").getString("loglevel"))
        assertTrue(!untouched.has("routing"))
        // Not even JSON at all: still the base config, never an exception.
        val garbage = ConfigOverride.applyTo(base, "{not json")
        assertEquals("warning", garbage.getJSONObject("log").getString("loglevel"))
        // The base object itself is never mutated by a merge.
        assertTrue(!base.has("routing"))
        assertEquals(1, base.getJSONObject("log").length())
    }

    @Test
    fun dnsServersPortOutOfRangeIsRefused() {
        // A-F6's dynamic case: port 70000 passes every shape check but
        // Xray refuses the merged config outright.
        val result = ConfigOverride.validate(
            """{"dns": {"servers": [{"address": "1.1.1.1", "port": 70000}]}}""",
        )
        assertTrue(result is ConfigOverride.Validation.Invalid)
    }

    @Test
    fun dnsServersPortMustBeANumberInRange() {
        val zero = ConfigOverride.validate(
            """{"dns": {"servers": [{"address": "1.1.1.1", "port": 0}]}}""",
        )
        assertTrue(zero is ConfigOverride.Validation.Invalid)
        val asString = ConfigOverride.validate(
            """{"dns": {"servers": [{"address": "1.1.1.1", "port": "53"}]}}""",
        )
        assertTrue(asString is ConfigOverride.Validation.Invalid)
    }

    @Test
    fun dnsServersValidPortIsAccepted() {
        val withPort = ConfigOverride.validate(
            """{"dns": {"servers": [{"address": "1.1.1.1", "port": 53}, "8.8.8.8", {"address": "9.9.9.9"}]}}""",
        )
        assertTrue(withPort is ConfigOverride.Validation.Valid)
    }

    @Test
    fun emptyFragmentIsANoOp() {
        val base = JSONObject("""{"log": {"loglevel": "warning"}}""")
        assertEquals("warning", ConfigOverride.applyTo(base, "").getJSONObject("log").getString("loglevel"))
        assertEquals("warning", ConfigOverride.applyTo(base, "  ").getJSONObject("log").getString("loglevel"))
    }
}
