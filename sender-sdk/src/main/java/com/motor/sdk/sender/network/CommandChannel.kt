package com.motor.sdk.sender.network

import android.util.Log
import com.motor.sdk.sender.model.SenderConfig
import com.motor.sdk.sender.model.VehicleData
import com.motor.sdk.sender.protocol.Protocol
import com.motor.sdk.sender.protocol.ProtocolEncoder
import com.motor.sdk.sender.vehicle.VehicleDataReceiver
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 指令通道（Sender端）
 * 负责TCP指令通道的通信（端口11113）
 */
class CommandChannel {
    
    companion object {
        private const val TAG = "CommandChannel"
        private const val BUFFER_SIZE = 8192
    }
    
    private var socket: Socket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    
    private val encoder = ProtocolEncoder()
    private val vehicleDataReceiver = VehicleDataReceiver()
    
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var heartbeatJob: Job? = null
    private var receiveJob: Job? = null
    
    private val connectionState = AtomicBoolean(false)
    private var callback: CommandChannelCallback? = null
    private var vehicleDataCallback: VehicleDataCallback? = null
    private var pendingBytes: ByteArray = ByteArray(0)
    
    /**
     * 连接到服务器
     */
    fun connect(ip: String, network: android.net.Network? = null, callback: CommandChannelCallback) {
        this.callback = callback
        
        scope.launch {
            try {
                Log.d(TAG, "Connecting to $ip:${Protocol.PORT_COMMAND}")
                
                val newSocket = (network?.socketFactory?.createSocket() as? Socket) ?: Socket()
                newSocket.connect(InetSocketAddress(ip, Protocol.PORT_COMMAND), 3000)
                newSocket.soTimeout = 0  // 无限超时，避免 Read timed out
                newSocket.keepAlive = true
                newSocket.tcpNoDelay = true
                socket = newSocket
                
                inputStream = socket?.getInputStream()
                outputStream = socket?.getOutputStream()
                
                connectionState.set(true)
                
                withContext(Dispatchers.Main) {
                    callback.onConnected()
                }
                
                // 开始接收数据
                startReceiving()
                
                Log.d(TAG, "Connected successfully")
                
            } catch (e: IOException) {
                Log.e(TAG, "Connection failed", e)
                withContext(Dispatchers.Main) {
                    callback.onError(NetworkError.CONNECTION_FAILED)
                }
            }
        }
    }
    
    /**
     * 发送数据
     */
    fun send(packet: ByteArray) {
        if (!connectionState.get()) {
            Log.w(TAG, "Not connected, cannot send")
            callback?.onError(NetworkError.NOT_CONNECTED)
            return
        }
        
        scope.launch {
            try {
                outputStream?.write(packet)
                outputStream?.flush()
                Log.d(TAG, "Sent ${packet.size} bytes")
            } catch (e: IOException) {
                Log.e(TAG, "Send failed", e)
                handleDisconnection()
            }
        }
    }
    
    /**
     * 开始接收数据
     */
    private fun startReceiving() {
        receiveJob = scope.launch {
            val buffer = ByteArray(BUFFER_SIZE)
            
            try {
                while (connectionState.get()) {
                    val bytesRead = inputStream?.read(buffer) ?: -1
                    
                    if (bytesRead > 0) {
                        handleIncomingBytes(buffer, bytesRead)
                    } else if (bytesRead == -1) {
                        // 连接关闭
                        Log.d(TAG, "Connection closed by server")
                        handleDisconnection()
                        break
                    }
                }
            } catch (e: SocketException) {
                Log.e(TAG, "Socket exception", e)
                handleDisconnection()
            } catch (e: IOException) {
                Log.e(TAG, "Receive failed", e)
                handleDisconnection()
            }
        }
    }

    private suspend fun handleIncomingBytes(buffer: ByteArray, bytesRead: Int) {
        val data = buffer.copyOf(bytesRead)
        Log.d(TAG, "Received $bytesRead bytes")

        val merged = ByteArray(pendingBytes.size + data.size)
        System.arraycopy(pendingBytes, 0, merged, 0, pendingBytes.size)
        System.arraycopy(data, 0, merged, pendingBytes.size, data.size)
        pendingBytes = merged

        drainPendingPackets()
    }

    private suspend fun drainPendingPackets() {
        while (true) {
            val start = findCommandHeader(pendingBytes, 0)
            if (start < 0) {
                pendingBytes = if (pendingBytes.size >= 1) {
                    pendingBytes.copyOfRange(pendingBytes.size - 1, pendingBytes.size)
                } else {
                    ByteArray(0)
                }
                return
            }

            if (start > 0) {
                pendingBytes = pendingBytes.copyOfRange(start, pendingBytes.size)
            }

            if (pendingBytes.size < Protocol.COMMAND_HEADER_SIZE + Protocol.COMMAND_JSON_LENGTH_SIZE) {
                return
            }

            val jsonLength = readIntBigEndian(pendingBytes, 2)
            if (jsonLength < 0 || jsonLength > Protocol.MAX_PACKET_SIZE) {
                pendingBytes = pendingBytes.copyOfRange(1, pendingBytes.size)
                continue
            }

            val totalNeeded = computeCommandPacketSize(pendingBytes, jsonLength) ?: return
            if (pendingBytes.size < totalNeeded) {
                return
            }

            val packet = pendingBytes.copyOfRange(0, totalNeeded)
            pendingBytes = pendingBytes.copyOfRange(totalNeeded, pendingBytes.size)

            val vehicleData = vehicleDataReceiver.tryExtractVehicleData(packet)
            if (vehicleData != null) {
                withContext(Dispatchers.Main) {
                    vehicleDataCallback?.onVehicleDataReceived(vehicleData)
                }
            }

            withContext(Dispatchers.Main) {
                callback?.onDataReceived(packet)
            }
        }
    }

