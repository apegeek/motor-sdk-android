package com.motor.sdk.receiver.model

/**
 * 指令数据模型
 */
sealed class Command {
    
    /**
     * TBT导航指令
     * @param roadName 当前道路名称
     * @param distance 剩余距离（米）
     * @param turnIcon 转向图标ID
     * @param nextRoadName 下一条道路名称
     */
    data class TBTNavigation(
        val roadName: String,
        val distance: Int,
        val turnIcon: Int,
        val nextRoadName: String
    ) : Command()
    
    /**
     * 车辆数据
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
    ) : Command()
    
    /**
     * 心跳数据
     * @param type 心跳类型 ("Mapheart" 或 "GPSheart")
     */
    data class Heartbeat(
        val type: String
    ) : Command()
}
