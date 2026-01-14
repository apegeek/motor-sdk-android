package com.motor.sdk.sender.map

import android.util.Log
import com.motor.sdk.sender.model.TBTNavigation
import com.motor.sdk.sender.network.CommandChannel
import com.motor.sdk.sender.protocol.ProtocolEncoder
import org.json.JSONObject

/**
 * 导航数据发送器
 * 负责将TBT导航数据封装并发送到仪表端
 */
class NavigationDataSender(
    private val commandChannel: CommandChannel
) {
    
    companion object {
        private const val TAG = "NavigationDataSender"
    }
    
    private val protocolEncoder = ProtocolEncoder()
    
    /**
     * 发送TBT导航数据
     */
    fun sendTBTData(tbtData: TBTNavigation) {
        try {
            // 构建JSON
            val json = buildTBTJson(tbtData)
            
            // 封装为导航JSON协议包
            val packet = protocolEncoder.encodeNavigationJson(json)
            
            // 发送数据包
            commandChannel.send(packet)
            
            Log.d(TAG, "TBT data sent: $json")
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send TBT data", e)
        }
    }
    
    /**
     * 发送开始导航指令
     */
    fun sendStartNavigation() {
        try {
            val packet = protocolEncoder.encodeStartNavigation()
            commandChannel.send(packet)
            Log.d(TAG, "Start navigation command sent")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send start navigation", e)
        }
    }
    
    /**
     * 发送结束导航指令
     */
    fun sendEndNavigation() {
        try {
            val packet = protocolEncoder.encodeEndNavigation()
            commandChannel.send(packet)
            Log.d(TAG, "End navigation command sent")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send end navigation", e)
        }
    }
    
    /**
     * 发送到达目的地指令
     */
    fun sendArriveDestination() {
        try {
            val packet = protocolEncoder.encodeArriveDestination()
            commandChannel.send(packet)
            Log.d(TAG, "Arrive destination command sent")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send arrive destination", e)
        }
    }
    
    /**
     * 构建TBT JSON数据
     */
    private fun buildTBTJson(tbtData: TBTNavigation): String {
        val json = JSONObject().apply {
            put("roadName", tbtData.roadName)
            put("distance", tbtData.distance)
            put("turnIcon", tbtData.turnIcon)
            put("nextRoadName", tbtData.nextRoadName)
        }
        
        return json.toString()
    }
    
    /**
     * 验证TBT数据完整性
     */
    fun validateTBTData(tbtData: TBTNavigation): Boolean {
        return try {
            // 验证必需字段
            tbtData.roadName.isNotEmpty() &&
            tbtData.distance >= 0 &&
            tbtData.turnIcon >= 0 &&
            tbtData.nextRoadName.isNotEmpty()
        } catch (e: Exception) {
            Log.e(TAG, "TBT data validation failed", e)
            false
        }
    }
}
