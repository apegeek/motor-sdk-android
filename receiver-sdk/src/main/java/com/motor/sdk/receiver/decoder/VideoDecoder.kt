package com.motor.sdk.receiver.decoder

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.view.Surface
import com.motor.sdk.receiver.model.ErrorCode
import com.motor.sdk.receiver.protocol.Protocol
import com.motor.sdk.receiver.util.SDKLogger
import java.util.ArrayDeque

/**
 * 视频解码器
 * 负责H.264解码和渲染
 * 需求: 8.1, 8.2, 8.3, 8.4, 8.5, 8.6, 14.3
 */
class VideoDecoder {
    
    companion object {
        private const val TAG = "VideoDecoder"
    }
    
    private var mediaCodec: MediaCodec? = null
    private var surface: Surface? = null
    
    private var callback: DecoderCallback? = null
    private var isDecoding = false
    
    private var consecutiveFailures = 0

    private data class PendingFrame(
        val nalu: ByteArray,
        val presentationTimeUs: Long
    )

    private val queueLock = Any()
    private val availableInputIndices = ArrayDeque<Int>()
    private val pendingFrames = ArrayDeque<PendingFrame>()
    
    /**
     * 初始化解码器
     */
    fun initialize(
        surface: Surface,
        width: Int = Protocol.VIDEO_WIDTH,
        height: Int = Protocol.VIDEO_HEIGHT,
        callback: DecoderCallback
    ): Boolean {
        this.surface = surface
        this.callback = callback
        
        return initializeCodec(width, height)
    }
    
