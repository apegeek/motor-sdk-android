package com.motor.sdk.sender.model

/**
 * 连接状态枚举
 */
enum class ConnectionState {
    /** 未连接 */
    DISCONNECTED,
    
    /** BLE扫描中 */
    BLE_SCANNING,
    
    /** BLE已连接 */
    BLE_CONNECTED,
    
    /** Wi-Fi连接中 */
    WIFI_CONNECTING,
    
    /** Wi-Fi已连接 */
    WIFI_CONNECTED,
    
    /** TCP连接中 */
    TCP_CONNECTING,
    
    /** TCP已连接 */
    TCP_CONNECTED,
    
    /** 投屏中 */
    STREAMING
}
