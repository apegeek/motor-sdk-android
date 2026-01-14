package com.motor.sdk.sender.streaming

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.Looper
import android.view.Surface
import com.motor.sdk.sender.capture.CaptureCallback
import com.motor.sdk.sender.capture.CaptureError
import com.motor.sdk.sender.capture.ScreenCaptureManager
import com.motor.sdk.sender.connection.ConnectionManager
import com.motor.sdk.sender.encoder.EncoderCallback
import com.motor.sdk.sender.encoder.EncoderError
import com.motor.sdk.sender.encoder.H264Encoder
import com.motor.sdk.sender.model.ErrorCode
import com.motor.sdk.sender.model.SDKError
import com.motor.sdk.sender.model.SenderConfig
import com.motor.sdk.sender.network.NetworkError
import com.motor.sdk.sender.network.VideoChannel
import com.motor.sdk.sender.network.VideoChannelCallback
import com.motor.sdk.sender.protocol.ProtocolEncoder
import com.motor.sdk.sender.util.SDKLogger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * 投屏会话管理器
 * 负责投屏会话的完整生命周期管理
 * 需求: 12.1, 12.2, 12.3, 12.4, 12.6
 */
class StreamingSessionManager(
    private val context: Context,
    private val screenCaptureManager: ScreenCaptureManager,
    private val connectionManager: ConnectionManager
) {
    
    companion object {
        private const val TAG = "StreamingSessionManager"
        
        // 投屏时长监控：2小时 = 7200000毫秒
        private const val SESSION_DURATION_WARNING_MS = 7200000L
    }
    
    private val protocolEncoder = ProtocolEncoder()
    private val handler = Handler(Looper.getMainLooper())
    
    private var encoder: H264Encoder? = null
    private var videoChannel: VideoChannel? = null
    private var encodingThread: Thread? = null
    @Volatile private var isEncodingActive = false
    @Volatile private var isFramePumpActive = false
    private var framePumpThread: Thread? = null
    private val frameLock = Any()
    @Volatile private var latestFrame: Bitmap? = null
    @Volatile private var frameRequestInFlight = false
    @Volatile private var frameRequestStartMs = 0L
    private var useScreenCapture = true
    private var mapFrameProvider: VideoFrameProvider? = null
    
    private var sessionCallback: SessionCallback? = null
    private var sessionState = SessionState.IDLE
    
    private var sessionStartTime = 0L
    private var durationWarningShown = false
    private var hasStartedStreamingFlow = false
    
    // 会话时长监控Runnable
    private val durationCheckRunnable = object : Runnable {
        override fun run() {
            checkSessionDuration()
            // 每分钟检查一次
            handler.postDelayed(this, 60000L)
        }
    }

    // 保存录屏权限结果，用于重启录屏
    private var savedResultCode: Int = 0
    private var savedResultData: Intent? = null

    // 屏幕宽高同步Runnable（每2秒发送一次）
    private val widthHeightSyncRunnable = object : Runnable {
        override fun run() {
            sendWidthHeight()
            // 每2秒发送一次
            handler.postDelayed(this, 2000L)
        }
    }
    
    /**
     * 更新分辨率配置
     * 来自 CommandChannel (Func Code 4)
     */
    fun updateResolution(config: SenderConfig) {
        SDKLogger.i(TAG, "Updating resolution from config: $config")
        
        // 1. 更新 VideoChannel 的参数 (用于发送 WIDTH_HEIGHT 包)
        // 优先使用横屏分辨率 (车载通常是横屏)
        val targetWidth = if (config.landscapeWidth > 0) config.landscapeWidth else config.portraitWidth
        val targetHeight = if (config.landscapeHeight > 0) config.landscapeHeight else config.portraitHeight
        
        if (targetWidth > 0 && targetHeight > 0) {
            videoChannel?.updateResolution(targetWidth, targetHeight)
            
            // 2. 如果正在投屏，需要重启编码器以应用新的分辨率
            if (sessionState == SessionState.ACTIVE && isEncodingActive) {
                SDKLogger.i(TAG, "Restarting encoder to apply new resolution: ${targetWidth}x${targetHeight}")
                
                // 停止当前编码
                stopEncoding()
                
                // 更新配置
                screenCaptureManager.setEncoderConfig(
                    targetWidth, 
                    targetHeight, 
                    if (config.frameRate > 0) config.frameRate else screenCaptureManager.getEncoderFps(),
                    if (config.bitRate > 0) config.bitRate else screenCaptureManager.getEncoderBitrate()
                )
                
                // 重新启动编码 (复用之前的 resultCode 和 data)
                if (useScreenCapture) {
                    if (savedResultData != null) {
                        startStreamingFlow(savedResultCode, savedResultData!!)
                    } else {
                        SDKLogger.e(TAG, "Cannot restart streaming: savedResultData is null")
                    }
                } else {
                    val provider = mapFrameProvider
                    if (provider != null) {
                        startMapStreamingFlow(provider)
                    } else {
                        SDKLogger.e(TAG, "Cannot restart map streaming: frameProvider is null")
                    }
                }
            } else if (sessionState == SessionState.STARTING) {
                // 如果正在启动中，直接更新配置
                 screenCaptureManager.setEncoderConfig(
                    targetWidth, 
                    targetHeight, 
                    if (config.frameRate > 0) config.frameRate else screenCaptureManager.getEncoderFps(),
                    if (config.bitRate > 0) config.bitRate else screenCaptureManager.getEncoderBitrate()
                )
            }
        }
    }

    /**
     * 停止编码和录屏
     */
    private fun stopEncoding() {
        SDKLogger.i(TAG, "Stopping encoding and screen capture")
        
        // 1. 停止编码循环
        isEncodingActive = false
        encodingThread?.let { thread ->
            try {
                thread.interrupt()
                thread.join(1000)
            } catch (e: InterruptedException) {
                SDKLogger.w(TAG, "Encoding thread join interrupted", e)
                Thread.currentThread().interrupt()
            }
        }
        encodingThread = null
        
        stopFramePump()

        if (useScreenCapture) {
            screenCaptureManager.stopCapture()
        }
        
        // 3. 停止编码器
        try {
            encoder?.stop()
            encoder?.release()
        } catch (e: Exception) {
            SDKLogger.e(TAG, "Error stopping encoder", e)
        }
        encoder = null
        
        // 4. 移除定时器
        handler.removeCallbacks(durationCheckRunnable)
        handler.removeCallbacks(widthHeightSyncRunnable)
    }

    /**
     * 开始投屏会话
     * 流程：连接视频通道 → 发送开始指令 → 启动编码 → 开始传输
     */
    fun startSession(
        resultCode: Int,
        data: Intent,
        callback: SessionCallback
    ) {
        if (sessionState != SessionState.IDLE) {
            SDKLogger.w(TAG, "Session already active: $sessionState")
            callback.onSessionFailed(SDKError(
                code = ErrorCode.STREAMING_ALREADY_STARTED,
                message = "投屏会话已经在运行"
            ))
            return
        }
        
        useScreenCapture = true
        mapFrameProvider = null

        val ip = connectionManager.getConnectedIp()
        if (ip.isNullOrEmpty()) {
            SDKLogger.e(TAG, "Cannot start streaming: Device IP unknown")
            callback.onSessionFailed(SDKError(
                code = ErrorCode.CONNECTION_FAILED,
                message = "无法获取设备IP地址"
            ))
            return
        }
        
        this.sessionCallback = callback
        sessionState = SessionState.STARTING
        hasStartedStreamingFlow = false
        
        SDKLogger.i(TAG, "Starting streaming session to $ip")
        
        try {
            // 步骤1: 创建并连接视频通道
            val screenWidth = screenCaptureManager.getScreenWidth()
            val screenHeight = screenCaptureManager.getScreenHeight()
            videoChannel = VideoChannel(protocolEncoder, screenWidth, screenHeight)
            if (videoChannel == null) {
                throw IllegalStateException("Video channel not available")
            }
            
            val network = connectionManager.getConnectedNetwork()
            val localIp = connectionManager.getLocalIp()
            
            videoChannel?.connect(ip, network, localIp, object : VideoChannelCallback {
                private val timeoutRunnable = Runnable {
                    if (sessionState == SessionState.STARTING && !hasStartedStreamingFlow) {
                        SDKLogger.w(TAG, "Configuration timeout, using default settings")
                        hasStartedStreamingFlow = true
                        startStreamingFlow(resultCode, data)
                    }
                }

                override fun onConnected() {
                    SDKLogger.d(TAG, "Video channel connected, waiting for configuration...")
                    // Wait for configuration from receiver (timeout 2s)
                    handler.postDelayed(timeoutRunnable, 2000L)
                }

                override fun onConfigurationReceived(width: Int, height: Int, fps: Int, bitrate: Int) {
                    SDKLogger.i(TAG, "✅ Configuration received: ${width}x${height}, $fps fps, $bitrate bps")
                    handler.removeCallbacks(timeoutRunnable)
                    
                    if (sessionState == SessionState.STARTING && !hasStartedStreamingFlow) {
                        hasStartedStreamingFlow = true
                        // 关键修复：先更新配置，再启动编码器
                        screenCaptureManager.setEncoderConfig(width, height, fps, bitrate)
                        
                        SDKLogger.i(TAG, "🚀 Starting encoder with car config: ${width}x${height}")
                        
                        // Continue start flow
                        savedResultCode = resultCode
                        savedResultData = data
                        startStreamingFlow(resultCode, data)
                    }
                }

                override fun onDisconnected() {
                    handler.removeCallbacks(timeoutRunnable)
                    if (sessionState == SessionState.STARTING || sessionState == SessionState.ACTIVE) {
                        handleSessionError(SDKError(ErrorCode.CONNECTION_LOST, "视频通道断开"))
                    }
                }
                
                override fun onError(error: NetworkError) {
                    handler.removeCallbacks(timeoutRunnable)
                    SDKLogger.e(TAG, "Video channel error: $error")
                    // 如果正在启动中，通知失败
                    if (sessionState == SessionState.STARTING) {
                        handleSessionError(SDKError(ErrorCode.CONNECTION_FAILED, "视频通道连接失败: $error"))
                    } else if (sessionState == SessionState.ACTIVE) {
                        handleSessionError(SDKError(ErrorCode.CONNECTION_LOST, "视频通道错误: $error"))
                    }
                }
            })
            
        } catch (e: Exception) {
            SDKLogger.e(TAG, "Failed to start session", e)
            handleSessionError(SDKError(
                code = ErrorCode.STREAMING_FAILED,
                message = "启动投屏会话失败: ${e.message}",
                cause = e
            ))
        }
    }

    fun startMapSession(
        frameProvider: VideoFrameProvider,
        callback: SessionCallback
    ) {
        if (sessionState != SessionState.IDLE) {
            SDKLogger.w(TAG, "Session already active: $sessionState")
            callback.onSessionFailed(SDKError(
                code = ErrorCode.STREAMING_ALREADY_STARTED,
                message = "投屏会话已经在运行"
            ))
            return
        }

        useScreenCapture = false
        mapFrameProvider = frameProvider

        val ip = connectionManager.getConnectedIp()
        if (ip.isNullOrEmpty()) {
            SDKLogger.e(TAG, "Cannot start streaming: Device IP unknown")
            callback.onSessionFailed(SDKError(
                code = ErrorCode.CONNECTION_FAILED,
                message = "无法获取设备IP地址"
            ))
            return
        }

        this.sessionCallback = callback
        sessionState = SessionState.STARTING
        hasStartedStreamingFlow = false

        SDKLogger.i(TAG, "Starting map streaming session to $ip")

        try {
            val screenWidth = screenCaptureManager.getScreenWidth()
            val screenHeight = screenCaptureManager.getScreenHeight()
            videoChannel = VideoChannel(protocolEncoder, screenWidth, screenHeight)
            if (videoChannel == null) {
                throw IllegalStateException("Video channel not available")
            }

            val network = connectionManager.getConnectedNetwork()
            val localIp = connectionManager.getLocalIp()

            videoChannel?.connect(ip, network, localIp, object : VideoChannelCallback {
                private val timeoutRunnable = Runnable {
                    if (sessionState == SessionState.STARTING && !hasStartedStreamingFlow) {
                        SDKLogger.w(TAG, "Configuration timeout, using default settings")
                        hasStartedStreamingFlow = true
                        startMapStreamingFlow(frameProvider)
                    }
                }

                override fun onConnected() {
                    SDKLogger.d(TAG, "Video channel connected, waiting for configuration...")
                    handler.postDelayed(timeoutRunnable, 2000L)
                }

                override fun onConfigurationReceived(width: Int, height: Int, fps: Int, bitrate: Int) {
                    SDKLogger.i(TAG, "✅ Configuration received: ${width}x${height}, $fps fps, $bitrate bps")
                    handler.removeCallbacks(timeoutRunnable)

                    if (sessionState == SessionState.STARTING && !hasStartedStreamingFlow) {
                        hasStartedStreamingFlow = true
                        screenCaptureManager.setEncoderConfig(width, height, fps, bitrate)
                        SDKLogger.i(TAG, "🚀 Starting map encoder with car config: ${width}x${height}")
                        startMapStreamingFlow(frameProvider)
                    }
                }

                override fun onDisconnected() {
                    handler.removeCallbacks(timeoutRunnable)
                    if (sessionState == SessionState.STARTING || sessionState == SessionState.ACTIVE) {
                        handleSessionError(SDKError(ErrorCode.CONNECTION_LOST, "视频通道断开"))
                    }
                }

                override fun onError(error: NetworkError) {
                    handler.removeCallbacks(timeoutRunnable)
                    SDKLogger.e(TAG, "Video channel error: $error")
                    if (sessionState == SessionState.STARTING) {
                        handleSessionError(SDKError(ErrorCode.CONNECTION_FAILED, "视频通道连接失败: $error"))
                    } else if (sessionState == SessionState.ACTIVE) {
                        handleSessionError(SDKError(ErrorCode.CONNECTION_LOST, "视频通道错误: $error"))
                    }
                }
            })
        } catch (e: Exception) {
            SDKLogger.e(TAG, "Failed to start map session", e)
            handleSessionError(SDKError(
                code = ErrorCode.STREAMING_FAILED,
                message = "启动地图投送失败: ${e.message}",
                cause = e
            ))
        }
    }
    
    /**
     * 启动流媒体流程（在通道连接后调用）
     * 完全模仿bdSDK的实现
     */
    private fun startStreamingFlow(resultCode: Int, data: Intent) {
        try {
            // 步骤2: 初始化编码器（先初始化，再发送START_MIRROR）
            val newEncoder = H264Encoder()
            encoder = newEncoder
            
            // 获取编码配置
            val width = screenCaptureManager.getScreenWidth()
            val height = screenCaptureManager.getScreenHeight()
            val fps = screenCaptureManager.getEncoderFps()
            val bitrate = screenCaptureManager.getEncoderBitrate()
            
            val surface = newEncoder.initialize(
                width = width,
                height = height,
                fps = fps,
                bitrate = bitrate,
                callback = object : EncoderCallback {
                    override fun onEncodedData(nalu: ByteArray, timestampMs: Long) {
                        // ✅ 关键修复：使用handler.post确保回调不会阻塞编码线程
                        handler.post {
                            handleEncodedData(nalu, timestampMs)
                        }
                    }
                    
                    override fun onError(error: EncoderError) {
                        SDKLogger.e(TAG, "Encoder error: $error")
                        handler.post {
                            handleSessionError(SDKError(
                                code = ErrorCode.ENCODER_ENCODE_FAILED,
                                message = "编码器错误: $error"
                            ))
                        }
                    }
                }
            )
            
            if (surface == null) {
                throw IllegalStateException("Failed to get encoder surface")
            }
            
            // 步骤4: 启动屏幕录制
            screenCaptureManager.startCapture(resultCode, data, surface, object : CaptureCallback {
                override fun onStarted() {
                    onCaptureStarted()
                }
                
                override fun onStopped() {
                    SDKLogger.d(TAG, "Screen capture stopped")
                }
                
                override fun onError(error: CaptureError) {
                    SDKLogger.e(TAG, "Screen capture error: $error")
                    handleSessionError(SDKError(
                        code = ErrorCode.SCREEN_CAPTURE_FAILED,
                        message = "屏幕录制错误: $error"
                    ))
                }
            })
            
        } catch (e: Exception) {
            SDKLogger.e(TAG, "Failed to start streaming flow", e)
            handleSessionError(SDKError(
                code = ErrorCode.STREAMING_FAILED,
                message = "启动流媒体失败: ${e.message}",
                cause = e
            ))
        }
    }

    private fun startMapStreamingFlow(frameProvider: VideoFrameProvider) {
        try {
            val newEncoder = H264Encoder()
            encoder = newEncoder

            val width = screenCaptureManager.getScreenWidth()
            val height = screenCaptureManager.getScreenHeight()
            val fps = screenCaptureManager.getEncoderFps()
            val bitrate = screenCaptureManager.getEncoderBitrate()

            val surface = newEncoder.initialize(
                width = width,
                height = height,
                fps = fps,
                bitrate = bitrate,
                callback = object : EncoderCallback {
                    override fun onEncodedData(nalu: ByteArray, timestampMs: Long) {
                        handler.post {
                            handleEncodedData(nalu, timestampMs)
                        }
                    }

                    override fun onError(error: EncoderError) {
                        SDKLogger.e(TAG, "Encoder error: $error")
                        handler.post {
                            handleSessionError(SDKError(
                                code = ErrorCode.ENCODER_ENCODE_FAILED,
                                message = "编码器错误: $error"
                            ))
                        }
                    }
                }
            )

            if (surface == null) {
                throw IllegalStateException("Failed to get encoder surface")
            }

            startFramePump(surface, fps, width, height, frameProvider)
            onCaptureStarted()
        } catch (e: Exception) {
            SDKLogger.e(TAG, "Failed to start map streaming flow", e)
            handleSessionError(SDKError(
                code = ErrorCode.STREAMING_FAILED,
                message = "启动地图投送失败: ${e.message}",
                cause = e
            ))
        }
    }
    
    /**
     * 屏幕录制启动成功回调
     * 启动编码循环线程（模仿bdSDK）
     * 
     * ✅ 关键修复：完全按照bdSDK实现
     * - 不在这里发送START_MIRROR（只在TCP握手时发送一次）
     * - 会话激活后立即同步一次WIDTH_HEIGHT并启动定时同步
     */
    private fun onCaptureStarted() {
        sessionState = SessionState.ACTIVE
        sessionStartTime = System.currentTimeMillis()
        durationWarningShown = false
        
        // 启动时长监控
        handler.postDelayed(durationCheckRunnable, 60000L)

        sendWidthHeight()
        handler.postDelayed(widthHeightSyncRunnable, 2000L)
        
        // ✅ 修复：不在这里发送START_MIRROR
        // START_MIRROR只在TCP握手时发送一次
        
        // 启动编码循环线程（模仿bdSDK的mExecutorService.execute）
        isEncodingActive = true
        encodingThread = Thread {
            SDKLogger.i(TAG, "Encoding thread started")
            var loopCount = 0L
            
            while (isEncodingActive) {
                try {
                    // 调用编码器的encodeFrame()方法
                    // 这会轮询MediaCodec的输出buffer
                    encoder?.encodeFrame()
                    
                    loopCount++
                    // 每1000次循环打印一次日志
                    if (loopCount % 1000 == 0L) {
                        SDKLogger.d(TAG, "🔍 Encoding loop: $loopCount iterations, videoPackets=$videoPacketCount")
                    }
                } catch (e: Exception) {
                    SDKLogger.e(TAG, "Error in encoding loop", e)
                    if (isEncodingActive) {
                        // 短暂休眠后继续
                        Thread.sleep(10)
                    }
                }
            }
            
            SDKLogger.i(TAG, "Encoding thread stopped")
        }.apply {
            name = "H264EncodingThread"
            start()
        }
        
        SDKLogger.i(TAG, "Streaming session started successfully")
        sessionCallback?.onSessionStarted()
    }

    private fun startFramePump(
        surface: Surface,
        encoderFps: Int,
        targetWidth: Int,
        targetHeight: Int,
        frameProvider: VideoFrameProvider
    ) {
        stopFramePump()

        isFramePumpActive = true
        frameRequestInFlight = false

        framePumpThread = Thread {
            val eglDisplay: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                isFramePumpActive = false
                return@Thread
            }

            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                isFramePumpActive = false
                return@Thread
            }

            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, configs.size, numConfigs, 0)) {
                EGL14.eglTerminate(eglDisplay)
                isFramePumpActive = false
                return@Thread
            }

            val eglConfig = configs[0] ?: run {
                EGL14.eglTerminate(eglDisplay)
                isFramePumpActive = false
                return@Thread
            }

            val contextAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
            )
            val eglContext: EGLContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) {
                EGL14.eglTerminate(eglDisplay)
                isFramePumpActive = false
                return@Thread
            }

            val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
            val eglSurface: EGLSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, surfaceAttribs, 0)
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglTerminate(eglDisplay)
                isFramePumpActive = false
                return@Thread
            }

            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                EGL14.eglDestroySurface(eglDisplay, eglSurface)
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglTerminate(eglDisplay)
                isFramePumpActive = false
                return@Thread
            }

            val program = createProgram(
                vertexSource = """
                    attribute vec4 aPosition;
                    attribute vec2 aTexCoord;
                    varying vec2 vTexCoord;
                    void main() {
                        gl_Position = aPosition;
                        vTexCoord = aTexCoord;
                    }
                """.trimIndent(),
                fragmentSource = """
                    precision mediump float;
                    varying vec2 vTexCoord;
                    uniform sampler2D uTexture;
                    void main() {
                        gl_FragColor = texture2D(uTexture, vTexCoord);
                    }
                """.trimIndent()
            )

            val positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
            val texCoordHandle = GLES20.glGetAttribLocation(program, "aTexCoord")
            val textureHandle = GLES20.glGetUniformLocation(program, "uTexture")

            val vertexCoords = floatArrayOf(
                -1f, -1f,
                1f, -1f,
                -1f, 1f,
                1f, 1f
            )
            val texCoords = floatArrayOf(
                0f, 1f,
                1f, 1f,
                0f, 0f,
                1f, 0f
            )

            val vertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(vertexCoords.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(vertexCoords)
                .apply { position(0) }

            val texBuffer: FloatBuffer = ByteBuffer.allocateDirect(texCoords.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(texCoords)
                .apply { position(0) }

            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            val textureId = textures[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)

            val pumpFps = encoderFps.coerceIn(1, 15)
            val frameIntervalMs = (1000L / pumpFps).coerceAtLeast(16L)

            while (isFramePumpActive) {
                val frameStartMs = System.currentTimeMillis()

                if (frameRequestInFlight && frameRequestStartMs > 0L) {
                    val requestElapsed = frameStartMs - frameRequestStartMs
                    if (requestElapsed > 1500L) {
                        frameRequestInFlight = false
                        frameRequestStartMs = 0L
                    }
                }

                if (!frameRequestInFlight) {
                    frameRequestInFlight = true
                    frameRequestStartMs = frameStartMs
                    runCatching {
                        frameProvider.requestFrame(targetWidth, targetHeight) { bitmap ->
                            if (!isFramePumpActive) {
                                if (bitmap != null && !bitmap.isRecycled) {
                                    runCatching { bitmap.recycle() }
                                }
                                frameRequestInFlight = false
                                frameRequestStartMs = 0L
                                return@requestFrame
                            }

                            val previous = synchronized(frameLock) {
                                val old = latestFrame
                                latestFrame = bitmap
                                old
                            }

                            if (previous != null && previous !== bitmap && !previous.isRecycled) {
                                runCatching { previous.recycle() }
                            }

                            frameRequestInFlight = false
                            frameRequestStartMs = 0L
                        }
                    }.onFailure {
                        frameRequestInFlight = false
                        frameRequestStartMs = 0L
                    }
                }

                val frameBitmap = synchronized(frameLock) {
                    val bitmap = latestFrame
                    latestFrame = null
                    bitmap
                }
                if (frameBitmap != null && !frameBitmap.isRecycled) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, frameBitmap, 0)
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
                    runCatching { frameBitmap.recycle() }
                }

                GLES20.glViewport(0, 0, targetWidth, targetHeight)
                GLES20.glClearColor(0f, 0f, 0f, 1f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

                GLES20.glUseProgram(program)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
                GLES20.glUniform1i(textureHandle, 0)

                GLES20.glEnableVertexAttribArray(positionHandle)
                GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)

                GLES20.glEnableVertexAttribArray(texCoordHandle)
                GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 0, texBuffer)

                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

                GLES20.glDisableVertexAttribArray(positionHandle)
                GLES20.glDisableVertexAttribArray(texCoordHandle)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
                GLES20.glUseProgram(0)

                EGL14.eglSwapBuffers(eglDisplay, eglSurface)

                val elapsedMs = System.currentTimeMillis() - frameStartMs
                val sleepMs = frameIntervalMs - elapsedMs
                if (sleepMs > 0) {
                    try {
                        Thread.sleep(sleepMs)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                    }
                }
            }

            GLES20.glDeleteProgram(program)
            GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)

            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(eglDisplay, eglSurface)
            EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
        }.apply {
            name = "MapFramePumpThread"
            start()
        }
    }

    private fun stopFramePump() {
        isFramePumpActive = false
        val thread = framePumpThread
        framePumpThread = null
        thread?.interrupt()
        if (thread != null) {
            try {
                thread.join(1000)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }

        frameRequestInFlight = false
        frameRequestStartMs = 0L
        val bitmap = synchronized(frameLock) {
            val b = latestFrame
            latestFrame = null
            b
        }
        if (bitmap != null && !bitmap.isRecycled) {
            bitmap.recycle()
        }
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vertexShader = loadShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragmentShader = loadShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)
        return program
    }

    private fun loadShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        return shader
    }
    
    
    private var videoPacketCount = 0L
    private var lastVideoPacketLogTime = 0L
    
    /**
     * 处理编码数据
     * 需求: 12.1 - 开始传输
     * 
     * ✅ 关键修复：完全模仿bdSDK的sendFrame()实现
     * 在第一帧后启动WIDTH_HEIGHT定时器
     */
    private fun handleEncodedData(nalu: ByteArray, timestampMs: Long) {
        // 🔍 调试日志：检查是否被调用
        if (videoPacketCount < 20 || videoPacketCount % 30 == 0L) {
            SDKLogger.d(TAG, "🔍 handleEncodedData: count=$videoPacketCount, size=${nalu.size}, state=$sessionState, channel=${videoChannel != null}")
        }
        
        if (sessionState != SessionState.ACTIVE) {
            SDKLogger.w(TAG, "❌ Session not active: $sessionState")
            return
        }
        
        try {
            val isImportant = containsImportantNalu(nalu)
            val videoPacket = protocolEncoder.encodeVideoPacket(nalu)
            
            if (videoChannel == null) {
                SDKLogger.e(TAG, "❌ videoChannel is null!")
                return
            }
            
            videoChannel?.send(videoPacket, isImportant)
            
            videoPacketCount++
            
            // 获取NALU类型用于日志
            val naluType = getNaluType(nalu)
            val naluTypeStr = when(naluType) {
                5 -> "IDR(关键帧)"
                7 -> "SPS"
                8 -> "PPS"
                1 -> "P帧"
                else -> "类型$naluType"
            }
            
            // Log every 100 packets or every 5 seconds
            val now = System.currentTimeMillis()
            if (videoPacketCount % 100 == 0L || now - lastVideoPacketLogTime >= 5000) {
                val queueSize = videoChannel?.getQueueSize() ?: 0
                SDKLogger.i(TAG, "📤 发送数据：VIDEO (0x00) - 已发送${videoPacketCount}包 (最新: $naluTypeStr, ${videoPacket.size}字节, 队列:$queueSize)")
                lastVideoPacketLogTime = now
            }
            
            // Log first 10 packets with details
            if (videoPacketCount <= 10) {
                SDKLogger.i(TAG, "📤 发送数据：VIDEO (0x00) #$videoPacketCount - $naluTypeStr, ${videoPacket.size}字节, 重要=${isImportant}")
            }
            
        } catch (e: Exception) {
            SDKLogger.e(TAG, "❌ 发送视频包失败", e)
            // 不中断会话，继续尝试发送下一帧
        }
    }
    
    /**
     * 获取NALU类型
     */
    private fun getNaluType(nalu: ByteArray): Int {
        var i = 0
        while (i + 4 <= nalu.size) {
            val startCodeLength = when {
                i + 4 <= nalu.size &&
                    nalu[i] == 0.toByte() &&
                    nalu[i + 1] == 0.toByte() &&
                    nalu[i + 2] == 0.toByte() &&
                    nalu[i + 3] == 1.toByte() -> 4
                i + 3 <= nalu.size &&
                    nalu[i] == 0.toByte() &&
                    nalu[i + 1] == 0.toByte() &&
                    nalu[i + 2] == 1.toByte() -> 3
                else -> 0
            }

            if (startCodeLength > 0) {
                val nalHeaderIndex = i + startCodeLength
                if (nalHeaderIndex < nalu.size) {
                    return nalu[nalHeaderIndex].toInt() and 0x1F
                }
            }
            i++
        }
        return -1
    }
    
    /**
     * 停止投屏会话
     * 需求: 12.2
     * 流程：停止传输 → 停止编码 → 发送停止指令
     */
    fun stopSession() {
        if (sessionState == SessionState.IDLE) {
            SDKLogger.w(TAG, "No active session to stop")
            return
        }
        
        SDKLogger.i(TAG, "Stopping streaming session")
        sessionState = SessionState.STOPPING
        
        try {
            // 步骤1-4: 停止编码和录屏
            stopEncoding()
            
            // 步骤5: 发送投屏停止指令
            sendStopCommand()
            
            // 步骤6: 清理资源
            cleanupResources()
            
            sessionState = SessionState.IDLE
            sessionStartTime = 0L
            durationWarningShown = false
            mapFrameProvider = null
            
            SDKLogger.i(TAG, "Streaming session stopped successfully")
            sessionCallback?.onSessionStopped()
            
        } catch (e: Exception) {
            SDKLogger.e(TAG, "Error stopping session", e)
            // 即使出错也要清理资源
            cleanupResources()
            sessionState = SessionState.IDLE
            
            sessionCallback?.onSessionFailed(SDKError(
                code = ErrorCode.STREAMING_FAILED,
                message = "停止投屏会话失败: ${e.message}",
                cause = e
            ))
        }
    }
    
    /**
     * 发送投屏停止指令
     */
    private fun sendStopCommand() {
        try {
            val stopPacket = protocolEncoder.encodeStopMirrorCommand()
            videoChannel?.send(stopPacket, true)
            SDKLogger.i(TAG, "📤 发送数据：STOP_MIRROR (0x05) - 包大小=${stopPacket.size}字节")
        } catch (e: Exception) {
            SDKLogger.e(TAG, "❌ 发送STOP_MIRROR失败", e)
            // 不抛出异常，继续清理流程
        }
    }
    
    /**
     * 清理资源
     * 需求: 12.3, 12.4, 12.5
     */
    private fun cleanupResources() {
        try {
            // 释放编码器
            encoder?.release()
            encoder = null
            
            // 关闭视频通道
            videoChannel?.close()
            videoChannel = null
            
            SDKLogger.d(TAG, "Resources cleaned up")
        } catch (e: Exception) {
            SDKLogger.e(TAG, "Error cleaning up resources", e)
        }
    }
    
    /**
     * 发送屏幕宽高数据包
     */
    private fun sendWidthHeight() {
        if (sessionState != SessionState.ACTIVE) {
            return
        }
        
        try {
            // 发送编码器实际使用的分辨率
            val width = screenCaptureManager.getScreenWidth()
            val height = screenCaptureManager.getScreenHeight()
            
            val whPacket = protocolEncoder.encodeWidthHeight(width, height)
            videoChannel?.send(whPacket, true)
            
            SDKLogger.i(TAG, "📤 发送数据：WIDTH_HEIGHT (0x06) - 分辨率=${width}x${height}, 包大小=${whPacket.size}字节")
        } catch (e: Exception) {
            SDKLogger.e(TAG, "❌ 发送WIDTH_HEIGHT失败", e)
            // 不中断会话，继续尝试
        }
    }

    private fun containsImportantNalu(nalu: ByteArray): Boolean {
        var i = 0
        while (i + 4 <= nalu.size) {
            val startCodeLength = when {
                i + 4 <= nalu.size &&
                    nalu[i] == 0.toByte() &&
                    nalu[i + 1] == 0.toByte() &&
                    nalu[i + 2] == 0.toByte() &&
                    nalu[i + 3] == 1.toByte() -> 4
                i + 3 <= nalu.size &&
                    nalu[i] == 0.toByte() &&
                    nalu[i + 1] == 0.toByte() &&
                    nalu[i + 2] == 1.toByte() -> 3
                else -> 0
            }

            if (startCodeLength == 0) {
                i++
                continue
            }

            val nalHeaderIndex = i + startCodeLength
            if (nalHeaderIndex >= nalu.size) return false

            val nalType = nalu[nalHeaderIndex].toInt() and 0x1F
            if (nalType == 5 || nalType == 7 || nalType == 8) return true

            i = nalHeaderIndex + 1
        }

        return false
    }
    
    /**
     * 处理会话错误
     * 需求: 12.5 - 异常断开时的资源清理
     */
    private fun handleSessionError(error: SDKError) {
        SDKLogger.e(TAG, "Session error: ${error.message}")
        
        // 停止编码线程
        isEncodingActive = false
        encodingThread?.interrupt()
        
        // 清理资源
        handler.removeCallbacks(durationCheckRunnable)
        handler.removeCallbacks(widthHeightSyncRunnable)
        stopFramePump()
        if (useScreenCapture) {
            screenCaptureManager.stopCapture()
        }
        encoder?.stop()
        cleanupResources()
        
        sessionState = SessionState.IDLE
        sessionStartTime = 0L
        durationWarningShown = false
        mapFrameProvider = null
        
        sessionCallback?.onSessionFailed(error)
    }
    
    /**
     * 检查会话时长
     * 需求: 12.6 - 投屏时长监控（2小时提示）
     */
    private fun checkSessionDuration() {
        if (sessionState != SessionState.ACTIVE) {
            return
        }
        
        val currentTime = System.currentTimeMillis()
        val duration = currentTime - sessionStartTime
        
        if (duration >= SESSION_DURATION_WARNING_MS && !durationWarningShown) {
            durationWarningShown = true
            SDKLogger.i(TAG, "Session duration exceeded 2 hours")
            sessionCallback?.onSessionDurationWarning(duration)
        }
    }
    
    /**
     * 获取当前会话状态
     */
    fun getSessionState(): SessionState {
        return sessionState
    }
    
    /**
     * 检查是否有活跃会话
     */
    fun isSessionActive(): Boolean {
        return sessionState == SessionState.ACTIVE
    }
    
    /**
     * 获取会话持续时长（毫秒）
     */
    fun getSessionDuration(): Long {
        if (sessionStartTime == 0L) {
            return 0L
        }
        return System.currentTimeMillis() - sessionStartTime
    }
    
    /**
     * 释放管理器资源
     */
    fun release() {
        handler.removeCallbacks(durationCheckRunnable)
        handler.removeCallbacks(widthHeightSyncRunnable)
        
        if (sessionState != SessionState.IDLE) {
            stopSession()
        }
        
        cleanupResources()
    }
}

/**
 * 会话状态枚举
 */
enum class SessionState {
    /** 空闲 */
    IDLE,
    
    /** 启动中 */
    STARTING,
    
    /** 活跃中 */
    ACTIVE,
    
    /** 停止中 */
    STOPPING
}

/**
 * 会话回调接口
 */
interface SessionCallback {
    /**
     * 会话启动成功
     */
    fun onSessionStarted()
    
    /**
     * 会话停止
     */
    fun onSessionStopped()
    
    /**
     * 会话失败
     */
    fun onSessionFailed(error: SDKError)
    
    /**
     * 会话时长警告（超过2小时）
     * @param durationMs 当前会话时长（毫秒）
     */
    fun onSessionDurationWarning(durationMs: Long)
}
