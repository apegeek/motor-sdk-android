package com.motor.sdk.receiver.streaming

import android.util.Log
import android.view.Surface
import com.motor.sdk.receiver.decoder.DecoderCallback
import com.motor.sdk.receiver.decoder.DecoderError
import com.motor.sdk.receiver.decoder.VideoDecoder
import com.motor.sdk.receiver.network.VideoChannel
import com.motor.sdk.receiver.network.VideoChannelCallback
import com.motor.sdk.receiver.network.VideoChannelError
import kotlinx.coroutines.*

/**
 * 视频流处理器
 * 负责协调视频接收和解码渲染
 */
class VideoStreamHandler {
    
    companion object {
        private const val TAG = "VideoStreamHandler"
    }
    
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    private val videoChannel = VideoChannel()
    private val videoDecoder = VideoDecoder()
    
    private var callback: VideoStreamCallback? = null
    private var isStreaming = false
    
    /**
     * 启动视频流
     */
    fun startStreaming(surface: Surface, callback: VideoStreamCallback) {
        this.callback = callback
        
        // 初始化解码器
        val decoderInitialized = videoDecoder.initialize(
            surface = surface,
            callback = object : DecoderCallback {
                override fun onError(error: DecoderError) {
                    Log.e(TAG, "Decoder error: $error")
                    
                    when (error) {
                        DecoderError.CONSECUTIVE_FAILURES -> {
                            // 连续失败，通知用户
                            callback.onStreamingError("连续解码失败，投屏连接异常")
                        }
                        DecoderError.INIT_FAILED -> {
                            callback.onStreamingError("解码器初始化失败")
                        }
                        else -> {
                            callback.onStreamingError("解码错误: $error")
                        }
                    }
                }
            }
        )
        
        if (!decoderInitialized) {
            callback.onStreamingError("解码器初始化失败")
            return
        }
        
        // 启动视频通道
        videoChannel.startServer(
            callback = object : VideoChannelCallback {
                override fun onServerStarted() {
                    Log.d(TAG, "Video server started")
                    callback.onStreamingStarted()
                }
                
                override fun onClientConnected() {
                    Log.d(TAG, "Video client connected")
                    isStreaming = true
                }
                
                override fun onClientDisconnected() {
                    Log.d(TAG, "Video client disconnected")
                    isStreaming = false
                    callback.onStreamingStopped()
                }
                
                override fun onVideoFrameReceived(nalu: ByteArray, timestamp: Long, type: Byte) {
                    handleVideoFrame(nalu, timestamp)
                }
                
                override fun onError(error: VideoChannelError) {
                    Log.e(TAG, "Video channel error: $error")
                    callback.onStreamingError("视频通道错误: $error")
                }
            }
        )
    }
    
    /**
     * 处理视频帧数据
     */
    private fun handleVideoFrame(nalu: ByteArray, timestamp: Long) {
        scope.launch(Dispatchers.IO) {
            try {
                videoDecoder.decode(nalu)
                withContext(Dispatchers.Main) {
                    callback?.onFrameDecoded(timestamp)
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error handling video data", e)
            }
        }
    }
    
    /**
     * 停止视频流
     */
    fun stopStreaming() {
        isStreaming = false
        
        videoChannel.close()
        videoDecoder.release()
        
        callback?.onStreamingStopped()
        
        Log.d(TAG, "Video streaming stopped")
    }
    
    /**
     * 检查是否正在流式传输
     */
    fun isStreaming(): Boolean {
        return isStreaming
    }
    
    /**
     * 检查是否使用硬件加速
     */
    fun isHardwareAccelerated(): Boolean {
        return videoDecoder.isHardwareAccelerated()
    }
    
    /**
     * 释放资源
     */
    fun release() {
        stopStreaming()
        scope.cancel()
    }
}

/**
 * 视频流回调
 */
interface VideoStreamCallback {
    /**
     * 流式传输已启动
     */
    fun onStreamingStarted()
    
    /**
     * 流式传输已停止
     */
    fun onStreamingStopped()
    
    /**
     * 帧已解码
     */
    fun onFrameDecoded(timestamp: Long)
    
    /**
     * 流式传输错误
     */
    fun onStreamingError(error: String)
}
