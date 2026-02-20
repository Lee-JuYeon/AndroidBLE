package com.jupond.androidble.connection

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Configuration for BLE connection behavior.
 */
data class ConnectionConfig(
    val connectionTimeout: Duration = 15.seconds,
    val autoConnect: Boolean = false,
    val autoReconnect: Boolean = true,
    val maxReconnectAttempts: Int = 5,
    val reconnectBaseDelay: Duration = 1.seconds,
    val preferredMtu: Int = 512
)

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    READY
}