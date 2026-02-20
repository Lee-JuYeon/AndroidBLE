package com.jupond.androidble.workaround

import android.os.Build

/**
 * Detects device manufacturer and applies OEM-specific workarounds.
 */
data class DeviceProfile(
    val manufacturer: String,
    val model: String,
    val sdkVersion: Int,
    val workarounds: Set<Workaround>
) {
    fun shouldConnectOnMainThread(): Boolean =
        Workaround.CONNECT_ON_MAIN_THREAD in workarounds

    fun shouldDelayAfterConnect(): Boolean =
        Workaround.DELAY_AFTER_CONNECT in workarounds

    fun shouldRestartScannerOnFailure(): Boolean =
        Workaround.RESTART_SCANNER_ON_FAILURE in workarounds

    fun summary(): String =
        "$manufacturer $model (API $sdkVersion) | workarounds: ${workarounds.joinToString()}"

    companion object {
        fun detect(): DeviceProfile {
            val manufacturer = Build.MANUFACTURER.lowercase()
            val model = Build.MODEL
            val sdk = Build.VERSION.SDK_INT

            val workarounds = mutableSetOf<Workaround>()

            // Samsung: some models need main thread connection
            if (manufacturer.contains("samsung")) {
                workarounds.add(Workaround.CONNECT_ON_MAIN_THREAD)
                if (sdk <= 30) {
                    workarounds.add(Workaround.DELAY_AFTER_CONNECT)
                }
            }

            // Huawei: scanner can stall, needs restart
            if (manufacturer.contains("huawei") || manufacturer.contains("honor")) {
                workarounds.add(Workaround.RESTART_SCANNER_ON_FAILURE)
                workarounds.add(Workaround.DELAY_AFTER_CONNECT)
            }

            // Xiaomi: some models have scan filter issues
            if (manufacturer.contains("xiaomi") || manufacturer.contains("redmi")) {
                workarounds.add(Workaround.RESTART_SCANNER_ON_FAILURE)
            }

            return DeviceProfile(
                manufacturer = Build.MANUFACTURER,
                model = model,
                sdkVersion = sdk,
                workarounds = workarounds
            )
        }
    }
}

enum class Workaround {
    CONNECT_ON_MAIN_THREAD,
    DELAY_AFTER_CONNECT,
    RESTART_SCANNER_ON_FAILURE,
    CLEAR_CACHE_ON_DISCONNECT,
    FORCE_REFRESH_SERVICES
}