package com.motor.sdk.sender.connection

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.content.Context
import android.net.Network
import android.util.Log
import com.motor.sdk.sender.ble.*
import com.motor.sdk.sender.model.ConnectionState
import com.motor.sdk.sender.model.HotspotInfo
import com.motor.sdk.sender.protocol.Protocol
import com.motor.sdk.sender.wifi.HotspotCallback
import com.motor.sdk.sender.wifi.WiFiError
import com.motor.sdk.sender.wifi.WiFiHotspotManager
import kotlinx.coroutines.*
import java.util.UUID

/**
 * 连接管理器
 * 负责管理整个连接流程和状态
 */
class ConnectionManager(private val context: Context) {
    
    companion object {
        private const val TAG = "ConnectionManager"
    }
    
    private val bleManager = BLEClientManager(context)
    private val wifiManager = WiFiHotspotManager(context)
    
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    private var currentState: ConnectionState = ConnectionState.DISCONNECTED
    private var stateCallback: ConnectionStateCallback? = null
    
    private var connectedGatt: BluetoothGatt? = null
    private var retryCount = 0
    private var connectedIp: String? = null
    private var connectedDeviceId: String? = null
    
    private val commandChannel = com.motor.sdk.sender.network.CommandChannel()

    /**
     * 获取已连接设备的ID
     */
    fun getConnectedDeviceId(): String? {
        return connectedDeviceId
    }
    
    /**
     * 获取已连接设备的IP地址
     */
    fun getConnectedIp(): String? {
        return connectedIp
    }
    
    /**
     * 获取本地IP地址
     */
    fun getLocalIp(): String? {
        return commandChannel.getLocalAddress()
    }

    fun getConnectedNetwork(): Network? {
        return wifiManager.getConnectedNetwork()
    }
    
    /**
     * 开始连接流程
     */
    fun startConnection(callback: ConnectionStateCallback) {
        this.stateCallback = callback
        updateState(ConnectionState.BLE_SCANNING)
        
        // 开始BLE扫描
        bleManager.startScan(object : ScanResultCallback {
            override fun onDeviceFound(device: BluetoothDevice, rssi: Int) {
                Log.d(TAG, "Device found, rssi=$rssi")
                callback.onDeviceFound(device, rssi)
            }
            
            override fun onScanTimeout() {
                Log.w(TAG, "Scan timeout")
                callback.onError(ConnectionError.SCAN_TIMEOUT)
                updateState(ConnectionState.DISCONNECTED)
            }
            
            override fun onError(error: BLEError) {
                Log.e(TAG, "Scan error: $error")
                callback.onError(ConnectionError.BLE_ERROR)
                updateState(ConnectionState.DISCONNECTED)
            }
        })
    }
    
    /**
     * 连接到指定设备
     */
    fun connectToDevice(device: BluetoothDevice) {
        bleManager.stopScan()
        
        bleManager.connect(device, object : ConnectionCallback {
            override fun onConnected(gatt: BluetoothGatt) {
                Log.d(TAG, "BLE connected")
                connectedGatt = gatt
                updateState(ConnectionState.BLE_CONNECTED)
                
                // 读取设备信息
                readDeviceInfo()
            }
            
            override fun onDisconnected() {
                Log.d(TAG, "BLE disconnected")
                updateState(ConnectionState.DISCONNECTED)
                stateCallback?.onDisconnected()
            }
            
            override fun onCharacteristicRead(uuid: UUID, data: ByteArray) {
                handleCharacteristicRead(uuid, data)
            }
            
            override fun onCharacteristicWritten(uuid: UUID) {
                handleCharacteristicWritten(uuid)
            }
            
            override fun onError(error: BLEError) {
                Log.e(TAG, "Connection error: $error")
                stateCallback?.onError(ConnectionError.BLE_ERROR)
                
                // 重试逻辑
                if (retryCount < Protocol.CONNECTION_RETRY_MAX) {
                    retryCount++
                    scope.launch {
                        delay(Protocol.CONNECTION_RETRY_DELAY_MS)
                        connectToDevice(device)
                    }
                } else {
                    updateState(ConnectionState.DISCONNECTED)
                }
            }
        })
    }
    
    /**
     * 读取设备信息
     */
    private fun readDeviceInfo() {
        bleManager.readCharacteristic(
            UUID.fromString(Protocol.CHAR_AUTH),
            object : ReadCallback {
                override fun onSuccess(data: ByteArray) {
                    Log.d(TAG, "Device info read: ${data.size} bytes")
                    // 写入手机类型
                    writePhoneType()
                }
                
                override fun onError(error: BLEError) {
                    Log.e(TAG, "Failed to read device info: $error")
                    stateCallback?.onError(ConnectionError.BLE_ERROR)
                }
            }
        )
    }
    
