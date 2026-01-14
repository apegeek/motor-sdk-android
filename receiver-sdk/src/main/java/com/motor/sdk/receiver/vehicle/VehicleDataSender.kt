package com.motor.sdk.receiver.vehicle

import android.util.Log
import com.motor.sdk.receiver.network.CommandChannel
import com.motor.sdk.receiver.protocol.ProtocolEncoder
import com.google.gson.Gson
import com.google.gson.JsonObject

/**
 * 车辆数据发送器
 * 负责将车辆数据转换为JSON并通过CommandChannel发送
 * 需求: 10.2, 10.3, 10.4
 */
class VehicleDataSender(
    private val commandChannel: CommandChannel
) {
    
    companion object {
        private const val TAG = "VehicleDataSender"
        
        // JSON字段名称
        private const val FIELD_SPEED = "speed"
        private const val FIELD_RPM = "rpm"
        private const val FIELD_FUEL_LEVEL = "fuelLevel"
        private const val FIELD_TEMPERATURE = "temperature"
        private const val FIELD_TIMESTAMP = "timestamp"
        
        // 必需字段列表
        private val REQUIRED_FIELDS = setOf(
            FIELD_SPEED,
            FIELD_RPM,
            FIELD_FUEL_LEVEL,
            FIELD_TEMPERATURE
        )
    }
    
    private val gson = Gson()
    private val encoder = ProtocolEncoder()
    
    /**
     * 发送车辆数据
     */
    fun sendVehicleData(data: VehicleData) {
        try {
            // 转换为JSON
            val json = buildJson(data)
            
            // 验证JSON完整性
            if (!validateJson(json)) {
                Log.e(TAG, "Invalid JSON: missing required fields")
                return
            }
            
            // 协议封装
            val packet = encoder.encodeCommandPacket(json)
            
            // 发送数据
            commandChannel.send(packet)
            
            Log.d(TAG, "Vehicle data sent: $json")
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send vehicle data", e)
        }
    }
    
    /**
     * 构建JSON字符串
     */
    private fun buildJson(data: VehicleData): String {
        val jsonObject = JsonObject().apply {
            addProperty(FIELD_SPEED, data.speed)
            addProperty(FIELD_RPM, data.rpm)
            addProperty(FIELD_FUEL_LEVEL, data.fuelLevel)
            addProperty(FIELD_TEMPERATURE, data.temperature)
            addProperty(FIELD_TIMESTAMP, data.timestamp)
        }
        
        return gson.toJson(jsonObject)
    }
    
    /**
     * 验证JSON字段完整性
     */
    private fun validateJson(json: String): Boolean {
        try {
            val jsonObject = gson.fromJson(json, JsonObject::class.java)
            
            // 检查所有必需字段是否存在
            for (field in REQUIRED_FIELDS) {
                if (!jsonObject.has(field)) {
                    Log.w(TAG, "Missing required field: $field")
                    return false
                }
            }
            
            return true
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to validate JSON", e)
            return false
        }
    }
    
    /**
     * 验证车辆数据并发送
     */
    fun sendIfValid(data: VehicleData) {
        if (data.isValid()) {
            sendVehicleData(data)
        } else {
            Log.w(TAG, "Vehicle data is invalid, not sending: $data")
        }
    }
}

/**
 * 车辆数据管理器
 * 集成VehicleDataReader和VehicleDataSender
 * 自动读取并发送车辆数据
 */
class VehicleDataManager(
    private val commandChannel: CommandChannel
) {
    
    companion object {
        private const val TAG = "VehicleDataManager"
    }
    
    private val reader = VehicleDataReader()
    private val sender = VehicleDataSender(commandChannel)
    
    private var callback: VehicleDataManagerCallback? = null
    
    /**
     * 启动车辆数据管理
     */
    fun start(callback: VehicleDataManagerCallback? = null) {
        this.callback = callback
        
        Log.d(TAG, "Starting vehicle data manager")
        
        reader.startReading(callback = object : VehicleDataCallback {
            override fun onDataRead(data: VehicleData) {
                // 发送数据
                sender.sendVehicleData(data)
                
                // 通知回调
                callback?.onDataSent(data)
            }
            
            override fun onError(error: VehicleDataError) {
                Log.e(TAG, "Vehicle data error: $error")
                callback?.onError(error)
            }
        })
    }
    
    /**
     * 停止车辆数据管理
     */
    fun stop() {
        Log.d(TAG, "Stopping vehicle data manager")
        reader.stopReading()
    }
    
    /**
     * 设置数据源
     */
    fun setDataSource(source: VehicleDataSource) {
        reader.setDataSource(source)
    }
    
    /**
     * 获取当前数据
     */
    fun getCurrentData(): VehicleData {
        return reader.getCurrentData()
    }
    
    /**
     * 释放资源
     */
    fun release() {
        stop()
        reader.release()
    }
}

/**
 * 车辆数据管理器回调
 */
interface VehicleDataManagerCallback {
    /**
     * 数据已发送
     */
    fun onDataSent(data: VehicleData)
    
    /**
     * 发生错误
     */
    fun onError(error: VehicleDataError)
}
