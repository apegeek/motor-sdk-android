# Sender SDK - 手机端SDK集成指南

Motor SDK Sender是运行在Android手机上的SDK，用于与摩托车仪表建立连接、发送导航数据和屏幕投屏。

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

在你的应用模块的 `build.gradle.kts` 中添加:

```kotlin
dependencies {
    implementation(project(":sender-sdk"))
    
    // 如果使用高德地图
    implementation("com.amap.api:map2d:latest.version")
    implementation("com.amap.api:navi-3dmap:latest.version")
    
    // 如果使用百度地图
    implementation("com.baidu.lbsyun:BaiduMapSDK_Map:latest.version")
    implementation("com.baidu.lbsyun:BaiduMapSDK_Navi:latest.version")
}
```

### 2. 配置权限

在 `AndroidManifest.xml` 中添加必要权限:

```xml
<!-- 蓝牙权限 -->
<uses-permission android:name="android.permission.BLUETOOTH" />
<uses-permission android:name="android.permission.BLUETOOTH_ADMIN" />
<uses-permission android:name="android.permission.BLUETOOTH_SCAN" />
<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />

<!-- 位置权限 (BLE扫描需要) -->
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />

<!-- Wi-Fi权限 -->
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
<uses-permission android:name="android.permission.CHANGE_WIFI_STATE" />
<uses-permission android:name="android.permission.INTERNET" />

<!-- 屏幕录制权限 -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION" />
```

### 3. 初始化SDK

```kotlin
val sdk = SenderSDK.getInstance(context)

sdk.initialize(
    provider = MapProvider.AMAP,  // 或 MapProvider.BAIDU
    apiKey = "your-api-key",
    callback = object : SenderSDK.InitializationCallback {
        override fun onInitialized() {
            Log.d(TAG, "SDK初始化成功")
        }
        
        override fun onInitializationFailed(error: SDKError) {
            Log.e(TAG, "SDK初始化失败: ${error.message}")
        }
    }
)
```

## 系统要求

- **最低Android版本**: Android 8.0 (API 26)
- **推荐Android版本**: Android 10.0 (API 29) 及以上
- **必需硬件**: 蓝牙4.0+, Wi-Fi
- **推荐硬件**: 支持H.264硬件编码的设备

## 集成步骤

### 步骤1: 初始化SDK

```kotlin
class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        
        val sdk = SenderSDK.getInstance(this)
        sdk.initialize(
            provider = MapProvider.AMAP,
            apiKey = "your-amap-api-key",
            callback = initCallback
        )
    }
}
```

### 步骤2: 扫描和连接设备

```kotlin
// 开始扫描
sdk.startScan(object : SenderSDK.DeviceScanCallback {
    override fun onDeviceFound(device: BluetoothDevice, rssi: Int) {
        Log.d(TAG, "发现设备: ${device.name}")
    }
    
    override fun onScanFailed(error: SDKError) {
        Log.e(TAG, "扫描失败: ${error.message}")
    }
})

// 连接设备
sdk.connect(device, object : SenderSDK.ConnectionCallback {
    override fun onConnectionStateChanged(state: ConnectionState) {
        Log.d(TAG, "连接状态: $state")
    }
    
    override fun onConnected() {
        Log.d(TAG, "连接成功")
    }
    
    override fun onDisconnected() {
        Log.d(TAG, "连接断开")
    }
    
    override fun onConnectionFailed(error: SDKError) {
        Log.e(TAG, "连接失败: ${error.message}")
    }
})
```

### 步骤3: 使用功能

```kotlin
// 启动导航
sdk.startNavigation(start, end, waypoints, navigationCallback)

// 开始投屏
sdk.startScreenMirroring(resultCode, data, streamingCallback)

// 接收车辆数据
sdk.registerVehicleDataCallback(vehicleDataCallback)
```

## 核心功能

### 1. 设备管理

#### 扫描设备

```kotlin
sdk.startScan(object : SenderSDK.DeviceScanCallback {
    override fun onDeviceFound(device: BluetoothDevice, rssi: Int) {
        // 设备被发现
        // device.name 以 "EY_" 或 "LQMT" 开头
        // rssi 是信号强度
    }
    
    override fun onScanFailed(error: SDKError) {
        // 扫描失败
    }
})
```

#### 停止扫描

```kotlin
sdk.stopScan()
```

#### 连接设备

