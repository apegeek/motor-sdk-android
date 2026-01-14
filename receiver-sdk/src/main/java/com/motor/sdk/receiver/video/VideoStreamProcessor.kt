package com.motor.sdk.receiver.video

import android.util.Log
import android.view.Surface
import com.motor.sdk.receiver.decoder.DecoderCallback
import com.motor.sdk.receiver.decoder.DecoderError
import com.motor.sdk.receiver.decoder.VideoDecoder
import com.motor.sdk.receiver.network.VideoChannel
import com.motor.sdk.receiver.network.VideoChannelCallback
import com.motor.sdk.receiver.network.VideoChannelError
import com.motor.sdk.receiver.protocol.Protocol

/**
 * 视频流处理器
 * 连接VideoChannel和VideoDecoder，实现视频数据流处理管道
 * 需求: 8.4, 12.2
 */
class VideoStreamProcessor {
    
    companion object {
        private const val TAG = "VideoStreamProcessor"
    }
    
    private val videoChannel = VideoChannel()
    private val videoDecoder = VideoDecoder()
    
    private var callback: VideoStreamCallback? = null
    private var isStreaming = false
    
    /**
     * 启动视频流处理
     */
    fun start(surface: Surface, callback: VideoStreamCallback) {
        this.callback = callback
        
        Log.d(TAG, "Starting video stream processor")
        
        // 初始化解码器
        val decoderInitialized = videoDecoder.initialize(
            surface = surface,
            width = Protocol.VIDEO_WIDTH,
            height = Protocol.VIDEO_HEIGHT,
            callback = object : DecoderCallback {
                override fun onError(error: DecoderError) {
                    handleDecoderError(error)
                }
            }
        )
        
        if (!decoderInitialized) {
            Log.e(TAG, "Failed to initialize decoder")
            callback.onError(VideoStreamError.DECODER_INIT_FAILED)
            return
        }
        
        // 启动视频通道服务器
        videoChannel.startServer(
            port = Protocol.PORT_VIDEO,
            callback = object : VideoChannelCallback {
                override fun onServerStarted() {
                    Log.d(TAG, "Video channel server started")
                    callback.onServerStarted()
                }
                
                override fun onClientConnected() {
                    Log.d(TAG, "Video client connected")
                    isStreaming = true
                    callback.onStreamingStarted()
                }
                
                override fun onClientDisconnected() {
                    Log.d(TAG, "Video client disconnected")
                    isStreaming = false
                    callback.onStreamingStopped()
                }
                
                override fun onVideoFrameReceived(nalu: ByteArray, timestamp: Long, type: Byte) {
                    handleVideoFrame(nalu, timestamp, type)
                }
                
                override fun onError(error: VideoChannelError) {
                    handleChannelError(error)
                }
            }
        )
    }
    
    /**
     * 处理视频帧
     */
    private fun handleVideoFrame(nalu: ByteArray, timestamp: Long, type: Byte) {
        try {
            when (type) {
                Protocol.VIDEO_TYPE_DATA -> {
                    // 视频数据，送入解码器
                    videoDecoder.decode(nalu)
                }
                Protocol.VIDEO_TYPE_START_MIRROR -> {
                    // 开始投屏指令
                    Log.d(TAG, "Received start mirror command")
                    callback?.onMirrorCommandReceived(MirrorCommand.START)
                }
                Protocol.VIDEO_TYPE_STOP_MIRROR -> {
                    // 停止投屏指令
                    Log.d(TAG, "Received stop mirror command")
                    callback?.onMirrorCommandReceived(MirrorCommand.STOP)
                }
                else -> {
                    Log.w(TAG, "Unknown video packet type: $type")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling video frame", e)
        }
    }
    
    /**
     * 处理解码器错误
     */
    private fun handleDecoderError(error: DecoderError) {
        Log.e(TAG, "Decoder error: $error")
        
        when (error) {
            DecoderError.INIT_FAILED -> {
                callback?.onError(VideoStreamError.DECODER_INIT_FAILED)
            }
            DecoderError.DECODE_FAILED -> {
                // 解码失败，但会自动重试
                callback?.onError(VideoStreamError.DECODE_FAILED)
            }
            DecoderError.CONSECUTIVE_FAILURES -> {
                // 连续失败，通知用户
                callback?.onError(VideoStreamError.CONSECUTIVE_DECODE_FAILURES)
            }
            DecoderError.NOT_SUPPORTED -> {
                callback?.onError(VideoStreamError.DECODER_NOT_SUPPORTED)
            }
        }
    }
    
    /**
     * 处理通道错误
     */
    private fun handleChannelError(error: VideoChannelError) {
        Log.e(TAG, "Channel error: $error")
        
        when (error) {
            VideoChannelError.SERVER_START_FAILED -> {
                callback?.onError(VideoStreamError.SERVER_START_FAILED)
            }
            VideoChannelError.RECEIVE_FAILED -> {
                callback?.onError(VideoStreamError.RECEIVE_FAILED)
            }
        }
    }
    
    /**
     * 停止视频流处理
     */
    fun stop() {
        Log.d(TAG, "Stopping video stream processor")
        
        isStreaming = false
        
        // 关闭视频通道
        videoChannel.close()
        
        // 释放解码器
        videoDecoder.release()
        
        callback?.onStreamingStopped()
    }
    
    /**
     * 检查是否正在投屏
     */
    fun isStreaming(): Boolean = isStreaming
    
    /**
     * 检查解码器是否使用硬件加速
     */
    fun isHardwareAccelerated(): Boolean = videoDecoder.isHardwareAccelerated()
}

/**
 * 视频流回调
 */
interface VideoStreamCallback {
    fun onServerStarted()
    fun onStreamingStarted()
    fun onStreamingStopped()
    fun onMirrorCommandReceived(command: MirrorCommand)
    fun onError(error: VideoStreamError)
}

/**
 * 投屏指令
 */
enum class MirrorCommand {
    START,
    STOP
}

/**
 * 视频流错误类型
 */
enum class VideoStreamError {
    DECODER_INIT_FAILED,
    DECODE_FAILED,
    CONSECUTIVE_DECODE_FAILURES,
    DECODER_NOT_SUPPORTED,
    SERVER_START_FAILED,
    RECEIVE_FAILED
}
