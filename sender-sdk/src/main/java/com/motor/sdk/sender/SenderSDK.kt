package com.motor.sdk.sender

import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent
import com.motor.sdk.sender.ble.BLEClientManager
import com.motor.sdk.sender.ble.ScanResultCallback
import com.motor.sdk.sender.capture.ScreenCaptureManager
import com.motor.sdk.sender.connection.ConnectionManager
import com.motor.sdk.sender.connection.ConnectionStateCallback
import com.motor.sdk.sender.connection.ConnectionError
import com.motor.sdk.sender.map.MapEngine
import com.motor.sdk.sender.map.MapEngineFactory
import com.motor.sdk.sender.model.*
import com.motor.sdk.sender.network.CommandChannelCallback
import com.motor.sdk.sender.network.NetworkError
import com.motor.sdk.sender.streaming.StreamingCoordinator
import com.motor.sdk.sender.vehicle.VehicleDataManager
import com.motor.sdk.sender.vehicle.VehicleDataCallback

/**
 * Sender SDK主类
 * 提供手机端SDK的所有公共API接口
 * 
 * 使用示例:
 * ```
 * val sdk = SenderSDK.getInstance(context)
 * sdk.initialize(MapProvider.AMAP, "your-api-key")
 * sdk.startScan(scanCallback)
 * ```
 */
class SenderSDK private constructor(private val context: Context) {
    
    private var isInitialized = false
    private var mapProvider: MapProvider? = null
    private var apiKey: String? = null
    
    // 内部组件
    private val connectionManager: ConnectionManager by lazy { 
        ConnectionManager(context) 
    }
    private val commandChannel: com.motor.sdk.sender.network.CommandChannel by lazy {
        com.motor.sdk.sender.network.CommandChannel()
    }
    private val screenCaptureManager: ScreenCaptureManager by lazy { 
        ScreenCaptureManager(context) 
    }
    private val streamingCoordinator: StreamingCoordinator by lazy { 
        StreamingCoordinator(context, screenCaptureManager, connectionManager) 
    }
    private val vehicleDataManager: VehicleDataManager by lazy { 
        VehicleDataManager(commandChannel) 
    }
    
    private var mapEngine: MapEngine? = null
    private var currentDevice: BluetoothDevice? = null
    
    // 回调接口
    private var initCallback: InitializationCallback? = null
    private var scanCallback: DeviceScanCallback? = null
    private var connectionCallback: ConnectionCallback? = null
    private var navigationCallback: NavigationCallback? = null
    private var streamingCallback: StreamingCallback? = null
    private var vehicleDataCallback: VehicleDataCallback? = null
    private var errorCallback: ErrorCallback? = null
    
    companion object {
        @Volatile
        private var instance: SenderSDK? = null
        
        /**
         * 获取SDK单例实例
         * @param context Android上下文
         * @return SenderSDK实例
         */
        fun getInstance(context: Context): SenderSDK {
            return instance ?: synchronized(this) {
                instance ?: SenderSDK(context.applicationContext).also { instance = it }
            }
        }
    }
    
