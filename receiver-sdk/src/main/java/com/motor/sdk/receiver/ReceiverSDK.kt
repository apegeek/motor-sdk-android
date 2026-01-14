package com.motor.sdk.receiver

import android.content.Context
import android.view.Surface
import com.motor.sdk.receiver.connection.ConnectionManager
import com.motor.sdk.receiver.model.ConnectionState
import com.motor.sdk.receiver.model.ErrorCode
import com.motor.sdk.receiver.model.SDKError
import com.motor.sdk.receiver.model.TBTNavigation
import com.motor.sdk.receiver.model.VehicleData as ModelVehicleData
import com.motor.sdk.receiver.network.CommandProcessor
import com.motor.sdk.receiver.network.CommandProcessorCallback
import com.motor.sdk.receiver.protocol.Protocol
import com.motor.sdk.receiver.streaming.StreamingSessionManager
import com.motor.sdk.receiver.vehicle.VehicleDataReader
import com.motor.sdk.receiver.vehicle.VehicleDataCallback
import com.motor.sdk.receiver.vehicle.VehicleDataError
import com.motor.sdk.receiver.vehicle.VehicleDataSender
import com.motor.sdk.receiver.vehicle.VehicleData as VehicleVehicleData

/**
 * Receiver SDK主类
 * 提供仪表端SDK的所有公共API接口
 * 
 * 使用示例:
 * ```
 * val sdk = ReceiverSDK.getInstance(context)
 * sdk.initialize()
 * sdk.startService(serviceCallback)
 * ```
 */
class ReceiverSDK private constructor(private val context: Context) {
    
    private var isInitialized = false
    private var isServiceRunning = false
    
    // 内部组件
    private val connectionManager: ConnectionManager by lazy { ConnectionManager(context) }
    private val commandProcessor: CommandProcessor by lazy { CommandProcessor() }
    private val streamingSessionManager: StreamingSessionManager by lazy { StreamingSessionManager(context) }
    private val vehicleDataReader: VehicleDataReader by lazy { VehicleDataReader() }
    private val vehicleDataSender: VehicleDataSender by lazy {
        VehicleDataSender(connectionManager.getCommandChannel())
    }
    
    // 回调接口
    private var initCallback: InitializationCallback? = null
    private var serviceCallback: ServiceCallback? = null
    private var connectionCallback: ConnectionCallback? = null
    private var navigationCallback: NavigationCallback? = null
    private var streamingCallback: StreamingCallback? = null
    private var errorCallback: ErrorCallback? = null
    
    companion object {
        @Volatile
        private var instance: ReceiverSDK? = null
        
        /**
         * 获取SDK单例实例
         * @param context Android上下文
         * @return ReceiverSDK实例
         */
        fun getInstance(context: Context): ReceiverSDK {
            return instance ?: synchronized(this) {
                instance ?: ReceiverSDK(context.applicationContext).also { instance = it }
            }
        }
    }
    
