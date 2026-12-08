package com.example.hrmonitor.data.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import com.example.hrmonitor.data.model.EcgSample
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*
import java.util.UUID

object BleConfig {
    val SERVICE_UUID: UUID = UUID.fromString("4fa86970-43ac-11ed-b878-0242ac120002")
    val CHARACTERISTIC_UUID: UUID = UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26a8")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    const val DEVICE_NAME = "ECG_Monitor_C3"
    const val SCAN_TIMEOUT_MS = 15_000L
    const val CONNECT_TIMEOUT_MS = 12_000L
    const val SETUP_TIMEOUT_MS = 10_000L
    const val MAX_RECONNECT = 3
    const val RECONNECT_DELAY_MS = 1_500L
    const val DISCOVER_DELAY_MS = 600L
}

sealed interface BleState {
    data object Idle : BleState
    data object Scanning : BleState
    data object Connecting : BleState
    data object Connected : BleState
    data class Error(val message: String) : BleState
}

@SuppressLint("MissingPermission")
class BleHeartRateRepository(private val context: Context) {

    private val adapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter
    private val main = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow<BleState>(BleState.Idle)
    val state: StateFlow<BleState> = _state.asStateFlow()

    private val _samples = MutableSharedFlow<EcgSample>(
        extraBufferCapacity = 512,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val samples: SharedFlow<EcgSample> = _samples.asSharedFlow()

    private var gatt: BluetoothGatt? = null
    private var lastDevice: BluetoothDevice? = null
    private var scanning = false
    private var userRequestedDisconnect = false
    private var reconnectAttempts = 0
    private val lineBuffer = StringBuilder()

    // ---------- Timeouts ----------
    private val stopScanRunnable = Runnable {
        if (scanning) { stopScan(); _state.value = BleState.Error("Perangkat tidak ditemukan") }
    }
    private val connectTimeoutRunnable = Runnable {
        if (_state.value !is BleState.Connected) failAndCleanup("Koneksi timeout, coba lagi")
    }

    // ---------- Scan ----------
    fun start() {
        val ad = adapter
        if (ad == null || !ad.isEnabled) {
            _state.value = BleState.Error("Bluetooth mati / tidak tersedia"); return
        }
        val scanner = ad.bluetoothLeScanner ?: run {
            _state.value = BleState.Error("BLE scanner tidak tersedia"); return
        }
        userRequestedDisconnect = false
        reconnectAttempts = 0
        stopScan()
        closeGatt()

        val filters = listOf(
            ScanFilter.Builder().setServiceUuid(ParcelUuid(BleConfig.SERVICE_UUID)).build(),
            ScanFilter.Builder().setDeviceName(BleConfig.DEVICE_NAME).build()
        )
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanning = true
        _state.value = BleState.Scanning
        try {
            scanner.startScan(filters, settings, scanCallback)
        } catch (e: Exception) {
            scanning = false
            _state.value = BleState.Error("Scan gagal: ${e.message}")
            return
        }
        main.postDelayed(stopScanRunnable, BleConfig.SCAN_TIMEOUT_MS)
    }

    private fun stopScan() {
        if (!scanning) return
        scanning = false
        main.removeCallbacks(stopScanRunnable)
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!scanning) return
            stopScan()
            lastDevice = result.device
            main.post { connect(result.device) }
        }
        override fun onScanFailed(errorCode: Int) {
            scanning = false
            main.removeCallbacks(stopScanRunnable)
            _state.value = BleState.Error("Scan gagal (kode $errorCode)")
        }
    }

    // ---------- Connect ----------
    private fun connect(device: BluetoothDevice) {
        if (userRequestedDisconnect) return
        closeGatt()
        _state.value = BleState.Connecting
        main.removeCallbacks(connectTimeoutRunnable)
        main.postDelayed(connectTimeoutRunnable, BleConfig.CONNECT_TIMEOUT_MS)
        gatt = if (Build.VERSION.SDK_INT >= 23) {
            device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } else {
            device.connectGatt(context, false, gattCallback)
        }
    }

    private fun closeGatt() {
        main.removeCallbacks(connectTimeoutRunnable)
        gatt?.let { g ->
            runCatching { g.disconnect() }
            runCatching { g.close() }
        }
        gatt = null
        lineBuffer.setLength(0)
    }

    private fun failAndCleanup(message: String) {
        main.removeCallbacks(connectTimeoutRunnable)
        closeGatt()
        _state.value = BleState.Error(message)
    }

    private fun tryReconnect(reason: String) {
        val dev = lastDevice
        if (userRequestedDisconnect || dev == null || reconnectAttempts >= BleConfig.MAX_RECONNECT) {
            failAndCleanup(reason)
            return
        }
        reconnectAttempts++
        closeGatt()
        _state.value = BleState.Connecting
        main.postDelayed({ if (!userRequestedDisconnect) connect(dev) }, BleConfig.RECONNECT_DELAY_MS)
    }

    // ---------- GATT ----------
    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            main.post {
                if (g !== gatt) { runCatching { g.close() }; return@post } // callback usang
                when {
                    newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS -> {
                        if (Build.VERSION.SDK_INT >= 21) {
                            runCatching { g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH) }
                        }
                        main.removeCallbacks(connectTimeoutRunnable)
                        main.postDelayed(connectTimeoutRunnable, BleConfig.SETUP_TIMEOUT_MS)
                        main.postDelayed({
                            if (g === gatt) {
                                if (!g.requestMtu(64)) g.discoverServices()
                            }
                        }, BleConfig.DISCOVER_DELAY_MS)
                    }
                    newState == BluetoothProfile.STATE_DISCONNECTED -> {
                        val wasConnected = _state.value is BleState.Connected
                        if (userRequestedDisconnect) {
                            closeGatt(); _state.value = BleState.Idle
                        } else {
                            tryReconnect(
                                if (wasConnected) "Koneksi terputus"
                                else "Gagal terhubung (kode $status)"
                            )
                        }
                    }
                    else -> tryReconnect("Koneksi bermasalah (kode $status)")
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            main.post { if (g === gatt) g.discoverServices() }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            main.post {
                if (g !== gatt) return@post
                val ch = g.getService(BleConfig.SERVICE_UUID)
                    ?.getCharacteristic(BleConfig.CHARACTERISTIC_UUID)
                val cccd = ch?.getDescriptor(BleConfig.CCCD_UUID)
                if (status != BluetoothGatt.GATT_SUCCESS || ch == null || cccd == null) {
                    failAndCleanup("Characteristic tidak ditemukan"); return@post
                }
                if (!g.setCharacteristicNotification(ch, true)) {
                    failAndCleanup("Gagal mengaktifkan notifikasi"); return@post
                }
                val ok = if (Build.VERSION.SDK_INT >= 33) {
                    g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                            BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    g.writeDescriptor(cccd)
                }
                if (!ok) failAndCleanup("Gagal subscribe notifikasi")
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            main.post {
                if (g !== gatt) return@post
                if (d.uuid != BleConfig.CCCD_UUID) return@post
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    main.removeCallbacks(connectTimeoutRunnable)
                    reconnectAttempts = 0
                    _state.value = BleState.Connected
                } else {
                    failAndCleanup("Gagal subscribe notifikasi")
                }
            }
        }

        // Android 13+
        override fun onCharacteristicChanged(
            g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray
        ) = handlePayload(value)

        // Android 12 ke bawah
        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            handlePayload(c.value ?: return)
        }
    }

    @Synchronized
    private fun handlePayload(bytes: ByteArray) {
        lineBuffer.append(String(bytes, Charsets.UTF_8))
        while (true) {
            val idx = lineBuffer.indexOf("\n")
            if (idx < 0) break
            val line = lineBuffer.substring(0, idx)
            lineBuffer.delete(0, idx + 1)
            parse(line)?.let { _samples.tryEmit(it) }
        }
        if (lineBuffer.length > 128) lineBuffer.setLength(0)
    }

    private fun parse(line: String): EcgSample? {
        val parts = line.trim().split(',')
        if (parts.size < 2) return null
        val raw = parts[0].trim().toIntOrNull() ?: return null
        val bpm = parts[1].trim().toIntOrNull() ?: return null
        return EcgSample(raw, bpm)
    }

    fun disconnect() {
        userRequestedDisconnect = true
        stopScan()
        main.removeCallbacks(connectTimeoutRunnable)
        val g = gatt
        if (g != null) {
            runCatching { g.disconnect() }
            main.postDelayed({
                if (userRequestedDisconnect && gatt === g) { closeGatt(); _state.value = BleState.Idle }
            }, 1_500)
        } else {
            _state.value = BleState.Idle
        }
    }
}