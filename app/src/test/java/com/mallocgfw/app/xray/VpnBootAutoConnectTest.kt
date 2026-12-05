package com.mallocgfw.app.xray

import com.mallocgfw.app.wifi.WifiRulesConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T1-2: [VpnBootAutoConnect.shouldSkipForHomeWifi] — boot/update
 * auto-connect must not fire while the phone is already on a home Wi-Fi
 * network (the Wi-Fi rule wants the proxy OFF there). Before the fix,
 * maybeAutoConnect never read WifiRules: at boot it connected and the
 * watcher disconnected it ~3s later; after an update it connected and
 * stayed on at home forever (lastZone not cleared, watcher sees
 * Home -> Home -> None).
 */
class VpnBootAutoConnectTest {

    private fun rules(enabled: Boolean, vararg home: String) =
        WifiRulesConfig(enabled = enabled, homeNetworks = home.toList())

    @Test
    fun `home wifi skips auto-connect`() {
        assertTrue(VpnBootAutoConnect.shouldSkipForHomeWifi(rules(true, "HomeWifi", "Office"), "HomeWifi"))
    }

    @Test
    fun `non-home wifi does not skip`() {
        assertFalse(VpnBootAutoConnect.shouldSkipForHomeWifi(rules(true, "HomeWifi"), "CoffeeShop"))
    }

    @Test
    fun `unreadable wifi name does not skip`() {
        // Null (no location permission, location off, or off Wi-Fi) must
        // not skip: the watcher sorts it out once it settles.
        assertFalse(VpnBootAutoConnect.shouldSkipForHomeWifi(rules(true, "HomeWifi"), null))
    }

    @Test
    fun `disabled rules never skip even on a home network`() {
        assertFalse(VpnBootAutoConnect.shouldSkipForHomeWifi(rules(false, "HomeWifi"), "HomeWifi"))
    }

    @Test
    fun `empty home list never skips`() {
        assertFalse(VpnBootAutoConnect.shouldSkipForHomeWifi(rules(true), "HomeWifi"))
    }
}
