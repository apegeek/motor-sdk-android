package com.motor.sdk.sender.map

import android.content.Context
import com.motor.sdk.sender.model.Location
import com.motor.sdk.sender.model.MapProvider
import com.motor.sdk.sender.model.NavigationConfig
import com.motor.sdk.sender.model.TBTNavigation

/**
 * 地图引擎接口
 * 定义地图和导航功能的统一接口
 */
interface MapEngine {
    
    /**
     * 初始化地图引擎
     */
    fun initialize(context: Context, apiKey: String): Boolean
    
    /**
     * 开始导航
     */
    fun startNavigation(
        start: Location,
        end: Location,
        waypoints: List<Location> = emptyList()
    ): Boolean

    /**
     * 开始导航（高级配置）
     */
    fun startNavigation(config: NavigationConfig): Boolean
    
    /**
     * 停止导航
     */
    fun stopNavigation()
    
    /**
     * 设置导航回调
     */
    fun setNavigationCallback(callback: NavigationCallback)
    
    /**
     * 检查地图SDK是否可用
     */
    fun isAvailable(): Boolean
    
    /**
     * 获取地图提供商
     */
    fun getProvider(): MapProvider
    
    /**
     * 释放资源
     */
    fun release()
}

/**
 * 导航回调接口
 */
interface NavigationCallback {
    /**
     * 导航信息更新
     */
    fun onNavigationUpdate(tbtData: TBTNavigation)
    
    /**
     * 导航错误
     */
    fun onNavigationError(error: NavigationError)
    
    /**
     * 到达目的地
     */
    fun onArrived()
    
    /**
     * 路线规划完成
     * @param routePoints 路线坐标点列表
     */
    fun onRouteCalculated(routePoints: List<Location>)
}

/**
 * 导航错误类型
 */
enum class NavigationError {
    INIT_FAILED,
    ROUTE_PLANNING_FAILED,
    SDK_NOT_AVAILABLE,
    INVALID_LOCATION,
    NETWORK_ERROR
}


