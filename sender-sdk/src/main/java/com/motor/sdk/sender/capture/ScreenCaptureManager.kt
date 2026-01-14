package com.motor.sdk.sender.capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.util.DisplayMetrics
import android.util.Log
import android.view.Surface
import android.view.WindowManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.Build
import com.motor.sdk.sender.protocol.Protocol

import com.motor.sdk.sender.gles.EglCore
import android.os.Handler
import android.os.Looper
import android.annotation.SuppressLint

/**
 * 屏幕录制管理器
 * 负责屏幕录制和编码器配置
 */
class ScreenCaptureManager(private val context: Context) {
    
    companion object {
        private const val TAG = "ScreenCaptureManager"
        const val REQUEST_CODE_SCREEN_CAPTURE = 1001
    }
    
    private val mediaProjectionManager: MediaProjectionManager =
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var eglCore: EglCore? = null
    
    private var screenWidth = Protocol.VIDEO_WIDTH
    private var screenHeight = Protocol.VIDEO_HEIGHT
    private var encoderFps = Protocol.VIDEO_FPS
    private var encoderBitrate = Protocol.VIDEO_BITRATE
    private var screenDensity = 0
    
    private var callback: CaptureCallback? = null
    private var serviceReadyReceiver: BroadcastReceiver? = null
    
    private var realScreenWidth = 0
    private var realScreenHeight = 0

    init {
        // 获取屏幕参数
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(metrics)
        screenDensity = metrics.densityDpi
        
        realScreenWidth = metrics.widthPixels
        realScreenHeight = metrics.heightPixels
        
        // 使用 Protocol 定义的标准分辨率 (1280x720) 作为输出分辨率
        screenWidth = Protocol.VIDEO_WIDTH
        screenHeight = Protocol.VIDEO_HEIGHT
        
        Log.d(TAG, "Screen Real: ${realScreenWidth}x${realScreenHeight}, Target: ${screenWidth}x${screenHeight}, density: $screenDensity")
    }
    
    /**
     * 创建屏幕录制权限请求 Intent
     */
    fun createScreenCaptureIntent(): Intent = mediaProjectionManager.createScreenCaptureIntent()

