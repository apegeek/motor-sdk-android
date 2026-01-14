# Receiver SDK - 仪表端SDK集成指南

Motor SDK Receiver是运行在Android摩托车仪表上的SDK，用于接收手机连接、显示投屏画面和回传车辆数据。

## 目录

- [快速开始](#快速开始)
- [系统要求](#系统要求)
- [集成步骤](#集成步骤)
- [核心功能](#核心功能)
- [API参考](#api参考)
- [错误处理](#错误处理)
- [最佳实践](#最佳实践)
- [常见问题](#常见问题)

## 快速开始

### 1. 添加依赖

在你的仪表应用模块的 `build.gradle.kts` 中添加:

```kotlin
dependencies {
    implementation(project(":receiver-sdk"))
}
```

### 2. 配置权限

在 `AndroidManifest.xml` 中添加必要权限:

```xml
<!-- 蓝牙权限 -->
<uses-permission android:name="android.permission.BLUETOOTH" />
<uses-permission android:name="android.permission.BLUETOOTH_ADMIN" />
<uses-permission android:name="android.permission.BLUETOOTH_ADVERTISE" />

<!-- Wi-Fi权限 -->
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
<uses-permission android:name="android.permission.CHANGE_WIFI_STATE" />
<uses-permission android:name="android.permission.INTERNET" />
```

### 3. 初始化SDK

```kotlin
val sdk = ReceiverSDK.getInstance(context)

sdk.initialize(object : ReceiverSDK.InitializationCallback {
    override fun onInitialized() {
        Log.d(TAG, "SDK初始化成功")
    }
    
    override fun onInitializationFailed(error: SDKError) {
        Log.e(TAG, "SDK初始化失败: ${error.message}")
    }
})
```

## 系统要求

- **最低Android版本**: Android 8.0 (API 26)
- **推荐Android版本**: Android 10.0 (API 29) 及以上
- **必需硬件**: 蓝牙4.0+, Wi-Fi
- **推荐硬件**: 支持H.264硬件解码的设备

## 集成步骤

### 步骤1: 初始化SDK

```kotlin
class InstrumentApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        
        val sdk = ReceiverSDK.getInstance(this)
        sdk.initialize(initCallback)
    }
}
```

### 步骤2: 启动服务

```kotlin
// 启动BLE广播和TCP服务器
sdk.startService(object : ReceiverSDK.ServiceCallback {
    override fun onServiceStarted() {
        Log.d(TAG, "服务已启动")
    }
    
    override fun onServiceStopped() {
        Log.d(TAG, "服务已停止")
    }
    
    override fun onServiceFailed(error: SDKError) {
        Log.e(TAG, "服务启动失败: ${error.message}")
    }
})
```

### 步骤3: 处理连接和数据

```kotlin
// 注册连接回调
sdk.registerConnectionCallback(connectionCallback)

// 注册投屏回调
sdk.registerStreamingCallback(streamingCallback)

// 注册导航数据回调
sdk.registerNavigationCallback(navigationCallback)

// 设置车辆数据源
sdk.setVehicleDataSource(vehicleDataSource)
```

## 核心功能

### 1. 服务管理

#### 启动服务

```kotlin
sdk.startService(object : ReceiverSDK.ServiceCallback {
    override fun onServiceStarted() {
        // BLE广播和TCP服务器已启动
        // 设备现在可以被手机发现和连接
    }
    
    override fun onServiceStopped() {
        // 服务已停止
    }
    
    override fun onServiceFailed(error: SDKError) {
        // 服务启动失败
    }
})
```

#### 停止服务

```kotlin
sdk.stopService()
```

#### 检查服务状态

```kotlin
val isRunning = sdk.isServiceRunning()
```

### 2. 连接管理

#### 注册连接回调

```kotlin
sdk.registerConnectionCallback(object : ReceiverSDK.ConnectionCallback {
    override fun onConnectionStateChanged(state: ConnectionState) {
        when (state) {
            ConnectionState.DISCONNECTED -> {
                Log.d(TAG, "未连接")
            }
            ConnectionState.BLE_CONNECTED -> {
                Log.d(TAG, "BLE已连接")
            }
            ConnectionState.WIFI_CONNECTED -> {
                Log.d(TAG, "Wi-Fi已连接")
            }
            ConnectionState.TCP_CONNECTED -> {
                Log.d(TAG, "TCP已连接，可以接收数据")
            }
            else -> {}
        }
    }
    
    override fun onClientConnected(clientInfo: ClientInfo) {
        Log.d(TAG, "客户端已连接: ${clientInfo.deviceName}")
    }
    
    override fun onClientDisconnected() {
        Log.d(TAG, "客户端已断开")
    }
})
```

#### 注销连接回调

```kotlin
sdk.unregisterConnectionCallback()
```

### 3. 投屏接收

#### 注册投屏回调

```kotlin
sdk.registerStreamingCallback(object : ReceiverSDK.StreamingCallback {
    override fun onStreamingStarted() {
        Log.d(TAG, "投屏已开始")
        // 显示投屏界面
        showStreamingActivity()
    }
    
    override fun onStreamingStopped() {
        Log.d(TAG, "投屏已停止")
        // 关闭投屏界面
        hideStreamingActivity()
    }
    
    override fun onStreamingFailed(error: SDKError) {
        Log.e(TAG, "投屏失败: ${error.message}")
    }
    
    override fun onFrameDecoded(frameInfo: FrameInfo) {
        // 帧解码成功（可选，用于监控）
        Log.d(TAG, "解码帧: ${frameInfo.frameNumber}")
    }
})
```

#### 设置渲染Surface

```kotlin
// 在Activity或Fragment中
val surfaceView = findViewById<SurfaceView>(R.id.surfaceView)
surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
    override fun surfaceCreated(holder: SurfaceHolder) {
        sdk.setRenderSurface(holder.surface)
    }
    
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        // Surface尺寸变化
    }
    
    override fun surfaceDestroyed(holder: SurfaceHolder) {
        sdk.setRenderSurface(null)
    }
})
```

#### 注销投屏回调

```kotlin
sdk.unregisterStreamingCallback()
```

### 4. 导航数据接收

#### 注册导航回调

```kotlin
sdk.registerNavigationCallback(object : ReceiverSDK.NavigationCallback {
    override fun onNavigationDataReceived(tbtData: TBTNavigation) {
        // 接收TBT导航数据
        Log.d(TAG, "当前道路: ${tbtData.roadName}")
        Log.d(TAG, "剩余距离: ${tbtData.distance}米")
        Log.d(TAG, "转向图标: ${tbtData.turnIcon}")
        Log.d(TAG, "下一条道路: ${tbtData.nextRoadName}")
        
        // 更新仪表UI显示导航信息
        runOnUiThread {
            textViewRoadName.text = tbtData.roadName
            textViewDistance.text = "${tbtData.distance}m"
            imageViewTurnIcon.setImageResource(getTurnIconResource(tbtData.turnIcon))
            textViewNextRoad.text = tbtData.nextRoadName
        }
    }
})
```

#### 注销导航回调

```kotlin
sdk.unregisterNavigationCallback()
```

### 5. 车辆数据回传

#### 实现车辆数据源

```kotlin
class MyVehicleDataSource : VehicleDataSource {
    override fun readVehicleData(): VehicleData {
        // 从CAN总线或系统API读取车辆数据
        val speed = readSpeedFromCAN()
        val rpm = readRpmFromCAN()
        val fuelLevel = readFuelLevelFromCAN()
        val temperature = readTemperatureFromCAN()
        
        return VehicleData(
            speed = speed,
            rpm = rpm,
            fuelLevel = fuelLevel,
            temperature = temperature
        )
    }
    
    private fun readSpeedFromCAN(): Float {
        // 实际实现：从CAN总线读取车速
        // 这里返回模拟数据
        return 60.5f
    }
    
    private fun readRpmFromCAN(): Int {
        // 实际实现：从CAN总线读取转速
        return 3000
    }
    
    private fun readFuelLevelFromCAN(): Float {
        // 实际实现：从CAN总线读取油量
        return 75.0f
    }
    
    private fun readTemperatureFromCAN(): Float {
        // 实际实现：从CAN总线读取温度
        return 85.0f
    }
}
```

#### 设置车辆数据源

```kotlin
val vehicleDataSource = MyVehicleDataSource()
sdk.setVehicleDataSource(vehicleDataSource)
```

SDK会自动每秒读取一次车辆数据并发送给手机端。

## API参考

### ReceiverSDK

主SDK类，使用单例模式。

#### 获取实例

```kotlin
fun getInstance(context: Context): ReceiverSDK
```

#### 初始化

```kotlin
fun initialize(callback: InitializationCallback)
```

#### 服务管理

```kotlin
fun startService(callback: ServiceCallback)
fun stopService()
fun isServiceRunning(): Boolean
```

#### 连接管理

```kotlin
fun registerConnectionCallback(callback: ConnectionCallback)
fun unregisterConnectionCallback()
fun isConnected(): Boolean
fun getConnectionState(): ConnectionState
```

#### 投屏

```kotlin
fun registerStreamingCallback(callback: StreamingCallback)
fun unregisterStreamingCallback()
fun setRenderSurface(surface: Surface?)
fun isStreaming(): Boolean
```

#### 导航

```kotlin
fun registerNavigationCallback(callback: NavigationCallback)
fun unregisterNavigationCallback()
```

#### 车辆数据

```kotlin
fun setVehicleDataSource(source: VehicleDataSource)
```

#### 错误处理

```kotlin
fun registerErrorCallback(callback: ErrorCallback)
fun unregisterErrorCallback()
```

#### 资源释放

```kotlin
fun release()
```

### 数据模型

#### ConnectionState

```kotlin
enum class ConnectionState {
    DISCONNECTED,        // 未连接
    BLE_CONNECTED,       // BLE已连接
    WIFI_CONNECTED,      // Wi-Fi已连接
    TCP_CONNECTED        // TCP已连接
}
```

#### ClientInfo

```kotlin
data class ClientInfo(
    val deviceName: String,      // 设备名称
    val deviceAddress: String,   // 设备地址
    val phoneType: PhoneType     // 手机类型
)

enum class PhoneType {
    ANDROID,
    IOS
}
```

#### TBTNavigation

```kotlin
data class TBTNavigation(
    val roadName: String,      // 当前道路名称
    val distance: Int,         // 剩余距离（米）
    val turnIcon: Int,         // 转向图标ID
    val nextRoadName: String   // 下一条道路名称
)
```

#### VehicleData

```kotlin
data class VehicleData(
    val speed: Float,        // 车速 (km/h)
    val rpm: Int,            // 转速 (转/分钟)
    val fuelLevel: Float,    // 油量 (0-100%)
    val temperature: Float   // 温度 (摄氏度)
)
```

#### FrameInfo

```kotlin
data class FrameInfo(
    val frameNumber: Long,   // 帧编号
    val timestamp: Long,     // 时间戳
    val size: Int            // 帧大小（字节）
)
```

### 回调接口

#### InitializationCallback

```kotlin
interface InitializationCallback {
    fun onInitialized()
    fun onInitializationFailed(error: SDKError)
}
```

#### ServiceCallback

```kotlin
interface ServiceCallback {
    fun onServiceStarted()
    fun onServiceStopped()
    fun onServiceFailed(error: SDKError)
}
```

#### ConnectionCallback

```kotlin
interface ConnectionCallback {
    fun onConnectionStateChanged(state: ConnectionState)
    fun onClientConnected(clientInfo: ClientInfo)
    fun onClientDisconnected()
}
```

#### StreamingCallback

```kotlin
interface StreamingCallback {
    fun onStreamingStarted()
    fun onStreamingStopped()
    fun onStreamingFailed(error: SDKError)
    fun onFrameDecoded(frameInfo: FrameInfo)
}
```

#### NavigationCallback

```kotlin
interface NavigationCallback {
    fun onNavigationDataReceived(tbtData: TBTNavigation)
}
```

#### ErrorCallback

```kotlin
interface ErrorCallback {
    fun onError(error: SDKError)
}
```

#### VehicleDataSource

```kotlin
interface VehicleDataSource {
    fun readVehicleData(): VehicleData
}
```

## 错误处理

### 错误码

```kotlin
enum class ErrorCode {
    // 初始化错误
    INITIALIZATION_FAILED,
    
    // BLE错误
    BLE_NOT_SUPPORTED,
    BLE_NOT_ENABLED,
    BLE_PERMISSION_DENIED,
    BLE_ADVERTISING_FAILED,
    BLE_GATT_SERVER_FAILED,
    
    // Wi-Fi错误
    WIFI_NOT_SUPPORTED,
    WIFI_PERMISSION_DENIED,
    WIFI_CONNECTION_FAILED,
    
    // TCP错误
    TCP_SERVER_START_FAILED,
    TCP_CONNECTION_FAILED,
    TCP_RECEIVE_FAILED,
    
    // 解码错误
    DECODER_INITIALIZATION_FAILED,
    DECODER_DECODE_FAILED,
    DECODER_CONTINUOUS_FAILURE,
    
    // 协议错误
    PROTOCOL_DECODE_FAILED,
    PROTOCOL_INVALID_DATA,
    
    // 通用错误
    SERVICE_START_FAILED,
    DISCONNECTED,
    TIMEOUT,
    UNKNOWN_ERROR
}
```

### 错误处理示例

```kotlin
sdk.registerErrorCallback(object : ReceiverSDK.ErrorCallback {
    override fun onError(error: SDKError) {
        when (error.code) {
            ErrorCode.BLE_ADVERTISING_FAILED -> {
                // BLE广播失败，重试
                retryBLEAdvertising()
            }
            ErrorCode.DECODER_CONTINUOUS_FAILURE -> {
                // 连续解码失败，通知用户
                showDecoderErrorDialog()
            }
            ErrorCode.TCP_CONNECTION_FAILED -> {
                // TCP连接失败
                showConnectionErrorDialog()
            }
            else -> {
                // 显示通用错误消息
                showErrorDialog(error.message)
            }
        }
    }
})
```

## 最佳实践

### 1. 服务生命周期

在系统启动时自动启动SDK服务:

```kotlin
class InstrumentApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        
        val sdk = ReceiverSDK.getInstance(this)
        sdk.initialize(object : ReceiverSDK.InitializationCallback {
            override fun onInitialized() {
                // 初始化成功后启动服务
                sdk.startService(serviceCallback)
            }
            
            override fun onInitializationFailed(error: SDKError) {
                Log.e(TAG, "SDK初始化失败: ${error.message}")
            }
        })
    }
}
```

### 2. UI线程更新

SDK回调可能在后台线程执行，更新UI时使用主线程:

```kotlin
override fun onNavigationDataReceived(tbtData: TBTNavigation) {
    runOnUiThread {
        textViewRoadName.text = tbtData.roadName
        textViewDistance.text = "${tbtData.distance}m"
    }
}
```

### 3. Surface管理

正确管理渲染Surface的生命周期:

```kotlin
class StreamingActivity : AppCompatActivity() {
    
    private lateinit var surfaceView: SurfaceView
    private lateinit var sdk: ReceiverSDK
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_streaming)
        
        sdk = ReceiverSDK.getInstance(this)
        surfaceView = findViewById(R.id.surfaceView)
        
        surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                sdk.setRenderSurface(holder.surface)
            }
            
            override fun surfaceDestroyed(holder: SurfaceHolder) {
                sdk.setRenderSurface(null)
            }
            
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                // Surface尺寸变化
            }
        })
    }
}
```

### 4. 车辆数据源实现

实现高效的车辆数据读取:

```kotlin
class CANBusDataSource : VehicleDataSource {
    
    private val canBus = CANBusManager.getInstance()
    
    override fun readVehicleData(): VehicleData {
        // 批量读取所有数据，避免多次访问CAN总线
        val data = canBus.readBatch(
            CANSignal.SPEED,
            CANSignal.RPM,
            CANSignal.FUEL_LEVEL,
            CANSignal.TEMPERATURE
        )
        
        return VehicleData(
            speed = data[CANSignal.SPEED] as Float,
            rpm = data[CANSignal.RPM] as Int,
            fuelLevel = data[CANSignal.FUEL_LEVEL] as Float,
            temperature = data[CANSignal.TEMPERATURE] as Float
        )
    }
}
```

### 5. 错误恢复

实现自动错误恢复机制:

```kotlin
private var reconnectAttempts = 0
private val maxReconnectAttempts = 3

override fun onClientDisconnected() {
    if (reconnectAttempts < maxReconnectAttempts) {
        reconnectAttempts++
        Handler(Looper.getMainLooper()).postDelayed({
            // SDK会自动等待新的连接
            Log.d(TAG, "等待重新连接... (尝试 $reconnectAttempts/$maxReconnectAttempts)")
        }, 3000)
    } else {
        Log.e(TAG, "达到最大重连次数")
        reconnectAttempts = 0
    }
}

override fun onClientConnected(clientInfo: ClientInfo) {
    reconnectAttempts = 0
    Log.d(TAG, "客户端已连接")
}
```

### 6. 资源管理

在应用退出时正确释放资源:

```kotlin
override fun onDestroy() {
    super.onDestroy()
    
    // 注销所有回调
    sdk.unregisterConnectionCallback()
    sdk.unregisterStreamingCallback()
    sdk.unregisterNavigationCallback()
    sdk.unregisterErrorCallback()
    
    // 停止服务
    sdk.stopService()
}
```

### 7. 日志管理

启用详细日志以便调试:

```kotlin
// 在Application中
if (BuildConfig.DEBUG) {
    SDKLogger.setLogLevel(LogLevel.DEBUG)
} else {
    SDKLogger.setLogLevel(LogLevel.ERROR)
}
```

## 常见问题

### Q1: BLE广播失败？

**A:** 检查以下几点:
1. 确保已授予蓝牙权限 (BLUETOOTH, BLUETOOTH_ADMIN, BLUETOOTH_ADVERTISE)
2. 确保设备蓝牙已开启
3. 确保设备支持BLE外设模式
4. 检查设备名称是否以"EY_"或"LQMT"开头
5. 查看错误日志获取详细信息

### Q2: 无法接收投屏画面？

**A:** 可能的原因:
1. Surface未正确设置
2. 解码器初始化失败
3. TCP连接未建立
4. 设备不支持H.264硬件解码
5. 查看解码器错误日志

### Q3: 导航数据显示不正常？

**A:** 检查:
1. 是否已注册导航回调
2. TCP连接是否正常
3. 手机端是否正在发送导航数据
4. JSON解析是否正确

### Q4: 车辆数据无法发送？

**A:** 确认:
1. 已设置车辆数据源
2. TCP连接已建立
3. 车辆数据源实现正确
4. CAN总线或系统API可访问

### Q5: 投屏画面卡顿？

**A:** 优化建议:
1. 确保使用硬件解码器
2. 检查Wi-Fi信号强度
3. 检查设备性能
4. 降低渲染分辨率
5. 关闭其他占用资源的应用

### Q6: 连接频繁断开？

**A:** 检查:
1. Wi-Fi信号是否稳定
2. 心跳机制是否正常
3. 网络环境是否良好
4. 是否有其他应用干扰

### Q7: 内存占用过高？

**A:** 优化:
1. 及时注销不需要的回调
2. 正确释放Surface资源
3. 检查解码器是否正确释放
4. 检查是否有内存泄漏

### Q8: 如何自定义设备名称？

**A:** 在启动服务前设置:
```kotlin
sdk.setDeviceName("EY_MyDevice")
sdk.startService(callback)
```

### Q9: 如何处理多个客户端连接？

**A:** SDK当前只支持单个客户端连接。如果新客户端连接，旧连接会自动断开。

### Q10: 如何测试SDK功能？

**A:** 
1. 使用Demo App的Sender SDK进行测试
2. 启用调试日志查看详细信息
3. 使用真机测试BLE和解码功能
4. 模拟车辆数据源进行测试

## 技术支持

### 文档

- [Receiver SDK API文档](./API.md)
- [需求文档](../.kiro/specs/motor-sdk/requirements.md)
- [设计文档](../.kiro/specs/motor-sdk/design.md)

### 示例代码

参考Sender SDK的Demo App了解完整的使用流程。

### 联系方式

如有问题或建议，请通过以下方式联系:
- 提交Issue到项目仓库
- 查看项目Wiki
- 联系技术支持团队

## 更新日志

### v1.0.0 (2024-12-18)
- 初始版本发布
- 支持BLE GATT Server和广播
- 支持Wi-Fi客户端连接
- 支持TCP服务器
- 支持视频解码和渲染
- 支持导航数据接收
- 支持车辆数据回传
- 完整的错误处理机制

## 许可证

[许可证信息]
