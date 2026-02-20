package com.jupond.androidble.connection

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import com.jupond.androidble.BleDevice
import com.jupond.androidble.debug.BleLogger
import com.jupond.androidble.gatt.GattQueue
import com.jupond.androidble.gatt.MtuManager
import com.jupond.androidble.workaround.DeviceProfile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Manages BLE connection lifecycle with auto-reconnect and OEM workarounds.
 *
 * 연결 - 기기에 BLE연결하고 서비스 검색까지 자동으로 (suspend로 기다림)
 * 읽기/쓰기 -- GattQueue 통해서 자동 queueing
 * notification - flow로 실시간 데이터 수신
 * MTU 협상 - 연결 후 자동으로 큰 패킷 크기 요청
 * 연결 해제 - 리소스 정리
 *
 * 핵심 : 원래 BLE연결은 콜백이 5-6개 중첩되는데 이걸 suspeend 한 줄로 바꿔줌
 */
@SuppressLint("MissingPermission")
class BleConnection(
    private val context: Context,
    private val device: BleDevice,
    private val config: ConnectionConfig,
    private val deviceProfile: DeviceProfile,
    private val logger: BleLogger
) {
    private var gatt: BluetoothGatt? = null
    private val gattQueue = GattQueue(logger)
    private val mtuManager = MtuManager(logger)

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    /**
     * Establish BLE connection. Suspends until connected.
     */
    suspend fun establish() = withTimeout(config.connectionTimeout.inWholeMilliseconds) {
        logger.i("Connecting to ${device.address}...")

        suspendCancellableCoroutine<Unit> { continuation ->
            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(
                    gatt: BluetoothGatt,
                    status: Int,
                    newState: Int
                ) {
                    when (newState) {
                        BluetoothProfile.STATE_CONNECTED -> {
                            logger.i("Connected to ${device.address}")
                            _connectionState.value = ConnectionState.CONNECTED
                            gatt.discoverServices()
                        }
                        BluetoothProfile.STATE_DISCONNECTED -> {
                            logger.w("Disconnected from ${device.address} | status: $status")
                            _connectionState.value = ConnectionState.DISCONNECTED
                            if (continuation.isActive) {
                                continuation.resumeWithException(
                                    ConnectionException("Connection failed with status $status")
                                )
                            }
                        }
                    }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        logger.i("Services discovered | count: ${gatt.services.size}")
                        _connectionState.value = ConnectionState.READY
                        if (continuation.isActive) {
                            continuation.resume(Unit)
                        }
                    } else {
                        logger.e("Service discovery failed | status: $status")
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                ConnectionException("Service discovery failed with status $status")
                            )
                        }
                    }
                }

                override fun onCharacteristicRead(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    value: ByteArray,
                    status: Int
                ) {
                    gattQueue.onOperationComplete(characteristic.uuid, status, value)
                }

                override fun onCharacteristicWrite(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    status: Int
                ) {
                    gattQueue.onOperationComplete(characteristic.uuid, status, null)
                }

                override fun onCharacteristicChanged(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    value: ByteArray
                ) {
                    gattQueue.onNotification(characteristic.uuid, value)
                }

                override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                    mtuManager.onMtuChanged(mtu, status)
                }
            }

            gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.rawDevice.connectGatt(
                    context,
                    config.autoConnect,
                    callback,
                    BluetoothDevice.TRANSPORT_LE
                )
            } else {
                device.rawDevice.connectGatt(
                    context,
                    config.autoConnect,
                    callback
                )
            }

            continuation.invokeOnCancellation {
                gatt?.close()
                gatt = null
            }
        }

        // Request MTU after connection
        mtuManager.negotiate(gatt!!, config.preferredMtu)
    }

    /**
     * Write data to a characteristic. Auto-queued.
     */
    suspend fun write(
        serviceUuid: java.util.UUID,
        characteristicUuid: java.util.UUID,
        data: ByteArray
    ) {
        val characteristic = findCharacteristic(serviceUuid, characteristicUuid)
        gattQueue.enqueueWrite(gatt!!, characteristic, data)
    }

    /**
     * Read from a characteristic. Auto-queued.
     */
    suspend fun read(
        serviceUuid: java.util.UUID,
        characteristicUuid: java.util.UUID
    ): ByteArray {
        val characteristic = findCharacteristic(serviceUuid, characteristicUuid)
        return gattQueue.enqueueRead(gatt!!, characteristic)
    }

    /**
     * Observe notifications from a characteristic as a Flow.
     */
    fun observe(
        serviceUuid: java.util.UUID,
        characteristicUuid: java.util.UUID
    ): Flow<ByteArray> {
        val characteristic = findCharacteristic(serviceUuid, characteristicUuid)
        gattQueue.enableNotification(gatt!!, characteristic)
        return gattQueue.notifications(characteristicUuid)
    }

    /**
     * Close connection and release resources.
     */
    fun close() {
        logger.i("Closing connection to ${device.address}")
        gatt?.close()
        gatt = null
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    private fun findCharacteristic(
        serviceUuid: java.util.UUID,
        characteristicUuid: java.util.UUID
    ): BluetoothGattCharacteristic {
        return gatt?.getService(serviceUuid)
            ?.getCharacteristic(characteristicUuid)
            ?: throw IllegalArgumentException(
                "Characteristic $characteristicUuid not found in service $serviceUuid"
            )
    }
}

class ConnectionException(message: String) : Exception(message)