    /**
     * 开始屏幕录制
     * 
     * @param resultCode Activity result code
     * @param data Activity result data
     * @param surface 编码器的输入Surface (MediaCodec Input Surface)
     * @param callback 回调
     */
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    fun startCapture(
        resultCode: Int,
        data: Intent?,
        surface: Surface,
        callback: CaptureCallback
    ) {
        this.callback = callback
        
        if (resultCode != Activity.RESULT_OK || data == null) {
            Log.e(TAG, "Permission denied")
            callback.onError(CaptureError.PERMISSION_DENIED)
            return
        }
        
        try {
            val appContext = context.applicationContext
            val serviceIntent = Intent(appContext, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_START
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                appContext.startForegroundService(serviceIntent)
            } else {
                appContext.startService(serviceIntent)
            }

            val readyAction = ScreenCaptureService.ACTION_READY
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action != readyAction) return
                    try {
                        appContext.unregisterReceiver(this)
                    } catch (_: Exception) {
                    }
                    serviceReadyReceiver = null
                    Handler(Looper.getMainLooper()).post {
                        try {
                            startProjection(resultCode, data, surface)
                        } catch (e: Exception) {
                            Log.e(TAG, "Error starting capture on main thread", e)
                            callback.onError(CaptureError.START_FAILED)
                        }
                    }
                }
            }
            serviceReadyReceiver = receiver
            val filter = IntentFilter(readyAction)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appContext.registerReceiver(receiver, filter)
            }

            Handler(Looper.getMainLooper()).postDelayed({
                if (serviceReadyReceiver != null) {
                    try {
                        appContext.unregisterReceiver(serviceReadyReceiver)
                    } catch (_: Exception) {
                    }
                    serviceReadyReceiver = null
                    Log.e(TAG, "ScreenCaptureService not ready in time")
                    callback.onError(CaptureError.START_FAILED)
                }
            }, 5000)
            
        } catch (e: Exception) {
            Log.e(TAG, "Error starting capture", e)
            callback.onError(CaptureError.START_FAILED)
        }
    }
    
    private fun startProjection(resultCode: Int, data: Intent, surface: Surface) {
        try {
            // 创建MediaProjection
            mediaProjection = mediaProjectionManager.getMediaProjection(resultCode, data)
            
            if (mediaProjection == null) {
                Log.e(TAG, "Failed to create MediaProjection")
                callback?.onError(CaptureError.PROJECTION_FAILED)
                return
            }
            
            // 注册回调
            mediaProjection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    Log.d(TAG, "MediaProjection stopped")
                    callback?.onStopped()
                }
            }, null)
            
            // 创建VirtualDisplay
            // 关键修复：使用正确的density和flags
            // density应该使用实际屏幕密度，而不是1
            // flags应该包含AUTO_MIRROR标志以自动镜像主屏幕内容
            Log.d(TAG, "Creating VirtualDisplay: ${screenWidth}x$screenHeight, density=$screenDensity")
            virtualDisplay = mediaProjection?.createVirtualDisplay(
                "MotorSDK-ScreenCapture",
                screenWidth,
                screenHeight,
                screenDensity, // 使用实际屏幕密度
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR or DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC, // 添加AUTO_MIRROR标志
                surface,
                null,
                null
            )
            
            if (virtualDisplay == null) {
                Log.e(TAG, "Failed to create VirtualDisplay")
                callback?.onError(CaptureError.VIRTUAL_DISPLAY_FAILED)
                return
            }
            
            Log.i(TAG, "✓ VirtualDisplay created successfully")
            Log.i(TAG, "✓ Surface connected to encoder: $surface")
            Log.d(TAG, "Screen capture started: ${screenWidth}x$screenHeight, density=$screenDensity")
            callback?.onStarted()

        } catch (e: Exception) {
            Log.e(TAG, "Error starting projection", e)
            callback?.onError(CaptureError.START_FAILED)
        }
    }
    
    /**
     * 停止屏幕录制
     */
    fun stopCapture() {
        try {
            val appContext = context.applicationContext
            serviceReadyReceiver?.let {
                try {
                    appContext.unregisterReceiver(it)
                } catch (_: Exception) {
                }
            }
            serviceReadyReceiver = null

            virtualDisplay?.release()
            virtualDisplay = null
            
            mediaProjection?.stop()
            mediaProjection = null
            
            eglCore?.release()
            eglCore = null
            
            // 停止前台服务
            val serviceIntent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_STOP
            }
            context.startService(serviceIntent)
            
            Log.d(TAG, "Screen capture stopped")
            callback?.onStopped()
            
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping capture", e)
        }
    }
    
    /**
     * 设置编码器配置
     */
    fun setEncoderConfig(width: Int, height: Int, fps: Int, bitrate: Int) {
        screenWidth = width
        screenHeight = height
        encoderFps = fps
        encoderBitrate = bitrate
        Log.d(TAG, "Encoder config: ${width}x$height, $fps fps, $bitrate bps")
    }
    
    /**
     * 获取屏幕宽度
     */
    fun getScreenWidth(): Int = screenWidth
    
    /**
     * 获取屏幕高度
     */
    fun getScreenHeight(): Int = screenHeight
    
    fun getEncoderFps(): Int = encoderFps
    fun getEncoderBitrate(): Int = encoderBitrate
    
    fun getRealScreenWidth(): Int {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(metrics)
        return metrics.widthPixels
    }
    
    fun getRealScreenHeight(): Int {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(metrics)
        return metrics.heightPixels
    }
    
    /**
     * 获取屏幕密度
     */
    fun getScreenDensity(): Int = screenDensity
    
    /**
     * 检查是否正在录制
     */
    fun isCapturing(): Boolean {
        return mediaProjection != null && virtualDisplay != null
    }
    
    /**
     * 释放资源
     */
    fun release() {
        stopCapture()
    }
}

/**
 * 录制回调
 */
interface CaptureCallback {
    fun onStarted()
    fun onStopped()
    fun onError(error: CaptureError)
}

/**
 * 录制错误类型
 */
enum class CaptureError {
    PERMISSION_DENIED,
    PROJECTION_FAILED,
    VIRTUAL_DISPLAY_FAILED,
    START_FAILED
}
