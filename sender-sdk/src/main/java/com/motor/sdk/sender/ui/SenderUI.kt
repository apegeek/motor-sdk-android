package com.motor.sdk.sender.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import com.motor.sdk.sender.SenderSDK
import com.motor.sdk.sender.model.MapProvider

/**
 * Motor SDK UI入口类
 * 提供启动SDK内置UI的API
 * 
 * 使用方式:
 * 1. 在Application中初始化: SenderUI.initSDK(application, mapProvider, apiKey)
 * 2. 启动连接界面: SenderUI.startConnect(context)
 */
object SenderUI {
    
    internal var application: Application? = null
    private var sdkInstance: SenderSDK? = null
    
    /**
     * 初始化SDK
     * 必须在Application.onCreate()中调用
     * 
     * @param app Application实例
     * @param mapProvider 地图提供商（高德或百度），可选
     * @param apiKey 地图API Key，可选
     */
    fun initSDK(
        app: Application, 
        mapProvider: MapProvider = MapProvider.AMAP,
        apiKey: String = ""
    ) {
        application = app
        
        // 获取SenderSDK实例
        sdkInstance = SenderSDK.getInstance(app)
        
        // 初始化SDK（即使没有地图API Key也要初始化）
        if (apiKey.isNotEmpty()) {
            // 有API Key，初始化地图功能
            sdkInstance?.initialize(mapProvider, apiKey)
        } else {
            // 没有API Key，只初始化基础功能（不包括地图）
            sdkInstance?.initialize(mapProvider, "")
        }
    }
    
    /**
     * 启动连接界面 (带导航配置)
     * 
     * @param context Context
     * @param navConfig 导航配置
     */
    fun startConnect(context: Context, navConfig: com.motor.sdk.sender.model.NavigationConfig? = null) {
        // 保存配置到单例或传递给PermissionActivity
        if (navConfig != null) {
            currentNavConfig = navConfig
        }
        
        val intent = Intent(context, com.motor.sdk.sender.ui.main.MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        context.startActivity(intent)
    }
    
    // 临时保存导航配置
    internal var currentNavConfig: com.motor.sdk.sender.model.NavigationConfig? = null

    
    /**
     * 启动设备连接界面
     * 
     * @param context Context
     * @param requestCode 请求码
     */
    fun startDeviceConnection(context: android.app.Activity, requestCode: Int) {
        val intent = Intent(context, com.motor.sdk.sender.ui.connection.DeviceConnectionActivity::class.java)
        context.startActivityForResult(intent, requestCode)
    }
    
    /**
     * 启动设置界面
     * 
     * @param context Context
     */
    fun startSettings(context: Context) {
        val intent = Intent(context, com.motor.sdk.sender.ui.settings.SettingsActivity::class.java)
        context.startActivity(intent)
    }
    
    /**
     * 反初始化SDK
     * 断开连接并清理资源
     */
    fun uninitSDK() {
        sdkInstance?.disconnect()
    }
    
    /**
     * 获取SDK实例
     */
    fun getSDKInstance(): SenderSDK? {
        return sdkInstance
    }
    
    // ==================== 常量定义 ====================
    
    /**
     * 请求码
     */
    const val REQUEST_CODE_DEVICE_CONNECTION = 1001
    
    /**
     * Intent Extra键
     */
    const val EXTRA_START_LOCATION = "extra_start_location"
    const val EXTRA_END_LOCATION = "extra_end_location"
    const val EXTRA_DEVICE_INFO = "extra_device_info"
    
    /**
     * Result codes
     */
    const val RESULT_DEVICE_CONNECTED = android.app.Activity.RESULT_OK
    const val RESULT_CONNECTION_CANCELLED = android.app.Activity.RESULT_CANCELED
}
