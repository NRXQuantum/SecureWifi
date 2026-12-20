package com.practice.securewifi.check.wifi_points_selection.mapper

import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import com.practice.securewifi.check.wifi_points_selection.model.WifiListState
import com.practice.securewifi.check.wifi_points_selection.model.WifiPointItem

class WifiListStateMapper {

    fun map(
        scanResults: List<ScanResult>,
        selectedWifiesSsids: List<String>
    ): WifiListState {
        val nearbyWifies = scanResults
            .map { scanResult ->
                val ssid = scanResult.SSID
                val signalLevel = WifiManager.calculateSignalLevel(scanResult.level, 6)
                val selected = selectedWifiesSsids.contains(scanResult.SSID)
                WifiPointItem(
                    ssid = ssid,
                    signalLevel = signalLevel,
                    selected = selected
                )
            }
        val selectedWifiesNotInScanResults = selectedWifiesSsids.filter { selectedWifiSsid ->
            scanResults.find { scanResult -> scanResult.SSID == selectedWifiSsid } == null
        }.map { selectedWifiSsid ->
            WifiPointItem(
                ssid = selectedWifiSsid,
                signalLevel = WifiManager.calculateSignalLevel(0, 6),
                selected = true
            )
        }
        val wifiPointItems = selectedWifiesNotInScanResults + nearbyWifies
        return if (wifiPointItems.isEmpty()) {
            WifiListState.NoResults
        } else {
            WifiListState.WifiList(wifiPointItems)
        }
    }
}
