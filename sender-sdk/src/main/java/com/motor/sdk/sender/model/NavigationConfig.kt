package com.motor.sdk.sender.model

/**
 * 导航配置
 * @param mode 导航模式（汽车、摩托车、骑行等）
 * @param startPoint 起点（可选，null表示当前位置）
 * @param endPoint 终点
 * @param waypoints 途经点（可选）
 * @param isDebugMode 是否开启调试模式
 */
data class NavigationConfig(
    val mode: NavigationMode = NavigationMode.MOTORCYCLE,
    val startPoint: Location? = null,
    val endPoint: Location? = null,
    val waypoints: List<Location> = emptyList(),
    val routeIndex: Int = 0,
    val avoidHighway: Boolean = false,
    val isDebugMode: Boolean = false
)
