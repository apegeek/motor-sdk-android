package com.motor.sdk.receiver.network

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.motor.sdk.receiver.model.TBTNavigation
import com.motor.sdk.receiver.model.VehicleData

/**
 * 命令处理器
 * 负责解析和处理各种类型的命令
 */
class CommandProcessor {
    
    companion object {
        private const val TAG = "CommandProcessor"
        
        // 命令类型
        private const val CMD_TYPE_TBT = "tbt"
        private const val CMD_TYPE_HEARTBEAT = "heartbeat"
        private const val CMD_TYPE_MIRROR_START = "mirror_start"
        private const val CMD_TYPE_MIRROR_STOP = "mirror_stop"
        private const val CMD_TYPE_VEHICLE_DATA = "vehicle_data"
    }
    
    private val gson = Gson()
    private var callback: CommandProcessorCallback? = null
    
    /**
     * 设置回调
     */
    fun setCallback(callback: CommandProcessorCallback) {
        this.callback = callback
    }
    
    /**
     * 处理命令
     */
    fun processCommand(json: String) {
        try {
            val jsonObject = JsonParser.parseString(json).asJsonObject
            
            // 检查命令类型
            when {
                isTBTCommand(jsonObject) -> processTBTCommand(jsonObject)
                isHeartbeatCommand(jsonObject) -> processHeartbeatCommand(jsonObject)
                isMirrorStartCommand(jsonObject) -> processMirrorStartCommand(jsonObject)
                isMirrorStopCommand(jsonObject) -> processMirrorStopCommand(jsonObject)
                else -> {
                    Log.w(TAG, "Unknown command type: $json")
                    callback?.onUnknownCommand(json)
                }
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Error processing command", e)
            callback?.onCommandError(e.message ?: "Unknown error")
        }
    }
    
    /**
     * 检查是否是TBT导航命令
     */
    private fun isTBTCommand(json: JsonObject): Boolean {
        return json.has("roadName") || json.has("distance") || json.has("turnIcon")
    }
    
    /**
     * 处理TBT导航命令
     */
    private fun processTBTCommand(json: JsonObject) {
        try {
            val tbtData = TBTNavigation(
                roadName = json.get("roadName")?.asString ?: "",
                distance = json.get("distance")?.asInt ?: 0,
                turnIcon = json.get("turnIcon")?.asInt ?: 0,
                nextRoadName = json.get("nextRoadName")?.asString ?: ""
            )
            
            Log.d(TAG, "TBT command received: $tbtData")
            callback?.onTBTDataReceived(tbtData)
            
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing TBT command", e)
            callback?.onCommandError("Failed to parse TBT data")
        }
    }
    
    /**
     * 检查是否是心跳命令
     */
    private fun isHeartbeatCommand(json: JsonObject): Boolean {
        return json.has("EYLINKheart")
    }
    
    /**
     * 处理心跳命令
     */
    private fun processHeartbeatCommand(json: JsonObject) {
        val heartbeatType = json.get("EYLINKheart")?.asString ?: ""
        Log.d(TAG, "Heartbeat command received: $heartbeatType")
        callback?.onHeartbeatCommand(heartbeatType)
    }
    
    /**
     * 检查是否是投屏开始命令
     */
    private fun isMirrorStartCommand(json: JsonObject): Boolean {
        return json.has("mirror") && json.get("mirror")?.asString == "start"
    }
    
    /**
     * 处理投屏开始命令
     */
    private fun processMirrorStartCommand(json: JsonObject) {
        Log.d(TAG, "Mirror start command received")
        callback?.onMirrorStartCommand()
    }
    
    /**
     * 检查是否是投屏停止命令
     */
    private fun isMirrorStopCommand(json: JsonObject): Boolean {
        return json.has("mirror") && json.get("mirror")?.asString == "stop"
    }
    
    /**
     * 处理投屏停止命令
     */
    private fun processMirrorStopCommand(json: JsonObject) {
        Log.d(TAG, "Mirror stop command received")
        callback?.onMirrorStopCommand()
    }
    
    /**
     * 构建车辆数据JSON
     */
    fun buildVehicleDataJson(vehicleData: VehicleData): String {
        return gson.toJson(vehicleData)
    }
}

/**
 * 命令处理器回调
 */
interface CommandProcessorCallback {
    /**
     * TBT导航数据接收
     */
    fun onTBTDataReceived(tbtData: TBTNavigation)
    
    /**
     * 心跳命令接收
     */
    fun onHeartbeatCommand(type: String)
    
    /**
     * 投屏开始命令
     */
    fun onMirrorStartCommand()
    
    /**
     * 投屏停止命令
     */
    fun onMirrorStopCommand()
    
    /**
     * 未知命令
     */
    fun onUnknownCommand(json: String)
    
    /**
     * 命令错误
     */
    fun onCommandError(error: String)
}
