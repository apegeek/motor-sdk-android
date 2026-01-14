# Motor SDK Android

Motor SDK Android 是一个专为摩托车智慧互联设计的软件开发工具包（SDK），实现了 Android 手机与摩托车仪表盘/车机系统之间的无缝连接和交互。

## 项目概览

本项目包含以下主要模块：

*   **Sender SDK (`sender-sdk`)**: 运行在用户 Android 手机端的 SDK。负责设备发现、建立连接、发送导航数据、屏幕投屏以及接收车辆状态信息。
*   **Receiver SDK (`receiver-sdk`)**: 运行在摩托车仪表盘/车机端的 SDK。负责广播服务、建立热点、接收数据并进行渲染（如导航画面、投屏内容）。
*   **Demo App (`demo-app`)**: 一个完整的示例应用程序，展示了如何集成 `sender-sdk` 并实现所有核心功能。

## 核心功能

1.  **多模态连接**
    *   **BLE (低功耗蓝牙)**: 用于设备发现、握手和初步配对。
    *   **Wi-Fi / 热点**: 建立高速数据传输通道。
    *   **TCP/IP**: 可靠的指令和数据传输协议。

2.  **智能导航**
    *   支持 **高德地图 (AMap)** 和 **百度地图 (Baidu Map)**。
    *   提供 TBT (Turn-by-Turn) 导航指令同步。
    *   支持实时路况、剩余距离/时间更新。

3.  **屏幕投屏 (Screen Casting)**
    *   基于 MediaProjection API 的屏幕捕获。
    *   H.264 硬件编码，低延迟传输。
    *   支持动态分辨率和码率调整。

4.  **车辆数据交互**
    *   实时读取车辆状态：车速、转速、油量、水温等。
    *   双向通信：手机可控制部分车机功能，车机可反向控制手机（如音乐、电话）。

## 项目结构

```
motor-sdk-android/
├── sender-sdk/         # 手机端 SDK 源码
│   ├── src/main/java/  # 核心逻辑 (连接管理, 导航, 投屏)
│   └── README.md       # Sender SDK 详细文档
├── receiver-sdk/       # 车机端 SDK 源码
│   └── README.md       # Receiver SDK 详细文档
├── demo-app/           # 示例应用
│   ├── src/            # 演示代码
│   └── README.md       # Demo App 使用说明
├── build.gradle.kts    # 项目级构建配置
└── settings.gradle.kts # 模块配置
```

## 快速开始

### 环境要求

*   Android Studio Ladybug | 2024.2.1 或更高版本
*   JDK 17+
*   Android SDK API 34 (compileSdk)
*   minSdk 26 (Android 8.0)

### 构建项目

1.  克隆仓库：
    ```bash
    git clone <repository-url>
    cd motor-sdk-android
    ```

2.  打开 Android Studio，选择项目根目录打开。

3.  等待 Gradle Sync 完成。

4.  运行 Demo App：
    *   连接 Android 手机。
    *   选择 `demo-app` 配置。
    *   点击 **Run** (绿色播放按钮)。

## 集成指南

### Sender SDK 集成

在你的 App 模块 `build.gradle.kts` 中添加依赖：

```kotlin
dependencies {
    implementation(project(":sender-sdk"))
    // 添加地图依赖 (高德或百度)
}
```

初始化 SDK：

```kotlin
// 在 Application 或 Activity 中
val sdk = SenderSDK.getInstance(context)
sdk.initialize(
    provider = MapProvider.AMAP, // 选择地图提供商
    apiKey = "YOUR_API_KEY"
)
```

更多详细信息请参考 [Sender SDK 文档](sender-sdk/README.md)。

## 权限说明

本项目需要以下关键权限：

*   `BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT`: 用于设备连接。
*   `ACCESS_FINE_LOCATION`: 用于 BLE 扫描和 Wi-Fi 连接。
*   `ACCESS_WIFI_STATE` / `CHANGE_WIFI_STATE`: 用于网络切换。
*   `FOREGROUND_SERVICE_MEDIA_PROJECTION`: 用于屏幕投屏。

## 许可证

[License Name] - 查看 LICENSE 文件获取详情。
