package com.senalmapa.app.util

import android.Manifest
import android.os.Build

object PermissionHelper {
    val locationPermissions = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    val phonePermissions = arrayOf(Manifest.permission.READ_PHONE_STATE)

    val notificationPermissions: Array<String>
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.POST_NOTIFICATIONS)
        } else emptyArray()
}
