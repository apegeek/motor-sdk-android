# Motor SDK 常见问题解答 (FAQ)

本文档收集了Motor SDK使用过程中的常见问题和解决方案。

## 目录

- [通用问题](#通用问题)
- [Sender SDK问题](#sender-sdk问题)
- [Receiver SDK问题](#receiver-sdk问题)
- [连接问题](#连接问题)
- [投屏问题](#投屏问题)
- [导航问题](#导航问题)
- [性能问题](#性能问题)
- [开发调试](#开发调试)

## 通用问题

### Q: SDK支持哪些Android版本？

**A:** 
- **最低版本**: Android 8.0 (API 26)
- **推荐版本**: Android 10.0 (API 29) 及以上
- **最佳体验**: Android 11.0 (API 30) 及以上

某些功能在不同版本上的支持情况:
- 屏幕录制: Android 5.0+ (API 21+)
- BLE外设模式: Android 5.0+ (API 21+)
- 硬件编解码: 取决于设备硬件

---

### Q: SDK需要哪些权限？

**A:** 

**Sender SDK (手机端):**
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

**Receiver SDK (仪表端):**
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

---

### Q: SDK是否支持iOS？

**A:** 当前版本仅支持Android平台。iOS版本的Sender SDK正在开发中。

---

### Q: SDK是否开源？

**A:** SDK以AAR库的形式提供，源代码根据许可协议提供。

---

### Q: 如何获取技术支持？

**A:** 
1. 查看本文档和API参考文档
2. 查看Demo App示例代码
3. 提交Issue到项目仓库
4. 联系技术支持团队

---

## Sender SDK问题

### Q: 扫描不到设备？

**A:** 请按以下步骤排查:

1. **检查权限**
   ```kotlin
   // Android 12+ (API 31+)
   if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
       checkPermission(Manifest.permission.BLUETOOTH_SCAN)
       checkPermission(Manifest.permission.BLUETOOTH_CONNECT)
   }
   // 所有版本都需要位置权限
   checkPermission(Manifest.permission.ACCESS_FINE_LOCATION)
   ```

2. **检查蓝牙状态**
   ```kotlin
   val bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
   if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
       // 蓝牙未开启
   }
   ```

3. **检查位置服务**
   - Android要求BLE扫描必须开启位置服务
   - 在设置中开启位置服务

4. **检查设备名称**
   - 仪表设备名称必须以"EY_"或"LQMT"开头
   - 设备必须包含Service UUID 0xAAA0

5. **检查扫描时间**
   - BLE扫描需要一定时间
   - 建议扫描至少5-10秒

---

### Q: 连接失败，错误码CONNECTION_FAILED？

**A:** 可能的原因和解决方案:

1. **Wi-Fi热点创建失败**
   - 检查是否有其他应用占用热点
   - 某些设备不支持编程方式创建热点
   - 尝试手动创建热点

2. **网络连接问题**
   - 检查网络权限
   - 检查防火墙设置
   - 确保TCP端口未被占用

3. **仪表端未启动服务**
   - 确认仪表端SDK服务已启动
   - 检查仪表端日志

4. **超时**
   - 网络环境较差时可能超时
   - SDK会自动重试3次
   - 可以手动重试连接

---

### Q: 投屏没有画面或画面黑屏？

**A:** 排查步骤:

1. **检查权限**
   ```kotlin
   // 确保已获得屏幕录制权限
   sdk.requestScreenCapturePermission(activity, REQUEST_CODE)
   ```

2. **检查连接状态**
   ```kotlin
   if (!sdk.isConnected()) {
       // 必须先连接设备
   }
   ```

3. **检查编码器**
   - 查看日志中的编码器错误
   - 某些设备不支持H.264硬件编码
   - SDK会自动尝试软件编码

4. **检查网络**
   - 确保TCP连接正常
   - 检查网络带宽
   - 查看是否有丢包

5. **重启投屏**
   ```kotlin
   sdk.stopScreenMirroring()
   // 等待1-2秒
   sdk.startScreenMirroring(resultCode, data, callback)
   ```

---

### Q: 收不到车辆数据？

**A:** 检查以下几点:

1. **确认已注册回调**
   ```kotlin
   sdk.registerVehicleDataCallback(callback)
   ```

2. **确认已连接**
   ```kotlin
   if (!sdk.isConnected()) {
       // 必须先连接设备
   }
   ```

3. **确认仪表端正在发送**
   - 检查仪表端是否设置了车辆数据源
   - 查看仪表端日志

4. **检查网络连接**
   - 车辆数据通过TCP端口11113传输
   - 确保TCP连接正常

---

### Q: 导航无法启动？

**A:** 可能的原因:

1. **SDK未初始化**
   ```kotlin
   sdk.initialize(provider, apiKey, callback)
   ```

2. **地图API Key错误**
   - 检查API Key是否正确
   - 确认API Key对应的地图提供商

3. **未连接设备**
   - 导航需要先连接设备
   - 检查连接状态

4. **坐标无效**
   - 检查起点和终点坐标是否有效
   - 确保坐标在地图支持的范围内

5. **地图SDK问题**
   - 检查地图SDK是否正确集成
   - 查看地图SDK的错误日志

---

## Receiver SDK问题

### Q: BLE广播失败？

**A:** 排查步骤:

1. **检查权限**
   ```kotlin
   if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
       checkPermission(Manifest.permission.BLUETOOTH_ADVERTISE)
   }
   ```

2. **检查设备支持**
   - 不是所有设备都支持BLE外设模式
   - 使用以下代码检查:
   ```kotlin
   val bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
   if (!bluetoothAdapter.isMultipleAdvertisementSupported) {
       // 设备不支持BLE广播
   }
   ```

3. **检查设备名称**
   - 名称必须以"EY_"或"LQMT"开头
   - 名称长度不超过20个字符

4. **重启蓝牙**
   - 有时需要重启蓝牙才能正常广播

---

### Q: 无法接收投屏画面？

**A:** 检查以下几点:

1. **Surface未设置**
   ```kotlin
   sdk.setRenderSurface(surface)
   ```

2. **解码器初始化失败**
   - 查看日志中的解码器错误
   - 某些设备不支持H.264硬件解码
   - SDK会自动尝试软件解码

3. **TCP连接问题**
   - 确保TCP服务器已启动
   - 检查端口11111是否被占用

4. **数据接收问题**
   - 查看是否接收到视频数据
   - 检查网络连接状态

---

### Q: 车辆数据无法发送？

**A:** 排查步骤:

1. **确认已设置数据源**
   ```kotlin
   sdk.setVehicleDataSource(dataSource)
   ```

2. **检查数据源实现**
   ```kotlin
   class MyDataSource : VehicleDataSource {
       override fun readVehicleData(): VehicleData {
           // 确保返回有效数据
           return VehicleData(...)
       }
   }
   ```

3. **检查TCP连接**
   - 车辆数据通过TCP端口11113发送
   - 确保TCP连接正常

4. **检查CAN总线访问**
   - 确保有权限访问CAN总线
   - 检查CAN总线数据是否正常

---

## 连接问题

### Q: 连接过程很慢？

**A:** 连接过程包含多个步骤，每个步骤都需要时间:

1. **BLE连接**: 2-5秒
2. **Wi-Fi连接**: 5-10秒
3. **TCP连接**: 1-2秒

**总计**: 约10-20秒

**优化建议**:
- 确保蓝牙和Wi-Fi信号良好
- 减少周围的无线干扰
- 使用性能较好的设备

---

### Q: 连接频繁断开？

**A:** 可能的原因:

1. **信号不稳定**
   - 检查Wi-Fi信号强度
   - 减少设备之间的距离
   - 避免障碍物遮挡

2. **心跳超时**
   - SDK使用心跳机制保持连接
   - 超过2秒未收到心跳会断开
   - 检查网络延迟

3. **资源不足**
   - 设备内存或CPU不足
   - 关闭其他占用资源的应用

4. **网络切换**
   - 避免在连接期间切换网络
   - 保持Wi-Fi连接稳定

**解决方案**:
```kotlin
// 实现自动重连
override fun onDisconnected() {
    Handler(Looper.getMainLooper()).postDelayed({
        sdk.connect(lastDevice, callback)
    }, 3000)
}
```

---

### Q: 如何处理连接超时？

**A:** SDK内置了超时和重试机制:

- **BLE连接超时**: 10秒
- **Wi-Fi连接超时**: 30秒
- **TCP连接超时**: 10秒
- **自动重试**: 最多3次，间隔3秒

如果仍然超时:
1. 检查网络环境
2. 检查设备状态
3. 手动重试连接
4. 查看详细错误日志

---

## 投屏问题

### Q: 投屏延迟很高？

**A:** 优化建议:

1. **使用硬件编解码**
   - 确保设备支持H.264硬件编解码
   - 查看日志确认使用的编解码器类型

2. **优化网络**
   - 使用5GHz Wi-Fi频段
   - 减少网络干扰
   - 确保信号强度良好

3. **降低分辨率**
   - 当前默认1280x720
   - 可以根据需要调整

4. **关闭其他应用**
   - 减少CPU和网络占用
   - 释放更多资源给SDK

**目标延迟**: <300ms

---

### Q: 投屏画面卡顿？

**A:** 可能的原因和解决方案:

1. **编码性能不足**
   - 检查CPU使用率
   - 降低编码参数
   - 使用硬件编码器

2. **网络带宽不足**
   - 检查网络速度
   - 降低码率
   - 优化网络环境

3. **解码性能不足**
   - 检查仪表端CPU使用率
   - 使用硬件解码器
   - 降低分辨率

4. **帧率不稳定**
   - 当前默认30fps
   - 可以根据设备性能调整

---

### Q: 投屏画面模糊？

**A:** 调整编码参数:

当前默认参数:
- 分辨率: 1280x720
- 帧率: 30fps
- 码率: 2Mbps

如果画面模糊，可以:
1. 提高码率 (需要更好的网络)
2. 提高分辨率 (需要更强的性能)
3. 检查原始画面质量

---

## 导航问题

### Q: 导航数据不更新？

**A:** 检查以下几点:

1. **导航是否已启动**
   ```kotlin
   if (!sdk.isNavigating()) {
       // 导航未启动
   }
   ```

2. **TCP连接是否正常**
   - 导航数据通过TCP传输
   - 检查连接状态

3. **地图SDK是否正常**
   - 查看地图SDK日志
   - 确认导航回调被触发

4. **仪表端是否接收**
   - 检查仪表端日志
   - 确认数据解析正确

---

### Q: 如何切换地图提供商？

**A:** 在初始化时指定:

```kotlin
// 使用高德地图
sdk.initialize(
    provider = MapProvider.AMAP,
    apiKey = "your-amap-key",
    callback = callback
)

// 使用百度地图
sdk.initialize(
    provider = MapProvider.BAIDU,
    apiKey = "your-baidu-key",
    callback = callback
)
```

**注意**: 初始化后无法更改，需要重新初始化SDK。

---

## 性能问题

### Q: SDK占用内存过高？

**A:** 优化建议:

1. **及时注销回调**
   ```kotlin
   override fun onDestroy() {
       sdk.unregisterVehicleDataCallback()
       sdk.unregisterErrorCallback()
   }
   ```

2. **停止不使用的功能**
   ```kotlin
   sdk.stopNavigation()
   sdk.stopScreenMirroring()
   ```

3. **释放资源**
   ```kotlin
   sdk.disconnect()
   ```

4. **检查内存泄漏**
   - 使用LeakCanary检测
   - 确保正确管理生命周期

**正常内存占用**: <150MB

---

### Q: SDK占用CPU过高？

**A:** 优化建议:

1. **使用硬件编解码**
   - 硬件编解码CPU占用更低
   - 检查设备是否支持

2. **降低编码参数**
   - 降低分辨率
   - 降低帧率
   - 降低码率

3. **优化数据处理**
   - 减少不必要的数据拷贝
   - 使用高效的数据结构

**目标CPU占用**: <30%

---

### Q: 电池消耗过快？

**A:** 投屏功能会消耗较多电量，这是正常现象。

优化建议:
1. 降低屏幕亮度
2. 关闭不必要的功能
3. 使用充电器
4. 优化编码参数

---

## 开发调试

### Q: 如何启用调试日志？

**A:** 

```kotlin
// 在Application中
if (BuildConfig.DEBUG) {
    SDKLogger.setLogLevel(LogLevel.DEBUG)
} else {
    SDKLogger.setLogLevel(LogLevel.ERROR)
}
```

日志级别:
- `VERBOSE`: 所有日志
- `DEBUG`: 调试日志
- `INFO`: 信息日志
- `WARN`: 警告日志
- `ERROR`: 错误日志

---

### Q: 如何查看协议数据包？

**A:** 启用详细日志后，SDK会输出协议数据包的十六进制内容:

```
D/ProtocolEncoder: 发送指令包: 45 59 00 00 00 1A 7B 22 ...
D/ProtocolDecoder: 接收视频包: AA BB CC 00 00 00 10 00 ...
```

---

### Q: 如何测试SDK功能？

**A:** 

1. **使用Demo App**
   - Demo App包含所有功能的示例
   - 可以直接运行测试

2. **单元测试**
   - SDK包含完整的单元测试
   - 运行测试验证功能

3. **集成测试**
   - 在真实设备上测试
   - 测试完整的连接流程

4. **性能测试**
   - 测试延迟和帧率
   - 测试资源占用

---

### Q: 如何报告Bug？

**A:** 报告Bug时请提供:

1. **设备信息**
   - 设备型号
   - Android版本
   - SDK版本

2. **复现步骤**
   - 详细的操作步骤
   - 预期结果和实际结果

3. **日志信息**
   - 完整的错误日志
   - 相关的调试日志

4. **其他信息**
   - 截图或录屏
   - 网络环境
   - 其他相关信息

---

## 其他问题

### Q: SDK是否支持多设备连接？

**A:** 
- **Sender SDK**: 一次只能连接一个仪表设备
- **Receiver SDK**: 一次只能接受一个手机连接

如果需要切换设备，需要先断开当前连接。

---

### Q: SDK是否支持后台运行？

**A:** 
- **投屏功能**: 需要前台运行
- **导航功能**: 可以后台运行
- **数据传输**: 可以后台运行

建议使用前台服务保持连接稳定。

---

### Q: SDK是否支持横屏？

**A:** SDK支持任意屏幕方向，会自动适配。

---

### Q: 如何更新SDK版本？

**A:** 

1. 下载新版本AAR文件
2. 替换旧版本
3. 清理并重新构建项目
4. 查看更新日志了解变更
5. 测试所有功能

---

### Q: SDK是否收集用户数据？

**A:** SDK不收集任何用户数据，所有数据都在本地处理。

---

## 联系我们

如果以上FAQ没有解决您的问题，请通过以下方式联系我们:

- 提交Issue到项目仓库
- 发送邮件到技术支持
- 查看项目Wiki
- 加入开发者社区

---

**最后更新**: 2024-12-18
