package com.motor.sdk.sender.map

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.motor.sdk.sender.model.Location
import com.motor.sdk.sender.model.MapProvider
import com.motor.sdk.sender.model.NavigationConfig
import com.motor.sdk.sender.model.NavigationMode
import com.motor.sdk.sender.model.TBTNavigation
import org.json.JSONObject
import com.amap.api.navi.AMapNavi
import com.amap.api.navi.AMapNaviListener
import com.amap.api.navi.model.NaviInfo
import com.amap.api.navi.model.NaviLatLng
import com.amap.api.services.route.RouteSearch
import com.amap.api.services.route.DriveRouteResult
import com.amap.api.services.core.LatLonPoint
import com.amap.api.services.core.AMapException
import com.amap.api.location.AMapLocationClient

/**
 * 高德地图引擎实现
 * 
 * 集成说明：
 * 1. 添加高德地图SDK依赖到build.gradle.kts:
 *    implementation("com.amap.api:navi-3dmap:latest.version")
 * 2. 在AndroidManifest.xml中配置权限和API Key
 * 3. 取消注释下方的实际SDK集成代码
 */
class AmapEngine : MapEngine {
    
    companion object {
        private const val TAG = "AmapEngine"
        private const val UPDATE_INTERVAL = 1000L // 导航更新间隔（毫秒）
    }
    
    private var context: Context? = null
    private var apiKey: String? = null
    private var callback: NavigationCallback? = null
    
    private var isInitialized = false
    private var isNavigating = false
    
    // 导航状态
    private var currentRoute: NavigationRoute? = null
    private var selectedRouteIndex: Int = 0
    private val handler = Handler(Looper.getMainLooper())
    private var navigationUpdateRunnable: Runnable? = null
    
    // 实际集成时使用的高德地图SDK对象
    private var aMapNavi: AMapNavi? = null
    private var routeSearch: RouteSearch? = null
    
    private var isDebugMode = false
    
    /**
     * 初始化地图引擎
     */
    override fun initialize(context: Context, apiKey: String): Boolean {
        this.context = context
        this.apiKey = apiKey
        
        try {
            // AMap SDK Privacy Compliance (Required)
            com.amap.api.maps.MapsInitializer.updatePrivacyShow(context, true, true)
            com.amap.api.maps.MapsInitializer.updatePrivacyAgree(context, true)
            
            AMapLocationClient.setApiKey(apiKey)
            com.amap.api.maps.MapsInitializer.setApiKey(apiKey)
            aMapNavi = AMapNavi.getInstance(context)
            aMapNavi?.addAMapNaviListener(naviListener)
            
            routeSearch = RouteSearch(context)
            routeSearch?.setRouteSearchListener(routeSearchListener)
            
            isInitialized = true
            Log.d(TAG, "Amap engine initialized with API key: ${apiKey.take(8)}...")
            return true
                
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to initialize Amap engine", e)
                callback?.onNavigationError(NavigationError.INIT_FAILED)
                return false
            }
        }
    
    /**
     * 开始导航
     */
    override fun startNavigation(
        start: Location,
        end: Location,
        waypoints: List<Location>
    ): Boolean {
        val config = NavigationConfig(
            mode = NavigationMode.CAR,
            startPoint = start,
            endPoint = end,
            waypoints = waypoints
        )
        return startNavigation(config)
    }

