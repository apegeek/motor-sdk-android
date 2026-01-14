package com.motor.sdk.receiver.model

/**
 * 车辆数据模型
 * @param speed 车速 (km/h)
 * @param rpm 转速 (转/分钟)
 * @param fuelLevel 油量百分比 (0-100)
 * @param temperature 温度 (摄氏度)
 */
data class VehicleData(
    val speed: Float,
    val rpm: Int,
    val fuelLevel: Float,
    val temperature: Float
)
