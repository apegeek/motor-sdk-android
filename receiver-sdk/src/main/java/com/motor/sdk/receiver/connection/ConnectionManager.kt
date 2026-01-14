package com.motor.sdk.receiver.connection

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.util.Log
import com.motor.sdk.receiver.ble.BLEPeripheralError
import com.motor.sdk.receiver.ble.BLEPeripheralManager
import com.motor.sdk.receiver.ble.GattServerCallback
import com.motor.sdk.receiver.model.ConnectionState
import com.motor.sdk.receiver.network.CommandChannel
import com.motor.sdk.receiver.network.CommandChannelCallback
import com.motor.sdk.receiver.network.CommandChannelError
import com.motor.sdk.receiver.network.VideoChannel
import com.motor.sdk.receiver.network.VideoChannelCallback
import com.motor.sdk.receiver.network.VideoChannelError
import com.motor.sdk.receiver.protocol.Protocol
import com.motor.sdk.receiver.wifi.WiFiClientError
import com.motor.sdk.receiver.wifi.WiFiClientManager
import com.motor.sdk.receiver.wifi.WiFiConnectCallback
import kotlinx.coroutines.*
import java.util.UUID

/**
 * 连接管理器（Receiver端）
 * 负责管理连接状态和服务端Socket
 */
class ConnectionManager(private val context: Context) {
    
    companion object {
        private const val TAG = "ConnectionManager"
    }
    
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    private val bleManager = BLEPeripheralManager(context)
    private val wifiManager = WiFiClientManager(context)
    private val commandChannel = CommandChannel()
    private val videoChannel = VideoChannel()
    
    private var connectionState = ConnectionState.DISCONNECTED
    private var callback: ConnectionStateCallback? = null

    private var commandServerStarted = false
    private var videoServerStarted = false
    private var commandClientConnected = false
    private var videoClientConnected = false
    
    // 连接参数
    private var receivedSsid: String? = null
    private var receivedPassword: String? = null
    private var localIpAddress: String? = null
    
    /**
     * 启动服务器
     */
    fun startServer(deviceName: String, callback: ConnectionStateCallback) {
        this.callback = callback
        
        Log.d(TAG, "Starting server...")

        commandServerStarted = false
        videoServerStarted = false
        commandClientConnected = false
        videoClientConnected = false
        
        // 启动BLE广播
        startBleAdvertising(deviceName)
    }
    
    /**
     * 启动BLE广播
     */
    private fun startBleAdvertising(deviceName: String) {
        updateState(ConnectionState.BLE_ADVERTISING)
        
        bleManager.startAdvertising(deviceName, object : GattServerCallback {
            override fun onAdvertisingStarted() {
                Log.d(TAG, "BLE advertising started")
                callback?.onBleAdvertisingStarted()
            }
            
            override fun onDeviceConnected(device: BluetoothDevice) {
                Log.d(TAG, "BLE device connected: ${device.address}")
                updateState(ConnectionState.BLE_CONNECTED)
                callback?.onBleDeviceConnected(device)
            }
            
            override fun onDeviceDisconnected(device: BluetoothDevice) {
                Log.d(TAG, "BLE device disconnected: ${device.address}")
                handleDisconnection()
            }
            
            override fun onCharacteristicRead(uuid: UUID, data: ByteArray) {
                Log.d(TAG, "Characteristic read: $uuid")
            }
            
            override fun onCharacteristicWritten(uuid: UUID, data: ByteArray) {
                Log.d(TAG, "Characteristic written: $uuid")
                handleCharacteristicWrite(uuid, data)
            }
            
            override fun onError(error: BLEPeripheralError) {
                Log.e(TAG, "BLE error: $error")
                callback?.onError(ConnectionError.BLE_ERROR)
            }
        })
    }
    
