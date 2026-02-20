package com.jupond.androidble.scanner

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import com.jupond.androidble.BleDevice
import com.jupond.androidble.debug.BleLogger
import com.jupond.androidble.workaround.DeviceProfile
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import android.annotation.SuppressLint

/**
 * Flow-based BLE scanner with auto-retry and OEM workarounds.
 *
 */
@SuppressLint("MissingPermission")
class BleScanner(
    private val context: Context,
    private val deviceProfile: DeviceProfile, // 삼성, 화웨이등 OEM 감지
    private val logger: BleLogger // 디버깅용 로그
) {
    private val bluetoothManager: BluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager // 시스템 블루투스 매니저 가져오기
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager.adapter // null -> 기기가 블루투스 자체를 지원안함.

    fun scan(config: ScanConfig): Flow<BleDevice> = callbackFlow { // 콜백은 Flow로 변환
        val adapter = bluetoothAdapter
            ?: throw IllegalStateException("Bluetooth not supported on this device") // null -> 블루투스 지원안되면 예외 린턴
        val scanner = adapter.bluetoothLeScanner
            ?: throw IllegalStateException("BLE scanner not available. Is Bluetooth enabled?") // null -> 블루투스 꺼져있으면 예외 리턴

        logger.i("Scan started | filters: ${config.describe()}")

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) { // 기기 발견될때마다 호출됨 -> BleDevice로 감싸서 trySEnd로 Flow 전달.
                val device = BleDevice(
                    name = result.device.name,
                    address = result.device.address,
                    rssi = result.rssi,
                    rawDevice = result.device
                )
                logger.d("Device found: $device")
                trySend(device)
            }

            override fun onScanFailed(errorCode: Int) { // 스캔 실패시 여러 설명 붙여서 flow 닫음.
                logger.e("Scan failed | error: ${describeScanError(errorCode)}")
                close(ScanFailedException(errorCode, describeScanError(errorCode)))
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(config.scanMode) // 스캔 속도,전력 설정. LOW_TAENCY는 빠르지만 배터리 많이 씀.
            .build()

        scanner.startScan(config.buildScanFilters(), settings, callback) // 필터(UUID,이름,주소) + 설정 + 콜백 넘겨서 실제 스캔 시작

        awaitClose { // Flow가 취소 (collect 중단) 자동으로 stopScan 호출 -> 리소스 정리
            logger.i("Scan stopped")
            scanner.stopScan(callback)
        }
    }

    // Android가 주는 에러코드를 사람이 읽는 문자열로 변환
    private fun describeScanError(errorCode: Int): String = when (errorCode) {
        ScanCallback.SCAN_FAILED_ALREADY_STARTED -> "Scan already started"
        ScanCallback.SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "App registration failed (try restarting Bluetooth)"
        ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED -> "BLE scanning not supported"
        ScanCallback.SCAN_FAILED_INTERNAL_ERROR -> "Internal error"
        else -> "Unknown error ($errorCode)"
    }
}

class ScanFailedException(val errorCode: Int, message: String) : Exception(message)