    /**
     * 写入手机类型
     */
    private fun writePhoneType() {
        bleManager.writeCharacteristic(
            UUID.fromString(Protocol.CHAR_AUTH),
            byteArrayOf(Protocol.PHONE_TYPE_ANDROID),
            object : WriteCallback {
                override fun onSuccess() {
                    Log.d(TAG, "Phone type written")
                    // 创建热点
                    createHotspot()
                }
                
                override fun onError(error: BLEError) {
                    Log.e(TAG, "Failed to write phone type: $error")
                    stateCallback?.onError(ConnectionError.BLE_ERROR)
                }
            }
        )
    }
    
    /**
     * 创建热点
     */
    private fun createHotspot() {
        updateState(ConnectionState.WIFI_CONNECTING)
        
        wifiManager.createHotspot(object : HotspotCallback {
            override fun onHotspotCreated(info: HotspotInfo) {
                Log.d(TAG, "Hotspot created: ${info.ssid}")
                // 发送热点信息到仪表
                sendHotspotInfo(info)
            }
            
            override fun onHotspotStopped() {
                Log.d(TAG, "Hotspot stopped")
            }
            
            override fun onError(error: WiFiError) {
                Log.e(TAG, "Hotspot error: $error")
                stateCallback?.onError(ConnectionError.WIFI_ERROR)
                updateState(ConnectionState.BLE_CONNECTED)
            }
        })
    }
    
    /**
     * 发送热点信息到仪表
     */
    private fun sendHotspotInfo(info: HotspotInfo) {
        // 写入SSID
        bleManager.writeCharacteristic(
            UUID.fromString(Protocol.CHAR_SSID),
            info.ssid.toByteArray(Charsets.UTF_8),
            object : WriteCallback {
                override fun onSuccess() {
                    Log.d(TAG, "SSID written")
                    // 写入密码
                    writePassword(info.password)
                }
                
                override fun onError(error: BLEError) {
                    Log.e(TAG, "Failed to write SSID: $error")
                    stateCallback?.onError(ConnectionError.BLE_ERROR)
                }
            }
        )
    }
    
    /**
     * 写入密码
     */
    private fun writePassword(password: String) {
        bleManager.writeCharacteristic(
            UUID.fromString(Protocol.CHAR_PASSWORD),
            password.toByteArray(Charsets.UTF_8),
            object : WriteCallback {
                override fun onSuccess() {
                    Log.d(TAG, "Password written")
                    // 发送连接指令
                    sendConnectCommand()
                }
                
                override fun onError(error: BLEError) {
                    Log.e(TAG, "Failed to write password: $error")
                    stateCallback?.onError(ConnectionError.BLE_ERROR)
                }
            }
        )
    }
    
    /**
     * 发送连接指令
     */
    private fun sendConnectCommand() {
        bleManager.writeCharacteristic(
            UUID.fromString(Protocol.CHAR_CONNECT_CMD),
            Protocol.CMD_CONNECT_HOTSPOT.toByteArray(Charsets.UTF_8),
            object : WriteCallback {
                override fun onSuccess() {
                    Log.d(TAG, "Connect command sent")
                    // 开始轮询IP地址
                    startIPPolling()
                }
                
                override fun onError(error: BLEError) {
                    Log.e(TAG, "Failed to send connect command: $error")
                    stateCallback?.onError(ConnectionError.BLE_ERROR)
                }
            }
        )
    }
    
    /**
     * 开始轮询IP地址
     */
    private fun startIPPolling() {
        var pollCount = 0
        val maxPolls = (Protocol.IP_POLL_TIMEOUT_MS / Protocol.IP_POLL_INTERVAL_MS).toInt()
        
        scope.launch {
            while (pollCount < maxPolls) {
                delay(Protocol.IP_POLL_INTERVAL_MS)
                
                bleManager.readCharacteristic(
                    UUID.fromString(Protocol.CHAR_IP_ADDRESS),
                    object : ReadCallback {
                        override fun onSuccess(data: ByteArray) {
                            val ip = String(data, Charsets.UTF_8).trim()
                            Log.d(TAG, "IP read: $ip")
                            
                            if (ip != Protocol.INVALID_IP && ip.isNotEmpty()) {
                                // 获得有效IP
                                connectedIp = ip
                                updateState(ConnectionState.WIFI_CONNECTED)
                                stateCallback?.onIPAddressObtained(ip)
                                cancel() // 停止轮询
                            }
                        }
                        
                        override fun onError(error: BLEError) {
                            Log.e(TAG, "Failed to read IP: $error")
                        }
                    }
                )
                
                pollCount++
            }
            
            if (pollCount >= maxPolls) {
                Log.e(TAG, "IP polling timeout")
                stateCallback?.onError(ConnectionError.IP_POLL_TIMEOUT)
            }
        }
    }
    
