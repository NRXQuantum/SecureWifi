package com.practice.securewifi

import com.practice.securewifi.check.connection.WifiOutputParser
import com.practice.securewifi.check.connection.WifiSecurityType
import com.practice.securewifi.core.root.RootShell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiOutputParserTest {

    @Test
    fun parsesConnectedSsidFromCmdWifiStatus() {
        val output = """
            Wifi is enabled
            Wifi scanning is only available when wifi is enabled
            ======== ClientModeManager instance: ClientModeManager{id=0 iface=wlan0} ========
            Wifi is connected to "My Home Wi-Fi"
            WifiInfo: SSID: "My Home Wi-Fi", BSSID: aa:bb:cc:dd:ee:ff
        """.trimIndent()

        assertTrue(WifiOutputParser.isCmdWifiStatusOutput(output))
        assertEquals(
            listOf("My Home Wi-Fi"),
            WifiOutputParser.parseCmdWifiConnectedSsids(output)
        )
    }

    @Test
    fun parsesDisconnectedCmdWifiStatus() {
        val output = """
            Wifi is enabled
            Wifi scanning is only available when wifi is enabled
            ======== ClientModeManager instance: ClientModeManager{id=0 iface=wlan0} ========
            Wifi is not connected
        """.trimIndent()

        assertTrue(WifiOutputParser.isCmdWifiStatusOutput(output))
        assertTrue(WifiOutputParser.parseCmdWifiConnectedSsids(output).isEmpty())
    }

    @Test
    fun doesNotTreatUnknownCommandAsStatus() {
        val output = "Unknown command: status\n"
        assertFalse(WifiOutputParser.isCmdWifiStatusOutput(output))
    }

    @Test
    fun parsesWpaCliStatusOnlyWhenCompleted() {
        val connected = """
            Selected interface 'wlan0'
            wpa_state=COMPLETED
            ip_address=192.168.1.5
            ssid=TestNetwork
        """.trimIndent()
        assertEquals("TestNetwork", WifiOutputParser.parseWpaCliStatusSsid(connected))

        val disconnected = """
            wpa_state=DISCONNECTED
            ssid=TestNetwork
        """.trimIndent()
        assertNull(WifiOutputParser.parseWpaCliStatusSsid(disconnected))
    }

    @Test
    fun parsesWpaCliNetworkId() {
        val output = "Selected interface 'wlan0'\n3\n"
        assertEquals("3", WifiOutputParser.parseWpaCliNetworkId(output))
        assertNull(WifiOutputParser.parseWpaCliNetworkId("FAIL"))
    }

    @Test
    fun derivesStandardWpaPsk() {
        // Known IEEE 802.11i test vector: ssid="IEEE", passphrase="password"
        assertEquals(
            "f42c6fc52df0ebef9ebb4b90b38a5f902e83fe1b135a70e23aed762e9710a12e",
            WifiOutputParser.wpaPskHex("IEEE", "password")
        )
        assertNull(WifiOutputParser.wpaPskHex("IEEE", "short"))
    }

    @Test
    fun encodesSsidAsHex() {
        assertEquals("63616665", WifiOutputParser.ssidHex("cafe"))
    }

    @Test
    fun detectsWifiSecurityType() {
        assertEquals(
            WifiSecurityType.WPA2,
            WifiSecurityType.fromCapabilities("[WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS]")
        )
        assertEquals(
            WifiSecurityType.WPA2,
            WifiSecurityType.fromCapabilities("[RSN-SAE-CCMP][RSN-PSK-CCMP][ESS]")
        )
        assertEquals(
            WifiSecurityType.WPA3,
            WifiSecurityType.fromCapabilities("[RSN-SAE-CCMP][ESS]")
        )
    }

    @Test
    fun quotesShellArguments() {
        assertEquals("'simple'", RootShell.shellQuote("simple"))
        assertEquals("'it'\\''s'", RootShell.shellQuote("it's"))
        assertEquals("'a b\"c\$d'", RootShell.shellQuote("a b\"c\$d"))
    }
}
