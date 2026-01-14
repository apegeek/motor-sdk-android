# Motor SDK 快速开始指南

本指南帮助您在5分钟内快速集成Motor SDK并运行第一个示例。

## 前提条件

- Android Studio Arctic Fox (2020.3.1) 或更高版本
- Android SDK API 26 或更高版本
- Kotlin 1.8.0 或更高版本
- Gradle 7.0 或更高版本

## 步骤1: 下载SDK (1分钟)

从发布页面下载最新版本的SDK:

- `sender-sdk-1.0.0.aar` - 手机端SDK
- `receiver-sdk-1.0.0.aar` - 仪表端SDK
- `demo-app-1.0.0.apk` - 演示应用

## 步骤2: 集成Sender SDK (2分钟)

### 2.1 添加AAR文件

1. 在Android Studio中打开您的项目
2. 将`sender-sdk-1.0.0.aar`复制到`app/libs/`目录
3. 在`app/build.gradle.kts`中添加依赖:

```kotlin
dependencies {
    implementation(files("libs/sender-sdk-1.0.0.aar"))
    
    // 必需依赖
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("com.google.code.gson:gson:2.10.1")
    
    // 地图SDK（选择一个）
    implementation("com.amap.api:map2d:latest.version")
    implementation("com.amap.api:navi-3dmap:latest.version")
}
```

### 2.2 添加权限

在`AndroidManifest.xml`中添加:

```xml
<uses-permission android:name="android.permission.BLUETOOTH" />
<uses-permission android:name="android.permission.BLUETOOTH_ADMIN" />
<uses-permission android:name="android.permission.BLUETOOTH_SCAN" />
<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
<uses-permission android:name="android.permission.CHANGE_WIFI_STATE" />
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION" />
```

## 步骤3: 编写第一个示例 (2分钟)

### 3.1 初始化SDK

```kotlin
class MainActivity : AppCompatActivity() {
    
    private lateinit var sdk: SenderSDK
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        
        // 获取SDK实例
        sdk = SenderSDK.getInstance(this)
        
        // 初始化SDK
        sdk.initialize(
            provider = MapProvider.AMAP,
            apiKey = "your-amap-api-key",
            callback = object : SenderSDK.InitializationCallback {
                override fun onInitialized() {
                    Log.d(TAG, "SDK初始化成功")
                    Toast.makeText(this@MainActivity, "SDK初始化成功", Toast.LENGTH_SHORT).show()
                }
                
                override fun onInitializationFailed(error: SDKError) {
                    Log.e(TAG, "SDK初始化失败: ${error.message}")
                    Toast.makeText(this@MainActivity, "SDK初始化失败", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
    
    companion object {
        private const val TAG = "MainActivity"
    }
}
```

### 3.2 扫描和连接设备

```kotlin
// 扫描设备
private fun startScan() {
    sdk.startScan(object : SenderSDK.DeviceScanCallback {
        override fun onDeviceFound(device: BluetoothDevice, rssi: Int) {
            Log.d(TAG, "发现设备: ${device.name}")
            // 添加到设备列表
            deviceList.add(device)
            adapter.notifyDataSetChanged()
        }
        
        override fun onScanFailed(error: SDKError) {
            Log.e(TAG, "扫描失败: ${error.message}")
        }
    })
}

// 连接设备
private fun connectDevice(device: BluetoothDevice) {
    sdk.connect(device, object : SenderSDK.ConnectionCallback {
        override fun onConnectionStateChanged(state: ConnectionState) {
            Log.d(TAG, "连接状态: $state")
            runOnUiThread {
                textViewStatus.text = "状态: $state"
            }
        }
        
        override fun onConnected() {
            Log.d(TAG, "连接成功")
            runOnUiThread {
                Toast.makeText(this@MainActivity, "连接成功", Toast.LENGTH_SHORT).show()
                buttonStartStreaming.isEnabled = true
            }
        }
        
        override fun onDisconnected() {
            Log.d(TAG, "连接断开")
        }
        
        override fun onConnectionFailed(error: SDKError) {
            Log.e(TAG, "连接失败: ${error.message}")
        }
    })
}
```

### 3.3 开始投屏

```kotlin
// 请求屏幕录制权限
private val screenCaptureRequest = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
) { result ->
    if (result.resultCode == RESULT_OK && result.data != null) {
        startStreaming(result.resultCode, result.data!!)
    }
}

private fun requestScreenCapture() {
    sdk.requestScreenCapturePermission(this, REQUEST_CODE_SCREEN_CAPTURE)
}

override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
    super.onActivityResult(requestCode, resultCode, data)
    if (requestCode == REQUEST_CODE_SCREEN_CAPTURE && resultCode == RESULT_OK && data != null) {
        startStreaming(resultCode, data)
    }
}

private fun startStreaming(resultCode: Int, data: Intent) {
    sdk.startScreenMirroring(
        resultCode = resultCode,
        data = data,
        callback = object : SenderSDK.StreamingCallback {
            override fun onStreamingStarted() {
                Log.d(TAG, "投屏已启动")
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "投屏已启动", Toast.LENGTH_SHORT).show()
                    buttonStopStreaming.isEnabled = true
                }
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
}

companion object {
    private const val REQUEST_CODE_SCREEN_CAPTURE = 1001
}
```

## 步骤4: 运行示例 (1分钟)

1. 连接Android手机到电脑
2. 点击Android Studio的"Run"按钮
3. 等待应用安装并启动
4. 授予必要的权限
5. 点击"初始化SDK"按钮
6. 点击"扫描设备"按钮
7. 选择设备并点击"连接"
8. 连接成功后点击"开始投屏"

## 完整示例代码

完整的示例代码请参考:
- [Demo App源码](demo-app/src/main/java/com/motor/sdk/demo/MainActivity.kt)
- [集成指南](demo-app/INTEGRATION_GUIDE.md)

## 常见问题

### Q: 扫描不到设备？
A: 
1. 确保已授予蓝牙和位置权限
2. 确保设备蓝牙已开启
3. 确保仪表设备已开启并处于可发现状态

### Q: 连接失败？
A:
1. 检查Wi-Fi权限
2. 确保手机支持创建热点
3. 查看错误日志

### Q: 投屏没有画面？
A:
1. 确保已授予屏幕录制权限
2. 确保设备支持MediaProjection
3. 检查TCP连接状态

## 下一步

- 阅读[完整API文档](docs/API_REFERENCE.md)
- 查看[常见问题](docs/FAQ.md)
- 探索[Demo App](demo-app/)的完整功能
- 集成导航功能
- 接收车辆数据

## 获取帮助

- 查看[Sender SDK README](sender-sdk/README.md)
- 查看[Receiver SDK README](receiver-sdk/README.md)
- 提交Issue到项目仓库
- 联系技术支持

## 许可证

[许可证信息]

---

**祝您使用愉快！**
