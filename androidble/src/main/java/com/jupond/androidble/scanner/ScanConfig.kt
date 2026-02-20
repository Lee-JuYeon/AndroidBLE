package com.jupond.androidble.scanner

import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanSettings
import android.os.ParcelUuid
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Configuration for BLE scanning.
 */
class ScanConfig {
    private val serviceUuids = mutableListOf<UUID>()
    private val deviceNames = mutableListOf<String>()
    private val deviceAddresses = mutableListOf<String>()

    var scanMode: Int = ScanSettings.SCAN_MODE_LOW_LATENCY
    var timeout: Duration = 30.seconds
    var retryOnFailure: Boolean = true
    var maxRetries: Int = 3

    fun filterByService(uuid: UUID) {
        serviceUuids.add(uuid)
    }

    fun filterByName(name: String) {
        deviceNames.add(name)
    }

    fun filterByAddress(address: String) {
        deviceAddresses.add(address)
    }

    fun timeout(duration: Duration) {
        timeout = duration
    }

    internal fun buildScanFilters(): List<ScanFilter> {
        val filters = mutableListOf<ScanFilter>()

        serviceUuids.forEach { uuid ->
            filters.add(
                ScanFilter.Builder()
                    .setServiceUuid(ParcelUuid(uuid))
                    .build()
            )
        }
        deviceNames.forEach { name ->
            filters.add(
                ScanFilter.Builder()
                    .setDeviceName(name)
                    .build()
            )
        }
        deviceAddresses.forEach { address ->
            filters.add(
                ScanFilter.Builder()
                    .setDeviceAddress(address)
                    .build()
            )
        }

        return filters
    }

    internal fun describe(): String {
        val parts = mutableListOf<String>()
        if (serviceUuids.isNotEmpty()) parts.add("services=${serviceUuids.size}")
        if (deviceNames.isNotEmpty()) parts.add("names=$deviceNames")
        if (deviceAddresses.isNotEmpty()) parts.add("addresses=$deviceAddresses")
        return if (parts.isEmpty()) "none" else parts.joinToString(", ")
    }
}