    /**
     * 初始化SDK
     * 需求: 16.1
     * 
     * @param provider 地图提供商（高德或百度）
     * @param apiKey 地图API Key
     * @param callback 初始化结果回调
     */
    fun initialize(
        provider: MapProvider,
        apiKey: String,
        callback: InitializationCallback? = null
    ) {
        this.initCallback = callback
        this.mapProvider = provider
        this.apiKey = apiKey
        
        try {
            // 初始化地图引擎
            mapEngine = MapEngineFactory.createMapEngine(context, provider)
            val isMapInitSuccess = mapEngine?.initialize(context, apiKey) ?: false
            
            if (!isMapInitSuccess) {
                 val error = SDKError(
                    code = ErrorCode.MAP_INITIALIZATION_FAILED,
                    message = "地图引擎初始化失败"
                )
                callback?.onInitializationFailed(error)
                errorCallback?.onError(error)
                return
            }
            
            isInitialized = true
            callback?.onInitialized()
        } catch (e: Throwable) {
            val error = SDKError(
                code = ErrorCode.MAP_INITIALIZATION_FAILED,
                message = "地图初始化发生严重错误: ${e.message}",
                cause = if (e is Exception) e else Exception(e)
            )
            callback?.onInitializationFailed(error)
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 开始扫描BLE设备
     * 需求: 16.2
     * 
     * @param callback 扫描结果回调
     */
    fun startScan(callback: DeviceScanCallback) {
        this.scanCallback = callback
        
        try {
            // 检查蓝牙是否可用
            val bleManager = BLEClientManager(context)
            if (!bleManager.checkPermissions()) {
                val error = SDKError(
                    code = ErrorCode.BLE_PERMISSION_DENIED,
                    message = "蓝牙权限未授予或蓝牙未开启，请检查：\n1. 蓝牙是否已开启\n2. 是否已授予蓝牙和位置权限"
                )
                callback.onScanFailed(error)
                errorCallback?.onError(error)
                return
            }
            
            connectionManager.startConnection(object : com.motor.sdk.sender.connection.ConnectionStateCallback {
                override fun onStateChanged(state: ConnectionState) {
                    // 忽略状态变化
                }
                
                override fun onDeviceFound(device: BluetoothDevice, rssi: Int) {
                    callback.onDeviceFound(device, rssi)
                }
                
                override fun onIPAddressObtained(ip: String) {
                    // 忽略
                }
                
                override fun onDisconnected() {
                    // 忽略
                }
                
                override fun onError(error: com.motor.sdk.sender.connection.ConnectionError) {
                    val sdkError = SDKError(
                        code = ErrorCode.BLE_SCAN_FAILED,
                        message = "BLE扫描失败: ${error.name}"
                    )
                    callback.onScanFailed(sdkError)
                    errorCallback?.onError(sdkError)
                }
            })
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.BLE_SCAN_FAILED,
                message = "启动BLE扫描失败: ${e.message}",
                cause = e
            )
            callback.onScanFailed(error)
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 停止扫描BLE设备
     */
    fun stopScan() {
        try {
            connectionManager.disconnect()
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.BLE_SCAN_FAILED,
                message = "停止BLE扫描失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 连接到指定设备
     * 需求: 16.3
     * 
     * @param device 要连接的蓝牙设备
     * @param callback 连接状态回调
     */
    fun connect(device: BluetoothDevice, callback: ConnectionCallback) {
        checkInitialized()
        this.connectionCallback = callback
        this.currentDevice = device
        
        try {
            // 先连接到设备
            connectionManager.connectToDevice(device)
            
            connectionManager.startConnection(object : com.motor.sdk.sender.connection.ConnectionStateCallback {
                override fun onStateChanged(state: ConnectionState) {
                    callback.onConnectionStateChanged(state)
                }
                
                override fun onDeviceFound(device: BluetoothDevice, rssi: Int) {
                    // 忽略,因为我们已经有设备了
                }
                
                override fun onIPAddressObtained(ip: String) {
                    connectCommandChannel(ip, callback)
                }
                
                override fun onDisconnected() {
                    callback.onDisconnected()
                }
                
                override fun onError(error: com.motor.sdk.sender.connection.ConnectionError) {
                    val sdkError = SDKError(
                        code = ErrorCode.CONNECTION_FAILED,
                        message = "连接失败: ${error.name}"
                    )
                    callback.onConnectionFailed(sdkError)
                    errorCallback?.onError(sdkError)
                }
            })
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.CONNECTION_FAILED,
                message = "连接失败: ${e.message}",
                cause = e
            )
            callback.onConnectionFailed(error)
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 使用设备信息直接连接（跳过BLE扫描）
     * 适用于通过二维码扫描获取设备信息的场景
     * 
     * @param deviceInfo 设备信息（包含IP、设备ID等）
     * @param callback 连接状态回调
     */
    fun connectWithDeviceInfo(deviceInfo: DeviceInfo, callback: ConnectionCallback) {
        checkInitialized()
        this.connectionCallback = callback
        
        try {
            // 使用 ConnectionManager 的直接连接方法
            connectionManager.connectWithDeviceInfo(
                deviceInfo,
                object : com.motor.sdk.sender.connection.ConnectionStateCallback {
                    override fun onStateChanged(state: ConnectionState) {
                        callback.onConnectionStateChanged(state)
                    }
                    
                    override fun onDeviceFound(device: BluetoothDevice, rssi: Int) {
                        // 直接连接不需要此回调
                    }
                    
                    override fun onIPAddressObtained(ip: String) {
                        connectCommandChannel(ip, callback)
                    }
                    
                    override fun onDisconnected() {
                        callback.onDisconnected()
                    }
                    
                    override fun onError(error: com.motor.sdk.sender.connection.ConnectionError) {
                        val sdkError = SDKError(
                            code = ErrorCode.CONNECTION_FAILED,
                            message = "连接失败: ${error.name}"
                        )
                        callback.onConnectionFailed(sdkError)
                        errorCallback?.onError(sdkError)
                    }
                }
            )
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.CONNECTION_FAILED,
                message = "连接失败: ${e.message}",
                cause = e
            )
            callback.onConnectionFailed(error)
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 断开当前连接
     * 需求: 16.8
     */
    fun disconnect() {
        try {
            // 停止投屏
            if (streamingCoordinator.isStreaming()) {
                stopScreenMirroring()
            }
            
            // 停止导航
            mapEngine?.stopNavigation()
            
            // 断开连接
            connectionManager.disconnect()
            commandChannel.close()
            
            currentDevice = null
            connectionCallback?.onDisconnected()
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.DISCONNECTION_FAILED,
                message = "断开连接失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 发送TBT导航数据
     * 允许外部组件（如AmapNaviPage）直接注入导航数据发送给车机
     * 
     * @param tbtData TBT导航数据
     */
    fun sendNavigationData(tbtData: TBTNavigation) {
        try {
            val encoder = com.motor.sdk.sender.protocol.ProtocolEncoder()
            commandChannel.send(encoder.encodeTBTNavigation(tbtData))
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.NAVIGATION_FAILED,
                message = "发送导航数据失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }
    
    fun sendRoute(points: List<Location>) {
        checkInitialized()
        checkConnected()
        
        try {
            val encoder = com.motor.sdk.sender.protocol.ProtocolEncoder()
            commandChannel.send(encoder.encodeRoute(points))
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.NAVIGATION_FAILED,
                message = "发送路线数据失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }

    /**
     * 启动导航
     * 需求: 16.4
     * 
     * @param start 起点位置
     * @param end 终点位置
     * @param waypoints 途经点列表（可选）
     * @param callback 导航回调
     */
    fun startNavigation(
        start: Location,
        end: Location,
        waypoints: List<Location> = emptyList(),
        callback: NavigationCallback? = null
    ) {
        val config = NavigationConfig(
            mode = NavigationMode.CAR,
            startPoint = start,
            endPoint = end,
            waypoints = waypoints
        )
        startNavigation(config, callback)
    }

    /**
     * 启动导航（高级配置）
     * 
     * @param config 导航配置
     * @param callback 导航回调
     */
    fun startNavigation(
        config: NavigationConfig,
        callback: NavigationCallback? = null
    ) {
        checkInitialized()
        checkConnected()
        this.navigationCallback = callback
        
        try {
            mapEngine?.let { engine ->
                // Create encoder for navigation packets
                val encoder = com.motor.sdk.sender.protocol.ProtocolEncoder()
                
                engine.setNavigationCallback(object : com.motor.sdk.sender.map.NavigationCallback {
                    override fun onNavigationUpdate(tbtData: TBTNavigation) {
                        // Send to car
                        commandChannel.send(encoder.encodeTBTNavigation(tbtData))
                        // Notify app
                        callback?.onNavigationUpdate(tbtData)
                    }
                    
                    override fun onNavigationError(error: com.motor.sdk.sender.map.NavigationError) {
                        val sdkError = SDKError(
                            code = ErrorCode.NAVIGATION_FAILED,
                            message = "导航错误: ${error.name}"
                        )
                        callback?.onNavigationFailed(sdkError)
                        errorCallback?.onError(sdkError)
                    }
                    
                    override fun onArrived() {
                        // Send to car
                        commandChannel.send(encoder.encodeArriveDestination())
                        // Notify app
                        callback?.onNavigationEnded()
                    }
                    
                    override fun onRouteCalculated(routePoints: List<Location>) {
                        // Send to car
                        commandChannel.send(encoder.encodeRoute(routePoints))
                        // Notify app
                        callback?.onRouteCalculated(routePoints)
                    }
                })
                
                // 通知导航开始
                commandChannel.send(encoder.encodeStartNavigation())
                callback?.onNavigationStarted()
                
                engine.startNavigation(config)
            } ?: run {
                val error = SDKError(
                    code = ErrorCode.MAP_NOT_INITIALIZED,
                    message = "地图引擎未初始化"
                )
                callback?.onNavigationFailed(error)
                errorCallback?.onError(error)
            }
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.NAVIGATION_FAILED,
                message = "启动导航失败: ${e.message}",
                cause = e
            )
            callback?.onNavigationFailed(error)
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 停止导航
     */
    fun stopNavigation() {
        try {
            if (isConnected()) {
                val encoder = com.motor.sdk.sender.protocol.ProtocolEncoder()
                commandChannel.send(encoder.encodeEndNavigation())
            }
            mapEngine?.stopNavigation()
            navigationCallback?.onNavigationEnded()
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.NAVIGATION_FAILED,
                message = "停止导航失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 请求屏幕录制权限
     * 需求: 16.5
     * 
     * @param activity 当前Activity
     * @param requestCode 请求码
     */
    @Deprecated("Use createScreenCaptureIntent() with ActivityResultContracts")
    fun requestScreenCapturePermission(activity: Activity, requestCode: Int) {
        checkInitialized()
        try {
            val intent = screenCaptureManager.createScreenCaptureIntent()
            activity.startActivityForResult(intent, requestCode)
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.SCREEN_CAPTURE_PERMISSION_DENIED,
                message = "请求屏幕录制权限失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }

    fun createScreenCaptureIntent(): Intent {
        checkInitialized()
        return screenCaptureManager.createScreenCaptureIntent()
    }
    
    /**
     * 开始屏幕投屏
     * 需求: 16.5
     * 
     * @param resultCode 权限请求结果码
     * @param data 权限请求返回的Intent
     * @param callback 投屏状态回调
     */
    fun startScreenMirroring(
        resultCode: Int,
        data: Intent,
        callback: StreamingCallback? = null
    ) {
        checkInitialized()
        checkConnected()
        this.streamingCallback = callback
        
        try {
            streamingCoordinator.startStreaming(resultCode, data, object : com.motor.sdk.sender.streaming.StreamingCallback {
                override fun onStreamingStarted() {
                    callback?.onStreamingStarted()
                }
                
                override fun onStreamingStopped() {
                    callback?.onStreamingStopped()
                }
                
                override fun onStreamingFailed(error: SDKError) {
                    callback?.onStreamingFailed(error)
                    errorCallback?.onError(error)
                }
                
                override fun onDurationWarning(durationMs: Long) {
                    callback?.onDurationWarning(durationMs)
                }
            })
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.STREAMING_FAILED,
                message = "开始投屏失败: ${e.message}",
                cause = e
            )
            callback?.onStreamingFailed(error)
            errorCallback?.onError(error)
        }
    }

    fun startMapStreaming(
        frameProvider: com.motor.sdk.sender.streaming.VideoFrameProvider,
        callback: StreamingCallback? = null
    ) {
        checkInitialized()
        checkConnected()
        this.streamingCallback = callback

        try {
            streamingCoordinator.startMapStreaming(frameProvider, object : com.motor.sdk.sender.streaming.StreamingCallback {
                override fun onStreamingStarted() {
                    callback?.onStreamingStarted()
                }

                override fun onStreamingStopped() {
                    callback?.onStreamingStopped()
                }

                override fun onStreamingFailed(error: SDKError) {
                    callback?.onStreamingFailed(error)
                    errorCallback?.onError(error)
                }

                override fun onDurationWarning(durationMs: Long) {
                    callback?.onDurationWarning(durationMs)
                }
            })
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.STREAMING_FAILED,
                message = "开始地图投送失败: ${e.message}",
                cause = e
            )
            callback?.onStreamingFailed(error)
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 停止屏幕投屏
     * 需求: 16.6
     */
    fun stopScreenMirroring() {
        try {
            streamingCoordinator.stopStreaming()
            streamingCallback?.onStreamingStopped()
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.STREAMING_FAILED,
                message = "停止投屏失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 注册车辆数据回调
     * 需求: 16.7
     * 
     * @param callback 车辆数据回调
     */
    fun registerVehicleDataCallback(callback: VehicleDataCallback) {
        this.vehicleDataCallback = callback
        vehicleDataManager.registerCallback(object : com.motor.sdk.sender.vehicle.VehicleDataCallback {
            override fun onVehicleDataReceived(data: VehicleData) {
                callback.onVehicleDataReceived(data)
            }
        })
    }
    
    /**
     * 注销车辆数据回调
     */
    fun unregisterVehicleDataCallback() {
        this.vehicleDataCallback = null
        // VehicleDataManager使用CopyOnWriteArrayList,需要单独处理注销
    }
    
    /**
     * 注册错误回调
     * 
     * @param callback 错误回调
     */
    fun registerErrorCallback(callback: ErrorCallback) {
        this.errorCallback = callback
    }
    
    /**
     * 注销错误回调
     */
    fun unregisterErrorCallback() {
        this.errorCallback = null
    }
    
    /**
     * 获取当前连接状态
     * 
     * @return 当前连接状态
     */
    fun getConnectionState(): ConnectionState {
        return connectionManager.getConnectionState()
    }
    
    /**
     * 检查是否已连接
     * 
     * @return true表示已连接
     */
    fun isConnected(): Boolean {
        val state = connectionManager.getConnectionState()
        return state == ConnectionState.TCP_CONNECTED ||
            state == ConnectionState.STREAMING ||
            (state == ConnectionState.WIFI_CONNECTED && commandChannel.isConnected())
    }
    
    /**
     * 检查是否正在投屏
     * 
     * @return true表示正在投屏
     */
    fun isStreaming(): Boolean {
        return streamingCoordinator.isStreaming()
    }
    
    /**
     * 获取当前连接的设备ID
     * 
     * @return 设备ID，未连接则返回null
     */
    fun getConnectedDeviceId(): String? {
        val name = try {
            currentDevice?.name
        } catch (_: SecurityException) {
            null
        }
        return name ?: connectionManager.getConnectedDeviceId()
    }
    
    /**
     * 释放SDK资源
     */
    fun release() {
        try {
            disconnect()
            connectionManager.disconnect()
            screenCaptureManager.release()
            mapEngine?.release()
            commandChannel.release()
            isInitialized = false
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.RELEASE_FAILED,
                message = "释放SDK资源失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }

    private fun connectCommandChannel(ip: String, callback: ConnectionCallback) {
        commandChannel.close()
        commandChannel.connect(ip, connectionManager.getConnectedNetwork(), object : CommandChannelCallback {
            override fun onConnected() {
                commandChannel.startHeartbeat()
                callback.onConnected()
            }

            override fun onDisconnected() {
                callback.onDisconnected()
            }

            override fun onDataReceived(data: ByteArray) {
            }

            override fun onConfigReceived(config: SenderConfig) {
                streamingCoordinator.updateResolution(config)
            }

            override fun onError(error: NetworkError) {
                val sdkError = SDKError(
                    code = ErrorCode.CONNECTION_FAILED,
                    message = "指令通道连接失败: ${error.name}"
                )
                callback.onConnectionFailed(sdkError)
                errorCallback?.onError(sdkError)
            }
        })
    }
    
    // ==================== UI相关方法 ====================
    
    /**
     * 启动SDK主界面
     * 会自动处理权限请求，然后显示主界面
     * 
     * @param context Context
     */
    fun startUI(context: Context) {
        com.motor.sdk.sender.ui.SenderUI.startConnect(context)
    }
    
    /**
     * 启动设备连接界面
     * 会自动处理权限请求，然后显示主界面
     * 
     * @param context Context
     */
    fun startDeviceConnection(context: Context) {
        com.motor.sdk.sender.ui.SenderUI.startConnect(context)
    }
    
    /**
     * 启动设置界面
     * 会自动处理权限请求，然后显示主界面
     * 
     * @param context Context
     */
    fun startSettings(context: Context) {
        com.motor.sdk.sender.ui.SenderUI.startConnect(context)
    }
    
    // 私有辅助方法
    
    private fun checkInitialized() {
        if (!isInitialized) {
            throw IllegalStateException("SDK未初始化，请先调用initialize()方法")
        }
    }
    
    private fun checkConnected() {
        if (!isConnected()) {
            throw IllegalStateException("设备未连接，请先调用connect()方法")
        }
    }
    
    // ==================== 回调接口定义 ====================
    
    /**
     * 初始化回调接口
     */
    interface InitializationCallback {
        /**
         * 初始化成功
         */
        fun onInitialized()
        
        /**
         * 初始化失败
         * @param error 错误信息
         */
        fun onInitializationFailed(error: SDKError)
    }
    
    /**
     * 设备扫描回调接口
     */
    interface DeviceScanCallback {
        /**
         * 发现设备
         * @param device 蓝牙设备
         * @param rssi 信号强度
         */
        fun onDeviceFound(device: BluetoothDevice, rssi: Int)
        
        /**
         * 扫描失败
         * @param error 错误信息
         */
        fun onScanFailed(error: SDKError)
    }
    
    /**
     * 连接回调接口
     */
    interface ConnectionCallback {
        /**
         * 连接状态改变
         * @param state 新的连接状态
         */
        fun onConnectionStateChanged(state: ConnectionState)
        
        /**
         * 连接成功
         */
        fun onConnected()
        
        /**
         * 连接断开
         */
        fun onDisconnected()
        
        /**
         * 连接失败
         * @param error 错误信息
         */
        fun onConnectionFailed(error: SDKError)
    }
    
    /**
     * 导航回调接口
     */
    interface NavigationCallback {
        /**
         * 导航开始
         */
        fun onNavigationStarted()
        
        /**
         * 导航信息更新
         * @param tbtData TBT导航数据
         */
        fun onNavigationUpdate(tbtData: TBTNavigation)
        
        /**
         * 导航结束
         */
        fun onNavigationEnded()
        
        /**
         * 路线规划完成
         * @param routePoints 路线坐标点列表
         */
        fun onRouteCalculated(routePoints: List<Location>)
        
        /**
         * 导航失败
         * @param error 错误信息
         */
        fun onNavigationFailed(error: SDKError)
    }
    
    /**
     * 投屏回调接口
     */
    interface StreamingCallback {
        /**
         * 投屏开始
         */
        fun onStreamingStarted()
        
        /**
         * 投屏停止
         */
        fun onStreamingStopped()
        
        /**
         * 投屏失败
         * @param error 错误信息
         */
        fun onStreamingFailed(error: SDKError)
        
        /**
         * 投屏时长警告（超过2小时）
         * @param durationMs 当前会话时长（毫秒）
         */
        fun onDurationWarning(durationMs: Long)
    }
    
    /**
     * 车辆数据回调接口
     */
    interface VehicleDataCallback {
        /**
         * 接收到车辆数据
         * @param data 车辆数据
         */
        fun onVehicleDataReceived(data: VehicleData)
    }
    
    /**
     * 错误回调接口
     */
    interface ErrorCallback {
        /**
         * 发生错误
         * @param error 错误信息
         */
        fun onError(error: SDKError)
    }
}
