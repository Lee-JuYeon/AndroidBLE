package com.jupond.androidble.gatt

import android.bluetooth.BluetoothGatt
import com.jupond.androidble.debug.BleLogger
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import android.annotation.SuppressLint
/**
 * Handles MTU negotiation automatically
 * MTU = Maximun Transmission Unit : 한번에 보낼 수 있는 데이터 크기.
 *
 * 문제
 * 1. BLE 기본 MTU가 23바이트(실제는 20바이트) -> 너무 작음
 * 2. 큰 데이터 보내려면 MTU 키워야하는데 기기마다 지원 크기가 다름.
 * 3. 개발자가 직접 requestMtu(0호출 -> 콜백대기 -> 결과 처리해야함
 *
 * 해결 방안
 * 1. 연결 후 자동으로 MTU 협상 ( negotiate)
 * 2. 5초 안에 응답없으면 기본(23)으로 폴백
 * 3. maxPayloadSize로 실제 보낼 수 있는 크기 바로 알 수 있음(MTU - 3)
 *
 * ex) MTU 512로 협상 성공하면 한 번에 509바이트 전송 가능. 기본값이면 20바이트씩 쪼개서 보내야해서 느림.
 */
@SuppressLint("MissingPermission")
class MtuManager(private val logger: BleLogger) {

    var currentMtu: Int = DEFAULT_MTU
        private set

    private var mtuCallback: ((Int) -> Unit)? = null

    suspend fun negotiate(gatt: BluetoothGatt, preferredMtu: Int) {
        try {
            withTimeout(5000) {
                suspendCancellableCoroutine<Int> { continuation ->
                    mtuCallback = { mtu ->
                        continuation.resume(mtu)
                    }
                    val success = gatt.requestMtu(preferredMtu)
                    if (!success) {
                        logger.w("MTU request failed, using default: $DEFAULT_MTU")
                        continuation.resume(DEFAULT_MTU)
                    }
                }
            }
        } catch (e: Exception) {
            logger.w("MTU negotiation timeout, using default: $DEFAULT_MTU")
        }
    }

    internal fun onMtuChanged(mtu: Int, status: Int) {
        currentMtu = mtu
        logger.i("MTU changed: $mtu (status: $status)")
        mtuCallback?.invoke(mtu)
        mtuCallback = null
    }

    /**
     * Maximum writable payload size = MTU - 3 (ATT header)
     */
    val maxPayloadSize: Int get() = currentMtu - 3

    companion object {
        const val DEFAULT_MTU = 23
    }
}