    /**
     * 处理Characteristic写入
     */
    private fun handleCharacteristicWrite(uuid: UUID, data: ByteArray) {
        when (uuid.toString().uppercase()) {
            Protocol.CHAR_SSID.uppercase() -> {
                receivedSsid = String(data, Charsets.UTF_8)
                Log.d(TAG, "Received SSID: $receivedSsid")
                callback?.onSsidReceived(receivedSsid!!)
            }
            
            Protocol.CHAR_PASSWORD.uppercase() -> {
                receivedPassword = String(data, Charsets.UTF_8)
                Log.d(TAG, "Received password")
                callback?.onPasswordReceived()
            }
            
            Protocol.CHAR_COMMAND.uppercase() -> {
                val command = String(data, Charsets.UTF_8)
                Log.d(TAG, "Received command: $command")
                
                if (command == Protocol.CMD_CONNECT_HOTSPOT) {
                    // 收到连接指令，开始连接WiFi
                    connectToWiFi()
                }
            }
            
            Protocol.CHAR_AUTH.uppercase() -> {
                Log.d(TAG, "Received auth data: ${data.size} bytes")
                // 处理鉴权数据
            }
        }
    }
    
    /**
     * 连接到WiFi热点
     */
    private fun connectToWiFi() {
        val ssid = receivedSsid
        val password = receivedPassword
        
        if (ssid == null || password == null) {
            Log.e(TAG, "SSID or password not received")
            callback?.onError(ConnectionError.WIFI_CREDENTIALS_MISSING)
            return
        }
        
        updateState(ConnectionState.WIFI_CONNECTING)
        
        wifiManager.connect(ssid, password, object : WiFiConnectCallback {
            override fun onConnected(ipAddress: String) {
                Log.d(TAG, "WiFi connected, IP: $ipAddress")
                localIpAddress = ipAddress
                
                updateState(ConnectionState.WIFI_CONNECTED)
                callback?.onWiFiConnected(ipAddress)
                
                // 将IP地址写入Characteristic 0xAAA1
                writeIpAddressToCharacteristic(ipAddress)
                
                // 启动TCP服务器
                startTcpServers()
            }
            
            override fun onDisconnected() {
                Log.d(TAG, "WiFi disconnected")
                handleDisconnection()
            }
            
            override fun onError(error: WiFiClientError) {
                Log.e(TAG, "WiFi error: $error")
                callback?.onError(ConnectionError.WIFI_CONNECTION_FAILED)
            }
        })
    }
    
    /**
     * 将IP地址写入Characteristic
     */
    private fun writeIpAddressToCharacteristic(ipAddress: String) {
        val ipBytes = ipAddress.toByteArray(Charsets.UTF_8)
        bleManager.updateCharacteristic(
            UUID.fromString(Protocol.CHAR_IP_ADDRESS),
            ipBytes
        )
        Log.d(TAG, "IP address written to characteristic: $ipAddress")
    }
    
    /**
     * 启动TCP服务器
     */
    private fun startTcpServers() {
        updateState(ConnectionState.TCP_STARTING)
        
        // 启动指令通道
        commandChannel.startServer(Protocol.PORT_COMMAND, object : CommandChannelCallback {
            override fun onServerStarted() {
                Log.d(TAG, "Command server started")
                commandServerStarted = true
                updateTcpStartedIfReady()
            }
            
            override fun onClientConnected() {
                Log.d(TAG, "Command client connected")
                commandClientConnected = true
                updateConnectedState()
                callback?.onTcpConnected()
            }
            
            override fun onClientDisconnected() {
                Log.d(TAG, "Command client disconnected")
                commandClientConnected = false
                handleDisconnection()
            }
            
            override fun onCommandReceived(json: String) {
                callback?.onCommandReceived(json)
            }
            
            override fun onHeartbeatReceived() {
                // 心跳接收
            }
            
            override fun onHeartbeatTimeout() {
                Log.w(TAG, "Heartbeat timeout")
                handleDisconnection()
            }
            
            override fun onError(error: CommandChannelError) {
                Log.e(TAG, "Command channel error: $error")
                callback?.onError(ConnectionError.TCP_ERROR)
            }
        })
        
        // 启动视频通道
        videoChannel.startServer(Protocol.PORT_VIDEO, object : VideoChannelCallback {
            override fun onServerStarted() {
                Log.d(TAG, "Video server started")
                videoServerStarted = true
                updateTcpStartedIfReady()
            }
            
            override fun onClientConnected() {
                Log.d(TAG, "Video client connected")
                videoClientConnected = true
                updateConnectedState()
            }
            
            override fun onClientDisconnected() {
                Log.d(TAG, "Video client disconnected")
                videoClientConnected = false
                updateConnectedState()
            }
            
            override fun onVideoFrameReceived(nalu: ByteArray, timestamp: Long, type: Byte) {
                callback?.onVideoFrameReceived(nalu, timestamp, type)
            }
            
            override fun onError(error: VideoChannelError) {
                Log.e(TAG, "Video channel error: $error")
                callback?.onError(ConnectionError.TCP_ERROR)
            }
        })
    }
    
