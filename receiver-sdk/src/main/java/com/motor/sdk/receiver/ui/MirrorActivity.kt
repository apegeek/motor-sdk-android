package com.motor.sdk.receiver.ui

import android.os.Bundle
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.motor.sdk.receiver.video.MirrorCommand
import com.motor.sdk.receiver.video.VideoStreamCallback
import com.motor.sdk.receiver.video.VideoStreamError
import com.motor.sdk.receiver.video.VideoStreamProcessor

/**
 * 投屏界面Activity
 * 显示手机投屏内容
 * 需求: 8.4, 12.2
 */
class MirrorActivity : AppCompatActivity() {
    
    companion object {
        private const val TAG = "MirrorActivity"
    }
    
    private lateinit var surfaceView: SurfaceView
    private lateinit var statusText: TextView
    
    private val videoStreamProcessor = VideoStreamProcessor()
    private var isSurfaceReady = false
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // 保持屏幕常亮
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        
        // 全屏显示
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )
        
        setupUI()
        setupSurfaceView()
    }
    
    /**
     * 设置UI
     */
    private fun setupUI() {
        // 创建SurfaceView
        surfaceView = SurfaceView(this)
        surfaceView.holder.addCallback(surfaceCallback)
        
        // 创建状态文本
        statusText = TextView(this).apply {
            text = "等待连接..."
            textSize = 16f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(32, 32, 32, 32)
        }
        
        // 设置布局
        val layout = android.widget.FrameLayout(this)
        layout.addView(surfaceView)
        layout.addView(statusText)
        
        setContentView(layout)
    }
    
    /**
     * 设置SurfaceView
     */
    private fun setupSurfaceView() {
        // SurfaceView会在surfaceCreated回调中初始化
    }
    
    /**
     * SurfaceView回调
     */
    private val surfaceCallback = object : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) {
            Log.d(TAG, "Surface created")
            isSurfaceReady = true
            startVideoStream(holder.surface)
        }
        
        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            Log.d(TAG, "Surface changed: ${width}x$height")
        }
        
        override fun surfaceDestroyed(holder: SurfaceHolder) {
            Log.d(TAG, "Surface destroyed")
            isSurfaceReady = false
            stopVideoStream()
        }
    }
    
    /**
     * 启动视频流
     */
    private fun startVideoStream(surface: android.view.Surface) {
        videoStreamProcessor.start(
            surface = surface,
            callback = object : VideoStreamCallback {
                override fun onServerStarted() {
                    runOnUiThread {
                        updateStatus("服务器已启动，等待连接...")
                    }
                }
                
                override fun onStreamingStarted() {
                    runOnUiThread {
                        updateStatus("投屏中...")
                        // 隐藏状态文本
                        statusText.postDelayed({
                            statusText.visibility = View.GONE
                        }, 2000)
                    }
                }
                
                override fun onStreamingStopped() {
                    runOnUiThread {
                        updateStatus("连接已断开")
                        statusText.visibility = View.VISIBLE
                    }
                }
                
                override fun onMirrorCommandReceived(command: MirrorCommand) {
                    runOnUiThread {
                        when (command) {
                            MirrorCommand.START -> {
                                updateStatus("开始投屏")
                            }
                            MirrorCommand.STOP -> {
                                updateStatus("停止投屏")
                                // 可以选择关闭Activity或返回等待状态
                            }
                        }
                    }
                }
                
                override fun onError(error: VideoStreamError) {
                    runOnUiThread {
                        handleError(error)
                    }
                }
            }
        )
    }
    
    /**
     * 停止视频流
     */
    private fun stopVideoStream() {
        videoStreamProcessor.stop()
    }
    
    /**
     * 更新状态文本
     */
    private fun updateStatus(status: String) {
        statusText.text = status
        Log.d(TAG, "Status: $status")
    }
    
    /**
     * 处理错误
     */
    private fun handleError(error: VideoStreamError) {
        val message = when (error) {
            VideoStreamError.DECODER_INIT_FAILED -> "解码器初始化失败"
            VideoStreamError.DECODE_FAILED -> "解码失败，正在重试..."
            VideoStreamError.CONSECUTIVE_DECODE_FAILURES -> "投屏连接异常，请检查网络"
            VideoStreamError.DECODER_NOT_SUPPORTED -> "设备不支持视频解码"
            VideoStreamError.SERVER_START_FAILED -> "服务器启动失败"
            VideoStreamError.RECEIVE_FAILED -> "接收数据失败"
        }
        
        updateStatus(message)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        
        // 对于致命错误，显示更长时间
        if (error == VideoStreamError.CONSECUTIVE_DECODE_FAILURES ||
            error == VideoStreamError.DECODER_NOT_SUPPORTED) {
            statusText.visibility = View.VISIBLE
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        stopVideoStream()
    }
    
    override fun onPause() {
        super.onPause()
        // 投屏时不应该暂停，保持运行
    }
    
    override fun onResume() {
        super.onResume()
        // 恢复全屏
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )
    }
}