    /**
     * 开始导航（高级配置）
     */
    override fun startNavigation(config: NavigationConfig): Boolean {
        if (!isInitialized) {
            Log.e(TAG, "Engine not initialized")
            callback?.onNavigationError(NavigationError.INIT_FAILED)
            return false
        }
        
        val start = config.startPoint
        val end = config.endPoint
        
        this.isDebugMode = config.isDebugMode
        this.selectedRouteIndex = config.routeIndex
        
        if (start == null || end == null) {
             Log.e(TAG, "Start or end point is null")
             callback?.onNavigationError(NavigationError.INVALID_LOCATION)
             return false
        }

        // 验证位置有效性
        if (!isValidLocation(start) || !isValidLocation(end)) {
            Log.e(TAG, "Invalid location coordinates")
            callback?.onNavigationError(NavigationError.INVALID_LOCATION)
            return false
        }
        
        try {
            Log.d(TAG, "Starting navigation (${config.mode}) from ${start.name ?: "起点"} to ${end.name ?: "终点"}")
            
            val sList = listOf(NaviLatLng(start.latitude, start.longitude))
            val eList = listOf(NaviLatLng(end.latitude, end.longitude))
            val wayList = config.waypoints.map { NaviLatLng(it.latitude, it.longitude) }
            
            when (config.mode) {
                NavigationMode.CAR -> {
                    val strategy = runCatching {
                        aMapNavi?.strategyConvert(true, config.avoidHighway, false, false, true)
                    }.getOrNull() ?: com.amap.api.navi.enums.PathPlanningStrategy.DRIVING_DEFAULT
                    aMapNavi?.calculateDriveRoute(sList, eList, wayList, strategy)
                }
                NavigationMode.MOTORCYCLE -> {
                    val strategy = runCatching {
                        aMapNavi?.strategyConvert(true, config.avoidHighway, false, false, true)
                    }.getOrNull() ?: com.amap.api.navi.enums.PathPlanningStrategy.DRIVING_DEFAULT
                    aMapNavi?.calculateDriveRoute(sList, eList, wayList, strategy)
                }
                NavigationMode.RIDE -> {
                    // 骑行不支持途经点
                    aMapNavi?.calculateRideRoute(sList[0], eList[0])
                }
                NavigationMode.WALK -> {
                    // 步行不支持途经点
                    aMapNavi?.calculateWalkRoute(sList[0], eList[0])
                }
            }
            
            // 保存路线信息
            currentRoute = NavigationRoute(start, end, config.waypoints)
            isNavigating = true
            
            Log.d(TAG, "Navigation calculation started")
            return true
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start navigation", e)
            callback?.onNavigationError(NavigationError.ROUTE_PLANNING_FAILED)
            return false
        }
    }
    
    /**
     * 停止导航
     */
    override fun stopNavigation() {
        if (!isNavigating) {
            return
        }
        
        isNavigating = false
        currentRoute = null
        
        // 停止导航更新
        stopNavigationUpdates()
        
        aMapNavi?.stopNavi()
        
        Log.d(TAG, "Navigation stopped")
    }
    
    /**
     * 设置导航回调
     */
    override fun setNavigationCallback(callback: NavigationCallback) {
        this.callback = callback
        Log.d(TAG, "Navigation callback set")
    }
    
    /**
     * 检查地图SDK是否可用
     */
    override fun isAvailable(): Boolean {
        return try {
            Class.forName("com.amap.api.navi.AMapNavi")
            isInitialized
        } catch (e: ClassNotFoundException) {
            false
        }
    }
    
    /**
     * 获取地图提供商
     */
    override fun getProvider(): MapProvider {
        return MapProvider.AMAP
    }
    
    /**
     * 释放资源
     */
    override fun release() {
        stopNavigation()
        
        aMapNavi?.removeAMapNaviListener(naviListener)
        aMapNavi = null
        routeSearch = null
        
        context = null
        apiKey = null
        callback = null
        isInitialized = false
        
        Log.d(TAG, "Amap engine released")
    }
    
    /**
     * 开始导航更新循环
     */
    private fun startNavigationUpdates() {
        navigationUpdateRunnable = object : Runnable {
            override fun run() {
                if (isNavigating) {
                    // 提取并发送TBT数据
                    // extractAndSendTBTData()
                    
                    // 继续下一次更新
                    handler.postDelayed(this, UPDATE_INTERVAL)
                }
            }
        }
        
        handler.post(navigationUpdateRunnable!!)
    }
    
    /**
     * 停止导航更新循环
     */
    private fun stopNavigationUpdates() {
        navigationUpdateRunnable?.let {
            handler.removeCallbacks(it)
        }
        navigationUpdateRunnable = null
    }
    
    /**
     * 提取并发送TBT导航数据
     * 
     * 实际集成时，这些数据来自高德地图SDK的导航回调：
     * AMapNaviListener.onNaviInfoUpdate(naviInfo: NaviInfo)
     */
    private fun extractAndSendTBTData() {
        // TBT数据通过 AMapNaviListener.onNaviInfoUpdate 回调获取，无需主动轮询
    }
    
    /**
     * 验证TBT数据完整性
     */
    private fun validateTBTData(tbtData: TBTNavigation): Boolean {
        return tbtData.roadName.isNotEmpty() &&
               tbtData.distance >= 0 &&
               tbtData.turnIcon >= 0 &&
               tbtData.nextRoadName.isNotEmpty()
    }
    
    /**
     * 验证位置坐标有效性
     */
    private fun isValidLocation(location: Location): Boolean {
        return location.latitude in -90.0..90.0 &&
               location.longitude in -180.0..180.0
    }
    