```kotlin
sdk.connect(device, object : SenderSDK.ConnectionCallback {
    override fun onConnectionStateChanged(state: ConnectionState) {
        when (state) {
            ConnectionState.DISCONNECTED -> {}
            ConnectionState.BLE_SCANNING -> {}
            ConnectionState.BLE_CONNECTED -> {}
            ConnectionState.WIFI_CONNECTING -> {}
            ConnectionState.WIFI_CONNECTED -> {}
            ConnectionState.TCP_CONNECTING -> {}
            ConnectionState.TCP_CONNECTED -> {}
            ConnectionState.STREAMING -> {}
        }
    }
    
    override fun onConnected() {
        // 完全连接成功，可以使用所有功能
    }
    
    override fun onDisconnected() {
        // 连接断开
    }
    
    override fun onConnectionFailed(error: SDKError) {
        // 连接失败
    }
})
```

#### 断开连接

```kotlin
sdk.disconnect()
```

#### 检查连接状态

```kotlin
val isConnected = sdk.isConnected()
val connectionState = sdk.getConnectionState()
```

### 2. 导航功能

#### 启动导航

```kotlin
val start = Location(39.9042, 116.4074, "北京天安门")
val end = Location(31.2304, 121.4737, "上海外滩")
val waypoints = listOf(
    Location(34.2658, 108.9541, "西安钟楼")
)

sdk.startNavigation(
    start = start,
    end = end,
    waypoints = waypoints,
    callback = object : SenderSDK.NavigationCallback {
        override fun onNavigationStarted() {
            Log.d(TAG, "导航已启动")
        }
        
        override fun onNavigationUpdate(tbtData: TBTNavigation) {
            // 接收实时导航数据
            Log.d(TAG, "当前道路: ${tbtData.roadName}")
            Log.d(TAG, "剩余距离: ${tbtData.distance}米")
            Log.d(TAG, "转向图标: ${tbtData.turnIcon}")
            Log.d(TAG, "下一条道路: ${tbtData.nextRoadName}")
        }
        
        override fun onNavigationEnded() {
            Log.d(TAG, "导航已结束")
        }
        
        override fun onNavigationFailed(error: SDKError) {
            Log.e(TAG, "导航失败: ${error.message}")
        }
    }
)
```

#### 停止导航

```kotlin
sdk.stopNavigation()
```

#### 检查导航状态

```kotlin
val isNavigating = sdk.isNavigating()
```

### 3. 屏幕投屏

#### 请求屏幕录制权限

```kotlin
// 在Activity中
private val screenCaptureRequest = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
) { result ->
    if (result.resultCode == RESULT_OK && result.data != null) {
        sdk.startScreenMirroring(
            resultCode = result.resultCode,
            data = result.data!!,
            callback = streamingCallback
        )
    }
}

// 请求权限
sdk.requestScreenCapturePermission(activity, REQUEST_CODE)

// 在 onActivityResult 中处理
override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
    super.onActivityResult(requestCode, resultCode, data)
    if (requestCode == REQUEST_CODE && resultCode == RESULT_OK && data != null) {
        sdk.startScreenMirroring(resultCode, data, streamingCallback)
    }
}
```

#### 开始投屏

```kotlin
val streamingCallback = object : SenderSDK.StreamingCallback {
    override fun onStreamingStarted() {
        Log.d(TAG, "投屏已启动")
    }
    
    override fun onStreamingStopped() {
        Log.d(TAG, "投屏已停止")
    }
    
    override fun onStreamingFailed(error: SDKError) {
        Log.e(TAG, "投屏失败: ${error.message}")
    }
    
    override fun onDurationWarning(durationMs: Long) {
        // 投屏超过2小时警告
        val hours = durationMs / (1000 * 60 * 60)
        Log.w(TAG, "投屏已持续 $hours 小时")
    }
}

sdk.startScreenMirroring(resultCode, data, streamingCallback)
```

#### 停止投屏

```kotlin
sdk.stopScreenMirroring()
```

#### 检查投屏状态

```kotlin
val isStreaming = sdk.isStreaming()
```

### 4. 车辆数据接收

#### 注册回调

