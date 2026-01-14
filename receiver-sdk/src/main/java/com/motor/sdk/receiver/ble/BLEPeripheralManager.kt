package com.motor.sdk.receiver.ble

import android.Manifest
import android.bluetooth.*
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import androidx.core.app.ActivityCompat
import com.motor.sdk.receiver.protocol.Protocol
import java.util.UUID

/**
 * BLE外设管理器
 * 负责BLE GATT Server的实现
 */
class BLEPeripheralManager(private val context: Context) {
    
    companion object {
        private const val TAG = "BLEPeripheralManager"
    }
    
    private val bluetoothManager: BluetoothManager = 
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager.adapter
    
    private var bluetoothLeAdvertiser: BluetoothLeAdvertiser? = bluetoothAdapter?.bluetoothLeAdvertiser
    
    private var bluetoothGattServer: BluetoothGattServer? = null
    
    private var advertiseCallback: AdvertiseCallback? = null
    
    private var gattCallback: GattServerCallback? = null
    
    // Characteristic数据存储
    private val characteristicData = mutableMapOf<UUID, ByteArray>()
    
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
        
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            listOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN
            )
        }
        
        return permissions.all {
            ActivityCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
    
    /**
     * 开始BLE广播
     */
    fun startAdvertising(deviceName: String, callback: GattServerCallback) {
        if (!checkPermissions()) {
            callback.onError(BLEPeripheralError.PERMISSION_DENIED)
            return
        }
        
        this.gattCallback = callback
        
        // 设置设备名称
        try {
            bluetoothAdapter?.name = deviceName
        } catch (e: SecurityException) {
            Log.e(TAG, "Failed to set device name", e)
        }
        
        // 创建GATT Server
        createGattServer()
        
        // 开始广播
        val advertiser = bluetoothLeAdvertiser
        if (advertiser == null) {
            callback.onError(BLEPeripheralError.ADVERTISE_FAILED)
            return
        }
        
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setConnectable(true)
            .setTimeout(0)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .build()
        
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .addServiceUuid(ParcelUuid(UUID.fromString(Protocol.SERVICE_UUID)))
            .build()
        
        advertiseCallback = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
                Log.d(TAG, "Advertising started successfully")
                callback.onAdvertisingStarted()
            }
            
            override fun onStartFailure(errorCode: Int) {
                Log.e(TAG, "Advertising failed: $errorCode")
                callback.onError(BLEPeripheralError.ADVERTISE_FAILED)
            }
        }
        
        try {
            advertiser.startAdvertising(settings, data, advertiseCallback)
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception during advertising", e)
            callback.onError(BLEPeripheralError.PERMISSION_DENIED)
        }
    }
    
    /**
     * 停止BLE广播
     */
    fun stopAdvertising() {
        try {
            advertiseCallback?.let { callback ->
                bluetoothLeAdvertiser?.stopAdvertising(callback)
            }
            advertiseCallback = null
            Log.d(TAG, "Advertising stopped")
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception stopping advertising", e)
        }
    }
    
    /**
     * 创建GATT Server
     */
    private fun createGattServer() {
        val gattServerCallback = object : BluetoothGattServerCallback() {
            override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        Log.d(TAG, "Device connected: ${device.address}")
                        gattCallback?.onDeviceConnected(device)
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        Log.d(TAG, "Device disconnected: ${device.address}")
                        gattCallback?.onDeviceDisconnected(device)
                    }
                }
            }
            
            override fun onCharacteristicReadRequest(
                device: BluetoothDevice,
                requestId: Int,
                offset: Int,
                characteristic: BluetoothGattCharacteristic
            ) {
                Log.d(TAG, "Read request for ${characteristic.uuid}")
                
                val data = characteristicData[characteristic.uuid] ?: ByteArray(0)
                
                try {
                    bluetoothGattServer?.sendResponse(
                        device,
                        requestId,
                        BluetoothGatt.GATT_SUCCESS,
                        offset,
                        data
                    )
                    
                    gattCallback?.onCharacteristicRead(characteristic.uuid, data)
                } catch (e: SecurityException) {
                    Log.e(TAG, "Security exception sending response", e)
                }
            }
            
            override fun onCharacteristicWriteRequest(
                device: BluetoothDevice,
                requestId: Int,
                characteristic: BluetoothGattCharacteristic,
                preparedWrite: Boolean,
                responseNeeded: Boolean,
                offset: Int,
                value: ByteArray
            ) {
                Log.d(TAG, "Write request for ${characteristic.uuid}: ${value.size} bytes")
                
                // 存储数据
                characteristicData[characteristic.uuid] = value
                
                if (responseNeeded) {
                    try {
                        bluetoothGattServer?.sendResponse(
                            device,
                            requestId,
                            BluetoothGatt.GATT_SUCCESS,
                            offset,
                            value
                        )
                    } catch (e: SecurityException) {
                        Log.e(TAG, "Security exception sending response", e)
                    }
                }
                
                gattCallback?.onCharacteristicWritten(characteristic.uuid, value)
            }
        }
        
        try {
            bluetoothGattServer = bluetoothManager.openGattServer(context, gattServerCallback)
            
            // 创建Service
            val service = BluetoothGattService(
                UUID.fromString(Protocol.SERVICE_UUID),
                BluetoothGattService.SERVICE_TYPE_PRIMARY
            )
            
            // 添加Characteristics
            service.addCharacteristic(createCharacteristic(
                Protocol.CHAR_IP_ADDRESS,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ
            ))
            
            service.addCharacteristic(createCharacteristic(
                Protocol.CHAR_SSID,
                BluetoothGattCharacteristic.PROPERTY_WRITE,
                BluetoothGattCharacteristic.PERMISSION_WRITE
            ))
            
            service.addCharacteristic(createCharacteristic(
                Protocol.CHAR_PASSWORD,
                BluetoothGattCharacteristic.PROPERTY_WRITE,
                BluetoothGattCharacteristic.PERMISSION_WRITE
            ))
            
            service.addCharacteristic(createCharacteristic(
                Protocol.CHAR_COMMAND,
                BluetoothGattCharacteristic.PROPERTY_WRITE,
                BluetoothGattCharacteristic.PERMISSION_WRITE
            ))
            
            service.addCharacteristic(createCharacteristic(
                Protocol.CHAR_AUTH,
                BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_WRITE,
                BluetoothGattCharacteristic.PERMISSION_READ or BluetoothGattCharacteristic.PERMISSION_WRITE
            ))
            
            bluetoothGattServer?.addService(service)
            
            Log.d(TAG, "GATT Server created")
            
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception creating GATT server", e)
            gattCallback?.onError(BLEPeripheralError.PERMISSION_DENIED)
        }
    }
    
    /**
     * 创建Characteristic
     */
    private fun createCharacteristic(
        uuidString: String,
        properties: Int,
        permissions: Int
    ): BluetoothGattCharacteristic {
        return BluetoothGattCharacteristic(
            UUID.fromString(uuidString),
            properties,
            permissions
        )
    }
    
    /**
     * 更新Characteristic值
     */
    fun updateCharacteristic(uuid: UUID, value: ByteArray) {
        characteristicData[uuid] = value
        Log.d(TAG, "Characteristic updated: $uuid")
    }
    
    /**
     * 释放资源
     */
    fun release() {
        stopAdvertising()
        
        try {
            bluetoothGattServer?.close()
            bluetoothGattServer = null
            Log.d(TAG, "GATT Server released")
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception releasing GATT server", e)
        }
    }
}

/**
 * GATT Server回调接口
 */
interface GattServerCallback {
    fun onAdvertisingStarted()
    fun onDeviceConnected(device: BluetoothDevice)
    fun onDeviceDisconnected(device: BluetoothDevice)
    fun onCharacteristicRead(uuid: UUID, data: ByteArray)
    fun onCharacteristicWritten(uuid: UUID, data: ByteArray)
    fun onError(error: BLEPeripheralError)
}

/**
 * BLE外设错误类型
 */
enum class BLEPeripheralError {
    PERMISSION_DENIED,
    ADVERTISE_FAILED,
    GATT_SERVER_FAILED
}
