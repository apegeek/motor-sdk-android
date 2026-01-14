package com.motor.sdk.receiver.protocol

/**
 * 协议常量定义
 * 定义所有通信协议相关的常量，包括端口号、UUID、Header等
 */
object Protocol {
    
    // TCP/UDP 端口定义
    const val PORT_COMMAND = 11113      // 指令控制通道
    const val PORT_VIDEO = 11111        // 音视频投屏通道
    const val PORT_DVR = 11114          // 行车记录仪通道
    
    // BLE Service UUID
    const val SERVICE_UUID = "0000AAA0-0000-1000-8000-00805F9B34FB"
    
    // BLE Characteristic UUIDs
    const val CHAR_IP_ADDRESS = "0000AAA1-0000-1000-8000-00805F9B34FB"  // IP地址 (Read)
    const val CHAR_SSID = "0000AAA2-0000-1000-8000-00805F9B34FB"        // SSID (Write)
    const val CHAR_PASSWORD = "0000AAA3-0000-1000-8000-00805F9B34FB"    // 密码 (Write)
    const val CHAR_COMMAND = "0000AAA4-0000-1000-8000-00805F9B34FB"     // 连接指令 (Write)
    const val CHAR_AUTH = "0000AAA5-0000-1000-8000-00805F9B34FB"        // 鉴权信息 (Read/Write)
    
    // BLE 设备名称前缀
    val DEVICE_NAME_PREFIXES = listOf("EY_", "LQMT")
    
    // 连接指令
    const val CMD_CONNECT_HOTSPOT = "-1"
    const val CMD_DISCONNECT = "-2"
    
    // 手机类型标识
    const val PHONE_TYPE_ANDROID: Byte = 0x00
    const val PHONE_TYPE_IOS: Byte = 0x01
    
    // 指令包 Header (端口 11113)
    val COMMAND_HEADER = byteArrayOf(0x45, 0x59)  // "EY"
    const val COMMAND_HEADER_SIZE = 2
    const val COMMAND_LENGTH_SIZE = 4
    
    // 视频包 Sync Word (端口 11111)
    val VIDEO_SYNC_WORD = byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte())
    const val VIDEO_SYNC_WORD_SIZE = 3
    const val VIDEO_TYPE_SIZE = 1
    const val VIDEO_RESERVED_SIZE = 4
    const val VIDEO_LENGTH_SIZE = 4
    const val VIDEO_BODY_TIMESTAMP_SIZE = 4
    const val VIDEO_HEADER_SIZE = VIDEO_SYNC_WORD_SIZE + VIDEO_TYPE_SIZE +
                                   VIDEO_RESERVED_SIZE + VIDEO_LENGTH_SIZE  // 12 bytes
    
    // 视频包类型
    const val VIDEO_TYPE_DATA: Byte = 0x00
    const val VIDEO_TYPE_START_MIRROR: Byte = 0x04
    const val VIDEO_TYPE_STOP_MIRROR: Byte = 0x05
    
    // 心跳包 Header
    val HEARTBEAT_SYNC_WORD = byteArrayOf(0xAF.toByte(), 0xBB.toByte(), 0xCC.toByte())
    const val HEARTBEAT_FUNC_CODE: Byte = 0x0F
    val HEARTBEAT_RESERVED = byteArrayOf(0x00, 0x00, 0x00, 0x00)
    const val HEARTBEAT_HEADER_SIZE = 12  // 3 + 1 + 4 + 4
    
    // 心跳JSON内容
    const val HEARTBEAT_JSON_MAP = """{"EYLINKheart":"Mapheart"}"""
    const val HEARTBEAT_JSON_GPS = """{"EYLINKheart":"GPSheart"}"""
    
    // 心跳间隔
    const val HEARTBEAT_INTERVAL_MS = 500L
    const val HEARTBEAT_TIMEOUT_MS = 2000L
    
    // 连接重试
    const val CONNECTION_RETRY_MAX = 3
    const val CONNECTION_RETRY_DELAY_MS = 3000L
    
    // 车辆数据发送间隔
    const val VEHICLE_DATA_INTERVAL_MS = 1000L
    
    // 数据包最大长度（防止缓冲区溢出）
    const val MAX_PACKET_SIZE = 10 * 1024 * 1024  // 10MB
    
    // 视频编解码参数
    const val VIDEO_WIDTH = 1280
    const val VIDEO_HEIGHT = 720
    const val VIDEO_FPS = 30
    const val VIDEO_BITRATE = 2_000_000  // 2 Mbps
    const val VIDEO_MIME_TYPE = "video/avc"  // H.264
    
    // 解码错误阈值
    const val DECODE_ERROR_THRESHOLD = 5
}
