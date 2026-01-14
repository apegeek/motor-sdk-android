package com.motor.sdk.sender.ble

import android.Manifest
import android.bluetooth.*
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.ActivityCompat
import com.motor.sdk.sender.protocol.Protocol
import kotlinx.coroutines.*
import java.util.UUID

/**
 * BLE客户端管理器
 * 负责BLE设备扫描、连接和数据交互
 */
class BLEClientManager(private val context: Context) {
    
    companion object {
        private const val TAG = "BLEClientManager"
        private const val SCAN_TIMEOUT_MS = 30000L
    }
    
    private val bluetoothManager: BluetoothManager = 
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager.adapter
    
    private var bluetoothLeScanner: BluetoothLeScanner? = bluetoothAdapter?.bluetoothLeScanner
    
    private var bluetoothGatt: BluetoothGatt? = null
    
    private var scanCallback: ScanCallback? = null
    
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    private var scanJob: Job? = null
    
    /**
     * 检查BLE权限
     */
    fun checkPermissions(): Boolean {
        if (bluetoothAdapter == null) {
            Log.e(TAG, "Bluetooth not supported")
            return false
        }
        
        if (!bluetoothAdapter.isEnabled) {
            Log.e(TAG, "Bluetooth not enabled")
            return false
        }
        
        // 检查权限
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        } else {
            listOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
        
        return permissions.all {
            ActivityCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
    
    /**
     * 开始扫描BLE设备
     * 过滤EY_/LQMT开头且Service UUID为0xAAA0的设备
     */
    fun startScan(callback: ScanResultCallback) {
        if (!checkPermissions()) {
            callback.onError(BLEError.PERMISSION_DENIED)
            return
        }
        
        stopScan()
        
        val scanner = bluetoothLeScanner
        if (scanner == null) {
            callback.onError(BLEError.BLUETOOTH_NOT_AVAILABLE)
            return
        }
        
        // 配置扫描过滤器
        val filters = listOf(
            ScanFilter.Builder()
                .setServiceUuid(ParcelUuid(UUID.fromString(Protocol.SERVICE_UUID)))
                .build()
        )
        
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        
        scanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device
                val deviceName = if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                ) {
                    ""
                } else {
                    try {
                        device.name ?: ""
                    } catch (_: SecurityException) {
                        ""
                    }
                }
                
                // 过滤设备名称
                if (Protocol.DEVICE_NAME_PREFIXES.any { deviceName.startsWith(it) }) {
                    Log.d(TAG, "Found device: $deviceName (${device.address})")
                    callback.onDeviceFound(device, result.rssi)
                }
            }
            
            override fun onScanFailed(errorCode: Int) {
                Log.e(TAG, "Scan failed with error: $errorCode")
                callback.onError(BLEError.SCAN_FAILED)
            }
        }
        
