package com.jupond.androidble.debug

import android.bluetooth.BluetoothGatt
import android.util.Log

/**
 * Structured BLE logger with GATT error code auto-resolution.
 */
class BleLogger(
    private val tag: String = "AndroidBLE",
    var enabled: Boolean = true,
    var minLevel: Level = Level.DEBUG
) {
    enum class Level { DEBUG, INFO, WARN, ERROR }

    fun d(message: String) = log(Level.DEBUG, message)
    fun i(message: String) = log(Level.INFO, message)
    fun w(message: String) = log(Level.WARN, message)
    fun e(message: String) = log(Level.ERROR, message)
    fun e(message: String, throwable: Throwable) {
        if (!enabled || Level.ERROR < minLevel) return
        Log.e(tag, "❌ $message", throwable)
    }

    private fun log(level: Level, message: String) {
        if (!enabled || level < minLevel) return
        val prefix = when (level) {
            Level.DEBUG -> "🔍"
            Level.INFO -> "✅"
            Level.WARN -> "⚠️"
            Level.ERROR -> "❌"
        }
        when (level) {
            Level.DEBUG -> Log.d(tag, "$prefix $message")
            Level.INFO -> Log.i(tag, "$prefix $message")
            Level.WARN -> Log.w(tag, "$prefix $message")
            Level.ERROR -> Log.e(tag, "$prefix $message")
        }
    }

    companion object {
        /**
         * Resolve GATT status code to human-readable description.
         */
        fun resolveGattStatus(status: Int): String = when (status) {
            BluetoothGatt.GATT_SUCCESS -> "Success (0)"
            BluetoothGatt.GATT_READ_NOT_PERMITTED -> "Read not permitted (2)"
            BluetoothGatt.GATT_WRITE_NOT_PERMITTED -> "Write not permitted (3)"
            BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION -> "Insufficient authentication (5)"
            BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED -> "Request not supported (6)"
            BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION -> "Insufficient encryption (15)"
            BluetoothGatt.GATT_INVALID_OFFSET -> "Invalid offset (7)"
            BluetoothGatt.GATT_INVALID_ATTRIBUTE_LENGTH -> "Invalid attribute length (13)"
            BluetoothGatt.GATT_CONNECTION_CONGESTED -> "Connection congested (143)"
            BluetoothGatt.GATT_FAILURE -> "Generic failure (257)"
            0x85 -> "Timeout / device unreachable (133) — most common Android BLE error"
            0x80 -> "No resources (128)"
            0x81 -> "Internal error (129)"
            0x82 -> "Wrong state (130)"
            0x83 -> "DB full (131)"
            0x84 -> "Busy (132)"
            0x86 -> "Controller busy (134)"
            0x87 -> "Unspecified (135)"
            else -> "Unknown GATT status ($status)"
        }
    }
}