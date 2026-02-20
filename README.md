# AndroidBLE

> Android BLE that just works — Coroutine-first, OEM-aware BLE library for Android

[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)
[![API](https://img.shields.io/badge/API-21%2B-brightgreen.svg)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-1.9%2B-purple.svg)](https://kotlinlang.org)

## Why AndroidBLE?

Common frustrations with Android BLE development:

- **Callback hell**: Connection → service discovery → read/write each require nested callbacks
- **GATT error 133**: The most common BLE error, yet undocumented by Android
- **Silent write drops**: Calling multiple writes simultaneously causes some to be silently ignored
- **OEM fragmentation**: Works on Pixel, breaks on Samsung

AndroidBLE tackles these problems with Kotlin Coroutines and Flow.

## Quick Start

### Initialize
```kotlin
// Application.onCreate()
AndroidBLE.init(this)
```

### Scan
```kotlin
AndroidBLE.scan {
    filterByService(MY_SERVICE_UUID)
}.collect { device ->
    Log.d("BLE", "Found: ${device.name} (${device.address})")
}
```

### Connect & Communicate
```kotlin
AndroidBLE.connect(device) { connection ->
    connection.write(SERVICE_UUID, CHAR_UUID, byteArrayOf(0x01))
    val data = connection.read(SERVICE_UUID, CHAR_UUID)
    connection.observe(SERVICE_UUID, NOTIFY_UUID).collect { value ->
        Log.d("BLE", "Received: ${value.toHexString()}")
    }
}
// connection auto-closed
```

## Before vs After

### Native Android BLE
```kotlin
// Callback inside callback inside callback...
val callback = object : BluetoothGattCallback() {
    override fun onConnectionStateChange(gatt, status, newState) {
        if (newState == STATE_CONNECTED) gatt.discoverServices()
    }
    override fun onServicesDiscovered(gatt, status) {
        gatt.readCharacteristic(char)
    }
    override fun onCharacteristicRead(gatt, char, value, status) {
        // Calling write here? → silently dropped if previous op isn't done
        gatt.writeCharacteristic(char2)
    }
}
device.connectGatt(context, false, callback)
```

### AndroidBLE
```kotlin
AndroidBLE.connect(device) { connection ->
    val data = connection.read(SERVICE_UUID, CHAR_UUID)
    connection.write(SERVICE_UUID, CHAR2_UUID, response) // auto-queued
}
```

## Architecture

```
AndroidBLE (Facade)
├── scanner/          Flow-based scanning with filters & error detection
├── connection/       Suspend connect/disconnect, state management
├── gatt/             Operation queue (Mutex), MTU negotiation
├── permission/       API 21~36 automatic permission handling
├── workaround/       OEM detection (Samsung, Huawei, Xiaomi)
└── debug/            GATT error code auto-resolver
```

## Key Features

### GATT Operation Queue
Android BLE can only process one read/write at a time. Concurrent calls cause silent drops. `GattQueue` uses `Mutex` to guarantee sequential execution.

### OEM Workarounds
`DeviceProfile` reads `Build.MANUFACTURER` and auto-applies known fixes.

| Manufacturer | Workaround Applied |
|---|---|
| Samsung | Connect on main thread, delay after connect (API ≤30) |
| Huawei / Honor | Restart scanner on failure, delay after connect |
| Xiaomi / Redmi | Restart scanner on failure |

### Permission Handler
Required permissions differ before and after Android 12. `PermissionHandler` automatically branches based on API level.

### GATT Error Resolver
`BleLogger` translates cryptic error codes into human-readable descriptions.

| Code | Description |
|---|---|
| 0 | Success |
| 133 (0x85) | Timeout / device unreachable — most common Android BLE error |
| 128 (0x80) | No resources — too many connections |
| 257 | Generic failure |

### MTU Auto-Negotiation
Automatically attempts 512-byte MTU negotiation on connect. Default is 23 bytes (20-byte payload), so this significantly improves throughput for large data transfers.

## Comparison with Existing Libraries

| | AndroidBLE | Nordic v1 | Nordic Kotlin (v2) | BLESSED Coroutines | Kable |
|---|---|---|---|---|---|
| **GitHub Stars** | New | ★2.3k | ★462 | ★141 | ★1.1k |
| **Latest Version** | 0.1.0-dev | 2.11.0 | Under construction | 0.5.0 | 0.40.2 |
| **Production Ready** | ❌ MVP | ✅ Production | ❌ Not recommended | ✅ | ✅ |
| **Language** | Kotlin | Java + Kotlin ext | Kotlin | Kotlin | Kotlin |
| **Coroutine/Flow** | ✅ | Partial (ble-ktx) | ✅ | ✅ | ✅ |
| **GATT Queue** | ✅ | ✅ | ✅ | ✅ | ✅ |
| **OEM Workarounds** | Samsung/Huawei/Xiaomi | ❌ | ❌ | Partial | ❌ |
| **Error Code Resolver** | ✅ | ❌ | ❌ | ❌ | ❌ |
| **Multiplatform** | Android only | Android only | Android only | Android only | KMP (Android/iOS/JS) |
| **Min SDK** | 21 | 18 | 21 | 26 (Android 8) | 21 |
| **Distribution** | Not published | Maven Central | Maven Central | Jitpack | Maven Central |
| **Maintainer** | Individual | Nordic Semiconductor | Nordic Semiconductor | Individual (weliem) | JUUL Labs |

### Honest Positioning

AndroidBLE is in **MVP stage**. It cannot be compared to mature libraries like Nordic v1 or Kable.

What AndroidBLE attempts to differentiate on:
- **OEM Workaround DB**: Auto-detection and device-specific fixes for Samsung, Huawei, and Xiaomi
- **GATT Error Auto-Resolver**: Translates error codes like 133 and 128 into readable descriptions
- **Logistics/Industrial Focus**: Supports legacy devices (API 21+), designed with barcode scanner integration in mind

## Current Status

- [x] Flow-based scanner (filters, error detection)
- [x] Coroutine connection management (suspend connect/disconnect)
- [x] GATT operation queue (Mutex-based)
- [x] MTU auto-negotiation
- [x] Permission handler (API 21~36)
- [x] OEM workarounds (Samsung/Huawei/Xiaomi basics)
- [x] GATT error code resolver
- [ ] Real device testing
- [ ] Auto-reconnect (exponential backoff)
- [ ] Bonding management
- [ ] Large write packet auto-splitting
- [ ] Sample app
- [ ] Maven Central / Jitpack publishing

## Installation

Currently only available as a direct module inclusion.

```kotlin
// settings.gradle.kts
include(":androidble")

// app/build.gradle.kts
dependencies {
    implementation(project(":androidble"))
}
```

## Contributing

We especially welcome **device workaround reports**.

1. Found a BLE issue on a specific device → [Report it](.github/ISSUE_TEMPLATE/device_workaround.md)
2. Want to contribute code → [CONTRIBUTING.md](CONTRIBUTING.md)

## License

```
Copyright 2025 Lee-JuYeon

Licensed under the Apache License, Version 2.0
```

See [LICENSE](LICENSE) for full text.