```kotlin
sdk.registerVehicleDataCallback(object : SenderSDK.VehicleDataCallback {
    override fun onVehicleDataReceived(data: VehicleData) {
        // 接收车辆数据（每秒更新一次）
        Log.d(TAG, "车速: ${data.speed} km/h")
        Log.d(TAG, "转速: ${data.rpm} RPM")
        Log.d(TAG, "油量: ${data.fuelLevel}%")
        Log.d(TAG, "温度: ${data.temperature}°C")
        
        // 更新UI
        runOnUiThread {
            textViewSpeed.text = "${data.speed} km/h"
            textViewRpm.text = "${data.rpm} RPM"
            textViewFuel.text = "${data.fuelLevel}%"
            textViewTemp.text = "${data.temperature}°C"
        }
    }
})
```

#### 注销回调

```kotlin
sdk.unregisterVehicleDataCallback()
```

## API参考

### SenderSDK

主SDK类，使用单例模式。

#### 获取实例

```kotlin
fun getInstance(context: Context): SenderSDK
```

#### 初始化

```kotlin
fun initialize(
    provider: MapProvider,
    apiKey: String,
    callback: InitializationCallback
)
```

**参数:**
- `provider`: 地图提供商 (MapProvider.AMAP 或 MapProvider.BAIDU)
- `apiKey`: 地图API密钥
- `callback`: 初始化回调

#### 设备扫描

```kotlin
fun startScan(callback: DeviceScanCallback)
fun stopScan()
```

#### 设备连接

```kotlin
fun connect(device: BluetoothDevice, callback: ConnectionCallback)
fun disconnect()
fun isConnected(): Boolean
fun getConnectionState(): ConnectionState
```

#### 导航

```kotlin
fun startNavigation(
    start: Location,
    end: Location,
    waypoints: List<Location>,
    callback: NavigationCallback
)
fun stopNavigation()
fun isNavigating(): Boolean
```

#### 投屏

```kotlin
fun requestScreenCapturePermission(activity: Activity, requestCode: Int)
fun startScreenMirroring(
    resultCode: Int,
    data: Intent,
    callback: StreamingCallback
)
fun stopScreenMirroring()
fun isStreaming(): Boolean
```

#### 车辆数据

```kotlin
fun registerVehicleDataCallback(callback: VehicleDataCallback)
fun unregisterVehicleDataCallback()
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
    BLE_SCANNING,        // BLE扫描中
    BLE_CONNECTED,       // BLE已连接
    WIFI_CONNECTING,     // Wi-Fi连接中
    WIFI_CONNECTED,      // Wi-Fi已连接
    TCP_CONNECTING,      // TCP连接中
    TCP_CONNECTED,       // TCP已连接
    STREAMING            // 投屏中
}
```

#### Location

