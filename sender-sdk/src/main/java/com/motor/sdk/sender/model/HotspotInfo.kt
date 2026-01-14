package com.motor.sdk.sender.model

/**
 * 热点信息模型
 * @param ssid 热点SSID
 * @param password 热点密码
 * @param isActive 是否激活
 */
data class HotspotInfo(
    val ssid: String,
    val password: String,
    val isActive: Boolean
)
