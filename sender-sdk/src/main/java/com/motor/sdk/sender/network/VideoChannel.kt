package com.motor.sdk.sender.network

import android.util.Log
import com.motor.sdk.sender.protocol.Protocol
import com.motor.sdk.sender.protocol.ProtocolEncoder
import com.motor.sdk.sender.util.SDKLogger
import kotlinx.coroutines.*
import java.io.IOException
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 视频通道（Sender端）
 * 负责视频数据的传输（端口11111）
 * TCP: 用于接收握手响应 (OK...)
 * UDP: 用于发送视频数据和控制指令 (MIRROR_START, VIDEO_DATA, WIDTH_HEIGHT)
 */
class VideoChannel(
    private val protocolEncoder: ProtocolEncoder,
    private var width: Int,
    private var height: Int
) {
    
    companion object {
        private const val TAG = "VideoChannel"
        // UDP 最大包大小 (64KB - IP header - UDP header)
        private const val MAX_UDP_PACKET_SIZE = 65507
    }
    
    private var tcpSocket: Socket? = null
    private var udpSocket: DatagramSocket? = null
    private var outputStream: OutputStream? = null
    private var inputStream: java.io.InputStream? = null
    private var serverIp: String? = null
    
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var sendJob: Job? = null
    private var receiveJob: Job? = null
    private var udpReceiveJob: Job? = null
    private var widthHeightJob: Job? = null
    
    private val connectionState = AtomicBoolean(false)
    private var callback: VideoChannelCallback? = null
    
    // 发送队列，避免阻塞 (Unbounded to match bdSDK behavior)
    private val sendQueue = LinkedBlockingQueue<ByteArray>()
    
    // Handshake job
    private var handshakeJob: Job? = null
    
    fun updateResolution(width: Int, height: Int) {
        this.width = width
        this.height = height
        SDKLogger.i(TAG, "Resolution updated to ${width}x${height}")
    }

    /**
     * 连接到服务器
     */
    fun connect(ip: String, network: android.net.Network? = null, localIp: String? = null, callback: VideoChannelCallback) {
        this.callback = callback
        this.serverIp = ip
        
        scope.launch {
            try {
                Log.d(TAG, "Connecting to $ip:${Protocol.PORT_VIDEO} (network: $network, localIp: $localIp)")
                
                // 1) 建立 UDP Socket (用于发送数据)
                val newUdpSocket = try {
                    val socket = DatagramSocket(Protocol.PORT_VIDEO)
                    Log.d(TAG, "Bound to UDP port ${Protocol.PORT_VIDEO}")
                    socket
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to bind to UDP port ${Protocol.PORT_VIDEO}, using random port", e)
                    DatagramSocket()
                }
                
                runCatching {
                    if (network != null) {
                        network.bindSocket(newUdpSocket)
                    }
                }.onFailure { e ->
                    Log.w(TAG, "Failed to bind UDP socket to network=$network", e)
                }

                newUdpSocket.sendBufferSize = 1024 * 1024 // 1MB 发送缓冲区 (参考 bdSDK)
                newUdpSocket.receiveBufferSize = 1024 * 1024 // 1MB 接收缓冲区
                udpSocket = newUdpSocket

                // 2) 尝试建立 TCP 连接 (用于接收握手/配置；失败则降级 UDP-only)
                var tcpEstablished = false
                var lastTcpError: IOException? = null

                var newSocket: Socket? = null
                var retryCount = 0
                val maxRetries = 3

                while (!tcpEstablished && retryCount < maxRetries) {
                    try {
                        if (retryCount > 0) {
                            Log.d(TAG, "Retrying TCP connection ($retryCount/$maxRetries)...")
                            delay(500)
                        }

                        // Strategy: 
                        // First attempt: Use the provided network (if any)
                        // Subsequent attempts: If provided network failed, try without network binding (fallback to default route)
                        // This handles cases where findWiFiNetwork() returns the wrong network (e.g. office WiFi)
                        // while the device is actually connected via hotspot or another interface.
                        val useNetwork = if (retryCount > 0 && network != null) null else network
                        
                        if (useNetwork != network) {
                            Log.w(TAG, "Fallback: Trying without network binding")
                        }

                        newSocket = (useNetwork?.socketFactory?.createSocket() as? Socket) ?: Socket()

                        runCatching {
                            if (useNetwork != null) {
                                useNetwork.bindSocket(newSocket!!)
                            }
                        }.onFailure { e ->
                            Log.w(TAG, "Failed to bind TCP socket to network=$useNetwork", e)
                        }

                        if (!localIp.isNullOrEmpty()) {
                            runCatching {
                                Log.d(TAG, "Binding TCP socket to local IP: $localIp")
                                newSocket!!.bind(InetSocketAddress(localIp, 0))
                            }.onFailure { e ->
                                Log.w(TAG, "Failed to bind TCP socket to local IP $localIp", e)
                            }
                        }

                        newSocket!!.connect(InetSocketAddress(ip, Protocol.PORT_VIDEO), 2000)
                        tcpEstablished = true
                    } catch (e: IOException) {
                        lastTcpError = e
                        runCatching { newSocket?.close() }
                        retryCount++
                    }
                }

                if (tcpEstablished) {
                    val finalSocket = newSocket ?: throw IOException("Failed to create TCP socket")
                    finalSocket.soTimeout = 0
                    finalSocket.keepAlive = true
                    finalSocket.tcpNoDelay = true
                    tcpSocket = finalSocket

                    outputStream = tcpSocket?.getOutputStream()
                    inputStream = tcpSocket?.getInputStream()
                } else {
                    Log.w(TAG, "TCP video port unavailable, fallback to UDP-only", lastTcpError)
                    tcpSocket = null
                    outputStream = null
                    inputStream = null
                }
                
                connectionState.set(true)
                
                // 启动握手发送循环 (每秒一次，直到收到配置)
                this@VideoChannel.startHandshakeLoop()

                // 启动定期宽高发送循环 (每2秒一次，参考 bdSDK)
                this@VideoChannel.startPeriodicWidthHeightSending()
                
                // 开始接收配置 (TCP)
                if (tcpEstablished) {
                    startReceiving()
                }
                
                // 开始接收配置 (UDP)
                startUdpReceiving()
                
                // 开始发送队列处理 (UDP)
                startSendingQueue()
                
                withContext(Dispatchers.Main) {
                    callback.onConnected()
                }
                
                Log.d(TAG, "Connected successfully (tcp=$tcpEstablished, udp=true)")
                
            } catch (e: IOException) {
                Log.e(TAG, "Connection failed", e)
                withContext(Dispatchers.Main) {
                    callback.onError(NetworkError.CONNECTION_FAILED)
                }
            }
        }
    }

    /**
     * 启动握手发送循环
     */
    private fun startHandshakeLoop() {
        handshakeJob?.cancel()
        handshakeJob = scope.launch {
            while (connectionState.get()) {
                sendStartMirrorHandshake()
                delay(1000)
            }
        }
    }

    /**
     * 发送START_MIRROR握手包（16字节）
     * 根据协议文档：手机应该主动发送这个包，车机收到后才会回复配置
     */
    private fun sendStartMirrorHandshake() {
        try {
            // 使用 ProtocolEncoder 编码 START_MIRROR 包
            // 这会更新 encoder 中的 mirrorStartTime，确保后续视频帧的时间戳正确
            val packet = protocolEncoder.encodeStartMirrorCommand(width, height)
            
            // 1. 通过 UDP 发送
            send(packet, true)
            SDKLogger.i(TAG, "✅ Sent START_MIRROR handshake via UDP (using ProtocolEncoder)")

            // 2. 尝试通过 TCP 发送 (双保险)
            if (tcpSocket?.isConnected == true && outputStream != null) {
                scope.launch(Dispatchers.IO) {
                    try {
                        synchronized(outputStream!!) {
                            outputStream?.write(packet)
                            outputStream?.flush()
                        }
                        SDKLogger.i(TAG, "✅ Sent START_MIRROR handshake via TCP")
                    } catch (e: Exception) {
                        SDKLogger.e(TAG, "❌ Failed to send START_MIRROR via TCP", e)
                    }
                }
            }
        } catch (e: Exception) {
            SDKLogger.e(TAG, "❌ Failed to send START_MIRROR handshake", e)
        }
    }
    
    /**
     * 启动定期发送宽高信息的循环 (每2秒一次)
     * 参考 bdSDK 的 ScreenRecorder.sendPer2s() -> ClientSocket.sendWH()
     */
    private fun startPeriodicWidthHeightSending() {
        widthHeightJob?.cancel()
        widthHeightJob = scope.launch {
            while (connectionState.get()) {
                delay(2000)
                try {
                    // 发送宽高包
                    val packet = protocolEncoder.encodeWidthHeight(width, height)
                    send(packet)
                } catch (e: Exception) {
                    SDKLogger.e(TAG, "Failed to send WIDTH_HEIGHT packet", e)
                }
            }
        }
    }

    /**
     * 开始接收数据（主要是握手配置）- TCP
     */
    private fun startReceiving() {
        if (inputStream == null) return
        receiveJob = scope.launch {
            try {
                // 读取握手包 (13 bytes)
                val header = ByteArray(13)
                var bytesRead = 0
                while (bytesRead < 13 && connectionState.get()) {
                    val read = inputStream?.read(header, bytesRead, 13 - bytesRead) ?: -1
                    if (read == -1) throw IOException("EOF during handshake")
                    bytesRead += read
                }

                processHandshakeResponse(header, "TCP")

                // 继续读取以检测断开
                val buffer = ByteArray(1024)
                while (connectionState.get()) {
                    if (inputStream?.read(buffer) == -1) break
                }
            } catch (e: Exception) {
                if (connectionState.get()) {
                    Log.e(TAG, "TCP Receive error", e)
                    handleDisconnection()
                }
            }
        }
    }

    /**
     * 开始接收数据 - UDP
     * 某些车机可能通过UDP回复握手响应
     */
    private fun startUdpReceiving() {
        udpReceiveJob = scope.launch {
            val buffer = ByteArray(2048)
            val packet = DatagramPacket(buffer, buffer.size)
            
            SDKLogger.i(TAG, "🎧 UDP接收监听已启动")
            
            while (connectionState.get()) {
                try {
                    udpSocket?.receive(packet)
                    
                    if (packet.length > 0) {
                        val data = ByteArray(packet.length)
                        System.arraycopy(packet.data, 0, data, 0, packet.length)
                        
                        // 尝试解析握手响应
                        if (data.size >= 13 && data[0] == 'O'.toByte() && data[1] == 'K'.toByte()) {
                            processHandshakeResponse(data, "UDP")
                        }
                    }
                } catch (e: IOException) {
                    if (connectionState.get()) {
                        SDKLogger.e(TAG, "UDP Receive error: ${e.message}")
                    }
                    // UDP receive failure shouldn't necessarily disconnect everything, 
                    // but for now we log it. If socket is closed, loop terminates.
                    if (udpSocket?.isClosed == true) break
                } catch (e: Exception) {
                    SDKLogger.e(TAG, "UDP Receive exception", e)
                }
            }
        }
    }

    /**
     * 处理握手响应
     */
    private fun processHandshakeResponse(data: ByteArray, source: String) {
        if (data.size < 13) return

        if (data[0] == 'O'.toByte() && data[1] == 'K'.toByte()) {
            // 收到配置，停止握手发送
            if (handshakeJob?.isActive == true) {
                handshakeJob?.cancel()
                SDKLogger.i(TAG, "✅ Received handshake response via $source, stopped handshake loop")
                
                // 解析参数 (Little Endian)
                val landscapeWidth = (data[7].toInt() and 0xFF shl 8) or (data[6].toInt() and 0xFF)
                val landscapeHeight = (data[9].toInt() and 0xFF shl 8) or (data[8].toInt() and 0xFF)
                val fps = data[10].toInt() and 0xFF
                val bitrateVal = (data[12].toInt() and 0xFF shl 8) or (data[11].toInt() and 0xFF)
                
                // Bitrate 可能是 kbps，转为 bps
                val bitrate = if (bitrateVal < 100000) bitrateVal * 1000 else bitrateVal
                
                Log.i(TAG, "Received configuration ($source): ${landscapeWidth}x${landscapeHeight}, $fps fps, $bitrate bps")

                scope.launch(Dispatchers.Main) {
                    callback?.onConfigurationReceived(landscapeWidth, landscapeHeight, fps, bitrate)
                }
            }
        } else {
            Log.w(TAG, "Invalid handshake header via $source: ${data[0].toChar()}${data[1].toChar()}")
        }
    }
    
    /**
     * 发送视频数据（异步，使用队列）
     */
    fun send(packet: ByteArray, isHighPriority: Boolean = false) {
        if (!connectionState.get()) {
            SDKLogger.w(TAG, "❌ 未连接，无法发送数据包")
            callback?.onError(NetworkError.NOT_CONNECTED)
            return
        }
        
        // 添加到队列 (Unbounded queue always accepts)
        val added = sendQueue.offer(packet)
        if (!added) {
            SDKLogger.e(TAG, "❌ 队列已满，数据包丢失！")
        }
    }
    
    private var packetsSent = 0L
    private var lastPacketLogTime = 0L
    
    private fun startSendingQueue() {
        sendJob = scope.launch {
            try {
                SDKLogger.i(TAG, "🚀 发送队列已启动 (TCP Mode)")
                
                while (connectionState.get()) {
                    // 使用 poll() 非阻塞获取，如果为空则等待 10ms
                    val packetData = sendQueue.poll()
                    
                    if (packetData == null) {
                        delay(10)
                        continue
                    }
                    
                    try {
                        // 优先使用 TCP 发送 (更可靠)
                        if (tcpSocket?.isConnected == true && outputStream != null) {
                            synchronized(outputStream!!) {
                                outputStream?.write(packetData)
                                outputStream?.flush()
                            }
                            
                            packetsSent++
                            val now = System.currentTimeMillis()
                            if (now - lastPacketLogTime > 5000) {
                                SDKLogger.d(TAG, "📊 TCP Sent $packetsSent packets")
                                lastPacketLogTime = now
                            }
                        } else {
                            // TCP 未连接，尝试 UDP (Fallback)
                            val address = InetAddress.getByName(serverIp)
                            if (packetData.size > MAX_UDP_PACKET_SIZE) {
                                SDKLogger.w(TAG, "⚠️ Packet size ${packetData.size} exceeds UDP limit $MAX_UDP_PACKET_SIZE, might be dropped")
                            }
                            
                            val packet = DatagramPacket(packetData, packetData.size, address, Protocol.PORT_VIDEO)
                            udpSocket?.send(packet)
                            
                            packetsSent++
                            val now = System.currentTimeMillis()
                            if (now - lastPacketLogTime > 5000) {
                                SDKLogger.d(TAG, "📊 UDP Sent $packetsSent packets")
                                lastPacketLogTime = now
                            }
                        }
                    } catch (e: IOException) {
                        SDKLogger.e(TAG, "❌ Failed to send packet: ${e.message}")
                    } catch (e: Exception) {
                        SDKLogger.e(TAG, "❌ Error in sending queue", e)
                    }
                }
            } catch (e: InterruptedException) {
                SDKLogger.i(TAG, "Sending queue interrupted")
            } catch (e: Exception) {
                SDKLogger.e(TAG, "Sending queue error", e)
            }
        }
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
     * 关闭连接
     */
    fun close() {
        sendJob?.cancel()
        receiveJob?.cancel()
        udpReceiveJob?.cancel()
        
        connectionState.set(false)
        sendQueue.clear()
        
        try {
            outputStream?.close()
            inputStream?.close()
            tcpSocket?.close()
            udpSocket?.close()
            Log.d(TAG, "Connection closed")
        } catch (e: IOException) {
            Log.e(TAG, "Error closing connection", e)
        }
        
        outputStream = null
        inputStream = null
        tcpSocket = null
        udpSocket = null
    }
    
    /**
     * 检查是否已连接
     */
    fun isConnected(): Boolean {
        return connectionState.get() && tcpSocket?.isConnected == true && !tcpSocket!!.isClosed
    }
    
    /**
     * 获取队列大小
     */
    fun getQueueSize(): Int {
        return sendQueue.size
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
 * 视频通道回调
 */
interface VideoChannelCallback {
    fun onConnected()
    fun onDisconnected()
    fun onError(error: NetworkError)
    fun onConfigurationReceived(width: Int, height: Int, fps: Int, bitrate: Int)
}
