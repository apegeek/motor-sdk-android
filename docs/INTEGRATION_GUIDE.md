# Motor SDK Integration Guide

本指南基于Demo App的实现，帮助第三方开发者快速集成Motor SDK。

## 快速开始

### 1. 添加依赖

在你的应用模块的 `build.gradle.kts` 中添加:

```kotlin
dependencies {
    implementation(project(":sender-sdk"))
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
            // SDK初始化成功
        }
        
        override fun onInitializationFailed(error: SDKError) {
            // 处理初始化失败
        }
    }
)
```

## 核心功能集成

### 设备扫描和连接

#### 1. 扫描设备

```kotlin
sdk.startScan(object : SenderSDK.DeviceScanCallback {
    override fun onDeviceFound(device: BluetoothDevice, rssi: Int) {
        // 发现设备，添加到列表
        Log.d(TAG, "Found device: ${device.name} (${device.address})")
    }
    
    override fun onScanFailed(error: SDKError) {
        // 扫描失败
        Log.e(TAG, "Scan failed: ${error.message}")
    }
})
```

#### 2. 停止扫描

```kotlin
sdk.stopScan()
```

#### 3. 连接设备

```kotlin
sdk.connect(device, object : SenderSDK.ConnectionCallback {
    override fun onConnectionStateChanged(state: ConnectionState) {
        // 连接状态变化
        when (state) {
            ConnectionState.BLE_CONNECTED -> Log.d(TAG, "BLE connected")
            ConnectionState.WIFI_CONNECTED -> Log.d(TAG, "WiFi connected")
            ConnectionState.TCP_CONNECTED -> Log.d(TAG, "TCP connected")
            else -> {}
        }
    }
    
    override fun onConnected() {
        // 连接成功，可以开始使用其他功能
        Log.d(TAG, "Connected successfully")
    }
    
    override fun onDisconnected() {
        // 连接断开
        Log.d(TAG, "Disconnected")
    }
    
    override fun onConnectionFailed(error: SDKError) {
        // 连接失败
        Log.e(TAG, "Connection failed: ${error.message}")
    }
})
```

#### 4. 断开连接

```kotlin
sdk.disconnect()
```

### 导航功能

#### 1. 启动导航

```kotlin
val start = Location(39.9042, 116.4074, "北京天安门")
val end = Location(31.2304, 121.4737, "上海外滩")

sdk.startNavigation(
    start = start,
    end = end,
    waypoints = emptyList(),  // 可选的途经点
    callback = object : SenderSDK.NavigationCallback {
        override fun onNavigationStarted() {
            Log.d(TAG, "Navigation started")
        }
        
        override fun onNavigationUpdate(tbtData: TBTNavigation) {
            // 接收TBT导航数据
            Log.d(TAG, "Road: ${tbtData.roadName}, Distance: ${tbtData.distance}m")
        }
        
        override fun onNavigationEnded() {
            Log.d(TAG, "Navigation ended")
        }
        
        override fun onNavigationFailed(error: SDKError) {
            Log.e(TAG, "Navigation failed: ${error.message}")
        }
    }
)
```

#### 2. 停止导航

```kotlin
sdk.stopNavigation()
```

### 屏幕投屏

#### 1. 请求屏幕录制权限

```kotlin
// 在Activity中
private val screenCaptureRequest = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
) { result ->
    if (result.resultCode == RESULT_OK && result.data != null) {
        sdk.startScreenMirroring(result.resultCode, result.data!!, streamingCallback)
    }
}

// 请求权限
sdk.requestScreenCapturePermission(activity, REQUEST_CODE)
```

#### 2. 开始投屏

```kotlin
val streamingCallback = object : SenderSDK.StreamingCallback {
    override fun onStreamingStarted() {
        Log.d(TAG, "Streaming started")
    }
    
    override fun onStreamingStopped() {
        Log.d(TAG, "Streaming stopped")
    }
    
    override fun onStreamingFailed(error: SDKError) {
        Log.e(TAG, "Streaming failed: ${error.message}")
    }
    
    override fun onDurationWarning(durationMs: Long) {
        // 投屏超过2小时警告
        Log.w(TAG, "Streaming duration: ${durationMs}ms")
    }
}

// 在权限回调中调用
sdk.startScreenMirroring(resultCode, data, streamingCallback)
```

#### 3. 停止投屏

```kotlin
sdk.stopScreenMirroring()
```

### 车辆数据接收

#### 1. 注册回调

```kotlin
sdk.registerVehicleDataCallback(object : SenderSDK.VehicleDataCallback {
    override fun onVehicleDataReceived(data: VehicleData) {
        // 接收车辆数据
        Log.d(TAG, "Speed: ${data.speed} km/h")
        Log.d(TAG, "RPM: ${data.rpm}")
        Log.d(TAG, "Fuel: ${data.fuelLevel}%")
        Log.d(TAG, "Temperature: ${data.temperature}°C")
        
        // 更新UI
        updateVehicleDataUI(data)
    }
})
```

