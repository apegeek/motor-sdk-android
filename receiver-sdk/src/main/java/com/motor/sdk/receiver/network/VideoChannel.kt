package com.motor.sdk.receiver.network

import android.util.Log
import com.motor.sdk.receiver.protocol.Protocol
import com.motor.sdk.receiver.protocol.ProtocolDecoder
import kotlinx.coroutines.*
import java.io.IOException
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket

/**
 * 视频通道（Receiver端）
 * 负责视频数据的接收
 */
class VideoChannel {
    
    companion object {
        private const val TAG = "VideoChannel"
        private const val BUFFER_SIZE = 65536  // 64KB
    }
    
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    
    private var serverSocket: ServerSocket? = null
    private var clientSocket: Socket? = null
    
    private var inputStream: InputStream? = null
    
    private val decoder = ProtocolDecoder()
    
    private var receiveJob: Job? = null
    private var isRunning = false
    
    private var callback: VideoChannelCallback? = null

    private val byteQueue = ByteQueue()
    
    /**
     * 启动服务器
     */
    fun startServer(port: Int = Protocol.PORT_VIDEO, callback: VideoChannelCallback) {
        this.callback = callback
        
        scope.launch {
            try {
                serverSocket = ServerSocket(port)
                isRunning = true
                
                Log.d(TAG, "Video server started on port $port")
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
                callback.onError(VideoChannelError.SERVER_START_FAILED)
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
        
        Log.d(TAG, "Client connected: ${socket.inetAddress.hostAddress}")
        callback?.onClientConnected()
        
        // 启动接收线程
        startReceiving()
    }
    
    /**
     * 启动接收数据
     */
    private fun startReceiving() {
        receiveJob?.cancel()
        
        receiveJob = scope.launch {
            val buffer = ByteArray(BUFFER_SIZE)
            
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
            byteQueue.append(data)
            
            // 尝试解析视频包
            processBuffer()
            
        } catch (e: Exception) {
            Log.e(TAG, "Error handling received data", e)
        }
    }
    
    /**
     * 处理缓冲区数据
     */
    private fun processBuffer() {
        while (byteQueue.size >= Protocol.VIDEO_HEADER_SIZE) {
            val syncWordIndex = findSyncWord()
            if (syncWordIndex == -1) {
                if (byteQueue.size > 1_000_000) {
                    byteQueue.discard(byteQueue.size - 2)
                }
                break
            }

            if (syncWordIndex > 0) {
                byteQueue.discard(syncWordIndex)
            }

            if (byteQueue.size < Protocol.VIDEO_HEADER_SIZE) break

            val bodyLength = readBodyLength()
            if (bodyLength < 0 || bodyLength > Protocol.MAX_PACKET_SIZE) {
                byteQueue.discard(1)
                continue
            }

            val totalPacketSize = Protocol.VIDEO_HEADER_SIZE + bodyLength
            if (byteQueue.size < totalPacketSize) break

            val packet = byteQueue.read(totalPacketSize)
            val videoFrame = decoder.decodeVideoPacket(packet)
            if (videoFrame != null) {
                callback?.onVideoFrameReceived(videoFrame.nalu, videoFrame.timestamp, videoFrame.type)
            }
        }
    }
    
    /**
     * 查找Sync Word
     */
    private fun findSyncWord(): Int {
        val limit = byteQueue.size - Protocol.VIDEO_SYNC_WORD_SIZE
        if (limit < 0) return -1
        for (i in 0..limit) {
            if (byteQueue[i] == Protocol.VIDEO_SYNC_WORD[0] &&
                byteQueue[i + 1] == Protocol.VIDEO_SYNC_WORD[1] &&
                byteQueue[i + 2] == Protocol.VIDEO_SYNC_WORD[2]
            ) {
                return i
            }
        }
        return -1
    }
    
    private fun readBodyLength(): Int {
        if (byteQueue.size < Protocol.VIDEO_HEADER_SIZE) return 0

        val b0 = byteQueue[8].toInt() and 0xFF
        val b1 = byteQueue[9].toInt() and 0xFF
        val b2 = byteQueue[10].toInt() and 0xFF
        val b3 = byteQueue[11].toInt() and 0xFF

        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }
    
    /**
     * 关闭客户端连接
     */
    private fun closeClientConnection() {
        receiveJob?.cancel()
        
        try {
            inputStream?.close()
            clientSocket?.close()
        } catch (e: IOException) {
            Log.e(TAG, "Error closing client connection", e)
        }
        
        inputStream = null
        clientSocket = null
        
        byteQueue.clear()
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
        
        Log.d(TAG, "Video server closed")
    }
}

private class ByteQueue(initialCapacity: Int = 128 * 1024) {
    private var buffer = ByteArray(initialCapacity)
    private var start = 0
    private var end = 0

    val size: Int
        get() = end - start

    operator fun get(index: Int): Byte {
        return buffer[start + index]
    }

    fun append(data: ByteArray) {
        ensureCapacity(size + data.size)
        System.arraycopy(data, 0, buffer, end, data.size)
        end += data.size
    }

    fun discard(length: Int) {
        if (length <= 0) return
        start = (start + length).coerceAtMost(end)
        if (start == end) {
            start = 0
            end = 0
        }
    }

    fun read(length: Int): ByteArray {
        val actual = length.coerceAtMost(size)
        val out = ByteArray(actual)
        System.arraycopy(buffer, start, out, 0, actual)
        discard(actual)
        return out
    }

    fun clear() {
        start = 0
        end = 0
    }

    private fun ensureCapacity(requiredSize: Int) {
        val available = buffer.size - start
        if (available >= requiredSize) {
            if (start > 0 && end > start) {
                System.arraycopy(buffer, start, buffer, 0, end - start)
                end -= start
                start = 0
            }
            return
        }

        val newCapacity = (requiredSize * 2).coerceAtLeast(256 * 1024)
        val newBuffer = ByteArray(newCapacity)
        val currentSize = size
        if (currentSize > 0) {
            System.arraycopy(buffer, start, newBuffer, 0, currentSize)
        }
        buffer = newBuffer
        start = 0
        end = currentSize
    }
}

/**
 * 视频通道回调
 */
interface VideoChannelCallback {
    fun onServerStarted()
    fun onClientConnected()
    fun onClientDisconnected()
    fun onVideoFrameReceived(nalu: ByteArray, timestamp: Long, type: Byte)
    fun onError(error: VideoChannelError)
}

/**
 * 视频通道错误类型
 */
enum class VideoChannelError {
    SERVER_START_FAILED,
    RECEIVE_FAILED
}