        try {
            scanner.startScan(filters, settings, scanCallback)
            Log.d(TAG, "BLE scan started")
            
            // 设置扫描超时
            scanJob = scope.launch {
                delay(SCAN_TIMEOUT_MS)
                stopScan()
                callback.onScanTimeout()
            }
            
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception during scan", e)
            callback.onError(BLEError.PERMISSION_DENIED)
        }
    }
    
    /**
     * 停止扫描
     */
    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        
        scanCallback?.let { callback ->
            try {
                bluetoothLeScanner?.stopScan(callback)
                Log.d(TAG, "BLE scan stopped")
            } catch (e: SecurityException) {
                Log.e(TAG, "Security exception stopping scan", e)
            }
        }
        scanCallback = null
    }
    
    /**
     * 连接到BLE设备
     */
    fun connect(device: BluetoothDevice, callback: ConnectionCallback) {
        if (!checkPermissions()) {
            callback.onError(BLEError.PERMISSION_DENIED)
            return
        }
        
        disconnect()
        
        val gattCallback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        Log.d(TAG, "Connected to GATT server")
                        bluetoothGatt = gatt
                        
                        // 发现服务
                        try {
                            gatt.discoverServices()
                        } catch (e: SecurityException) {
                            callback.onError(BLEError.PERMISSION_DENIED)
                        }
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        Log.d(TAG, "Disconnected from GATT server")
                        callback.onDisconnected()
                        bluetoothGatt = null
                    }
                }
            }
            
            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    Log.d(TAG, "Services discovered")
                    callback.onConnected(gatt)
                } else {
                    Log.e(TAG, "Service discovery failed: $status")
                    callback.onError(BLEError.SERVICE_DISCOVERY_FAILED)
                }
            }
            
            // Android 13以下的回调
            @Deprecated("Deprecated in Android 13")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        @Suppress("DEPRECATION")
                        callback.onCharacteristicRead(characteristic.uuid, characteristic.value)
                    } else {
                        callback.onError(BLEError.READ_FAILED)
                    }
                }
            }
            
            // Android 13+ 的新回调
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    callback.onCharacteristicRead(characteristic.uuid, value)
                } else {
                    callback.onError(BLEError.READ_FAILED)
                }
            }
            
            // Android 13以下的回调
            @Deprecated("Deprecated in Android 13")
            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        callback.onCharacteristicWritten(characteristic.uuid)
                    } else {
                        callback.onError(BLEError.WRITE_FAILED)
                    }
                }
            }
        }
        
        try {
            bluetoothGatt = device.connectGatt(context, false, gattCallback)
            Log.d(TAG, "Connecting to ${device.address}")
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception during connect", e)
            callback.onError(BLEError.PERMISSION_DENIED)
        }
    }
    
    /**
     * 断开连接
     */
    fun disconnect() {
        try {
            bluetoothGatt?.disconnect()
            bluetoothGatt?.close()
            bluetoothGatt = null
            Log.d(TAG, "Disconnected")
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception during disconnect", e)
        }
    }
    
    /**
     * 读取Characteristic
     * 
     * 注意：Android 13+ 使用新的API，旧API已废弃
     */
    fun readCharacteristic(uuid: UUID, callback: ReadCallback) {
        val gatt = bluetoothGatt
        if (gatt == null) {
            callback.onError(BLEError.NOT_CONNECTED)
            return
        }
        
        val service = gatt.getService(UUID.fromString(Protocol.SERVICE_UUID))
        if (service == null) {
            callback.onError(BLEError.SERVICE_NOT_FOUND)
            return
        }
        
        val characteristic = service.getCharacteristic(uuid)
        if (characteristic == null) {
            callback.onError(BLEError.CHARACTERISTIC_NOT_FOUND)
            return
        }
        
        try {
            // 使用旧API（Android 13以下）
            // 新API在Android 13+中通过BluetoothGattCallback.onCharacteristicRead处理
            @Suppress("DEPRECATION")
            if (!gatt.readCharacteristic(characteristic)) {
                callback.onError(BLEError.READ_FAILED)
            }
        } catch (e: SecurityException) {
            callback.onError(BLEError.PERMISSION_DENIED)
        }
    }
    
    /**
     * 写入Characteristic
     * 
     * 注意：Android 13+ 使用新的API，旧API已废弃
     */
    fun writeCharacteristic(uuid: UUID, data: ByteArray, callback: WriteCallback) {
        val gatt = bluetoothGatt
        if (gatt == null) {
            callback.onError(BLEError.NOT_CONNECTED)
            return
        }
        
        val service = gatt.getService(UUID.fromString(Protocol.SERVICE_UUID))
        if (service == null) {
            callback.onError(BLEError.SERVICE_NOT_FOUND)
            return
        }
        
        val characteristic = service.getCharacteristic(uuid)
        if (characteristic == null) {
            callback.onError(BLEError.CHARACTERISTIC_NOT_FOUND)
            return
        }
        
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Android 13+: 使用新API
                val result = gatt.writeCharacteristic(
                    characteristic,
                    data,
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                )
                if (result != BluetoothGatt.GATT_SUCCESS) {
                    callback.onError(BLEError.WRITE_FAILED)
                }
            } else {
                // Android 13以下: 使用旧API
                @Suppress("DEPRECATION")
                characteristic.value = data
                @Suppress("DEPRECATION")
                if (!gatt.writeCharacteristic(characteristic)) {
                    callback.onError(BLEError.WRITE_FAILED)
                }
            }
        } catch (e: SecurityException) {
            callback.onError(BLEError.PERMISSION_DENIED)
        }
    }
    
    /**
     * 释放资源
     */
    fun release() {
        stopScan()
        disconnect()
        scope.cancel()
    }
}

/**
 * 扫描结果回调
 */
interface ScanResultCallback {
    fun onDeviceFound(device: BluetoothDevice, rssi: Int)
    fun onScanTimeout()
    fun onError(error: BLEError)
}

/**
 * 连接回调
 */
interface ConnectionCallback {
    fun onConnected(gatt: BluetoothGatt)
    fun onDisconnected()
    fun onCharacteristicRead(uuid: UUID, data: ByteArray)
    fun onCharacteristicWritten(uuid: UUID)
    fun onError(error: BLEError)
}

/**
 * 读取回调
 */
interface ReadCallback {
    fun onSuccess(data: ByteArray)
    fun onError(error: BLEError)
}

/**
 * 写入回调
 */
interface WriteCallback {
    fun onSuccess()
    fun onError(error: BLEError)
}

/**
 * BLE错误类型
 */
enum class BLEError {
    BLUETOOTH_NOT_AVAILABLE,
    PERMISSION_DENIED,
    SCAN_FAILED,
    NOT_CONNECTED,
    SERVICE_NOT_FOUND,
    SERVICE_DISCOVERY_FAILED,
    CHARACTERISTIC_NOT_FOUND,
    READ_FAILED,
    WRITE_FAILED
}
