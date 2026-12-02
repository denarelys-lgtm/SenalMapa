package com.senalmapa.app.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

class LocationTracker(
    private val context: Context,
    private val onLocation: (Location) -> Unit
) {
    private val fused = LocationServices.getFusedLocationProviderClient(context)
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var usingFallback = false

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let(onLocation)
        }
    }

    private val fallbackListener = LocationListener { location -> onLocation(location) }

    fun start() {
        if (!hasLocationPermission()) return
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5_000L)
            .setMinUpdateDistanceMeters(3f)
            .setWaitForAccurateLocation(false)
            .build()

        try {
            fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
                .addOnFailureListener { startFallback() }
        } catch (_: SecurityException) {
            startFallback()
        }
    }

    private fun startFallback() {
        if (usingFallback || !hasLocationPermission()) return
        usingFallback = true
        try {
            val provider = when {
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                    LocationManager.GPS_PROVIDER
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                    LocationManager.NETWORK_PROVIDER
                else -> return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationManager.getCurrentLocation(provider, null, context.mainExecutor) { loc ->
                    loc?.let(onLocation)
                }
            }
            @Suppress("DEPRECATION")
            locationManager.requestLocationUpdates(provider, 5_000L, 3f, fallbackListener, Looper.getMainLooper())
        } catch (_: SecurityException) {
        }
    }

    fun stop() {
        fused.removeLocationUpdates(callback)
        try {
            @Suppress("DEPRECATION")
            locationManager.removeUpdates(fallbackListener)
        } catch (_: SecurityException) {
        }
        usingFallback = false
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
}