    /**
     * 模拟TBT导航数据（用于测试）
     * 实际使用时应从高德地图SDK获取真实数据
     */
    private fun simulateTBTData(): TBTNavigation {
        val route = currentRoute ?: return TBTNavigation("", 0, 0, "")
        
        // 模拟距离递减
        val remainingDistance = (Math.random() * 5000).toInt()
        
        // 模拟转向图标（高德地图的图标ID）
        val turnIcons = listOf(1, 2, 3, 4, 5, 6, 7, 8) // 直行、左转、右转等
        val turnIcon = turnIcons.random()
        
        return TBTNavigation(
            roadName = route.end.name ?: "目标路段",
            distance = remainingDistance,
            turnIcon = turnIcon,
            nextRoadName = "下一路段"
        )
    }
    
    /**
     * 构建TBT JSON数据
     * 符合协议规范的JSON格式
     */
    fun buildTBTJson(tbtData: TBTNavigation): String {
        val json = JSONObject().apply {
            put("roadName", tbtData.roadName)
            put("distance", tbtData.distance)
            put("turnIcon", tbtData.turnIcon)
            put("nextRoadName", tbtData.nextRoadName)
        }
        return json.toString()
    }
    
    /**
     * 导航路线数据类
     */
    private data class NavigationRoute(
        val start: Location,
        val end: Location,
        val waypoints: List<Location>
    )
    