    /**
     * 初始化MediaCodec
     */
    private fun initializeCodec(width: Int, height: Int): Boolean {
        try {
            // 创建MediaFormat
            val format = MediaFormat.createVideoFormat(Protocol.VIDEO_MIME_TYPE, width, height)
            
            // 检测硬件解码器
            val codecName = selectCodec(Protocol.VIDEO_MIME_TYPE)
            if (codecName != null) {
                SDKLogger.d(TAG, "Using codec: $codecName")
                mediaCodec = MediaCodec.createByCodecName(codecName)
            } else {
                SDKLogger.d(TAG, "Using default codec")
                mediaCodec = MediaCodec.createDecoderByType(Protocol.VIDEO_MIME_TYPE)
            }
            
            // 配置解码器
            mediaCodec?.configure(format, surface, null, 0)
            
            // 设置回调
            mediaCodec?.setCallback(object : MediaCodec.Callback() {
                override fun onInputBufferAvailable(codec: MediaCodec, index: Int) {
                    try {
                        synchronized(queueLock) {
                            availableInputIndices.addLast(index)
                            drainQueuesLocked(codec)
                        }
                    } catch (e: Exception) {
                        SDKLogger.e(TAG, "Error handling input buffer availability", e)
                        handleDecodeError(e)
                    }
                }
                
                override fun onOutputBufferAvailable(
                    codec: MediaCodec,
                    index: Int,
                    info: MediaCodec.BufferInfo
                ) {
                    try {
                        // 渲染到Surface
                        codec.releaseOutputBuffer(index, true)
                        
                        // 成功解码，重置失败计数器
                        if (consecutiveFailures > 0) {
                            SDKLogger.d(TAG, "Successful decode, resetting failure counter (was: $consecutiveFailures)")
                            consecutiveFailures = 0
                        }
                        
                    } catch (e: Exception) {
                        SDKLogger.e(TAG, "Error releasing output buffer", e)
                        handleDecodeError(e)
                    }
                }
                
                override fun onError(codec: MediaCodec, e: MediaCodec.CodecException) {
                    SDKLogger.e(TAG, "Codec error", e)
                    handleDecodeError(e)
                }
                
                override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
                    SDKLogger.d(TAG, "Output format changed: $format")
                }
            })
            
            // 启动解码器
            mediaCodec?.start()
            isDecoding = true

            synchronized(queueLock) {
                availableInputIndices.clear()
                pendingFrames.clear()
            }
            
            SDKLogger.i(TAG, "Decoder initialized: ${width}x$height")
            
            return true
            
        } catch (e: Exception) {
            SDKLogger.logCodecError(
                ErrorCode.DECODER_INIT_FAILED,
                "Failed to initialize decoder",
                "Width: $width, Height: $height",
                e
            )
            callback?.onError(DecoderError.INIT_FAILED)
            return false
        }
    }
    
    /**
     * 解码NALU数据
     */
    fun decode(nalu: ByteArray, presentationTimeUs: Long = System.nanoTime() / 1000L) {
        if (!isDecoding) {
            SDKLogger.w(TAG, "Decoder not initialized")
            return
        }
        
        try {
            val codec = mediaCodec
            if (codec == null) return

            synchronized(queueLock) {
                pendingFrames.addLast(PendingFrame(nalu = nalu, presentationTimeUs = presentationTimeUs))
                while (pendingFrames.size > 120) {
                    pendingFrames.removeFirst()
                }
                drainQueuesLocked(codec)
            }
            
        } catch (e: Exception) {
            SDKLogger.e(TAG, "Error decoding NALU", e)
            handleDecodeError(e)
        }
    }

    private fun drainQueuesLocked(codec: MediaCodec) {
        while (availableInputIndices.isNotEmpty() && pendingFrames.isNotEmpty()) {
            val index = availableInputIndices.removeFirst()
            val frame = pendingFrames.removeFirst()

            val inputBuffer = codec.getInputBuffer(index)
            if (inputBuffer == null) {
                continue
            }

            inputBuffer.clear()
            inputBuffer.put(frame.nalu)

            codec.queueInputBuffer(
                index,
                0,
                frame.nalu.size,
                frame.presentationTimeUs,
                0
            )
        }
    }
    
    /**
     * 处理解码错误
     * 需求 8.5, 8.6, 14.3
     * 
     * @param cause 错误原因（可选）
     */
    private fun handleDecodeError(cause: Throwable? = null) {
        consecutiveFailures++
        
        // 记录错误日志（需求 14.3）
        SDKLogger.logCodecError(
            ErrorCode.DECODER_ERROR,
            "Decode error occurred",
            "Consecutive failures: $consecutiveFailures/${Protocol.DECODE_ERROR_THRESHOLD}",
            cause
        )
        
        if (consecutiveFailures < Protocol.DECODE_ERROR_THRESHOLD) {
            // 需求 8.5: 失败次数<5时，尝试重新初始化解码器
            SDKLogger.i(TAG, "Attempting to reinitialize decoder (failure $consecutiveFailures/${Protocol.DECODE_ERROR_THRESHOLD})")
            
            val currentSurface = surface
            if (currentSurface != null) {
                try {
                    // 释放当前解码器
                    mediaCodec?.stop()
                    mediaCodec?.release()
                    mediaCodec = null

                    synchronized(queueLock) {
                        availableInputIndices.clear()
                        pendingFrames.clear()
                    }
                    
                    // 重新初始化
                    val success = initializeCodec(Protocol.VIDEO_WIDTH, Protocol.VIDEO_HEIGHT)
                    
                    if (success) {
                        SDKLogger.i(TAG, "Decoder reinitialized successfully")
                    } else {
                        SDKLogger.e(TAG, "Failed to reinitialize decoder")
                    }
                } catch (e: Exception) {
                    SDKLogger.logCodecError(
                        ErrorCode.DECODER_REINIT_FAILED,
                        "Error during decoder reinitialization",
                        "Failure count: $consecutiveFailures",
                        e
                    )
                }
            }
            
            // 通知解码失败，但不是致命错误
            callback?.onError(DecoderError.DECODE_FAILED)
            
        } else {
            // 需求 8.6: 连续5帧失败后，通知用户投屏连接异常
            SDKLogger.logCodecError(
                ErrorCode.DECODER_CONSECUTIVE_FAILURES,
                "Consecutive decode failures exceeded threshold",
                "Failed $consecutiveFailures times (threshold: ${Protocol.DECODE_ERROR_THRESHOLD})",
                cause
            )
            callback?.onError(DecoderError.CONSECUTIVE_FAILURES)
        }
    }
    
    /**
     * 选择解码器
     * 优先选择硬件解码器
     */
    private fun selectCodec(mimeType: String): String? {
        val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
        for (codecInfo in codecList.codecInfos) {
            if (codecInfo.isEncoder) {
                continue
            }
            
            val types = codecInfo.supportedTypes
            for (type in types) {
                if (type.equals(mimeType, ignoreCase = true)) {
                    // 优先选择硬件解码器
                    if (isHardwareAccelerated(codecInfo)) {
                        return codecInfo.name
                    }
                }
            }
        }
        
        return null
    }
    
    /**
     * 检查是否是硬件加速解码器
     */
    fun isHardwareAccelerated(): Boolean {
        val codecInfo = mediaCodec?.codecInfo
        return codecInfo?.let { isHardwareAccelerated(it) } ?: false
    }
    
    /**
     * 检查是否是硬件加速解码器
     */
    private fun isHardwareAccelerated(codecInfo: MediaCodecInfo): Boolean {
        val name = codecInfo.name.lowercase()
        
        // 硬件解码器通常包含这些关键字
        return name.contains("qcom") ||  // Qualcomm
               name.contains("exynos") ||  // Samsung
               name.contains("mtk") ||  // MediaTek
               name.contains("kirin") ||  // Huawei
               name.contains("omx.google") && name.contains("hardware")
    }
    
    /**
     * 释放资源
     */
    fun release() {
        isDecoding = false
        
        try {
            mediaCodec?.stop()
            mediaCodec?.release()
            mediaCodec = null
            
            SDKLogger.d(TAG, "Decoder released")
        } catch (e: Exception) {
            SDKLogger.e(TAG, "Error releasing decoder", e)
        }
        
        synchronized(queueLock) {
            availableInputIndices.clear()
            pendingFrames.clear()
        }

        consecutiveFailures = 0
    }
}

/**
 * 解码器回调
 */
interface DecoderCallback {
    fun onError(error: DecoderError)
}

/**
 * 解码器错误类型
 */
enum class DecoderError {
    INIT_FAILED,
    DECODE_FAILED,
    CONSECUTIVE_FAILURES,
    NOT_SUPPORTED
}
