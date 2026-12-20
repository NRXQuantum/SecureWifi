package com.practice.securewifi.check.connection

import android.net.wifi.SupplicantState
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.os.Build
import com.practice.securewifi.core.root.RootShell
import timber.log.Timber

interface WifiConnector {

    /** Starts a connection attempt. Returns false if the attempt could not be initiated. */
    fun connect(ssid: String, password: String, securityType: WifiSecurityType): Boolean

    /** Returns true only if the device is currently connected to [ssid]. */
    fun isConnectedTo(ssid: String): Boolean

    /** Called after an attempt failed so temporary state can be cleaned up. */
    fun onAttemptFailed()

    /** Disconnects from [ssid] if the device is currently connected to it. */
    fun disconnect(ssid: String)

    /** Returns true if this connector has a usable backend on the device. */
    fun hasBackend(): Boolean

    fun close()
}

/**
 * Wi-Fi connector for Android 7-9 where WifiManager.addNetwork() is still usable
 * by regular applications that hold the location permission.
 */
@Suppress("DEPRECATION")
class LegacyWifiConnector(
    private val wifiManager: WifiManager
) : WifiConnector {

    override fun connect(
        ssid: String,
        password: String,
        securityType: WifiSecurityType
    ): Boolean {
        return try {
            val configuration = WifiConfiguration().apply {
                SSID = "\"$ssid\""
                preSharedKey = "\"$password\""
                allowedKeyManagement.clear()
                allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
                allowedProtocols.clear()
                allowedProtocols.set(WifiConfiguration.Protocol.RSN)
                allowedProtocols.set(WifiConfiguration.Protocol.WPA)
                allowedAuthAlgorithms.clear()
                allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.OPEN)
            }

            val networkId = wifiManager.addNetwork(configuration)
            if (networkId == -1) return false

            wifiManager.disconnect()
            val enabled = wifiManager.enableNetwork(networkId, true)
            wifiManager.reconnect()
            enabled
        } catch (e: SecurityException) {
            Timber.tag(TAG).e(e)
            false
        }
    }

    override fun isConnectedTo(ssid: String): Boolean {
        return try {
            val info = wifiManager.connectionInfo ?: return false
            info.supplicantState == SupplicantState.COMPLETED &&
                WifiOutputParser.unquoteSsid(info.ssid ?: "") == ssid
        } catch (e: SecurityException) {
            false
        }
    }

    override fun onAttemptFailed() = Unit

    override fun disconnect(ssid: String) {
        try {
            if (isConnectedTo(ssid)) {
                wifiManager.disconnect()
            }
        } catch (_: SecurityException) {
        }
    }

    override fun hasBackend(): Boolean = true

    override fun close() = Unit

    private companion object {
        const val TAG = "LegacyWifiConnector"
    }
}

/**
 * Root-backed Wi-Fi connector for Android 10+.
 *
 * Android 10 (API 29) removed the ability for normal apps to add/connect to Wi-Fi
 * networks. With root we control Wi-Fi through the framework shell interface:
 *  - Android 11+: `cmd wifi connect-network ...` and `cmd wifi status`
 *  - Fallback (required on Android 10): `wpa_cli` against the supplicant control socket
 */
class RootWifiConnector : WifiConnector {

    private var backendChecked = false
    private var cmdWifiAvailable = false
    private var wpaCliPath: String? = null
    private var wpaSocketDir: String? = null
    private var wpaInterface: String = "wlan0"
    private var wpaNetworkId: String? = null

    private fun ensureBackend() {
        if (backendChecked) return
        backendChecked = true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val status = RootShell.exec("cmd wifi status", 8_000)
            cmdWifiAvailable = WifiOutputParser.isCmdWifiStatusOutput(status.output)
        }

        val interfaceResult = RootShell.exec("getprop wifi.interface", 5_000)
        wpaInterface = interfaceResult.output.trim().takeIf { it.isNotEmpty() } ?: "wlan0"