    /**
     * 处理Characteristic读取
     */
    private fun handleCharacteristicRead(uuid: UUID, data: ByteArray) {
        // 由回调处理
    }
    
    /**
     * 处理Characteristic写入
     */
    private fun handleCharacteristicWritten(uuid: UUID) {
        // 由回调处理
    }
    
    /**
     * 断开连接
     */
    fun disconnect() {
        connectedIp = null
        bleManager.disconnect()
        wifiManager.disconnectFromNetwork()
        wifiManager.stopHotspot()
        updateState(ConnectionState.DISCONNECTED)
        stateCallback?.onDisconnected()
    }
    
    /**
     * 获取当前状态
     */
    fun getConnectionState(): ConnectionState {
        return currentState
    }
    
    /**
     * 更新状态
     */
    private fun updateState(newState: ConnectionState) {
        currentState = newState
        stateCallback?.onStateChanged(newState)
    }
    
    /**
     * 使用设备信息直接连接（跳过BLE，可能需要先连接WiFi）
     * 适用于通过二维码扫描获取设备信息的场景
     */
    fun connectWithDeviceInfo(
        deviceInfo: com.motor.sdk.sender.model.DeviceInfo,
        callback: ConnectionStateCallback
    ) {
        this.stateCallback = callback
        
        Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.d(TAG, "开始设备连接流程")
        Log.d(TAG, "  设备ID: ${deviceInfo.deviceId}")
        Log.d(TAG, "  设备名称: ${deviceInfo.deviceName ?: "未知"}")
        Log.d(TAG, "  目标IP: ${deviceInfo.ip}")
        if (deviceInfo.hasWiFiInfo()) {
            Log.d(TAG, "  WiFi SSID: ${deviceInfo.ssid}")
            Log.d(TAG, "  WiFi密码: ${deviceInfo.password}")
        }
        Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        
        // 检查是否需要先连接WiFi
        if (deviceInfo.hasWiFiInfo()) {
            Log.d(TAG, "检测到WiFi信息，需要先连接到设备热点")
            connectToDeviceWiFi(deviceInfo, callback)
        } else {
            Log.d(TAG, "无WiFi信息，直接尝试TCP连接")
            attemptTCPConnection(deviceInfo, callback)
        }
    }
    
    /**
     * 连接到设备WiFi热点
     */
    private fun connectToDeviceWiFi(
        deviceInfo: com.motor.sdk.sender.model.DeviceInfo,
        callback: ConnectionStateCallback
    ) {
        // Check if already connected to the target WiFi
        val currentNetwork = wifiManager.getConnectedNetwork()
        // Note: checking SSID might require location permission and additional logic, 
        // but if we have a network handle that has WIFI transport, we might be good.
        // For now, let's rely on the callback failure fallback.
        
        updateState(ConnectionState.WIFI_CONNECTING)
        
        Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.d(TAG, "开始连接设备WiFi热点")
        Log.d(TAG, "  SSID: ${deviceInfo.ssid}")
        Log.d(TAG, "  密码: ${deviceInfo.password}")
        Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        
        // 使用WiFiHotspotManager连接到设备热点
        wifiManager.connectToNetwork(
            ssid = deviceInfo.ssid!!,
            password = deviceInfo.password!!,
            object : com.motor.sdk.sender.wifi.WiFiConnectionCallback {
                override fun onConnected() {
                    Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    Log.d(TAG, "✓ WiFi连接成功")
                    Log.d(TAG, "  SSID: ${deviceInfo.ssid}")
                    Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    
                    updateState(ConnectionState.WIFI_CONNECTED)
                    
                    // WiFi连接成功后，等待2秒让网络稳定，然后尝试TCP连接
                    scope.launch {
                        delay(2000)
                        attemptTCPConnection(deviceInfo, callback)
                    }
                }
                
                override fun onConnectionFailed(error: com.motor.sdk.sender.wifi.WiFiError) {
                    Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    Log.e(TAG, "✗ WiFi连接失败")
                    Log.e(TAG, "  SSID: ${deviceInfo.ssid}")
                    Log.e(TAG, "  错误: ${error.name}")
                    Log.e(TAG, "  建议: 请手动连接到设备WiFi热点后重试")
                    Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    
                    // FALLBACK: Attempt TCP connection anyway.
                    // The user might be already connected manually, or the system reported failure incorrectly.
                    Log.w(TAG, "尝试直接进行TCP连接 (Fallback)...")
                    scope.launch {
                        attemptTCPConnection(deviceInfo, callback)
                    }
                }
            }
        )
    }
    
