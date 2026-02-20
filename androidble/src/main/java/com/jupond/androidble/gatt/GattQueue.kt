package com.jupond.androidble.gatt

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import com.jupond.androidble.debug.BleLogger
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import android.annotation.SuppressLint

/**
 * Sequential GATT operation queue.
 * Ensures only one BLE operation runs at a time to prevent dropped writes.
 *
 * BLE 읽기/쓰기 교통정리
 *
 * 문제 : Android BLE는 한 번에 하나의 읽기 혹은 쓰기만 가능. 동시에 2개 보내면 두 번째가 조용히 드롭됨. 여기서 개발자들이 많이 버그를 겪음.
 *
 * 해결 :
 * 1. 앱에서 Write1, Write2, Read1 동시 요청 -> GattQueue : Write1 -> 완료 확인 -> Write2 보냄 -> 완료 확인 -> REad1
 * 2. Mutex로 한 번에 하나만 실행되게 잠금
 * 3. Channel로 콜백 결과를 기다림 (콜백 ->suspend변환)
 * 4. 실패하면 자동으로 예외 던짐 (조용히 드롭 안됨)
 * 5. Notification은 SharedFlowj로 실시간 스트림
 *
 * 결론 :
 * 개발자가 Wrtie ,Read 막 호출해도 내부에서 알아서 줄 세워서 하나씩 처리해주는 큐.
 */

@SuppressLint("MissingPermission")
class GattQueue(private val logger: BleLogger) {

    private val mutex = Mutex()
    private val pendingResults = mutableMapOf<UUID, Channel<OperationResult>>()
    private val notificationFlow = MutableSharedFlow<NotificationData>(extraBufferCapacity = 64)

    /**
     * Enqueue a write operation. Suspends until write is confirmed.
     */
    suspend fun enqueueWrite(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        data: ByteArray
    ) = mutex.withLock {
        logger.d("Write enqueued | char: ${characteristic.uuid} | size: ${data.size}")

        val resultChannel = Channel<OperationResult>(1)
        pendingResults[characteristic.uuid] = resultChannel

        characteristic.value = data
        characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        val success = gatt.writeCharacteristic(characteristic)

        if (!success) {
            pendingResults.remove(characteristic.uuid)
            throw GattOperationException("Write initiation failed for ${characteristic.uuid}")
        }

        val result = resultChannel.receive()
        pendingResults.remove(characteristic.uuid)

        if (result.status != BluetoothGatt.GATT_SUCCESS) {
            throw GattOperationException(
                "Write failed | char: ${characteristic.uuid} | status: ${result.status}"
            )
        }

        logger.d("Write complete | char: ${characteristic.uuid}")
    }

    /**
     * Enqueue a read operation. Suspends until data is received.
     */
    suspend fun enqueueRead(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ): ByteArray = mutex.withLock {
        logger.d("Read enqueued | char: ${characteristic.uuid}")

        val resultChannel = Channel<OperationResult>(1)
        pendingResults[characteristic.uuid] = resultChannel

        val success = gatt.readCharacteristic(characteristic)

        if (!success) {
            pendingResults.remove(characteristic.uuid)
            throw GattOperationException("Read initiation failed for ${characteristic.uuid}")
        }

        val result = resultChannel.receive()
        pendingResults.remove(characteristic.uuid)

        if (result.status != BluetoothGatt.GATT_SUCCESS) {
            throw GattOperationException(
                "Read failed | char: ${characteristic.uuid} | status: ${result.status}"
            )
        }

        logger.d("Read complete | char: ${characteristic.uuid} | size: ${result.data?.size}")
        result.data ?: throw GattOperationException("Read returned null data")
    }

    /**
     * Enable notifications for a characteristic.
     */
    fun enableNotification(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ) {
        gatt.setCharacteristicNotification(characteristic, true)

        val descriptor = characteristic.getDescriptor(CCCD_UUID)
        descriptor?.let {
            it.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            gatt.writeDescriptor(it)
            logger.d("Notifications enabled | char: ${characteristic.uuid}")
        } ?: logger.w("CCCD not found for ${characteristic.uuid}")
    }

    /**
     * Get notification flow for a specific characteristic.
     */
    fun notifications(characteristicUuid: UUID): Flow<ByteArray> =
        notificationFlow
            .filter { it.uuid == characteristicUuid }
            .map { it.data }

    internal fun onOperationComplete(uuid: UUID, status: Int, data: ByteArray?) {
        pendingResults[uuid]?.trySend(OperationResult(status, data))
    }

    internal fun onNotification(uuid: UUID, data: ByteArray) {
        notificationFlow.tryEmit(NotificationData(uuid, data))
    }

    companion object {
        private val CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}

private data class OperationResult(val status: Int, val data: ByteArray?)
private data class NotificationData(val uuid: UUID, val data: ByteArray)

class GattOperationException(message: String) : Exception(message)