```kotlin
data class Location(
    val latitude: Double,    // 纬度
    val longitude: Double,   // 经度
    val name: String? = null // 地点名称（可选）
)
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

#### MapProvider

```kotlin
enum class MapProvider {
    AMAP,    // 高德地图
    BAIDU    // 百度地图
}
```

#### SDKError

```kotlin
data class SDKError(
    val code: ErrorCode,     // 错误码
    val message: String      // 错误消息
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

#### DeviceScanCallback

```kotlin
interface DeviceScanCallback {
    fun onDeviceFound(device: BluetoothDevice, rssi: Int)
    fun onScanFailed(error: SDKError)
}
```

#### ConnectionCallback

```kotlin
interface ConnectionCallback {
    fun onConnectionStateChanged(state: ConnectionState)
    fun onConnected()
    fun onDisconnected()
    fun onConnectionFailed(error: SDKError)
}
```

#### NavigationCallback

```kotlin
interface NavigationCallback {
    fun onNavigationStarted()
    fun onNavigationUpdate(tbtData: TBTNavigation)
    fun onNavigationEnded()
    fun onNavigationFailed(error: SDKError)
}
```

#### StreamingCallback

```kotlin
interface StreamingCallback {
    fun onStreamingStarted()
    fun onStreamingStopped()
    fun onStreamingFailed(error: SDKError)
    fun onDurationWarning(durationMs: Long)
}
```

#### VehicleDataCallback

```kotlin
interface VehicleDataCallback {
    fun onVehicleDataReceived(data: VehicleData)
}
```

#### ErrorCallback

```kotlin
interface ErrorCallback {
    fun onError(error: SDKError)
}
```

## 错误处理

### 错误码

```kotlin
enum class ErrorCode {
    // 初始化错误
    INITIALIZATION_FAILED,
    MAP_SDK_NOT_AVAILABLE,
    
    // BLE错误
    BLE_NOT_SUPPORTED,
    BLE_NOT_ENABLED,
    BLE_PERMISSION_DENIED,
    BLE_DEVICE_NOT_FOUND,
    BLE_CONNECTION_FAILED,
    
    // Wi-Fi错误
    WIFI_NOT_SUPPORTED,
    WIFI_PERMISSION_DENIED,
    WIFI_HOTSPOT_FAILED,
    WIFI_CONNECTION_FAILED,
    
    // TCP错误
    TCP_CONNECTION_FAILED,
    TCP_CONNECTION_TIMEOUT,
    TCP_SEND_FAILED,
    
    // 导航错误
    NAVIGATION_NOT_INITIALIZED,
    NAVIGATION_ROUTE_FAILED,
    NAVIGATION_ALREADY_RUNNING,
    
    // 投屏错误
    STREAMING_PERMISSION_DENIED,
    STREAMING_ENCODER_FAILED,
    STREAMING_NOT_CONNECTED,
    STREAMING_ALREADY_RUNNING,
    
    // 协议错误
    PROTOCOL_ENCODE_FAILED,
    PROTOCOL_DECODE_FAILED,
    PROTOCOL_INVALID_DATA,
    
    // 通用错误
    CONNECTION_FAILED,
    DISCONNECTED,
    TIMEOUT,
    UNKNOWN_ERROR
}
```

### 错误处理示例

```kotlin
sdk.registerErrorCallback(object : SenderSDK.ErrorCallback {
    override fun onError(error: SDKError) {
        when (error.code) {
            ErrorCode.BLE_PERMISSION_DENIED -> {
                // 请求蓝牙权限
                requestBluetoothPermissions()
            }
            ErrorCode.WIFI_HOTSPOT_FAILED -> {
                // 提示用户检查Wi-Fi设置
                showWifiSettingsDialog()
            }
            ErrorCode.TCP_CONNECTION_FAILED -> {
                // 尝试重新连接
                retryConnection()
            }
            ErrorCode.STREAMING_ENCODER_FAILED -> {
                // 提示用户设备不支持
                showEncoderErrorDialog()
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

### 1. 单例使用

SDK使用单例模式，在整个应用中共享同一个实例:

```kotlin
class MyApplication : Application() {
    lateinit var sdk: SenderSDK
        private set
    
    override fun onCreate() {
        super.onCreate()
        sdk = SenderSDK.getInstance(this)
    }
}

// 在Activity中使用
val sdk = (application as MyApplication).sdk
```

### 2. 权限管理

在使用SDK功能前检查并请求必要权限:

```kotlin
private fun checkPermissions(): Boolean {
    val permissions = mutableListOf<String>()
    
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
        }
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }
    
    if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
        permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    
    if (permissions.isNotEmpty()) {
        requestPermissions(permissions.toTypedArray(), PERMISSION_REQUEST_CODE)
        return false
    }
    
    return true
}
```

### 3. 生命周期管理

正确管理SDK的生命周期:

```kotlin
class MainActivity : AppCompatActivity() {
    
