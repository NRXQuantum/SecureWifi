package com.practice.securewifi.core.extensions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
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

fun String.safeCastToInt(): Int? {
    return try {
        toInt()
    } catch (e: NumberFormatException) {
        Timber.e("Couldn't properly cast \"$this\" to int")
        null
    }
}
