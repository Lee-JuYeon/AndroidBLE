package com.jupond.androidble

import android.content.Context
import com.jupond.androidble.scanner.BleScanner
import com.jupond.androidble.scanner.ScanConfig
import com.jupond.androidble.connection.BleConnection
import com.jupond.androidble.connection.ConnectionConfig
import com.jupond.androidble.debug.BleLogger
import com.jupond.androidble.workaround.DeviceProfile
import kotlinx.coroutines.flow.Flow

/**
 * AndroidBLE — Android BLE that just works.
 *
 * Usage:
 * ```
 * AndroidBLE.init(context)
 *
 * AndroidBLE.scan { filterByService(uuid) }.collect { device -> }
 *
 * AndroidBLE.connect(device) { peripheral ->
 *     peripheral.write(serviceUuid, charUuid, data)
 * }
 * ```
 */
object AndroidBLE {

    private lateinit var appContext: Context
    private lateinit var deviceProfile: DeviceProfile
    internal val logger = BleLogger()

    fun init(context: Context) {
        appContext = context.applicationContext
        deviceProfile = DeviceProfile.detect()
        logger.i("AndroidBLE initialized | Device: ${deviceProfile.summary()}")
    }

    fun scan(config: ScanConfig.() -> Unit = {}): Flow<BleDevice> {
        checkInitialized()
        val scanConfig = ScanConfig().apply(config)
        return BleScanner(appContext, deviceProfile, logger).scan(scanConfig)
    }

    suspend fun connect(
        device: BleDevice,
        config: ConnectionConfig = ConnectionConfig(),
        block: suspend (BleConnection) -> Unit
    ) {
        checkInitialized()
        val connection = BleConnection(appContext, device, config, deviceProfile, logger)
        try {
            connection.establish()
            block(connection)
        } finally {
            connection.close()
        }
    }

    private fun checkInitialized() {
        check(::appContext.isInitialized) {
            "AndroidBLE not initialized. Call AndroidBLE.init(context) first."
        }
    }
}