package com.motor.sdk.sender.model

/**
 * TBT（Turn-by-Turn）导航数据
 */
data class TBTNavigation(
    val roadName: String,        // 当前路名
    val distance: Int,           // 剩余距离（米）
    val turnIcon: Int,           // 转向图标ID
    val nextRoadName: String     // 下一路段名称
)
