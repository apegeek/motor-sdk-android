package com.motor.sdk.receiver.ui

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.motor.sdk.receiver.video.MirrorCommand
import com.motor.sdk.receiver.video.VideoStreamCallback
import com.motor.sdk.receiver.video.VideoStreamError
import com.motor.sdk.receiver.video.VideoStreamProcessor

/**
 * 投屏Fragment
 * 可以嵌入到其他Activity中使用
 * 需求: 8.4, 12.2
 */
class MirrorFragment : Fragment() {
    
    companion object {
        private const val TAG = "MirrorFragment"
        
        fun newInstance(): MirrorFragment {
            return MirrorFragment()
        }
    }
    
    private lateinit var surfaceView: SurfaceView
    private lateinit var statusText: TextView
    
    private val videoStreamProcessor = VideoStreamProcessor()
    private var isSurfaceReady = false
    
    private var mirrorCallback: MirrorFragmentCallback? = null
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return createView()
    }
    
    /**
     * 创建视图
     */
    private fun createView(): View {
        val context = requireContext()
        
        // 创建SurfaceView
        surfaceView = SurfaceView(context)
        surfaceView.holder.addCallback(surfaceCallback)
        
        // 创建状态文本
        statusText = TextView(context).apply {
            text = "等待连接..."
            textSize = 16f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(32, 32, 32, 32)
        }
        
        // 创建布局
        val layout = FrameLayout(context)
        layout.addView(surfaceView)
        layout.addView(statusText)
        
        return layout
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
                    activity?.runOnUiThread {
                        updateStatus("服务器已启动，等待连接...")
                        mirrorCallback?.onServerStarted()
                    }
                }
                
                override fun onStreamingStarted() {
                    activity?.runOnUiThread {
                        updateStatus("投屏中...")
                        // 隐藏状态文本
                        statusText.postDelayed({
                            statusText.visibility = View.GONE
                        }, 2000)
                        mirrorCallback?.onStreamingStarted()
                    }
                }
                
                override fun onStreamingStopped() {
                    activity?.runOnUiThread {
                        updateStatus("连接已断开")
                        statusText.visibility = View.VISIBLE
                        mirrorCallback?.onStreamingStopped()
                    }
                }
                
                override fun onMirrorCommandReceived(command: MirrorCommand) {
                    activity?.runOnUiThread {
                        when (command) {
                            MirrorCommand.START -> {
                                updateStatus("开始投屏")
                            }
                            MirrorCommand.STOP -> {
                                updateStatus("停止投屏")
                            }
                        }
                        mirrorCallback?.onMirrorCommandReceived(command)
                    }
                }
                
                override fun onError(error: VideoStreamError) {
                    activity?.runOnUiThread {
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
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        
        // 对于致命错误，显示更长时间
        if (error == VideoStreamError.CONSECUTIVE_DECODE_FAILURES ||
            error == VideoStreamError.DECODER_NOT_SUPPORTED) {
            statusText.visibility = View.VISIBLE
        }
        
        mirrorCallback?.onError(error)
    }
    
    /**
     * 设置回调
     */
    fun setCallback(callback: MirrorFragmentCallback) {
        this.mirrorCallback = callback
    }
    
    /**
     * 检查是否正在投屏
     */
    fun isStreaming(): Boolean = videoStreamProcessor.isStreaming()
    
    /**
     * 检查是否使用硬件加速
     */
    fun isHardwareAccelerated(): Boolean = videoStreamProcessor.isHardwareAccelerated()
    
    override fun onDestroyView() {
        super.onDestroyView()
        stopVideoStream()
    }
}

/**
 * MirrorFragment回调接口
 */
interface MirrorFragmentCallback {
    fun onServerStarted()
    fun onStreamingStarted()
    fun onStreamingStopped()
    fun onMirrorCommandReceived(command: MirrorCommand)
    fun onError(error: VideoStreamError)
}