    private lateinit var sdk: SenderSDK
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sdk = SenderSDK.getInstance(this)
        registerCallbacks()
    }
    
    override fun onDestroy() {
        super.onDestroy()
        // 注销回调
        sdk.unregisterVehicleDataCallback()
        sdk.unregisterErrorCallback()
        
        // 如果是最后一个Activity，断开连接
        if (isFinishing) {
            sdk.disconnect()
        }
    }
}
```

### 4. UI线程更新

SDK回调可能在后台线程执行，更新UI时使用主线程:

```kotlin
override fun onVehicleDataReceived(data: VehicleData) {
    runOnUiThread {
        textViewSpeed.text = "${data.speed} km/h"
        textViewRpm.text = "${data.rpm} RPM"
    }
}
```

### 5. 状态检查

在执行操作前检查SDK状态:

```kotlin
fun startNavigation() {
    if (!sdk.isConnected()) {
        Toast.makeText(this, "请先连接设备", Toast.LENGTH_SHORT).show()
        return
    }
    
    if (sdk.isNavigating()) {
        Toast.makeText(this, "导航已在进行中", Toast.LENGTH_SHORT).show()
        return
    }
    
    sdk.startNavigation(start, end, waypoints, callback)
}
```

### 6. 错误日志

启用详细日志以便调试:

```kotlin
// 在Application中
if (BuildConfig.DEBUG) {
    SDKLogger.setLogLevel(LogLevel.DEBUG)
} else {
    SDKLogger.setLogLevel(LogLevel.ERROR)
}
```

### 7. 资源释放

在应用退出时释放SDK资源:

```kotlin
override fun onDestroy() {
    super.onDestroy()
    
    // 停止所有活动
    sdk.stopNavigation()
    sdk.stopScreenMirroring()
    sdk.disconnect()
    
    // 注销所有回调
    sdk.unregisterVehicleDataCallback()
    sdk.unregisterErrorCallback()
}
```

## 常见问题

### Q1: 扫描不到设备？

**A:** 检查以下几点:
1. 确保已授予蓝牙权限 (BLUETOOTH_SCAN, BLUETOOTH_CONNECT)
2. 确保已授予位置权限 (ACCESS_FINE_LOCATION) - Android要求
3. 确保设备蓝牙已开启
4. 确保仪表设备已开启并处于可发现状态
5. 设备名称必须以"EY_"或"LQMT"开头

### Q2: 连接失败？

**A:** 可能的原因:
1. Wi-Fi权限未授予
2. 手机不支持创建热点
3. 网络连接问题
4. 仪表端未正确启动服务
5. 查看错误日志获取详细信息

### Q3: 投屏没有画面？

**A:** 检查:
1. 是否已授予屏幕录制权限
2. 设备是否支持MediaProjection (Android 5.0+)
3. TCP连接是否已建立
4. 查看日志中的编码器错误
5. 确认设备支持H.264硬件编码

### Q4: 收不到车辆数据？

**A:** 确认:
1. 已注册车辆数据回调
2. TCP连接已建立
3. 仪表端正在发送数据
4. 检查网络连接状态

### Q5: 导航无法启动？

**A:** 检查:
1. SDK是否已初始化
2. 地图API Key是否正确
3. 是否已连接到设备
4. 起点和终点坐标是否有效
5. 查看导航错误回调

### Q6: 投屏延迟很高？

**A:** 优化建议:
1. 确保使用硬件编码器
2. 检查Wi-Fi信号强度
3. 降低屏幕分辨率
4. 关闭其他占用网络的应用
5. 确保设备性能足够

### Q7: 内存占用过高？

**A:** 优化:
1. 及时注销不需要的回调
2. 停止不使用的功能
3. 定期调用 `disconnect()` 释放资源
4. 检查是否有内存泄漏

### Q8: 如何处理连接断开？

**A:** 实现重连逻辑:
```kotlin
override fun onDisconnected() {
    // 停止所有活动
    sdk.stopNavigation()
    sdk.stopScreenMirroring()
    
    // 尝试重新连接
    Handler(Looper.getMainLooper()).postDelayed({
        if (lastConnectedDevice != null) {
            sdk.connect(lastConnectedDevice!!, connectionCallback)
        }
    }, 3000)
}
```

### Q9: 如何支持多语言？

**A:** SDK内部错误消息支持中英文，根据系统语言自动切换。应用层UI文本需要自行实现多语言支持。

### Q10: 如何测试SDK功能？

**A:** 
1. 使用Demo App作为参考
2. 启用调试日志查看详细信息
3. 使用模拟器测试基本功能
4. 使用真机测试BLE和投屏功能
5. 参考单元测试和属性测试

## 技术支持

### 文档

- [Sender SDK API文档](./API.md)
- [需求文档](../.kiro/specs/motor-sdk/requirements.md)
- [设计文档](../.kiro/specs/motor-sdk/design.md)
- [Demo App源码](../demo-app/)

### 示例代码

完整的示例代码请参考:
- [Demo App MainActivity](../demo-app/src/main/java/com/motor/sdk/demo/MainActivity.kt)
- [集成指南](../demo-app/INTEGRATION_GUIDE.md)

### 联系方式

如有问题或建议，请通过以下方式联系:
- 提交Issue到项目仓库
- 查看项目Wiki
- 联系技术支持团队

## 更新日志

### v1.0.0 (2024-12-18)
- 初始版本发布
- 支持BLE设备扫描和连接
- 支持Wi-Fi热点创建和TCP通信
- 支持屏幕投屏功能
- 支持导航数据同步
- 支持车辆数据接收
- 完整的错误处理机制

## 许可证

[许可证信息]
