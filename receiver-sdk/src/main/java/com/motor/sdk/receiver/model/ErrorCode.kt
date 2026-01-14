package com.motor.sdk.receiver.model

/**
 * SDK错误码枚举
 * 定义所有可能的错误类型
 * 需求: 14.1, 14.2, 14.3, 14.4, 14.5, 14.6
 */
enum class ErrorCode(val code: Int, val description: String) {
    // 初始化错误 (1000-1099)
    SDK_INITIALIZATION_FAILED(1000, "SDK初始化失败"),
    SDK_NOT_INITIALIZED(1001, "SDK未初始化"),
    
    // BLE错误 (1100-1199)
    BLE_ADVERTISING_FAILED(1100, "BLE广播失败"),
    BLE_PERMISSION_DENIED(1101, "BLE权限被拒绝"),
    BLE_GATT_SERVER_FAILED(1102, "GATT服务器创建失败"),
    BLE_CHARACTERISTIC_UPDATE_FAILED(1103, "特征值更新失败"),
    BLE_NOT_SUPPORTED(1104, "设备不支持BLE"),
    BLE_ADAPTER_OFF(1105, "蓝牙适配器未开启"),
    
    // Wi-Fi错误 (1200-1299)
    WIFI_CONNECTION_TIMEOUT(1200, "Wi-Fi连接超时"),
    WIFI_CONNECTION_FAILED(1201, "Wi-Fi连接失败"),
    WIFI_PERMISSION_DENIED(1202, "Wi-Fi权限被拒绝"),
    WIFI_NOT_ENABLED(1203, "Wi-Fi未开启"),
    WIFI_INVALID_PASSWORD(1204, "Wi-Fi密码错误"),
    WIFI_GET_IP_FAILED(1205, "获取IP地址失败"),
    
    // TCP服务器错误 (1300-1399)
    TCP_SERVER_START_FAILED(1300, "TCP服务器启动失败"),
    TCP_SERVER_BIND_FAILED(1301, "TCP服务器绑定端口失败"),
    TCP_CLIENT_ACCEPT_FAILED(1302, "接受客户端连接失败"),
    TCP_SEND_FAILED(1303, "TCP发送失败"),
    TCP_RECEIVE_FAILED(1304, "TCP接收失败"),
    TCP_SERVER_STOP_FAILED(1305, "TCP服务器停止失败"),
    
    // 服务管理错误 (1400-1499)
    SERVICE_START_FAILED(1400, "服务启动失败"),
    SERVICE_STOP_FAILED(1401, "服务停止失败"),
    SERVICE_ALREADY_RUNNING(1402, "服务已在运行"),
    SERVICE_NOT_RUNNING(1403, "服务未运行"),
    CLIENT_NOT_CONNECTED(1404, "客户端未连接"),
    HEARTBEAT_TIMEOUT(1405, "心跳超时"),
    
    // 协议错误 (1500-1599)
    PROTOCOL_PARSE_ERROR(1500, "协议解析错误"),
    PROTOCOL_ENCODE_ERROR(1501, "协议编码错误"),
    PROTOCOL_INVALID_HEADER(1502, "协议头无效"),
    PROTOCOL_INVALID_LENGTH(1503, "协议长度无效"),
    PROTOCOL_BUFFER_OVERFLOW(1504, "协议缓冲区溢出"),
    JSON_PARSE_ERROR(1505, "JSON解析错误"),
    JSON_ENCODE_ERROR(1506, "JSON编码错误"),
    
    // 解码器错误 (1700-1799)
    DECODER_INITIALIZATION_FAILED(1700, "解码器初始化失败"),
    DECODER_DECODE_FAILED(1701, "解码失败"),
    DECODER_NOT_SUPPORTED(1702, "不支持的解码器"),
    DECODER_CONTINUOUS_FAILURE(1703, "解码器连续失败"),
    DECODER_SURFACE_NOT_SET(1704, "解码器Surface未设置"),
    DECODER_INIT_FAILED(1705, "解码器初始化失败"),
    DECODER_ERROR(1706, "解码错误"),
    DECODER_REINIT_FAILED(1707, "解码器重新初始化失败"),
    DECODER_CONSECUTIVE_FAILURES(1708, "解码器连续失败超过阈值"),
    
    // 视频流错误 (1800-1899)
    VIDEO_STREAM_PROCESSING_FAILED(1800, "视频流处理失败"),
    VIDEO_STREAM_NOT_STARTED(1801, "视频流未开始"),
    
    // 投屏错误 (1900-1999)
    STREAMING_FAILED(1900, "投屏失败"),
    STREAMING_NOT_STARTED(1901, "投屏未开始"),
    STREAMING_ALREADY_STARTED(1902, "投屏已开始"),
    
    // 车辆数据错误 (2100-2199)
    VEHICLE_DATA_READ_FAILED(2100, "车辆数据读取失败"),
    VEHICLE_DATA_SEND_FAILED(2101, "车辆数据发送失败"),
    VEHICLE_DATA_INVALID(2102, "车辆数据无效"),
    CAN_BUS_ERROR(2103, "CAN总线错误"),
    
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
