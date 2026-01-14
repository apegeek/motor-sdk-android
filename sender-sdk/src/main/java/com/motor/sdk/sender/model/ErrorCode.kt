package com.motor.sdk.sender.model

/**
 * SDK错误码枚举
 * 定义所有可能的错误类型
 * 需求: 14.1, 14.2, 14.3, 14.4, 14.5, 14.6
 */
enum class ErrorCode(val code: Int, val description: String) {
    // 初始化错误 (1000-1099)
    MAP_INITIALIZATION_FAILED(1000, "地图初始化失败"),
    MAP_NOT_INITIALIZED(1001, "地图引擎未初始化"),
    SDK_NOT_INITIALIZED(1002, "SDK未初始化"),
    
    // BLE错误 (1100-1199)
    BLE_DEVICE_NOT_FOUND(1100, "未找到BLE设备"),
    BLE_PERMISSION_DENIED(1101, "BLE权限被拒绝"),
    BLE_CONNECTION_TIMEOUT(1102, "BLE连接超时"),
    BLE_CONNECTION_FAILED(1103, "BLE连接失败"),
    BLE_SCAN_FAILED(1104, "BLE扫描失败"),
    BLE_READ_FAILED(1105, "BLE读取失败"),
    BLE_WRITE_FAILED(1106, "BLE写入失败"),
    BLE_NOT_SUPPORTED(1107, "设备不支持BLE"),
    BLE_ADAPTER_OFF(1108, "蓝牙适配器未开启"),
    
    // Wi-Fi错误 (1200-1299)
    WIFI_HOTSPOT_FAILED(1200, "创建Wi-Fi热点失败"),
    WIFI_CONNECTION_TIMEOUT(1201, "Wi-Fi连接超时"),
    WIFI_CONNECTION_FAILED(1202, "Wi-Fi连接失败"),
    WIFI_PERMISSION_DENIED(1203, "Wi-Fi权限被拒绝"),
    WIFI_NOT_ENABLED(1204, "Wi-Fi未开启"),
    WIFI_INVALID_PASSWORD(1205, "Wi-Fi密码错误"),
    
    // TCP连接错误 (1300-1399)
    TCP_CONNECTION_REFUSED(1300, "TCP连接被拒绝"),
    TCP_CONNECTION_TIMEOUT(1301, "TCP连接超时"),
    TCP_CONNECTION_FAILED(1302, "TCP连接失败"),
    TCP_NETWORK_UNREACHABLE(1303, "网络不可达"),
    TCP_SEND_FAILED(1304, "TCP发送失败"),
    TCP_RECEIVE_FAILED(1305, "TCP接收失败"),
    
    // 连接管理错误 (1400-1499)
    CONNECTION_FAILED(1400, "连接失败"),
    DISCONNECTION_FAILED(1401, "断开连接失败"),
    CONNECTION_LOST(1402, "连接丢失"),
    HEARTBEAT_TIMEOUT(1403, "心跳超时"),
    DEVICE_NOT_CONNECTED(1404, "设备未连接"),
    
    // 协议错误 (1500-1599)
    PROTOCOL_PARSE_ERROR(1500, "协议解析错误"),
    PROTOCOL_ENCODE_ERROR(1501, "协议编码错误"),
    PROTOCOL_INVALID_HEADER(1502, "协议头无效"),
    PROTOCOL_INVALID_LENGTH(1503, "协议长度无效"),
    PROTOCOL_BUFFER_OVERFLOW(1504, "协议缓冲区溢出"),
    JSON_PARSE_ERROR(1505, "JSON解析错误"),
    JSON_ENCODE_ERROR(1506, "JSON编码错误"),
    
    // 编码器错误 (1600-1699)
    ENCODER_INITIALIZATION_FAILED(1600, "编码器初始化失败"),
    ENCODER_ENCODE_FAILED(1601, "编码失败"),
    ENCODER_NOT_SUPPORTED(1602, "不支持的编码器"),
    ENCODER_RESOURCE_EXHAUSTED(1603, "编码器资源耗尽"),
    
    // 解码器错误 (1700-1799)
    DECODER_INITIALIZATION_FAILED(1700, "解码器初始化失败"),
    DECODER_DECODE_FAILED(1701, "解码失败"),
    DECODER_NOT_SUPPORTED(1702, "不支持的解码器"),
    DECODER_CONTINUOUS_FAILURE(1703, "解码器连续失败"),
    
    // 屏幕录制错误 (1800-1899)
    SCREEN_CAPTURE_PERMISSION_DENIED(1800, "屏幕录制权限被拒绝"),
    SCREEN_CAPTURE_FAILED(1801, "屏幕录制失败"),
    SCREEN_CAPTURE_NOT_SUPPORTED(1802, "不支持屏幕录制"),
    
    // 投屏错误 (1900-1999)
    STREAMING_FAILED(1900, "投屏失败"),
    STREAMING_NOT_STARTED(1901, "投屏未开始"),
    STREAMING_ALREADY_STARTED(1902, "投屏已开始"),
    
    // 导航错误 (2000-2099)
    NAVIGATION_FAILED(2000, "导航失败"),
    NAVIGATION_ROUTE_PLANNING_FAILED(2001, "路线规划失败"),
    NAVIGATION_NOT_STARTED(2002, "导航未开始"),
    NAVIGATION_ALREADY_STARTED(2003, "导航已开始"),
    
    // 车辆数据错误 (2100-2199)
    VEHICLE_DATA_READ_FAILED(2100, "车辆数据读取失败"),
    VEHICLE_DATA_INVALID(2101, "车辆数据无效"),
    
    // 安全错误 (2200-2299)
    ENCRYPTION_FAILED(2200, "加密失败"),
    DECRYPTION_FAILED(2201, "解密失败"),
    AUTHENTICATION_FAILED(2202, "认证失败"),
    INVALID_MAC_ADDRESS(2203, "无效的MAC地址"),
    INVALID_KEY(2204, "无效的密钥"),
    
    // 资源错误 (2300-2399)
    RELEASE_FAILED(2300, "资源释放失败"),
    MEMORY_EXHAUSTED(2301, "内存耗尽"),
    
    // 通用错误 (9000-9999)
    UNKNOWN_ERROR(9000, "未知错误"),
    OPERATION_TIMEOUT(9001, "操作超时"),
    INVALID_PARAMETER(9002, "无效参数"),
    OPERATION_NOT_SUPPORTED(9003, "不支持的操作"),
    INTERNAL_ERROR(9004, "内部错误");
    
    companion object {
        /**
         * 根据错误码获取ErrorCode枚举
         */
        fun fromCode(code: Int): ErrorCode {
            return values().find { it.code == code } ?: UNKNOWN_ERROR
        }
    }
}
