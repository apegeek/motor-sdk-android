package com.motor.sdk.sender.streaming

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import com.motor.sdk.sender.capture.ScreenCaptureManager
import com.motor.sdk.sender.connection.ConnectionManager
import com.motor.sdk.sender.model.SDKError
import com.motor.sdk.sender.model.SenderConfig

/**
 * 投屏协调器
 * 负责协调屏幕录制、编码和视频传输
 * 现在使用StreamingSessionManager来管理会话生命周期
 */
class StreamingCoordinator(
    private val context: Context,
    private val screenCaptureManager: ScreenCaptureManager,
    private val connectionManager: ConnectionManager
) {
    
    companion object {
        private const val TAG = "StreamingCoordinator"
    }
    
    private val sessionManager = StreamingSessionManager(context, screenCaptureManager, connectionManager)
    private var callback: StreamingCallback? = null
    
    /**
     * 更新分辨率配置
     */
    fun updateResolution(config: SenderConfig) {
        sessionManager.updateResolution(config)
    }

    /**
     * 开始投屏
     */
    fun startStreaming(
        resultCode: Int,
        data: Intent,
        callback: StreamingCallback
    ) {
        this.callback = callback
        
        sessionManager.startSession(resultCode, data, object : SessionCallback {
            override fun onSessionStarted() {
                callback.onStreamingStarted()
            }
            
            override fun onSessionStopped() {
                callback.onStreamingStopped()
            }
            
            override fun onSessionFailed(error: SDKError) {
                callback.onStreamingFailed(error)
            }
            
            override fun onSessionDurationWarning(durationMs: Long) {
                // 通知上层应用会话时长超过2小时
                callback.onDurationWarning(durationMs)
            }
        })
    }

    fun startMapStreaming(
        frameProvider: VideoFrameProvider,
        callback: StreamingCallback
    ) {
        this.callback = callback

        sessionManager.startMapSession(frameProvider, object : SessionCallback {
            override fun onSessionStarted() {
                callback.onStreamingStarted()
            }

            override fun onSessionStopped() {
                callback.onStreamingStopped()
            }

            override fun onSessionFailed(error: SDKError) {
                callback.onStreamingFailed(error)
            }

            override fun onSessionDurationWarning(durationMs: Long) {
                callback.onDurationWarning(durationMs)
            }
        })
    }
    
    /**
     * 停止投屏
     */
    fun stopStreaming() {
        sessionManager.stopSession()
    }
    
    /**
     * 检查是否正在投屏
     */
    fun isStreaming(): Boolean {
        return sessionManager.isSessionActive()
    }
    
    /**
     * 获取会话持续时长（毫秒）
     */
    fun getSessionDuration(): Long {
        return sessionManager.getSessionDuration()
    }
    
    /**
     * 释放资源
     */
    fun release() {
        sessionManager.release()
    }
}

/**
 * 投屏回调
 */
interface StreamingCallback {
    fun onStreamingStarted()
    fun onStreamingStopped()
    fun onStreamingFailed(error: SDKError)
    fun onDurationWarning(durationMs: Long)
}

fun interface VideoFrameProvider {
    fun requestFrame(targetWidth: Int, targetHeight: Int, onFrame: (Bitmap?) -> Unit)
}