        val pathResult = RootShell.exec(
            "command -v wpa_cli 2>/dev/null || " +
                "ls /system/bin/wpa_cli /system/xbin/wpa_cli /vendor/bin/wpa_cli " +
                "/product/bin/wpa_cli /system_ext/bin/wpa_cli 2>/dev/null | head -n 1",
            5_000
        )
        val path = pathResult.output.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.contains("not found") && !it.contains("No such") }
        if (path != null) {
            val candidates = listOf(
                "/data/misc/wifi/sockets",
                "/data/vendor/wifi/wpa/sockets",
                "/data/vendor/wifi/sockets"
            )
            for (dir in candidates) {
                val ping = RootShell.exec("$path -p $dir -i $wpaInterface PING", 5_000)
                if (ping.output.contains("PONG", ignoreCase = true)) {
                    wpaCliPath = path
                    wpaSocketDir = dir
                    break
                }
            }
        }

        Timber.tag(TAG).i(
            "Root Wi-Fi backend: cmdWifi=$cmdWifiAvailable, wpaCli=$wpaCliPath@$wpaSocketDir ($wpaInterface)"
        )
    }

    private fun hasWpaCli(): Boolean = wpaCliPath != null && wpaSocketDir != null

    override fun hasBackend(): Boolean {
        ensureBackend()
        return cmdWifiAvailable || hasWpaCli()
    }

    override fun connect(
        ssid: String,
        password: String,
        securityType: WifiSecurityType
    ): Boolean {
        ensureBackend()
        removeWpaNetwork()

        if (cmdWifiAvailable && tryCmdWifiConnect(ssid, password, securityType)) {
            return true
        }
        if (hasWpaCli() && tryWpaCliConnect(ssid, password)) {
            return true
        }
        return false
    }

    private fun tryCmdWifiConnect(
        ssid: String,
        password: String,
        securityType: WifiSecurityType
    ): Boolean {
        if (ssid.contains('\n') || ssid.contains('\r') ||
            password.contains('\n') || password.contains('\r')
        ) {
            return false
        }
        val type = if (securityType == WifiSecurityType.WPA3) "wpa3" else "wpa2"
        val command = "cmd wifi connect-network " +
            "${RootShell.shellQuote(ssid)} $type ${RootShell.shellQuote(password)}"
        val result = RootShell.exec(command, 15_000)
        val output = result.output
        if (output.contains("Connection initiated", ignoreCase = true)) {
            return true
        }
        if (output.contains("Unknown command", ignoreCase = true)) {
            cmdWifiAvailable = false
        }
        if (output.contains("Connection failed", ignoreCase = true) ||
            output.contains("Unknown command", ignoreCase = true)
        ) {
            Timber.tag(TAG).w("cmd wifi connect-network failed: $output")
        }
        return false
    }

    private fun tryWpaCliConnect(ssid: String, password: String): Boolean {
        val bin = wpaCliPath ?: return false
        val dir = wpaSocketDir ?: return false

        val addResult = RootShell.exec(
            "$bin -p $dir -i $wpaInterface ADD_NETWORK",
            5_000
        )
        val networkId = WifiOutputParser.parseWpaCliNetworkId(addResult.output)
        if (networkId == null) {
            Timber.tag(TAG).w("wpa_cli ADD_NETWORK failed: ${addResult.output}")
            return false
        }
        wpaNetworkId = networkId

        val ssidHex = WifiOutputParser.ssidHex(ssid)
        val pskHex = WifiOutputParser.wpaPskHex(ssid, password)
        if (pskHex == null) {
            removeWpaNetwork()
            return false
        }

        val commands = listOf(
            "SET_NETWORK $networkId ssid $ssidHex",
            "SET_NETWORK $networkId psk $pskHex",
            "SET_NETWORK $networkId key_mgmt WPA-PSK",
            "SELECT_NETWORK $networkId"
        )
        for (command in commands) {
            if (!wpaCliCommand(command)) {
                removeWpaNetwork()
                return false
            }
        }
        return true
    }

    private fun wpaCliCommand(args: String): Boolean {
        val bin = wpaCliPath ?: return false
        val dir = wpaSocketDir ?: return false
        val result = RootShell.exec("$bin -p $dir -i $wpaInterface $args", 5_000)
        return result.isSuccess && result.output.lineSequence().any { it.trim() == "OK" }
    }

    override fun isConnectedTo(ssid: String): Boolean {
        ensureBackend()
        if (cmdWifiAvailable) {
            val status = RootShell.exec("cmd wifi status", 8_000)
            if (WifiOutputParser.isCmdWifiStatusOutput(status.output)) {
                return WifiOutputParser.parseCmdWifiConnectedSsids(status.output).contains(ssid)
            }
        }
        if (hasWpaCli()) {
            val bin = wpaCliPath ?: return false
            val dir = wpaSocketDir ?: return false
            val status = RootShell.exec("$bin -p $dir -i $wpaInterface STATUS", 5_000)
            return WifiOutputParser.parseWpaCliStatusSsid(status.output) == ssid
        }
        return false
    }

    override fun onAttemptFailed() {
        removeWpaNetwork()
    }

    private fun removeWpaNetwork() {
        val networkId = wpaNetworkId ?: return
        wpaNetworkId = null
        val bin = wpaCliPath ?: return
        val dir = wpaSocketDir ?: return
        RootShell.exec("$bin -p $dir -i $wpaInterface REMOVE_NETWORK $networkId", 5_000)
    }

    override fun disconnect(ssid: String) {
        ensureBackend()
        if (!isConnectedTo(ssid)) return

        if (hasWpaCli()) {
            wpaCliCommand("DISCONNECT")
        }
        if (!isConnectedTo(ssid)) return

        // `cmd wifi` has no disconnect command on all supported versions, so toggle Wi-Fi.
        RootShell.exec("cmd wifi set-wifi-enabled disabled", 8_000)
        RootShell.exec("svc wifi disable", 8_000)
        try {
            Thread.sleep(500)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        RootShell.exec("cmd wifi set-wifi-enabled enabled", 8_000)
        RootShell.exec("svc wifi enable", 8_000)
        try {
            Thread.sleep(1_000)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    override fun close() {
        removeWpaNetwork()
    }

    private companion object {
        const val TAG = "RootWifiConnector"
    }
}
