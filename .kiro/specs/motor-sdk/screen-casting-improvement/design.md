# Design Document

## Overview

本设计文档描述了Motor SDK投屏导航功能的UI/UX改进方案。当前SDK的投屏功能需要用户在连接成功后切换到"导航"Tab才能使用，这不够直观。改进后，用户在连接成功后可以直接在主页面（LinkFragment）看到"开始投屏导航"按钮，点击即可启动投屏，提供与竞品一致的流畅体验。

## Architecture

### 现有架构

当前SDK采用三层架构：
1. **UI层**: MainActivity + 3个Fragment（LinkFragment、NavigationFragment、SettingsFragment）
2. **业务层**: SenderSDK、ConnectionManager、StreamingSessionManager
3. **底层**: BLE、WiFi、编码器、网络传输

### 改进架构

改进方案不改变整体架构，只在UI层和业务层之间增加状态同步机制：

```
LinkFragment <---> StreamingCoordinator <---> NavigationFragment
     |                      |
     +---> SenderSDK <------+
              |
              +---> StreamingSessionManager
```

**关键改进点：**
1. LinkFragment增加投屏控制功能
2. 增加Fragment间的状态同步机制
3. StreamingCoordinator作为投屏状态的中心协调者

## Components and Interfaces

### 1. LinkFragment (改进)

**职责：**
- 显示连接状态
- 提供连接方式选择
- **新增：显示投屏控制按钮**
- **新增：显示投屏状态**

**新增UI元素：**
```kotlin
// 投屏控制按钮
private lateinit var startCastingBtn: Button

// 投屏状态指示器
private lateinit var castingStatusView: View
private lateinit var castingStatusText: TextView
```

**新增方法：**
```kotlin
// 更新投屏按钮状态
private fun updateCastingButton()

// 启动投屏
private fun startScreenCasting()

// 停止投屏
private fun stopScreenCasting()

// 处理投屏状态变化
private fun onCastingStateChanged(state: CastingState)
```

### 2. NavigationFragment (改进)

**职责：**
- 显示地图
- 处理导航功能
- **新增：监听投屏状态**
- **新增：与LinkFragment同步状态**

**新增方法：**
```kotlin
// 投屏开始回调
fun onCastingStarted()

// 投屏停止回调
fun onCastingStopped()

// 暂停地图更新
private fun pauseMapUpdates()

// 恢复地图更新
private fun resumeMapUpdates()
```

### 3. CastingStateManager (新增)

**职责：**
- 管理全局投屏状态
- 通知所有监听者状态变化
- 协调Fragment间的状态同步

**接口定义：**
```kotlin
class CastingStateManager {
    private var currentState: CastingState = CastingState.IDLE
    private val listeners = mutableListOf<CastingStateListener>()
    
    fun registerListener(listener: CastingStateListener)
    fun unregisterListener(listener: CastingStateListener)
    fun updateState(newState: CastingState)
    fun getCurrentState(): CastingState
}

interface CastingStateListener {
    fun onCastingStateChanged(state: CastingState)
}

enum class CastingState {
    IDLE,           // 未投屏
    STARTING,       // 启动中
    ACTIVE,         // 投屏中
    STOPPING,       // 停止中
    ERROR           // 错误
}
```

### 4. MainActivity (改进)

**职责：**
- 管理Fragment切换
- **新增：初始化CastingStateManager**
- **新增：在Fragment间传递CastingStateManager实例**

**新增方法：**
```kotlin
private val castingStateManager = CastingStateManager()

private fun initCastingStateManager() {
    // 初始化状态管理器
}

fun getCastingStateManager(): CastingStateManager {
    return castingStateManager
}
```

## Data Models

### CastingState

投屏状态枚举：

```kotlin
enum class CastingState {
    /** 未投屏 */
    IDLE,
    
    /** 启动中 */
    STARTING,
    
    /** 投屏中 */
    ACTIVE,
    
    /** 停止中 */
    STOPPING,
    
    /** 错误 */
    ERROR
}
```

### CastingInfo

投屏信息数据类：

```kotlin
data class CastingInfo(
    val state: CastingState,
    val startTime: Long = 0L,
    val duration: Long = 0L,
    val errorMessage: String? = null
)
```

## Correctness Properties

