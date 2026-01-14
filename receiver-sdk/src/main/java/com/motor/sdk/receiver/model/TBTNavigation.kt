package com.motor.sdk.receiver.model

/**
 * TBT导航数据模型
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
)
