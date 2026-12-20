package com.practice.securewifi.check.connection

import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Pure parsing/crypto helpers used by the Wi-Fi connectors. Kept free of Android
 * dependencies so they can be covered by regular JVM unit tests.
 */
object WifiOutputParser {

    private val hexChars = "0123456789abcdefABCDEF"

    fun isCmdWifiStatusOutput(output: String): Boolean {
        return output.lineSequence().any { line ->
            val trimmed = line.trim()
            trimmed == "Wifi is enabled" ||
                trimmed == "Wifi is disabled" ||
                trimmed == "Wifi is not connected" ||
                trimmed.startsWith("Wifi is connected to ")
        }
    }

    fun parseCmdWifiConnectedSsids(output: String): List<String> {
        return output.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("Wifi is connected to ") }
            .map { unquoteSsid(it.removePrefix("Wifi is connected to ").trim()) }
            .filter { it.isNotEmpty() }
            .toList()
    }

    fun parseWpaCliStatusSsid(output: String): String? {
        var completed = false
        var ssid: String? = null
        output.lineSequence().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed == "wpa_state=COMPLETED" -> completed = true
                trimmed.startsWith("ssid=") -> ssid = unquoteSsid(trimmed.removePrefix("ssid="))
            }
        }
        return if (completed) ssid else null
    }

    fun parseWpaCliNetworkId(output: String): String? {
        return output.lineSequence()
            .map { it.trim() }
            .mapNotNull { it.toIntOrNull() }
            .firstOrNull { it >= 0 }
            ?.toString()
    }

    fun unquoteSsid(value: String): String {
        val trimmed = value.trim()
        return if (trimmed.length >= 2 &&
            trimmed.startsWith("\"") &&
            trimmed.endsWith("\"")
        ) {
            trimmed.substring(1, trimmed.length - 1)
        } else {
            trimmed
        }
    }

    fun ssidHex(ssid: String): String {
        return ssid.toByteArray(Charsets.UTF_8).toHex()
    }

    /**
     * Derives the 256-bit WPA/WPA2 PSK using PBKDF2-HMAC-SHA1 (IEEE 802.11i).
     * Returns a 64-character lowercase hex string, or null if derivation fails.
     */
    fun wpaPskHex(ssid: String, password: String): String? {
        if (password.length == 64 && password.all { it in hexChars }) {
            return password.lowercase(Locale.US)
        }
        if (password.length !in 8..63) return null
        return try {
            val spec = PBEKeySpec(
                password.toCharArray(),
                ssid.toByteArray(Charsets.UTF_8),
                4096,
                256
            )
            val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
                .generateSecret(spec)
                .encoded
            key.toHex()
        } catch (_: Exception) {
            null
        }
    }

    private fun ByteArray.toHex(): String {
        return joinToString("") { byte ->
            String.format(Locale.US, "%02x", byte.toInt() and 0xff)
        }
    }
}