*A property is a characteristic or behavior that should hold true across all valid executions of a system-essentially, a formal statement about what the system should do. Properties serve as the bridge between human-readable specifications and machine-verifiable correctness guarantees.*

### Property 1: Button visibility consistency

*For any* connection state, when the device is connected, the screen casting button should be visible; when disconnected, the button should be hidden.

**Validates: Requirements 1.1, 1.2**

### Property 2: State synchronization

*For any* casting state change, all registered listeners (LinkFragment and NavigationFragment) should receive the state update notification.

**Validates: Requirements 5.1, 5.2, 5.3, 5.4**

### Property 3: Button state consistency

*For any* casting state, the button text and enabled state should correctly reflect the current casting state (e.g., "Start Screen Casting" when IDLE, "Stop Screen Casting" when ACTIVE).

**Validates: Requirements 2.4**

### Property 4: Automatic navigation switch

*For any* successful casting start operation, the UI should automatically switch to the NavigationFragment.

**Validates: Requirements 2.2**

### Property 5: Status display consistency

*For any* casting state, the status card should display the correct status text and icon that matches the current state.

**Validates: Requirements 3.1, 3.2, 3.3, 3.4**

## Error Handling

### 错误场景

1. **投屏启动失败**
   - 原因：屏幕录制权限未授予、编码器初始化失败、网络连接断开
   - 处理：显示错误提示，保持在LinkFragment，按钮恢复为"开始投屏"

2. **投屏过程中断**
   - 原因：网络断开、设备断开连接、编码器错误
   - 处理：自动停止投屏，显示错误提示，更新状态为IDLE

3. **Fragment切换时状态不一致**
   - 原因：状态更新延迟、监听器未正确注册
   - 处理：在Fragment的onResume中主动查询当前状态并更新UI

4. **重复启动投屏**
   - 原因：用户快速点击按钮、状态更新延迟
   - 处理：在启动前检查当前状态，如果已经在投屏则忽略请求

### 错误恢复策略

1. **状态不一致恢复**
   ```kotlin
   override fun onResume() {
       super.onResume()
       // 主动同步状态
       val currentState = castingStateManager.getCurrentState()
       onCastingStateChanged(currentState)
   }
   ```

2. **投屏失败后清理**
   ```kotlin
   private fun handleCastingError(error: SDKError) {
       // 停止投屏会话
       streamingCoordinator.stopStreaming()
       // 更新状态
       castingStateManager.updateState(CastingState.IDLE)
       // 显示错误
       showError(error.message)
   }
   ```

## Testing Strategy

### Unit Tests

1. **CastingStateManager测试**
   - 测试状态更新通知所有监听者
   - 测试监听者注册和注销
   - 测试并发状态更新

2. **LinkFragment测试**
   - 测试连接状态变化时按钮可见性
   - 测试投屏按钮点击处理
   - 测试状态变化时UI更新

3. **NavigationFragment测试**
   - 测试投屏开始时的响应
   - 测试投屏停止时的响应
   - 测试地图更新的暂停和恢复

### Integration Tests

1. **完整投屏流程测试**
   - 连接设备 → 点击投屏 → 验证自动切换到导航页面 → 验证投屏状态
   - 投屏中 → 切换回连接页面 → 验证状态显示正确 → 点击停止 → 验证投屏停止

2. **Fragment切换测试**
   - 投屏中切换Fragment → 验证状态保持一致
   - 在不同Fragment中启动/停止投屏 → 验证状态同步

3. **错误场景测试**
   - 投屏启动失败 → 验证错误提示和状态恢复
   - 投屏过程中断 → 验证自动清理和状态更新

### UI Tests

1. **按钮状态测试**
   - 验证未连接时按钮不可见
   - 验证连接后按钮可见且文本为"开始投屏导航"
   - 验证投屏中按钮文本为"停止投屏"

2. **状态显示测试**
   - 验证不同状态下的图标和文本
   - 验证投屏中的动画效果

## Implementation Notes

### 1. 屏幕录制权限处理

投屏需要屏幕录制权限，处理流程：

