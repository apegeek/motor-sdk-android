package com.motor.sdk.sender.gles

import android.graphics.SurfaceTexture
import android.opengl.*
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Message
import android.util.Log
import android.view.Surface

/**
 * EGL 环境核心类
 * 负责创建 EGL Context，管理渲染线程，协调 SurfaceTexture 和 MediaCodec Input Surface
 */
class EglCore(
    private val outputSurface: Surface, // MediaCodec 的 Input Surface
    private val width: Int,  // Output Width (Encoder)
    private val height: Int, // Output Height (Encoder)
    private val inputWidth: Int = width, // Input Width (VirtualDisplay/Texture)
    private val inputHeight: Int = height // Input Height (VirtualDisplay/Texture)
) : SurfaceTexture.OnFrameAvailableListener {

    companion object {
        private const val TAG = "EglCore"
        private const val MSG_INIT = 100
        private const val MSG_RENDER = 200
        private const val MSG_RELEASE = 300
    }

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var eglConfig: EGLConfig? = null

    private var textureRenderer: TextureRenderer? = null
    private var surfaceTexture: SurfaceTexture? = null
    private var inputSurface: Surface? = null // 给 VirtualDisplay 的 Surface
    private var textureId = 0
    
    private val handlerThread = HandlerThread("EglCoreThread")
    private var handler: Handler? = null
    private var callback: Callback? = null
    
    private val transformMatrix = FloatArray(16)

    init {
        handlerThread.start()
        handler = object : Handler(handlerThread.looper) {
            override fun handleMessage(msg: Message) {
                when (msg.what) {
                    MSG_INIT -> initEGL()
                    MSG_RENDER -> drawFrame()
                    MSG_RELEASE -> releaseEGL()
                }
            }
        }
    }

    fun prepare(callback: Callback) {
        this.callback = callback
        handler?.sendEmptyMessage(MSG_INIT)
    }

    fun release() {
        handler?.sendEmptyMessage(MSG_RELEASE)
        handlerThread.quitSafely()
    }

    fun draw() {
        handler?.sendEmptyMessage(MSG_RENDER)
    }

    override fun onFrameAvailable(surfaceTexture: SurfaceTexture?) {
        // Do nothing. We control the frame rate explicitly.
        // handler?.sendEmptyMessage(MSG_RENDER)
    }

    private fun initEGL() {
        // 1. 获取 EGLDisplay
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
            throw RuntimeException("eglGetDisplay failed")
        }

        // 2. 初始化 EGL
        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
            throw RuntimeException("eglInitialize failed")
        }

        // 3. 配置 Config
        // 参考 bdSDK 配置，移除 EGL_RECORDABLE_ANDROID (0x3142)
        val attribList = intArrayOf(
            EGL14.EGL_BUFFER_SIZE, 32,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)) {
            throw RuntimeException("eglChooseConfig failed")
        }
        eglConfig = configs[0]

        // 4. 创建 Context
        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
            EGL14.EGL_NONE
        )
        eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        if (eglContext == EGL14.EGL_NO_CONTEXT) {
            throw RuntimeException("eglCreateContext failed")
        }

        // 5. 创建 Window Surface (绑定到 MediaCodec 的 Input Surface)
        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, outputSurface, surfaceAttribs, 0)
        if (eglSurface == EGL14.EGL_NO_SURFACE) {
            throw RuntimeException("eglCreateWindowSurface failed")
        }

        // 6. Make Current
        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            throw RuntimeException("eglMakeCurrent failed")
        }

        // 7. 初始化渲染器
        textureRenderer = TextureRenderer()
        textureRenderer?.surfaceCreated()
        textureId = textureRenderer?.textureId ?: 0

        // 8. 创建 SurfaceTexture (接收 VirtualDisplay 的数据)
        surfaceTexture = SurfaceTexture(textureId)
        // 使用 inputWidth/inputHeight 设置缓冲区大小，确保与 VirtualDisplay 一致
        surfaceTexture?.setDefaultBufferSize(inputWidth, inputHeight)
        surfaceTexture?.setOnFrameAvailableListener(this)
        
        inputSurface = Surface(surfaceTexture)
        
        // 通知回调：Input Surface 准备好了
        callback?.onInputSurfaceReady(inputSurface!!)
        
        Log.d(TAG, "EGL initialized, textureId=$textureId")
    }

    private fun drawFrame() {
        try {
            // Ensure context is current (matches bdSDK behavior)
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                Log.e(TAG, "eglMakeCurrent failed: ${EGL14.eglGetError()}")
                return
            }

            GLES20.glViewport(0, 0, width, height)

            surfaceTexture?.updateTexImage()
            surfaceTexture?.getTransformMatrix(transformMatrix)
            
            // 渲染到当前绑定的 EGLSurface (即 MediaCodec 的 Input Surface)
            // 传递变换矩阵以处理 OES 纹理的坐标变换（裁剪、旋转、Stride）
            textureRenderer?.drawFrame(transformMatrix)
            
            // 提交缓冲区 (设置时间戳)
            // Fix: 不要使用 surfaceTexture.timestamp，也不要显式设置时间戳
            // 让 EGL/Driver 使用当前系统时间，确保 CFR (Constant Frame Rate)
            if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
                Log.e(TAG, "eglSwapBuffers failed: ${EGL14.eglGetError()}")
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "drawFrame failed", e)
        }
    }

    private fun releaseEGL() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, eglSurface)
                eglSurface = EGL14.EGL_NO_SURFACE
            }
            
            if (eglContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            
            EGL14.eglTerminate(eglDisplay)
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
        
        inputSurface?.release()
        inputSurface = null
        
        surfaceTexture?.release()
        surfaceTexture = null
        
        Log.d(TAG, "EGL released")
    }
    
    interface Callback {
        fun onInputSurfaceReady(surface: Surface)
    }
}
