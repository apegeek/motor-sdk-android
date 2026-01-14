package com.motor.sdk.receiver.streaming

import android.content.Context
import android.view.Surface
import com.motor.sdk.receiver.decoder.DecoderCallback
import com.motor.sdk.receiver.decoder.DecoderError
import com.motor.sdk.receiver.decoder.VideoDecoder
import com.motor.sdk.receiver.model.ErrorCode
import com.motor.sdk.receiver.model.SDKError
import com.motor.sdk.receiver.util.SDKLogger

/**
 * 投屏会话管理器（接收端）
 * 负责投屏会话的完整生命周期管理
 * 需求: 12.2, 12.3, 12.4, 12.5
 */
class StreamingSessionManager(
    private val context: Context
) {
    
    companion object {
        private const val TAG = "StreamingSessionManager"
    }
    
    private var videoDecoder: VideoDecoder? = null
    private var sessionCallback: SessionCallback? = null
    private var sessionState = SessionState.IDLE
    private var renderSurface: Surface? = null
    
    /**
     * 设置渲染Surface
     */
    fun setRenderSurface(surface: Surface) {
        this.renderSurface = surface
        SDKLogger.d(TAG, "Render surface set")
    }
    
    /**
     * 开始投屏会话
     * 需求: 12.2
     */
    fun startSession(callback: SessionCallback) {
        if (sessionState != SessionState.IDLE) {
            SDKLogger.w(TAG, "Session already active: $sessionState")
            callback.onSessionFailed(SDKError(
                code = ErrorCode.STREAMING_ALREADY_STARTED,
                message = "投屏会话已经在运行"
            ))
            return
        }
        
        this.sessionCallback = callback
        sessionState = SessionState.STARTING
        
        SDKLogger.i(TAG, "Starting streaming session")
        
        try {
            val surface = renderSurface
            if (surface == null) {
                throw IllegalStateException("Render surface not set")
            }
            
            // 初始化解码器
            val decoder = VideoDecoder()
            videoDecoder = decoder
            
            val success = decoder.initialize(surface, callback = object : DecoderCallback {
                override fun onError(error: DecoderError) {
                    SDKLogger.e(TAG, "Decoder error: $error")
                    
                    when (error) {
                        DecoderError.CONSECUTIVE_FAILURES -> {
                            // 连续失败，通知用户
                            handleSessionError(SDKError(
                                code = ErrorCode.DECODER_CONSECUTIVE_FAILURES,
                                message = "解码器连续失败，投屏连接异常"
                            ))
                        }
                        else -> {
                            // 其他错误，记录但不中断会话
                            SDKLogger.w(TAG, "Decoder error occurred but session continues: $error")
                        }
                    }
                }
            })
            
            if (!success) {
                throw IllegalStateException("Failed to initialize decoder")
            }
            
            sessionState = SessionState.ACTIVE
            SDKLogger.i(TAG, "Streaming session started successfully")
            callback.onSessionStarted()
            
        } catch (e: Exception) {
            SDKLogger.e(TAG, "Failed to start session", e)
            handleSessionError(SDKError(
                code = ErrorCode.STREAMING_FAILED,
                message = "启动投屏会话失败: ${e.message}",
                cause = e
            ))
        }
    }
    
    /**
     * 解码视频数据
     */
    fun decodeVideoData(nalu: ByteArray) {
        if (sessionState != SessionState.ACTIVE) {
            SDKLogger.w(TAG, "Session not active, ignoring video data")
            return
        }
        
        try {
            videoDecoder?.decode(nalu)
        } catch (e: Exception) {
            SDKLogger.e(TAG, "Error decoding video data", e)
        }
    }
    
    /**
     * 停止投屏会话
     * 需求: 12.2, 12.4
     * 流程：释放解码器资源 → 关闭投屏界面
     */
    fun stopSession() {
        if (sessionState == SessionState.IDLE) {
            SDKLogger.w(TAG, "No active session to stop")
            return
        }
        
        SDKLogger.i(TAG, "Stopping streaming session")
        sessionState = SessionState.STOPPING
        
        try {
            // 清理资源
            cleanupResources()
            
            sessionState = SessionState.IDLE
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
     * 清理资源
     * 需求: 12.3, 12.4, 12.5
     */
    private fun cleanupResources() {
        try {
            // 释放解码器
            videoDecoder?.release()
            videoDecoder = null
            
            SDKLogger.d(TAG, "Resources cleaned up")
        } catch (e: Exception) {
            SDKLogger.e(TAG, "Error cleaning up resources", e)
        }
    }
    
    /**
     * 处理会话错误
     * 需求: 12.5 - 异常断开时的资源清理
     */
    private fun handleSessionError(error: SDKError) {
        SDKLogger.e(TAG, "Session error: ${error.message}")
        
        // 清理资源
        cleanupResources()
        
        sessionState = SessionState.IDLE
        sessionCallback?.onSessionFailed(error)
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
     * 释放管理器资源
     */
    fun release() {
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
}