    /**
     * 初始化SDK
     * 需求: 16.1
     * 
     * @param callback 初始化结果回调
     */
    fun initialize(callback: InitializationCallback? = null) {
        this.initCallback = callback
        
        try {
            commandProcessor.setCallback(object : CommandProcessorCallback {
                override fun onTBTDataReceived(tbtData: TBTNavigation) {
                    navigationCallback?.onNavigationDataReceived(tbtData)
                }
                
                override fun onHeartbeatCommand(type: String) {
                }
                
                override fun onMirrorStartCommand() {
                    streamingCallback?.onStreamingStartRequested()
                }
                
                override fun onMirrorStopCommand() {
                    streamingCallback?.onStreamingStopRequested()
                }
                
                override fun onUnknownCommand(json: String) {
                }
                
                override fun onCommandError(error: String) {
                    errorCallback?.onError(
                        SDKError(
                            code = ErrorCode.JSON_PARSE_ERROR,
                            message = error
                        )
                    )
                }
            })
            
            isInitialized = true
            callback?.onInitialized()
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.SDK_INITIALIZATION_FAILED,
                message = "SDK初始化失败: ${e.message}",
                cause = e
            )
            callback?.onInitializationFailed(error)
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 启动服务
     * 需求: 16.8
     * 
     * @param deviceName BLE广播设备名称（必须以"EY_"或"LQMT"开头）
     * @param callback 服务状态回调
     */
    fun startService(deviceName: String, callback: ServiceCallback) {
        checkInitialized()
        
        if (isServiceRunning) {
            val error = SDKError(
                code = ErrorCode.SERVICE_ALREADY_RUNNING,
                message = "服务已在运行"
            )
            callback.onServiceStartFailed(error)
            return
        }
        
        this.serviceCallback = callback
        
        try {
            if (Protocol.DEVICE_NAME_PREFIXES.none { deviceName.startsWith(it) }) {
                throw IllegalArgumentException("设备名称必须以'EY_'或'LQMT'开头")
            }
            
            connectionManager.startServer(deviceName, object : com.motor.sdk.receiver.connection.ConnectionStateCallback {
                override fun onBleAdvertisingStarted() {
                    isServiceRunning = true
                    callback.onServiceStarted()
                }
                
                override fun onBleDeviceConnected(device: android.bluetooth.BluetoothDevice) {
                }
                
                override fun onSsidReceived(ssid: String) {
                }
                
                override fun onPasswordReceived() {
                }
                
                override fun onWiFiConnected(ipAddress: String) {
                }
                
                override fun onTcpConnected() {
                    connectionCallback?.onConnected()
                }
                
                override fun onCommandReceived(json: String) {
                    commandProcessor.processCommand(json)
                }
                
                override fun onVideoFrameReceived(nalu: ByteArray, timestamp: Long, type: Byte) {
                    when (type) {
                        Protocol.VIDEO_TYPE_DATA -> streamingSessionManager.decodeVideoData(nalu)
                        Protocol.VIDEO_TYPE_START_MIRROR -> streamingCallback?.onStreamingStartRequested()
                        Protocol.VIDEO_TYPE_STOP_MIRROR -> streamingCallback?.onStreamingStopRequested()
                    }
                }
                
                override fun onStateChanged(state: ConnectionState) {
                }
                
                override fun onDisconnected() {
                    connectionCallback?.onDisconnected()
                }
                
                override fun onServerStopped() {
                }
                
                override fun onError(error: com.motor.sdk.receiver.connection.ConnectionError) {
                    val code = when (error) {
                        com.motor.sdk.receiver.connection.ConnectionError.BLE_ERROR -> ErrorCode.BLE_ADVERTISING_FAILED
                        com.motor.sdk.receiver.connection.ConnectionError.WIFI_CREDENTIALS_MISSING -> ErrorCode.INVALID_PARAMETER
                        com.motor.sdk.receiver.connection.ConnectionError.WIFI_CONNECTION_FAILED -> ErrorCode.WIFI_CONNECTION_FAILED
                        com.motor.sdk.receiver.connection.ConnectionError.TCP_ERROR -> ErrorCode.TCP_SERVER_START_FAILED
                    }
                    
                    val sdkError = SDKError(code = code, message = "连接错误: $error")
                    if (!isServiceRunning) {
                        callback.onServiceStartFailed(sdkError)
                    }
                    errorCallback?.onError(sdkError)
                }
            })
            
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.SERVICE_START_FAILED,
                message = "启动服务失败: ${e.message}",
                cause = e
            )
            callback.onServiceStartFailed(error)
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 停止服务
     * 需求: 16.8
     */
    fun stopService() {
        try {
            stopVehicleDataSending()
            streamingSessionManager.stopSession()
            connectionManager.stopServer()
            
            isServiceRunning = false
            serviceCallback?.onServiceStopped()
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.SERVICE_STOP_FAILED,
                message = "停止服务失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 设置视频渲染Surface
     * 
     * @param surface 用于渲染视频的Surface
     */
    fun setRenderSurface(surface: Surface) {
        try {
            streamingSessionManager.setRenderSurface(surface)
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.DECODER_INITIALIZATION_FAILED,
                message = "设置渲染Surface失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 开始车辆数据发送
     * 
     * @param interval 发送间隔（毫秒），默认1000ms
     */
    fun startVehicleDataSending(interval: Long = 1000) {
        checkInitialized()
        
        try {
            vehicleDataReader.startReading(interval, object : VehicleDataCallback {
                override fun onDataRead(data: VehicleVehicleData) {
                    vehicleDataSender.sendVehicleData(data)
                }
                
                override fun onError(error: VehicleDataError) {
                    val sdkError = SDKError(
                        code = when (error) {
                            VehicleDataError.READ_FAILED -> ErrorCode.VEHICLE_DATA_READ_FAILED
                            VehicleDataError.INVALID_DATA -> ErrorCode.VEHICLE_DATA_INVALID
                            VehicleDataError.SOURCE_NOT_AVAILABLE -> ErrorCode.CAN_BUS_ERROR
                        },
                        message = "车辆数据读取失败: $error"
                    )
                    errorCallback?.onError(sdkError)
                }
            })
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.VEHICLE_DATA_READ_FAILED,
                message = "启动车辆数据发送失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 停止车辆数据发送
     */
    fun stopVehicleDataSending() {
        try {
            vehicleDataReader.stopReading()
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.VEHICLE_DATA_READ_FAILED,
                message = "停止车辆数据发送失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 手动设置车辆数据
     * 用于测试或模拟场景
     * 
     * @param data 车辆数据
     */
    fun setVehicleData(data: ModelVehicleData) {
        try {
            val vehicleData = VehicleVehicleData(
                speed = data.speed,
                rpm = data.rpm,
                fuelLevel = data.fuelLevel,
                temperature = data.temperature
            )
            vehicleDataSender.sendVehicleData(vehicleData)
        } catch (e: Exception) {
            val error = SDKError(
                code = ErrorCode.VEHICLE_DATA_SEND_FAILED,
                message = "发送车辆数据失败: ${e.message}",
                cause = e
            )
            errorCallback?.onError(error)
        }
    }
    
    /**
     * 注册连接回调
     * 
     * @param callback 连接回调
     */
    fun registerConnectionCallback(callback: ConnectionCallback) {
        this.connectionCallback = callback
    }
    
    /**
     * 注销连接回调
     */
    fun unregisterConnectionCallback() {
        this.connectionCallback = null
    }
    
    /**
     * 注册导航回调
     * 
     * @param callback 导航回调
     */
    fun registerNavigationCallback(callback: NavigationCallback) {
        this.navigationCallback = callback
    }
    
    /**
     * 注销导航回调
     */
    fun unregisterNavigationCallback() {
        this.navigationCallback = null
    }
    
    /**
     * 注册投屏回调
     * 
     * @param callback 投屏回调
     */
    fun registerStreamingCallback(callback: StreamingCallback) {
        this.streamingCallback = callback
    }
    
    /**
     * 注销投屏回调
     */
    fun unregisterStreamingCallback() {
        this.streamingCallback = null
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
        return connectionManager.getConnectionState() == ConnectionState.CLIENT_CONNECTED ||
               connectionManager.getConnectionState() == ConnectionState.RECEIVING_STREAM
    }
    
    /**
     * 检查服务是否正在运行
     * 
     * @return true表示服务正在运行
     */
    fun isServiceRunning(): Boolean {
        return isServiceRunning
    }
    
    /**
     * 释放SDK资源
     */
    fun release() {
        try {
            stopService()
            vehicleDataReader.release()
            connectionManager.release()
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
    
    // 私有辅助方法
    
    private fun checkInitialized() {
        if (!isInitialized) {
            throw IllegalStateException("SDK未初始化，请先调用initialize()方法")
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
     * 服务回调接口
     */
    interface ServiceCallback {
        /**
         * 服务启动成功
         */
        fun onServiceStarted()
        
        /**
         * 服务停止
         */
        fun onServiceStopped()
        
        /**
         * 服务启动失败
         * @param error 错误信息
         */
        fun onServiceStartFailed(error: SDKError)
    }
    
    /**
     * 连接回调接口
     */
    interface ConnectionCallback {
        /**
         * 客户端连接
         */
        fun onConnected()
        
        /**
         * 客户端断开
         */
        fun onDisconnected()
    }
    
    /**
     * 导航回调接口
     */
    interface NavigationCallback {
        /**
         * 接收到导航数据
         * @param tbtData TBT导航数据
         */
        fun onNavigationDataReceived(tbtData: TBTNavigation)
    }
    
    /**
     * 投屏回调接口
     */
    interface StreamingCallback {
        /**
         * 请求开始投屏
         */
        fun onStreamingStartRequested()
        
        /**
         * 请求停止投屏
         */
        fun onStreamingStopRequested()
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
