package com.motor.sdk.sender.model

/**
 * 位置信息模型
 * @param latitude 纬度
 * @param longitude 经度
 * @param name 位置名称（可选）
 */
data class Location(
    val latitude: Double,
    val longitude: Double,
    val name: String? = null
)
