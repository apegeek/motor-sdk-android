package com.motor.sdk.sender.map

import android.content.Context
import com.motor.sdk.sender.model.MapProvider

/**
 * 地图引擎工厂
 * 根据地图提供商创建对应的地图引擎实例
 */
object MapEngineFactory {
    
    /**
     * 创建地图引擎
     * 
     * @param context 上下文
     * @param provider 地图提供商
     * @return 地图引擎实例
     */
    fun createMapEngine(context: Context, provider: MapProvider): MapEngine {
        return when (provider) {
            MapProvider.AMAP -> AmapEngine()
            MapProvider.BAIDU -> BaiduMapEngine()
        }
    }
    
    /**
     * 检查地图提供商是否可用
     * 
     * @param context 上下文
     * @param provider 地图提供商
     * @return 是否可用
     */
    fun isProviderAvailable(context: Context, provider: MapProvider): Boolean {
        return try {
            when (provider) {
                MapProvider.AMAP -> {
                    // 检查高德地图SDK是否存在
                    Class.forName("com.amap.api.maps.AMap")
                    true
                }
                MapProvider.BAIDU -> {
                    // 检查百度地图SDK是否存在
                    Class.forName("com.baidu.mapapi.map.MapView")
                    true
                }
            }
        } catch (e: ClassNotFoundException) {
            false
        }
    }
}