#### 2. 注销回调

```kotlin
sdk.unregisterVehicleDataCallback()
```

### 错误处理

#### 注册全局错误回调

```kotlin
sdk.registerErrorCallback(object : SenderSDK.ErrorCallback {
    override fun onError(error: SDKError) {
        Log.e(TAG, "SDK Error: ${error.code} - ${error.message}")
        
        // 根据错误码处理
        when (error.code) {
            ErrorCode.BLE_DEVICE_NOT_FOUND -> {
                // 处理设备未找到
            }
            ErrorCode.CONNECTION_FAILED -> {
                // 处理连接失败
            }
            ErrorCode.STREAMING_FAILED -> {
                // 处理投屏失败
            }
            else -> {
                // 其他错误
            }
        }
    }
})
```

## 权限处理

### 运行时权限请求

```kotlin
private fun requestPermissions() {
    val permissions = mutableListOf<String>()
    
    // 蓝牙权限
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        permissions.add(Manifest.permission.BLUETOOTH_SCAN)
        permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        permissions.add(Manifest.permission.BLUETOOTH)
        permissions.add(Manifest.permission.BLUETOOTH_ADMIN)
    }
    
    // 位置权限
    permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
    
    // 请求权限
    ActivityCompat.requestPermissions(
        this,
        permissions.toTypedArray(),
        PERMISSION_REQUEST_CODE
    )
}

override fun onRequestPermissionsResult(
    requestCode: Int,
    permissions: Array<out String>,
    grantResults: IntArray
) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    
    if (requestCode == PERMISSION_REQUEST_CODE) {
        val allGranted = grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        if (allGranted) {
            // 所有权限已授予，可以使用SDK
        } else {
            // 部分权限被拒绝
        }
    }
}
```

## 生命周期管理

### Activity生命周期

```kotlin
class YourActivity : AppCompatActivity() {
    
    private lateinit var sdk: SenderSDK
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // 获取SDK实例
        sdk = SenderSDK.getInstance(this)
        
        // 注册回调
        registerCallbacks()
    }
    
    override fun onDestroy() {
        super.onDestroy()
        
        // 注销回调
        sdk.unregisterVehicleDataCallback()
        sdk.unregisterErrorCallback()
        
        // 如果需要完全释放SDK
        // sdk.release()
    }
    
    private fun registerCallbacks() {
        sdk.registerVehicleDataCallback(vehicleDataCallback)
        sdk.registerErrorCallback(errorCallback)
    }
}
```

## 最佳实践

### 1. 单例模式

SDK使用单例模式，确保在整个应用中只有一个实例:

```kotlin
val sdk = SenderSDK.getInstance(context)
```

### 2. 错误处理

始终注册错误回调以捕获所有错误:

```kotlin
sdk.registerErrorCallback(errorCallback)
```

### 3. 状态检查

在执行操作前检查SDK状态:

```kotlin
if (sdk.isConnected()) {
    // 执行需要连接的操作
    sdk.startNavigation(...)
}

if (sdk.isStreaming()) {
    // 投屏正在进行
}
```

### 4. 资源释放

在不需要SDK时释放资源:

```kotlin
override fun onDestroy() {
    super.onDestroy()
    sdk.disconnect()
    sdk.unregisterVehicleDataCallback()
    sdk.unregisterErrorCallback()
}
```

### 5. UI线程更新

SDK回调可能在后台线程执行，更新UI时使用:

```kotlin
override fun onVehicleDataReceived(data: VehicleData) {
    runOnUiThread {
        // 更新UI
        textViewSpeed.text = data.speed.toString()
    }
}
```

## 常见问题

### Q: 扫描不到设备？
A: 
1. 检查蓝牙权限是否已授予
2. 检查位置权限是否已授予 (Android要求)
3. 确保设备蓝牙已开启
4. 确保仪表设备已开启并处于可发现状态

### Q: 连接失败？
A:
1. 检查Wi-Fi权限是否已授予
2. 确保手机支持创建热点
3. 检查网络连接
4. 查看错误日志获取详细信息

### Q: 投屏没有画面？
A:
1. 确保已授予屏幕录制权限
2. 检查设备是否支持MediaProjection
3. 确保TCP连接已建立
4. 查看日志中的错误信息

### Q: 收不到车辆数据？
A:
1. 确保已注册车辆数据回调
2. 确保TCP连接已建立
3. 确保仪表端正在发送数据

## 示例代码

完整的示例代码请参考Demo App的实现:
- `MainActivity.kt`: 主Activity实现
- `DeviceAdapter.kt`: 设备列表适配器
- 布局文件: `res/layout/`

## 技术支持

如有问题，请参考:
1. Demo App源代码
2. SDK API文档
3. 需求文档和设计文档
