package com.motor.sdk.receiver.network

import android.util.Log
import com.motor.sdk.receiver.protocol.Protocol
import com.motor.sdk.receiver.protocol.ProtocolDecoder
import kotlinx.coroutines.*
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket

/**
 * 指令通道（Receiver端）
 * 负责TCP指令通道的服务端实现
 */
class CommandChannel {
    
    companion object {
        private const val TAG = "CommandChannel"
        private const val HEARTBEAT_TIMEOUT_MS = 2000L
    }
    
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    
    private var serverSocket: ServerSocket? = null
    private var clientSocket: Socket? = null
    
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    
    private val decoder = ProtocolDecoder()
    private val commandProcessor = CommandProcessor()
    
    private var receiveJob: Job? = null
    private var heartbeatCheckJob: Job? = null
    
    private var lastHeartbeatTime = 0L
    private var isRunning = false
    
    private var callback: CommandChannelCallback? = null
    
    /**
     * 启动服务器
     */
    fun startServer(port: Int = Protocol.PORT_COMMAND, callback: CommandChannelCallback) {
        this.callback = callback
        
        scope.launch {
            try {
                serverSocket = ServerSocket(port)
                isRunning = true
                
                Log.d(TAG, "Command server started on port $port")
                callback.onServerStarted()
                
                // 等待客户端连接
                while (isRunning) {
                    try {
                        val socket = serverSocket?.accept()
                        if (socket != null) {
                            handleClientConnection(socket)
                        }
                    } catch (e: IOException) {
                        if (isRunning) {
                            Log.e(TAG, "Error accepting connection", e)
                        }
                    }
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start server", e)
                callback.onError(CommandChannelError.SERVER_START_FAILED)
            }
        }
    }
    
    /**
     * 处理客户端连接
     */
    private fun handleClientConnection(socket: Socket) {
        // 关闭之前的连接
        closeClientConnection()
        
        clientSocket = socket
        inputStream = socket.getInputStream()
        outputStream = socket.getOutputStream()
        
        Log.d(TAG, "Client connected: ${socket.inetAddress.hostAddress}")
        callback?.onClientConnected()
        
        // 更新心跳时间
        lastHeartbeatTime = System.currentTimeMillis()
        
        // 启动接收线程
        startReceiving()
        
        // 启动心跳检测
        startHeartbeatCheck()
    }
    
    /**
     * 启动接收数据
     */
    private fun startReceiving() {
        receiveJob?.cancel()
        
        receiveJob = scope.launch {
            val buffer = ByteArray(8192)
            
            try {
                while (isActive && isRunning) {
                    val input = inputStream ?: break
                    
                    val bytesRead = input.read(buffer)
                    if (bytesRead > 0) {
                        val data = buffer.copyOf(bytesRead)
                        handleReceivedData(data)
                    } else if (bytesRead == -1) {
                        // 连接断开
                        Log.d(TAG, "Client disconnected")
                        closeClientConnection()
                        callback?.onClientDisconnected()
                        break
                    }
                }
            } catch (e: IOException) {
                if (isRunning) {
                    Log.e(TAG, "Error receiving data", e)
                    closeClientConnection()
                    callback?.onClientDisconnected()
                }
            }
        }
    }
    
    /**
     * 处理接收到的数据
     */
    private fun handleReceivedData(data: ByteArray) {
        try {
            // 尝试解析为指令包
            val json = decoder.decodeCommandPacket(data)
            if (json != null) {
                callback?.onCommandReceived(json)
                // 使用CommandProcessor处理命令
                commandProcessor.processCommand(json)
                return
            }
            
            // 尝试解析为心跳包
            if (isHeartbeatPacket(data)) {
                lastHeartbeatTime = System.currentTimeMillis()
                callback?.onHeartbeatReceived()
                return
            }
            
            Log.w(TAG, "Unknown packet received")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error handling received data", e)
        }
    }
    
    /**
     * 设置命令处理器回调
     */
    fun setCommandProcessorCallback(callback: CommandProcessorCallback) {
        commandProcessor.setCallback(callback)
    }
    
    /**
     * 检查是否是心跳包
     */
    private fun isHeartbeatPacket(data: ByteArray): Boolean {
        if (data.size < 3) return false
        
        return data[0] == Protocol.HEARTBEAT_SYNC_WORD[0] &&
               data[1] == Protocol.HEARTBEAT_SYNC_WORD[1] &&
               data[2] == Protocol.HEARTBEAT_SYNC_WORD[2]
    }
    
    /**
     * 启动心跳检测
     */
    private fun startHeartbeatCheck() {
        heartbeatCheckJob?.cancel()
        
        heartbeatCheckJob = scope.launch {
            while (isActive && isRunning) {
                delay(1000)  // 每秒检查一次
                
                val timeSinceLastHeartbeat = System.currentTimeMillis() - lastHeartbeatTime
                
                if (timeSinceLastHeartbeat > HEARTBEAT_TIMEOUT_MS) {
                    Log.w(TAG, "Heartbeat timeout")
                    callback?.onHeartbeatTimeout()
                    closeClientConnection()
                    callback?.onClientDisconnected()
                    break
                }
            }
        }
    }
    
    /**
     * 发送数据
     */
    fun send(packet: ByteArray) {
        scope.launch {
            try {
                outputStream?.write(packet)
                outputStream?.flush()
            } catch (e: IOException) {
                Log.e(TAG, "Error sending data", e)
                callback?.onError(CommandChannelError.SEND_FAILED)
            }
        }
    }
    
    /**
     * 检查心跳超时
     */
    fun checkHeartbeat(timeout: Long = HEARTBEAT_TIMEOUT_MS): Boolean {
        val timeSinceLastHeartbeat = System.currentTimeMillis() - lastHeartbeatTime
        return timeSinceLastHeartbeat <= timeout
    }
    
    /**
     * 关闭客户端连接
     */
    private fun closeClientConnection() {
        receiveJob?.cancel()
        heartbeatCheckJob?.cancel()
        
        try {
            inputStream?.close()
            outputStream?.close()
            clientSocket?.close()
        } catch (e: IOException) {
            Log.e(TAG, "Error closing client connection", e)
        }
        
        inputStream = null
        outputStream = null
        clientSocket = null
    }
    
    /**
     * 关闭服务器
     */
    fun close() {
        isRunning = false
        
        closeClientConnection()
        
        try {
            serverSocket?.close()
            serverSocket = null
        } catch (e: IOException) {
            Log.e(TAG, "Error closing server", e)
        }
        
        scope.cancel()
        
        Log.d(TAG, "Command server closed")
    }
}

/**
 * 指令通道回调
 */
interface CommandChannelCallback {
    fun onServerStarted()
    fun onClientConnected()
    fun onClientDisconnected()
    fun onCommandReceived(json: String)
    fun onHeartbeatReceived()
    fun onHeartbeatTimeout()
    fun onError(error: CommandChannelError)
}

/**
 * 指令通道错误类型
 */
enum class CommandChannelError {
    SERVER_START_FAILED,
    SEND_FAILED,
    RECEIVE_FAILED
}
