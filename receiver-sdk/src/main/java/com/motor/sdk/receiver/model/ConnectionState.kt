package com.motor.sdk.receiver.model

/**
 * 连接状态枚举
 */
enum class ConnectionState {
    /** 未连接 */
    DISCONNECTED,
    
    /** BLE广播中 */
    BLE_ADVERTISING,
    
    /** BLE已连接 */
    BLE_CONNECTED,
    
    /** Wi-Fi连接中 */
    WIFI_CONNECTING,
    
    /** Wi-Fi已连接 */
    WIFI_CONNECTED,
    
    /** TCP服务启动中 */
    TCP_STARTING,
    
    /** TCP服务已启动 */
    TCP_STARTED,
    
    /** 客户端已连接 */
    CLIENT_CONNECTED,
    
    /** 接收投屏中 */
    RECEIVING_STREAM
}
