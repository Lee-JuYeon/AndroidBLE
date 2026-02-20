package com.jupond.androidble.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Handles BLE permission checks across Android versions.
 *
 * - Android 12+ (API 31): BLUETOOTH_SCAN, BLUETOOTH_CONNECT
 * - Android 11 and below: BLUETOOTH, BLUETOOTH_ADMIN, ACCESS_FINE_LOCATION
 */
object PermissionHandler {

    fun getMissingPermissions(context: Context): List<String> {
        return getRequiredPermissions().filter { permission ->
            ContextCompat.checkSelfPermission(context, permission) !=
                    PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasAllPermissions(context: Context): Boolean =
        getMissingPermissions(context).isEmpty()

    fun getRequiredPermissions(): List<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            listOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    fun describePermission(permission: String): String = when (permission) {
        Manifest.permission.BLUETOOTH_SCAN -> "Required to scan for BLE devices"
        Manifest.permission.BLUETOOTH_CONNECT -> "Required to connect to BLE devices"
        Manifest.permission.BLUETOOTH -> "Required for Bluetooth operations"
        Manifest.permission.BLUETOOTH_ADMIN -> "Required to initiate BLE scanning"
        Manifest.permission.ACCESS_FINE_LOCATION -> "Required for BLE scanning on Android 11 and below"
        else -> "Required for BLE operations"
    }
}