    /**
     * 发送数据
     */
    fun sendCommand(packet: ByteArray) {
        commandChannel.send(packet)
    }
    
    fun getCommandChannel(): CommandChannel {
        return commandChannel
    }
    
    /**
     * 获取连接状态
     */
    fun getConnectionState(): ConnectionState {
        return connectionState
    }
    
    /**
     * 更新连接状态
     */
    private fun updateState(newState: ConnectionState) {
        val oldState = connectionState
        connectionState = newState
        
        Log.d(TAG, "State changed: $oldState -> $newState")
        callback?.onStateChanged(newState)
    }
    
    /**
     * 处理断开连接
     */
    private fun handleDisconnection() {
        commandServerStarted = false
        videoServerStarted = false
        commandClientConnected = false
        videoClientConnected = false

        updateState(ConnectionState.DISCONNECTED)
        callback?.onDisconnected()
        
        // 清理资源
        cleanup()
    }
    
    /**
     * 停止服务器
     */
    fun stopServer() {
        Log.d(TAG, "Stopping server...")
        
        updateState(ConnectionState.DISCONNECTED)
        cleanup()
        
        callback?.onServerStopped()
    }
    
    /**
     * 清理资源
     */
    private fun cleanup() {
        // 关闭TCP通道
        commandChannel.close()
        videoChannel.close()
        
        // 断开WiFi
        wifiManager.disconnect()
        
        // 停止BLE广播
        bleManager.stopAdvertising()
        
        // 清空连接参数
        receivedSsid = null
        receivedPassword = null
        localIpAddress = null

        commandServerStarted = false
        videoServerStarted = false
        commandClientConnected = false
        videoClientConnected = false
        
        Log.d(TAG, "Resources cleaned up")
    }
    
    /**
     * 释放资源
     */
    fun release() {
        stopServer()
        bleManager.release()
        scope.cancel()
        
        Log.d(TAG, "Connection manager released")
    }

    private fun updateTcpStartedIfReady() {
        if (commandServerStarted && videoServerStarted) {
            updateState(ConnectionState.TCP_STARTED)
            updateConnectedState()
        }
    }

    private fun updateConnectedState() {
        val newState = when {
            commandClientConnected && videoClientConnected -> ConnectionState.RECEIVING_STREAM
            commandClientConnected -> ConnectionState.CLIENT_CONNECTED
            commandServerStarted && videoServerStarted -> ConnectionState.TCP_STARTED
            else -> null
        }

        if (newState != null && newState != connectionState) {
            updateState(newState)
        }
    }
}

/**
 * 连接状态回调
 */
interface ConnectionStateCallback {
    fun onBleAdvertisingStarted()
    fun onBleDeviceConnected(device: BluetoothDevice)
    fun onSsidReceived(ssid: String)
    fun onPasswordReceived()
    fun onWiFiConnected(ipAddress: String)
    fun onTcpConnected()
    fun onCommandReceived(json: String)
    fun onVideoFrameReceived(nalu: ByteArray, timestamp: Long, type: Byte)
    fun onStateChanged(state: ConnectionState)
    fun onDisconnected()
    fun onServerStopped()
    fun onError(error: ConnectionError)
}

/**
 * 连接错误类型
 */
enum class ConnectionError {
    BLE_ERROR,
    WIFI_CREDENTIALS_MISSING,
    WIFI_CONNECTION_FAILED,
    TCP_ERROR
}
