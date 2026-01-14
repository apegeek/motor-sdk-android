# Motor SDK API参考文档

本文档提供Motor SDK的完整API参考，包括Sender SDK和Receiver SDK的所有公共接口。

## 目录

- [Sender SDK API](#sender-sdk-api)
- [Receiver SDK API](#receiver-sdk-api)
- [共享数据模型](#共享数据模型)
- [错误码](#错误码)

## Sender SDK API

### SenderSDK类

主SDK类，使用单例模式。

#### getInstance

```kotlin
fun getInstance(context: Context): SenderSDK
```

获取SDK单例实例。

**参数:**
- `context`: Android Context

**返回:** SenderSDK实例

**示例:**
```kotlin
val sdk = SenderSDK.getInstance(context)
```

---

#### initialize

```kotlin
fun initialize(
    provider: MapProvider,
    apiKey: String,
    callback: InitializationCallback
)
```

初始化SDK，配置地图提供商和API密钥。

**参数:**
- `provider`: 地图提供商 (MapProvider.AMAP 或 MapProvider.BAIDU)
- `apiKey`: 地图API密钥
- `callback`: 初始化回调

**回调方法:**
- `onInitialized()`: 初始化成功
- `onInitializationFailed(error: SDKError)`: 初始化失败

**示例:**
```kotlin
sdk.initialize(
    provider = MapProvider.AMAP,
    apiKey = "your-api-key",
    callback = object : SenderSDK.InitializationCallback {
        override fun onInitialized() {
            Log.d(TAG, "初始化成功")
        }
        override fun onInitializationFailed(error: SDKError) {
            Log.e(TAG, "初始化失败: ${error.message}")
        }
    }
)
```

---

#### startScan

```kotlin
fun startScan(callback: DeviceScanCallback)
```

开始扫描BLE设备。

**参数:**
- `callback`: 设备扫描回调

**回调方法:**
- `onDeviceFound(device: BluetoothDevice, rssi: Int)`: 发现设备
- `onScanFailed(error: SDKError)`: 扫描失败

**注意:**
- 需要蓝牙和位置权限
- 只会返回名称以"EY_"或"LQMT"开头的设备
- 设备必须包含Service UUID 0xAAA0

**示例:**
```kotlin
sdk.startScan(object : SenderSDK.DeviceScanCallback {
    override fun onDeviceFound(device: BluetoothDevice, rssi: Int) {
        Log.d(TAG, "发现设备: ${device.name}, 信号强度: $rssi")
    }
    override fun onScanFailed(error: SDKError) {
        Log.e(TAG, "扫描失败: ${error.message}")
    }
})
```

---

#### stopScan

```kotlin
fun stopScan()
```

停止BLE设备扫描。

**示例:**
```kotlin
sdk.stopScan()
```

---

#### connect

```kotlin
fun connect(
    device: BluetoothDevice,
    callback: ConnectionCallback
)
```

连接到指定的BLE设备。

**参数:**
- `device`: 要连接的蓝牙设备
- `callback`: 连接回调

**回调方法:**
- `onConnectionStateChanged(state: ConnectionState)`: 连接状态变化
- `onConnected()`: 连接成功
- `onDisconnected()`: 连接断开
- `onConnectionFailed(error: SDKError)`: 连接失败

**连接流程:**
1. BLE连接
2. Wi-Fi热点创建
3. Wi-Fi连接协商
4. TCP连接建立

**示例:**
```kotlin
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

---

#### disconnect

```kotlin
fun disconnect()
```

断开当前连接。

**效果:**
- 停止所有正在进行的操作（导航、投屏）
- 关闭TCP连接
- 关闭Wi-Fi热点
- 断开BLE连接

**示例:**
```kotlin
sdk.disconnect()
```

---

#### isConnected

```kotlin
fun isConnected(): Boolean
```

检查是否已连接到设备。

**返回:** true表示已连接，false表示未连接

**示例:**
```kotlin
if (sdk.isConnected()) {
    // 执行需要连接的操作
}
```

---

#### getConnectionState

```kotlin
fun getConnectionState(): ConnectionState
```

获取当前连接状态。

**返回:** 当前连接状态

**示例:**
```kotlin
val state = sdk.getConnectionState()
when (state) {
    ConnectionState.TCP_CONNECTED -> Log.d(TAG, "TCP已连接")
    ConnectionState.DISCONNECTED -> Log.d(TAG, "未连接")
    else -> Log.d(TAG, "连接中: $state")
}
```

---

#### startNavigation

```kotlin
fun startNavigation(
    start: Location,
    end: Location,
    waypoints: List<Location>,
    callback: NavigationCallback
)
```

启动导航功能。

**参数:**
- `start`: 起点位置
- `end`: 终点位置
- `waypoints`: 途经点列表（可为空）
- `callback`: 导航回调

**回调方法:**
- `onNavigationStarted()`: 导航已启动
- `onNavigationUpdate(tbtData: TBTNavigation)`: 导航数据更新
- `onNavigationEnded()`: 导航已结束
- `onNavigationFailed(error: SDKError)`: 导航失败

**前提条件:**
- SDK已初始化
- 已连接到设备

**示例:**
```kotlin
val start = Location(39.9042, 116.4074, "北京天安门")
val end = Location(31.2304, 121.4737, "上海外滩")

sdk.startNavigation(
    start = start,
    end = end,
    waypoints = emptyList(),
    callback = object : SenderSDK.NavigationCallback {
        override fun onNavigationStarted() {
            Log.d(TAG, "导航已启动")
        }
        override fun onNavigationUpdate(tbtData: TBTNavigation) {
            Log.d(TAG, "导航更新: ${tbtData.roadName}")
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

---

#### stopNavigation

```kotlin
fun stopNavigation()
```

停止导航。

**示例:**
```kotlin
sdk.stopNavigation()
```

---

#### isNavigating

```kotlin
fun isNavigating(): Boolean
```

检查导航是否正在进行。

**返回:** true表示导航中，false表示未导航

**示例:**
```kotlin
if (sdk.isNavigating()) {
    Log.d(TAG, "导航正在进行")
}
```

---

#### requestScreenCapturePermission

```kotlin
fun requestScreenCapturePermission(
    activity: Activity,
    requestCode: Int
)
```

请求屏幕录制权限。

**参数:**
- `activity`: 当前Activity
- `requestCode`: 请求码

**注意:**
- 需要在Activity的onActivityResult中处理结果
- Android 5.0 (API 21) 及以上版本支持

**示例:**
```kotlin
sdk.requestScreenCapturePermission(this, REQUEST_CODE)

override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
    super.onActivityResult(requestCode, resultCode, data)
    if (requestCode == REQUEST_CODE && resultCode == RESULT_OK && data != null) {
        sdk.startScreenMirroring(resultCode, data, callback)
    }
}
```

---

#### startScreenMirroring

```kotlin
fun startScreenMirroring(
    resultCode: Int,
    data: Intent,
    callback: StreamingCallback
)
```

开始屏幕投屏。

**参数:**
- `resultCode`: 权限请求结果码
- `data`: 权限请求Intent
- `callback`: 投屏回调

**回调方法:**
- `onStreamingStarted()`: 投屏已启动
- `onStreamingStopped()`: 投屏已停止
- `onStreamingFailed(error: SDKError)`: 投屏失败
- `onDurationWarning(durationMs: Long)`: 投屏时长警告（超过2小时）

**前提条件:**
- 已连接到设备
- 已获得屏幕录制权限

**示例:**
```kotlin
sdk.startScreenMirroring(
    resultCode = resultCode,
    data = data,
    callback = object : SenderSDK.StreamingCallback {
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
            Log.w(TAG, "投屏已持续: ${durationMs}ms")
        }
    }
)
```

---

#### stopScreenMirroring

```kotlin
fun stopScreenMirroring()
```

停止屏幕投屏。

**示例:**
```kotlin
sdk.stopScreenMirroring()
```

---

#### isStreaming

```kotlin
fun isStreaming(): Boolean
```

检查投屏是否正在进行。

**返回:** true表示投屏中，false表示未投屏

**示例:**
```kotlin
if (sdk.isStreaming()) {
    Log.d(TAG, "投屏正在进行")
}
```

---

#### registerVehicleDataCallback

```kotlin
fun registerVehicleDataCallback(callback: VehicleDataCallback)
```

注册车辆数据回调。

**参数:**
- `callback`: 车辆数据回调

**回调方法:**
- `onVehicleDataReceived(data: VehicleData)`: 接收到车辆数据

**数据更新频率:** 每秒一次

**示例:**
```kotlin
sdk.registerVehicleDataCallback(object : SenderSDK.VehicleDataCallback {
    override fun onVehicleDataReceived(data: VehicleData) {
        Log.d(TAG, "车速: ${data.speed} km/h")
        Log.d(TAG, "转速: ${data.rpm} RPM")
        Log.d(TAG, "油量: ${data.fuelLevel}%")
        Log.d(TAG, "温度: ${data.temperature}°C")
    }
})
```

---

#### unregisterVehicleDataCallback

```kotlin
fun unregisterVehicleDataCallback()
```

注销车辆数据回调。

**示例:**
```kotlin
sdk.unregisterVehicleDataCallback()
```

---

#### registerErrorCallback

```kotlin
fun registerErrorCallback(callback: ErrorCallback)
```

注册全局错误回调。

**参数:**
- `callback`: 错误回调

**回调方法:**
- `onError(error: SDKError)`: 发生错误

**示例:**
```kotlin
sdk.registerErrorCallback(object : SenderSDK.ErrorCallback {
    override fun onError(error: SDKError) {
        Log.e(TAG, "SDK错误: ${error.code} - ${error.message}")
    }
})
```

---

#### unregisterErrorCallback

```kotlin
fun unregisterErrorCallback()
```

注销错误回调。

**示例:**
```kotlin
sdk.unregisterErrorCallback()
```

---

#### release

```kotlin
fun release()
```

释放SDK资源。

**注意:**
- 调用后SDK实例将不可用
- 需要重新获取实例并初始化

**示例:**
```kotlin
sdk.release()
```

## Receiver SDK API

### ReceiverSDK类

主SDK类，使用单例模式。

#### getInstance

```kotlin
fun getInstance(context: Context): ReceiverSDK
```

获取SDK单例实例。

**参数:**
- `context`: Android Context

**返回:** ReceiverSDK实例

**示例:**
```kotlin
val sdk = ReceiverSDK.getInstance(context)
```

---

#### initialize

```kotlin
fun initialize(callback: InitializationCallback)
```

初始化SDK。

**参数:**
- `callback`: 初始化回调

**回调方法:**
- `onInitialized()`: 初始化成功
- `onInitializationFailed(error: SDKError)`: 初始化失败

**示例:**
```kotlin
sdk.initialize(object : ReceiverSDK.InitializationCallback {
    override fun onInitialized() {
        Log.d(TAG, "初始化成功")
    }
    override fun onInitializationFailed(error: SDKError) {
        Log.e(TAG, "初始化失败: ${error.message}")
    }
})
```

---

#### startService

```kotlin
fun startService(callback: ServiceCallback)
```

启动SDK服务（BLE广播和TCP服务器）。

**参数:**
- `callback`: 服务回调

**回调方法:**
- `onServiceStarted()`: 服务已启动
- `onServiceStopped()`: 服务已停止
- `onServiceFailed(error: SDKError)`: 服务启动失败

**服务内容:**
- BLE GATT Server和广播
- TCP服务器（端口11113, 11111, 11114）
- 心跳检测
- 数据接收处理

**示例:**
```kotlin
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

---

#### stopService

```kotlin
fun stopService()
```

停止SDK服务。

**效果:**
- 停止BLE广播
- 关闭TCP服务器
- 断开所有连接
- 释放相关资源

**示例:**
```kotlin
sdk.stopService()
```

---

#### isServiceRunning

```kotlin
fun isServiceRunning(): Boolean
```

检查服务是否正在运行。

**返回:** true表示服务运行中，false表示服务已停止

**示例:**
```kotlin
if (sdk.isServiceRunning()) {
    Log.d(TAG, "服务正在运行")
}
```

---

#### setDeviceName

```kotlin
fun setDeviceName(name: String)
```

设置BLE广播设备名称。

**参数:**
- `name`: 设备名称（必须以"EY_"或"LQMT"开头）

**注意:**
- 必须在startService之前调用
- 名称长度限制：最多20个字符

**示例:**
```kotlin
sdk.setDeviceName("EY_MyInstrument")
sdk.startService(callback)
```

---

#### registerConnectionCallback

```kotlin
fun registerConnectionCallback(callback: ConnectionCallback)
```

注册连接回调。

**参数:**
- `callback`: 连接回调

**回调方法:**
- `onConnectionStateChanged(state: ConnectionState)`: 连接状态变化
- `onClientConnected(clientInfo: ClientInfo)`: 客户端已连接
- `onClientDisconnected()`: 客户端已断开

**示例:**
```kotlin
sdk.registerConnectionCallback(object : ReceiverSDK.ConnectionCallback {
    override fun onConnectionStateChanged(state: ConnectionState) {
        Log.d(TAG, "连接状态: $state")
    }
    override fun onClientConnected(clientInfo: ClientInfo) {
        Log.d(TAG, "客户端已连接: ${clientInfo.deviceName}")
    }
    override fun onClientDisconnected() {
        Log.d(TAG, "客户端已断开")
    }
})
```

---

#### unregisterConnectionCallback

```kotlin
fun unregisterConnectionCallback()
```

注销连接回调。

**示例:**
```kotlin
sdk.unregisterConnectionCallback()
```

---

#### isConnected

```kotlin
fun isConnected(): Boolean
```

检查是否有客户端连接。

**返回:** true表示已连接，false表示未连接

**示例:**
```kotlin
if (sdk.isConnected()) {
    Log.d(TAG, "客户端已连接")
}
```

---

#### getConnectionState

```kotlin
fun getConnectionState(): ConnectionState
```

获取当前连接状态。

**返回:** 当前连接状态

**示例:**
```kotlin
val state = sdk.getConnectionState()
```

---

#### registerStreamingCallback

```kotlin
fun registerStreamingCallback(callback: StreamingCallback)
```

注册投屏回调。

**参数:**
- `callback`: 投屏回调

**回调方法:**
- `onStreamingStarted()`: 投屏已开始
- `onStreamingStopped()`: 投屏已停止
- `onStreamingFailed(error: SDKError)`: 投屏失败
- `onFrameDecoded(frameInfo: FrameInfo)`: 帧解码成功（可选）

**示例:**
```kotlin
sdk.registerStreamingCallback(object : ReceiverSDK.StreamingCallback {
    override fun onStreamingStarted() {
        Log.d(TAG, "投屏已开始")
        showStreamingActivity()
    }
    override fun onStreamingStopped() {
        Log.d(TAG, "投屏已停止")
        hideStreamingActivity()
    }
    override fun onStreamingFailed(error: SDKError) {
        Log.e(TAG, "投屏失败: ${error.message}")
    }
    override fun onFrameDecoded(frameInfo: FrameInfo) {
        Log.d(TAG, "解码帧: ${frameInfo.frameNumber}")
    }
})
```

---

#### unregisterStreamingCallback

```kotlin
fun unregisterStreamingCallback()
```

注销投屏回调。

**示例:**
```kotlin
sdk.unregisterStreamingCallback()
```

---

#### setRenderSurface

```kotlin
fun setRenderSurface(surface: Surface?)
```

设置视频渲染Surface。

**参数:**
- `surface`: 渲染Surface，null表示清除

**注意:**
- 必须在投屏开始前设置
- Surface销毁时应设置为null

**示例:**
```kotlin
surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
    override fun surfaceCreated(holder: SurfaceHolder) {
        sdk.setRenderSurface(holder.surface)
    }
    override fun surfaceDestroyed(holder: SurfaceHolder) {
        sdk.setRenderSurface(null)
    }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
})
```

---

#### isStreaming

```kotlin
fun isStreaming(): Boolean
```

检查投屏是否正在进行。

**返回:** true表示投屏中，false表示未投屏

**示例:**
```kotlin
if (sdk.isStreaming()) {
    Log.d(TAG, "投屏正在进行")
}
```

---

#### registerNavigationCallback

```kotlin
fun registerNavigationCallback(callback: NavigationCallback)
```

注册导航数据回调。

**参数:**
- `callback`: 导航回调

**回调方法:**
- `onNavigationDataReceived(tbtData: TBTNavigation)`: 接收到导航数据

**示例:**
```kotlin
sdk.registerNavigationCallback(object : ReceiverSDK.NavigationCallback {
    override fun onNavigationDataReceived(tbtData: TBTNavigation) {
        Log.d(TAG, "导航数据: ${tbtData.roadName}")
        updateNavigationUI(tbtData)
    }
})
```

---

#### unregisterNavigationCallback

```kotlin
fun unregisterNavigationCallback()
```

注销导航回调。

**示例:**
```kotlin
sdk.unregisterNavigationCallback()
```

---

#### setVehicleDataSource

```kotlin
fun setVehicleDataSource(source: VehicleDataSource)
```

设置车辆数据源。

**参数:**
- `source`: 车辆数据源实现

**数据读取频率:** 每秒一次

**示例:**
```kotlin
class MyVehicleDataSource : VehicleDataSource {
    override fun readVehicleData(): VehicleData {
        return VehicleData(
            speed = readSpeedFromCAN(),
            rpm = readRpmFromCAN(),
            fuelLevel = readFuelLevelFromCAN(),
            temperature = readTemperatureFromCAN()
        )
    }
}

sdk.setVehicleDataSource(MyVehicleDataSource())
```

---

#### registerErrorCallback

```kotlin
fun registerErrorCallback(callback: ErrorCallback)
```

注册全局错误回调。

**参数:**
- `callback`: 错误回调

**回调方法:**
- `onError(error: SDKError)`: 发生错误

**示例:**
```kotlin
sdk.registerErrorCallback(object : ReceiverSDK.ErrorCallback {
    override fun onError(error: SDKError) {
        Log.e(TAG, "SDK错误: ${error.code} - ${error.message}")
    }
})
```

---

#### unregisterErrorCallback

```kotlin
fun unregisterErrorCallback()
```

注销错误回调。

**示例:**
```kotlin
sdk.unregisterErrorCallback()
```

---

#### release

```kotlin
fun release()
```

释放SDK资源。

**注意:**
- 调用后SDK实例将不可用
- 需要重新获取实例并初始化

**示例:**
```kotlin
sdk.release()
```