    /**
     * 尝试TCP连接
     */
    private fun attemptTCPConnection(
        deviceInfo: com.motor.sdk.sender.model.DeviceInfo,
        callback: ConnectionStateCallback
    ) {
        updateState(ConnectionState.TCP_CONNECTING)
        
        Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.d(TAG, "开始TCP连接")
        Log.d(TAG, "  目标: ${deviceInfo.ip}:${Protocol.PORT_COMMAND}")
        Log.d(TAG, "  超时: 10秒")
        Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        
        scope.launch(Dispatchers.IO) {
            try {
                // 建立TCP连接到指令通道
                val network = getConnectedNetwork()
                val socket = (network?.socketFactory?.createSocket() as? java.net.Socket) ?: java.net.Socket()
                socket.connect(
                    java.net.InetSocketAddress(deviceInfo.ip, Protocol.PORT_COMMAND),
                    10000 // 10秒超时（增加到10秒）
                )
                
                Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                Log.d(TAG, "✓ TCP连接成功!")
                Log.d(TAG, "  目标: ${deviceInfo.ip}:${Protocol.PORT_COMMAND}")
                Log.d(TAG, "  设备: ${deviceInfo.deviceName ?: deviceInfo.deviceId}")
                Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                
                // 更新状态为已连接
                withContext(Dispatchers.Main) {
                    connectedIp = deviceInfo.ip
                    connectedDeviceId = deviceInfo.deviceId
                    updateState(ConnectionState.TCP_CONNECTED)
                    callback.onIPAddressObtained(deviceInfo.ip)
                }
                
                // 发送认证信息（如果有密钥）
                if (!deviceInfo.key.isNullOrEmpty()) {
                    sendAuthentication(socket, deviceInfo)
                }
                
            } catch (e: java.net.ConnectException) {
                Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                Log.e(TAG, "✗ 连接被拒绝")
                Log.e(TAG, "  目标: ${deviceInfo.ip}:${Protocol.PORT_COMMAND}")
                Log.e(TAG, "  原因: ${e.message}")
                Log.e(TAG, "  可能原因:")
                Log.e(TAG, "    1. 端口号错误（当前使用${Protocol.PORT_COMMAND}）")
                Log.e(TAG, "    2. 设备服务未启动")
                Log.e(TAG, "    3. 防火墙阻止连接")
                Log.e(TAG, "  建议:")
                Log.e(TAG, "    1. 尝试其他端口: 11111, 11114")
                Log.e(TAG, "    2. 确认设备在线")
                Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                withContext(Dispatchers.Main) {
                    updateState(ConnectionState.DISCONNECTED)
                    callback.onError(ConnectionError.CONNECTION_FAILED)
                }
            } catch (e: java.net.SocketTimeoutException) {
                Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                Log.e(TAG, "✗ 连接超时")
                Log.e(TAG, "  目标: ${deviceInfo.ip}:${Protocol.PORT_COMMAND}")
                Log.e(TAG, "  超时: 10秒")
                Log.e(TAG, "  可能原因:")
                Log.e(TAG, "    1. 未连接到设备WiFi热点")
                Log.e(TAG, "    2. 设备不在线或IP错误")
                Log.e(TAG, "    3. 网络不通")
                if (deviceInfo.hasWiFiInfo()) {
                    Log.e(TAG, "  建议:")
                    Log.e(TAG, "    请手动连接到设备WiFi:")
                    Log.e(TAG, "    SSID: ${deviceInfo.ssid}")
                    Log.e(TAG, "    密码: ${deviceInfo.password}")
                } else {
                    Log.e(TAG, "  建议:")
                    Log.e(TAG, "    1. 检查手机WiFi连接")
                    Log.e(TAG, "    2. Ping设备IP: ${deviceInfo.ip}")
                    Log.e(TAG, "    3. 确认设备在线")
                }
                Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                withContext(Dispatchers.Main) {
                    updateState(ConnectionState.DISCONNECTED)
                    callback.onError(ConnectionError.CONNECTION_FAILED)
                }
            } catch (e: java.net.UnknownHostException) {
                Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                Log.e(TAG, "✗ 主机未知")
                Log.e(TAG, "  IP: ${deviceInfo.ip}")
                Log.e(TAG, "  原因: ${e.message}")
                Log.e(TAG, "  可能: IP地址格式错误")
                Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                withContext(Dispatchers.Main) {
                    updateState(ConnectionState.DISCONNECTED)
                    callback.onError(ConnectionError.CONNECTION_FAILED)
                }
            } catch (e: java.net.NoRouteToHostException) {
                Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                Log.e(TAG, "✗ 网络不可达")
                Log.e(TAG, "  目标: ${deviceInfo.ip}")
                Log.e(TAG, "  原因: ${e.message}")
                Log.e(TAG, "  可能: 不在同一网络或路由问题")
                if (deviceInfo.hasWiFiInfo()) {
                    Log.e(TAG, "  建议: 请手动连接到设备WiFi热点")
                    Log.e(TAG, "       SSID: ${deviceInfo.ssid}")
                    Log.e(TAG, "       密码: ${deviceInfo.password}")
                } else {
                    Log.e(TAG, "  建议: 确保手机和设备在同一网络")
                }
                Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                withContext(Dispatchers.Main) {
                    updateState(ConnectionState.DISCONNECTED)
                    callback.onError(ConnectionError.CONNECTION_FAILED)
                }
            } catch (e: Exception) {
                Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                Log.e(TAG, "✗ TCP连接失败")
                Log.e(TAG, "  目标: ${deviceInfo.ip}:${Protocol.PORT_COMMAND}")
                Log.e(TAG, "  异常: ${e.javaClass.simpleName}")
                Log.e(TAG, "  消息: ${e.message}")
                Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    updateState(ConnectionState.DISCONNECTED)
                    callback.onError(ConnectionError.CONNECTION_FAILED)
                }
            }
        }
    }
    
    /**
     * 发送认证信息
     */
    private fun sendAuthentication(
        socket: java.net.Socket,
        deviceInfo: com.motor.sdk.sender.model.DeviceInfo
    ) {
        try {
            // 构建认证数据包
            val authJson = """{"type":"auth","deviceId":"${deviceInfo.deviceId}","key":"${deviceInfo.key}","phoneType":"android"}"""
            val jsonBytes = authJson.toByteArray(Charsets.UTF_8)
            
            // 构建完整数据包
            val packet = ByteArray(Protocol.COMMAND_FIXED_HEADER_SIZE + jsonBytes.size)
            var offset = 0
            
            // Header
            System.arraycopy(Protocol.COMMAND_HEADER, 0, packet, offset, Protocol.COMMAND_HEADER_SIZE)
            offset += Protocol.COMMAND_HEADER_SIZE
            
            // Length (Big Endian)
            val length = jsonBytes.size
            packet[offset++] = (length shr 24).toByte()
            packet[offset++] = (length shr 16).toByte()
            packet[offset++] = (length shr 8).toByte()
            packet[offset++] = length.toByte()

            packet[offset++] = 0x00
            packet[offset++] = 0x00
            packet[offset++] = 0x00
            packet[offset++] = 0x00
            
            // JSON数据
            System.arraycopy(jsonBytes, 0, packet, offset, jsonBytes.size)
            
            // 发送
            socket.getOutputStream().write(packet)
            socket.getOutputStream().flush()
            
            Log.d(TAG, "认证信息已发送: $authJson")
            
        } catch (e: Exception) {
            Log.e(TAG, "发送认证信息失败", e)
        }
    }
    
    /**
     * 释放资源
     */
    fun release() {
        bleManager.release()
        scope.cancel()
    }
}

/**
 * 连接状态回调
 */
interface ConnectionStateCallback {
    fun onStateChanged(state: ConnectionState)
    fun onDeviceFound(device: BluetoothDevice, rssi: Int)
    fun onIPAddressObtained(ip: String)
    fun onDisconnected()
    fun onError(error: ConnectionError)
}

/**
 * 连接错误类型
 */
enum class ConnectionError {
    BLE_ERROR,
    WIFI_ERROR,
    SCAN_TIMEOUT,
    IP_POLL_TIMEOUT,
    CONNECTION_FAILED
}
