package com.practice.securewifi.check.connection

enum class WifiSecurityType {
    WPA2,
    WPA3;

    companion object {
        fun fromCapabilities(capabilities: String?): WifiSecurityType {
            val caps = capabilities?.uppercase() ?: return WPA2
            val hasSae = caps.contains("SAE")
            val hasPsk = caps.contains("PSK") || caps.contains("WPA2") || caps.contains("WPA-")
            // WPA2/WPA3 transition networks accept WPA2-PSK, so only pure SAE networks
            // should be tried as WPA3.
            return if (hasSae && !hasPsk) WPA3 else WPA2
        }
    }
}

data class ScannedNetwork(
    val ssid: String,
    val securityType: WifiSecurityType
)
