package com.practice.securewifi.scan_feature

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.practice.securewifi.core.util.WifiManagerProvider
import timber.log.Timber

/**
 * Registers for Wi-Fi scan results and makes sure a scan always terminates.
 *
 * Starting with Android 10 the system can reject [WifiManager.startScan] (scan
 * throttling, Wi-Fi off, location services off) without sending any broadcast.
 * Without the fallback watchdog below the UI would spin forever. When a scan
 * cannot produce fresh results we deliver the cached results instead.
 */
abstract class WifiScanManager(
    private val context: Context
) {

    private lateinit var wifiScanReceiver: BroadcastReceiver

    private val wifiManager = WifiManagerProvider.getWifiManager(context)

    private val mainHandler = Handler(Looper.getMainLooper())

    private var receiverWasRegistered = false

    private var scanTimeout: Runnable? = null

    init {
        prepareForScanningWifies()
    }

    /**
     * Starts a scan. Returns true when the platform accepted a fresh scan request.
     * Even when it returns false one of the callbacks is guaranteed to be invoked
     * with cached results (or an empty list).
     */
    fun startScan(): Boolean {
        cancelTimeout()

        val wifiEnabled = try {
            wifiManager.isWifiEnabled
        } catch (e: SecurityException) {
            Timber.tag(TAG).e(e)
            false
        }
        if (!wifiEnabled) {
            Timber.tag(TAG).w("Wi-Fi is disabled; returning cached scan results")
            deliverCachedResults()
            return false
        }

        val started = try {
            wifiManager.startScan()
        } catch (e: SecurityException) {
            Timber.tag(TAG).e(e)
            deliverCachedResults()
            return false
        }

        if (!started) {
            // Android 10+ throttles scans (4 per 2 minutes) and returns false.
            // The system may still deliver the previous results shortly, so give
            // it a short chance before falling back to cached results.
            Timber.tag(TAG).w("startScan() was rejected; falling back to cached results")
            scheduleTimeout(FALLBACK_TIMEOUT_MS)
            return false
        }

        scheduleTimeout(SCAN_TIMEOUT_MS)
        return true
    }

    fun stop() {
        cancelTimeout()
        if (receiverWasRegistered) {
            try {
                context.unregisterReceiver(wifiScanReceiver)
            } catch (_: IllegalArgumentException) {
            }
            receiverWasRegistered = false
        }
    }

    abstract fun onScanSuccess(scanResults: List<ScanResult>)

    abstract fun onScanFailure(oldScanResults: List<ScanResult>)

    private fun scheduleTimeout(delayMs: Long) {
        cancelTimeout()
        val timeout = Runnable {
            scanTimeout = null
            Timber.tag(TAG).w("Scan broadcast timed out after ${delayMs}ms; using cached results")
            deliverCachedResults()
        }
        scanTimeout = timeout
        mainHandler.postDelayed(timeout, delayMs)
    }

    private fun cancelTimeout() {
        scanTimeout?.let { mainHandler.removeCallbacks(it) }
        scanTimeout = null
    }

    private fun deliverCachedResults() {
        cancelTimeout()
        val cached = try {
            wifiManager.scanResults.filterScanResults()
        } catch (e: SecurityException) {
            Timber.tag(TAG).e(e)
            emptyList()
        }
        mainHandler.post {
            onScanFailure(cached)
        }
    }

    private fun prepareForScanningWifies() {

        wifiScanReceiver = object : BroadcastReceiver() {

            override fun onReceive(context: Context, intent: Intent) {
                cancelTimeout()
                val success = intent.getBooleanExtra(
                    WifiManager.EXTRA_RESULTS_UPDATED,
                    false
                )
                if (success) {
                    onScanSuccessLocal()
                } else {
                    onScanFailureLocal()
                }
            }
        }

        val intentFilter = IntentFilter()
        intentFilter.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        ContextCompat.registerReceiver(
            context,
            wifiScanReceiver,
            intentFilter,
            ContextCompat.RECEIVER_EXPORTED
        )
        receiverWasRegistered = true
    }

    private fun onScanSuccessLocal() {
        try {
            val rawResults = wifiManager.scanResults
            val filtered = rawResults.filterScanResults()
            Timber.tag(TAG).i(
                "Scan success! raw=%d filtered=%d ssids=%s",
                rawResults.size,
                filtered.size,
                filtered.joinToString { it.SSID }
            )
            onScanSuccess(filtered)
        } catch (e: SecurityException) {
            Timber.tag(TAG).e(e)
            onScanFailure(emptyList())
        }
    }

    private fun onScanFailureLocal() {
        try {
            Timber.tag(TAG).i("Scan failure!")
            onScanFailure(wifiManager.scanResults.filterScanResults())
        } catch (e: SecurityException) {
            Timber.tag(TAG).e(e)
            onScanFailure(emptyList())
        }
    }

    private fun List<ScanResult>.filterScanResults(): List<ScanResult> {
        return filter {
            !it.SSID.isNullOrEmpty()
        }.distinctBy {
            it.SSID
        }.sortedByDescending {
            it.level
        }
    }

    private companion object {
        const val TAG = "WifiScanManager"

        const val SCAN_TIMEOUT_MS = 8_000L

        const val FALLBACK_TIMEOUT_MS = 2_000L
    }
}