```kotlin
private fun startScreenCasting() {
    // 检查是否已有权限
    if (!hasScreenCapturePermission()) {
        // 请求权限
        requestScreenCapturePermission()
        return
    }
    
    // 启动投屏
    doStartScreenCasting()
}

override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
    super.onActivityResult(requestCode, resultCode, data)
    
    if (requestCode == REQUEST_SCREEN_CAPTURE) {
        if (resultCode == Activity.RESULT_OK && data != null) {
            // 权限授予，启动投屏
            doStartScreenCasting(resultCode, data)
        } else {
            // 权限拒绝
            showError("需要屏幕录制权限才能投屏")
        }
    }
}
```

### 2. 自动切换到导航页面

投屏启动成功后自动切换：

```kotlin
private fun doStartScreenCasting(resultCode: Int, data: Intent) {
    val sdk = SenderUI.getSDKInstance()
    
    sdk?.startScreenMirroring(resultCode, data, object : SenderSDK.StreamingCallback {
        override fun onStreamingStarted() {
            // 更新状态
            castingStateManager.updateState(CastingState.ACTIVE)
            
            // 自动切换到导航页面
            (activity as? MainActivity)?.switchToNavigationTab()
        }
        
        override fun onStreamingFailed(error: SDKError) {
            handleCastingError(error)
        }
        
        // ... 其他回调
    })
}
```

### 3. Fragment间通信

使用Activity作为中介：

```kotlin
// MainActivity
fun switchToNavigationTab() {
    bottomNav.selectedItemId = R.id.nav_navigation
}

// LinkFragment
private fun switchToNavigation() {
    (activity as? MainActivity)?.switchToNavigationTab()
}
```

### 4. 状态持久化

投屏状态不需要持久化，因为：
- 投屏会话是临时的
- App重启后投屏会自动停止
- 只需要在运行时保持状态一致

## UI/UX Design

### LinkFragment布局改进

在连接状态卡片下方添加投屏控制区域：

```xml
<!-- 投屏控制区域 -->
<androidx.cardview.widget.CardView
    android:id="@+id/casting_control_card"
    android:layout_width="0dp"
    android:layout_height="wrap_content"
    android:layout_marginTop="24dp"
    android:visibility="gone"
    app:cardCornerRadius="16dp"
    app:cardElevation="4dp">
    
    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical"
        android:padding="24dp">
        
        <!-- 投屏状态 -->
        <LinearLayout
            android:id="@+id/casting_status_container"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="horizontal"
            android:gravity="center_vertical"
            android:visibility="gone">
            
            <ImageView
                android:id="@+id/casting_status_icon"
                android:layout_width="24dp"
                android:layout_height="24dp"
                android:src="@drawable/ic_cast" />
            
            <TextView
                android:id="@+id/casting_status_text"
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:layout_marginStart="12dp"
                android:text="投屏中"
                android:textColor="#43A047"
                android:textSize="16sp"
                android:textStyle="bold" />
            
            <TextView
                android:id="@+id/casting_duration_text"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="00:00"
                android:textColor="#757575"
                android:textSize="14sp" />
        </LinearLayout>
        
        <!-- 投屏按钮 -->
        <Button
            android:id="@+id/btn_start_casting"
            android:layout_width="match_parent"
            android:layout_height="56dp"
            android:layout_marginTop="16dp"
            android:backgroundTint="#1976D2"
            android:text="开始投屏导航"
            android:textColor="@android:color/white"
            android:textSize="16sp"
            android:textStyle="bold"
            app:cornerRadius="28dp"
            app:icon="@drawable/ic_cast"
            app:iconGravity="textStart" />
    </LinearLayout>
</androidx.cardview.widget.CardView>
```

### 视觉设计

1. **投屏按钮**
   - 颜色：蓝色（#1976D2）- 主要操作色
   - 大小：56dp高度，全宽
   - 图标：投屏图标
   - 状态：
     - 未投屏：蓝色背景，文本"开始投屏导航"
     - 投屏中：红色背景（#E53935），文本"停止投屏"

2. **投屏状态指示**
   - 图标：投屏图标，投屏中时带动画
   - 文本：显示当前状态（投屏中、启动中等）
   - 时长：显示投屏持续时间（MM:SS格式）

3. **动画效果**
   - 按钮点击：涟漪效果
   - 状态切换：淡入淡出
   - 投屏图标：旋转动画（投屏中）
