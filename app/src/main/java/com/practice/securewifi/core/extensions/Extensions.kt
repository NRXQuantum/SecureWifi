package com.practice.securewifi.core.extensions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.practice.securewifi.R
import timber.log.Timber

fun requiredWifiPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    } else {
        arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}

fun Context.missingWifiPermissions(): Array<String> {
    return requiredWifiPermissions().filter { permission ->
        ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED
    }.toTypedArray()
}

fun Fragment.checkForWifiPermissions(): Boolean {
    val missingPermissions = requireContext().missingWifiPermissions()
    return if (missingPermissions.isNotEmpty()) {
        ActivityCompat.requestPermissions(
            requireActivity(),
            missingPermissions,
            1
        )
        false
    } else {
        true
    }
}

/**
 * On Android 10-12 the system only returns Wi-Fi scan results when Location
 * services are enabled, even if the runtime location permission is granted.
 */
fun Context.isLocationEnabledForWifiScan(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return true
    val locationManager =
        getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return true
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        locationManager.isLocationEnabled
    } else {
        locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }
}

fun Fragment.showLocationRequiredDialogIfNeeded(): Boolean {
    val ctx = context ?: return true
    if (ctx.isLocationEnabledForWifiScan()) return true
    AlertDialog.Builder(ctx)
        .setMessage(R.string.location_required_for_scan)
        .setPositiveButton(R.string.open_settings) { _, _ ->
            ctx.startActivity(
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        .setNegativeButton(R.string.cancel, null)
        .show()
    return false
}

fun String.safeCastToInt(): Int? {
    return try {
        toInt()
    } catch (e: NumberFormatException) {
        Timber.e("Couldn't properly cast \"$this\" to int")
        null
    }
}
