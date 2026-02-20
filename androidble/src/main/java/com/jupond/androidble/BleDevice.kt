package com.jupond.androidble

import android.bluetooth.BluetoothDevice

/**
 * Represents a discovered BLE device.
 */
data class BleDevice(
    val name: String?,
    val address: String,
    val rssi: Int,
    val rawDevice: BluetoothDevice
) {
    override fun toString(): String =
        "BleDevice(name=${name ?: "Unknown"}, address=$address, rssi=$rssi)"
}