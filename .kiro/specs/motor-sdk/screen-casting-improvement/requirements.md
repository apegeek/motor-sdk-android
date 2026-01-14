# Requirements Document

## Introduction

本需求文档定义了Motor SDK投屏导航功能的改进方案。当前SDK在设备连接成功后，用户需要切换到"导航"Tab才能使用投屏功能，这不如竞品直观。我们需要改进UI交互流程，让用户在连接成功后可以直接在主页面启动投屏导航。

## Glossary

- **SDK**: Software Development Kit，软件开发工具包
- **LinkFragment**: 连接页面Fragment，负责设备连接功能
- **NavigationFragment**: 导航页面Fragment，负责地图和导航功能
- **投屏导航**: 将手机端的导航画面实时传输到车机端显示的功能
- **ConnectionManager**: 连接管理器，负责管理设备连接状态
- **StreamingSessionManager**: 投屏会话管理器，负责管理投屏会话

## Requirements

### Requirement 1

**User Story:** 作为SDK用户，我希望在设备连接成功后能够直接在主页面看到投屏按钮，这样我可以快速启动投屏导航功能。

#### Acceptance Criteria

1. WHEN the device connection is established THEN the LinkFragment SHALL display a prominent "Start Screen Casting" button
2. WHEN the user is not connected THEN the LinkFragment SHALL hide the screen casting button and show connection options
3. WHEN the screen casting button is displayed THEN the button SHALL be visually distinct with primary color and large size
4. WHEN the connection status changes THEN the LinkFragment SHALL update the UI immediately to reflect the new state

### Requirement 2

**User Story:** 作为SDK用户，我希望点击投屏按钮后能够立即启动投屏导航，这样我可以快速开始使用导航功能。

#### Acceptance Criteria

1. WHEN the user clicks the screen casting button THEN the system SHALL start the streaming session
2. WHEN the streaming session starts THEN the system SHALL switch to the NavigationFragment automatically
3. WHEN the streaming session fails to start THEN the system SHALL display an error message and remain on the LinkFragment
4. WHEN the streaming session is active THEN the screen casting button SHALL change to "Stop Screen Casting"

### Requirement 3

**User Story:** 作为SDK用户，我希望在投屏过程中能够看到投屏状态，这样我可以了解投屏是否正常工作。

#### Acceptance Criteria

1. WHEN the streaming session is active THEN the status card SHALL display "投屏中" status
2. WHEN the streaming session is active THEN the status icon SHALL show a casting icon with animation
3. WHEN the streaming session encounters errors THEN the status card SHALL display error information
4. WHEN the user stops screen casting THEN the status card SHALL return to "已连接" state

### Requirement 4

**User Story:** 作为SDK用户，我希望能够方便地停止投屏，这样我可以在不需要时节省资源。

#### Acceptance Criteria

1. WHEN the streaming session is active THEN the LinkFragment SHALL display a "Stop Screen Casting" button
2. WHEN the user clicks the stop button THEN the system SHALL stop the streaming session
3. WHEN the streaming session stops THEN the system SHALL return to the connected state
4. WHEN the streaming session stops THEN the NavigationFragment SHALL pause map updates

### Requirement 5

**User Story:** 作为SDK用户，我希望投屏功能与导航Tab保持同步，这样我可以在两个页面之间切换时保持一致的状态。

#### Acceptance Criteria

1. WHEN the user starts screen casting from LinkFragment THEN the NavigationFragment SHALL be notified
2. WHEN the user switches to NavigationFragment during casting THEN the map SHALL continue to display
3. WHEN the user switches back to LinkFragment during casting THEN the casting status SHALL be correctly displayed
4. WHEN the streaming session ends THEN both fragments SHALL update their UI accordingly
