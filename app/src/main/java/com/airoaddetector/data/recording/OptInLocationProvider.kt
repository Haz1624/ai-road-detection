package com.airoaddetector.data.recording

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat

/**
 * Privacy-first optional GPS coordinate provider (Section 14).
 * Never queries location unless the user explicitly enables GPS tagging in Settings
 * AND has granted Android location permission.
 */
class OptInLocationProvider(private val context: Context) {

    @SuppressLint("MissingPermission")
    fun getLastKnownCoordinatesIfPermitted(gpsEnabledInSettings: Boolean): Pair<Double, Double>? {
        if (!gpsEnabledInSettings) return null

        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return null

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        for (provider in providers) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            if (loc != null) {
                return loc.latitude to loc.longitude
            }
        }
        return null
    }
}