    // 实际集成高德地图SDK时的监听器实现：
    private val naviListener = object : AMapNaviListener {
        override fun onNaviInfoUpdate(naviInfo: NaviInfo?) {
            if (naviInfo != null) {
                val tbtData = TBTNavigation(
                    roadName = naviInfo.currentRoadName ?: "",
                    distance = naviInfo.pathRetainDistance,
                    turnIcon = naviInfo.iconType,
                    nextRoadName = naviInfo.nextRoadName ?: ""
                )
                callback?.onNavigationUpdate(tbtData)
            }
        }
        
        override fun onArriveDestination() {
            callback?.onArrived()
            stopNavigation()
        }
        
        override fun onCalculateRouteFailure(errorInfo: Int) {
            callback?.onNavigationError(NavigationError.ROUTE_PLANNING_FAILED)
        }

        override fun onCalculateRouteFailure(result: com.amap.api.navi.model.AMapCalcRouteResult?) {
            callback?.onNavigationError(NavigationError.ROUTE_PLANNING_FAILED)
        }

        override fun onCalculateRouteSuccess(ids: IntArray?) {
            // 路径规划成功，选择用户指定的路线
            if (ids != null && ids.isNotEmpty()) {
                val index = if (selectedRouteIndex >= 0 && selectedRouteIndex < ids.size) selectedRouteIndex else 0
                val routeId = ids[index]
                aMapNavi?.selectRouteId(routeId)
                Log.d(TAG, "Selected route index: $index, id: $routeId")
            }

            // 根据调试模式决定是否模拟导航
            val naviType = if (isDebugMode) {
                Log.d(TAG, "Debug mode enabled: Starting emulator navigation")
                com.amap.api.navi.enums.NaviType.EMULATOR
            } else {
                Log.d(TAG, "Starting GPS navigation")
                com.amap.api.navi.enums.NaviType.GPS
            }
            aMapNavi?.startNavi(naviType)
        }

        override fun onCalculateRouteSuccess(result: com.amap.api.navi.model.AMapCalcRouteResult?) {
             val naviType = if (isDebugMode) {
                Log.d(TAG, "Debug mode enabled: Starting emulator navigation")
                com.amap.api.navi.enums.NaviType.EMULATOR
            } else {
                Log.d(TAG, "Starting GPS navigation")
                com.amap.api.navi.enums.NaviType.GPS
            }
             aMapNavi?.startNavi(naviType)
             
             // 提取路线点并回调
             try {
                 val path = aMapNavi?.naviPath
                 if (path != null && path.coordList != null) {
                     val points = path.coordList.map { Location(it.latitude, it.longitude) }
                     callback?.onRouteCalculated(points)
                     Log.d(TAG, "Route calculated with ${points.size} points")
                 }
             } catch (e: Exception) {
                 Log.e(TAG, "Error extracting route points", e)
             }
        }

        // Stubs for other required methods
        override fun onInitNaviFailure() { callback?.onNavigationError(NavigationError.INIT_FAILED) }
        override fun onInitNaviSuccess() {}
        override fun onStartNavi(type: Int) {}
        override fun onTrafficStatusUpdate() {}
        override fun onLocationChange(location: com.amap.api.navi.model.AMapNaviLocation?) {}
        override fun onGetNavigationText(text: String?) {}
        override fun onGetNavigationText(type: Int, text: String?) {}
        override fun onEndEmulatorNavi() {}
        override fun onReCalculateRouteForYaw() {}
        override fun onReCalculateRouteForTrafficJam() {}
        override fun onArrivedWayPoint(id: Int) {}
        override fun onGpsOpenStatus(enabled: Boolean) {}
        override fun updateCameraInfo(infos: Array<out com.amap.api.navi.model.AMapNaviCameraInfo>?) {}
        override fun updateIntervalCameraInfo(info1: com.amap.api.navi.model.AMapNaviCameraInfo?, info2: com.amap.api.navi.model.AMapNaviCameraInfo?, interval: Int) {}
        override fun onServiceAreaUpdate(info: Array<out com.amap.api.navi.model.AMapServiceAreaInfo>?) {}
        override fun showCross(cross: com.amap.api.navi.model.AMapNaviCross?) {}
        override fun hideCross() {}
        override fun showModeCross(cross: com.amap.api.navi.model.AMapModelCross?) {}
        override fun hideModeCross() {}
        override fun showLaneInfo(laneInfos: Array<out com.amap.api.navi.model.AMapLaneInfo>?, laneBackgroundInfo: ByteArray?, laneRecommendedInfo: ByteArray?) {}
        override fun showLaneInfo(laneInfo: com.amap.api.navi.model.AMapLaneInfo?) {}
        override fun hideLaneInfo() {}
        override fun notifyParallelRoad(parallelRoadType: Int) {}
        override fun OnUpdateTrafficFacility(trafficFacilityInfos: Array<out com.amap.api.navi.model.AMapNaviTrafficFacilityInfo>?) {}
        override fun OnUpdateTrafficFacility(trafficFacilityInfo: com.amap.api.navi.model.AMapNaviTrafficFacilityInfo?) {}
        override fun updateAimlessModeStatistics(aimLessModeStat: com.amap.api.navi.model.AimLessModeStat?) {}
        override fun updateAimlessModeCongestionInfo(aimLessModeCongestionInfo: com.amap.api.navi.model.AimLessModeCongestionInfo?) {}
        override fun onPlayRing(type: Int) {}
        override fun onNaviRouteNotify(naviRouteNotifyData: com.amap.api.navi.model.AMapNaviRouteNotifyData?) {}
        override fun onGpsSignalWeak(isWeak: Boolean) {}

        // Removed methods that are not in the interface for version 9.8.0
        // onNaviTurnClick, onScanViewButtonClick, onLockMap, onNaviViewLoaded, onMapTypeChanged, onNaviBackClick
        // showCross, hideCross, showModeCross, hideModeCross, showLaneInfo, hideLaneInfo, onCalculateRouteSuccess(result), onCalculateRouteFailure(result)
        // onNaviDirectionChanged, onDayAndNightModeChanged, onBroadcastModeChanged, onScaleAutoChanged, getCustomNaviView, getCustomNaviBottomView, stopVoice
        // updateAimlessModeStatistics, updateAimlessModeCongestionInfo, onPlayRing
    }
    
    private val routeSearchListener = object : RouteSearch.OnRouteSearchListener {
        override fun onDriveRouteSearched(result: DriveRouteResult?, errorCode: Int) {
            if (errorCode == AMapException.CODE_AMAP_SUCCESS && result != null && result.paths != null && result.paths.isNotEmpty()) {
                val start = currentRoute?.start ?: return
                val end = currentRoute?.end ?: return
                
                val sList = listOf(com.amap.api.navi.model.NaviLatLng(start.latitude, start.longitude))
                val eList = listOf(com.amap.api.navi.model.NaviLatLng(end.latitude, end.longitude))
                
                aMapNavi?.calculateDriveRoute(sList, eList, null, com.amap.api.navi.enums.PathPlanningStrategy.DRIVING_DEFAULT)
            } else {
                callback?.onNavigationError(NavigationError.ROUTE_PLANNING_FAILED)
            }
        }
        
        override fun onBusRouteSearched(result: com.amap.api.services.route.BusRouteResult?, errorCode: Int) {}
        override fun onWalkRouteSearched(result: com.amap.api.services.route.WalkRouteResult?, errorCode: Int) {}
        override fun onRideRouteSearched(result: com.amap.api.services.route.RideRouteResult?, errorCode: Int) {}
    }
}