    private fun computeCommandPacketSize(buffer: ByteArray, jsonLength: Int): Int? {
        if (buffer.size >= Protocol.COMMAND_FIXED_HEADER_SIZE) {
            val streamLength = readIntBigEndian(buffer, 6)
            if (streamLength in 0..Protocol.MAX_PACKET_SIZE) {
                val total = Protocol.COMMAND_FIXED_HEADER_SIZE + jsonLength + streamLength
                if (total >= Protocol.COMMAND_FIXED_HEADER_SIZE) {
                    return total
                }
            }
        }
        val total = Protocol.COMMAND_HEADER_SIZE + Protocol.COMMAND_JSON_LENGTH_SIZE + jsonLength
        if (total < 0) return null
        return total
    }

    private fun findCommandHeader(buffer: ByteArray, fromIndex: Int): Int {
        if (buffer.size < 2) return -1
        var i = fromIndex.coerceAtLeast(0)
        val max = buffer.size - 2
        while (i <= max) {
            if (buffer[i] == 0x45.toByte() && (buffer[i + 1] == 0x59.toByte() || buffer[i + 1] == 0x48.toByte())) {
                return i
            }
            i++
        }
        return -1
    }

    private fun readIntBigEndian(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF shl 24) or
            (bytes[offset + 1].toInt() and 0xFF shl 16) or
            (bytes[offset + 2].toInt() and 0xFF shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }
    
    /**
     * 开始心跳
     */
    fun startHeartbeat() {
        stopHeartbeat()
        
        heartbeatJob = scope.launch {
            while (connectionState.get()) {
                try {
                    // 发送心跳包 (使用命令通道协议 "EY")
                    // 注意：这里必须使用 encodeCommandPacket 而不是 encodeHeartbeat
                    // 因为 encodeHeartbeat 使用的是 AF BB CC 头 (用于 UDP/Video 通道?)
                    // 而 CommandChannel (11113) 使用的是 EY 头
                    val heartbeatPacket = encoder.encodeCommandPacket(Protocol.HEARTBEAT_JSON_MAP)
                    send(heartbeatPacket)
                    
                    Log.d(TAG, "Heartbeat sent (EY protocol)")
                    
                    delay(Protocol.HEARTBEAT_INTERVAL_MS)
                    
                } catch (e: Exception) {
                    Log.e(TAG, "Heartbeat error", e)
                    break
                }
            }
        }
    }
    
    /**
     * 停止心跳
     */
    fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }
    
    /**
     * 处理断开连接
     */
    private fun handleDisconnection() {
        if (connectionState.compareAndSet(true, false)) {
            scope.launch(Dispatchers.Main) {
                callback?.onDisconnected()
            }
        }
    }
    
    /**
     * 检查是否已连接
     */
    fun isConnected(): Boolean {
        return connectionState.get() && socket?.isConnected == true && !socket!!.isClosed
    }

    /**
     * 获取本地IP地址
     */
    fun getLocalAddress(): String? {
        return socket?.localAddress?.hostAddress
    }
    
    /**
     * 关闭连接
     */
    fun close() {
        stopHeartbeat()
        receiveJob?.cancel()
        
        connectionState.set(false)
        
        try {
            inputStream?.close()
            outputStream?.close()
            socket?.close()
            Log.d(TAG, "Connection closed")
        } catch (e: IOException) {
            Log.e(TAG, "Error closing connection", e)
        }
        
        inputStream = null
        outputStream = null
        socket = null
    }
    
    /**
     * 设置车辆数据回调
     */
    fun setVehicleDataCallback(callback: VehicleDataCallback?) {
        this.vehicleDataCallback = callback
    }
    
    /**
     * 释放资源
     */
    fun release() {
        close()
        scope.cancel()
    }
}

/**
 * 指令通道回调
 */
interface CommandChannelCallback {
    fun onConnected()
    fun onDisconnected()
    fun onDataReceived(data: ByteArray)
    fun onConfigReceived(config: SenderConfig)
    fun onError(error: NetworkError)
}

/**
 * 车辆数据回调接口
 * 需求: 10.5, 16.7
 */
interface VehicleDataCallback {
    /**
     * 接收到车辆数据
     * @param data 车辆数据
     */
    fun onVehicleDataReceived(data: VehicleData)
}

/**
 * 网络错误类型
 */
enum class NetworkError {
    CONNECTION_FAILED,
    NOT_CONNECTED,
    SEND_FAILED,
    RECEIVE_FAILED,
    TIMEOUT
}
