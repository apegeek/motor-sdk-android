package com.motor.sdk.sender.vehicle

import android.util.Log
import com.motor.sdk.sender.model.VehicleData
import com.motor.sdk.sender.protocol.ProtocolDecoder
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonSyntaxException

/**
 * 车辆数据接收器
 * 负责接收、解析和验证来自仪表端的车辆数据
 * 需求: 10.5
 */
class VehicleDataReceiver {
    
    companion object {
        private const val TAG = "VehicleDataReceiver"
        
        // JSON字段名称
        private const val FIELD_SPEED = "speed"
        private const val FIELD_RPM = "rpm"
        private const val FIELD_FUEL_LEVEL = "fuelLevel"
        private const val FIELD_TEMPERATURE = "temperature"
        
        // 必需字段列表
        private val REQUIRED_FIELDS = setOf(
            FIELD_SPEED,
            FIELD_RPM,
            FIELD_FUEL_LEVEL,
            FIELD_TEMPERATURE
        )
        
        // 数据范围验证
        private const val MIN_SPEED = 0f
        private const val MAX_SPEED = 300f  // km/h
        private const val MIN_RPM = 0
        private const val MAX_RPM = 20000
        private const val MIN_FUEL_LEVEL = 0f
        private const val MAX_FUEL_LEVEL = 100f
        private const val MIN_TEMPERATURE = -40f
        private const val MAX_TEMPERATURE = 150f
    }
    
    private val decoder = ProtocolDecoder()
    private val gson = Gson()
    
    /**
     * 处理接收到的数据包
     * 
     * @param data 原始字节数据
     * @return 解析后的车辆数据，解析失败返回null
     */
    fun processReceivedData(data: ByteArray): VehicleData? {
        try {
            // 1. 解码协议包
            val json = decoder.decodeCommandPacket(data)
            if (json == null) {
                Log.e(TAG, "Failed to decode command packet")
                return null
            }
            
            Log.d(TAG, "Received JSON: $json")
            
            // 2. 解析JSON
            val vehicleData = parseJson(json)
            if (vehicleData == null) {
                Log.e(TAG, "Failed to parse JSON")
                return null
            }
            
            // 3. 验证数据
            if (!validateData(vehicleData)) {
                Log.e(TAG, "Vehicle data validation failed: $vehicleData")
                return null
            }
            
            Log.d(TAG, "Vehicle data received and validated: $vehicleData")
            return vehicleData
            
        } catch (e: Exception) {
            Log.e(TAG, "Error processing received data", e)
            return null
        }
    }
    
    /**
     * 解析JSON字符串为VehicleData对象
     * 
     * @param json JSON字符串
     * @return VehicleData对象，解析失败返回null
     */
    private fun parseJson(json: String): VehicleData? {
        try {
            val jsonObject = gson.fromJson(json, JsonObject::class.java)
            
            // 验证必需字段是否存在
            if (!validateJsonFields(jsonObject)) {
                Log.e(TAG, "Missing required fields in JSON")
                return null
            }
            
            // 提取字段
            val speed = jsonObject.get(FIELD_SPEED).asFloat
            val rpm = jsonObject.get(FIELD_RPM).asInt
            val fuelLevel = jsonObject.get(FIELD_FUEL_LEVEL).asFloat
            val temperature = jsonObject.get(FIELD_TEMPERATURE).asFloat
            
            return VehicleData(
                speed = speed,
                rpm = rpm,
                fuelLevel = fuelLevel,
                temperature = temperature
            )
            
        } catch (e: JsonSyntaxException) {
            Log.e(TAG, "JSON syntax error", e)
            return null
        } catch (e: IllegalStateException) {
            Log.e(TAG, "JSON field type error", e)
            return null
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error parsing JSON", e)
            return null
        }
    }
    
    /**
     * 验证JSON字段完整性
     * 
     * @param jsonObject JSON对象
     * @return 是否包含所有必需字段
     */
    private fun validateJsonFields(jsonObject: JsonObject): Boolean {
        for (field in REQUIRED_FIELDS) {
            if (!jsonObject.has(field)) {
                Log.w(TAG, "Missing required field: $field")
                return false
            }
        }
        return true
    }
    
    /**
     * 验证车辆数据的合理性
     * 
     * @param data 车辆数据
     * @return 数据是否有效
     */
    private fun validateData(data: VehicleData): Boolean {
        // 验证速度范围
        if (data.speed < MIN_SPEED || data.speed > MAX_SPEED) {
            Log.w(TAG, "Speed out of range: ${data.speed}")
            return false
        }
        
        // 验证转速范围
        if (data.rpm < MIN_RPM || data.rpm > MAX_RPM) {
            Log.w(TAG, "RPM out of range: ${data.rpm}")
            return false
        }
        
        // 验证油量范围
        if (data.fuelLevel < MIN_FUEL_LEVEL || data.fuelLevel > MAX_FUEL_LEVEL) {
            Log.w(TAG, "Fuel level out of range: ${data.fuelLevel}")
            return false
        }
        
        // 验证温度范围
        if (data.temperature < MIN_TEMPERATURE || data.temperature > MAX_TEMPERATURE) {
            Log.w(TAG, "Temperature out of range: ${data.temperature}")
            return false
        }
        
        return true
    }
    
    /**
     * 尝试从数据中提取车辆数据
     * 如果数据不是车辆数据包，返回null（不记录错误）
     * 
     * @param data 原始字节数据
     * @return 车辆数据或null
     */
    fun tryExtractVehicleData(data: ByteArray): VehicleData? {
        try {
            val json = decoder.decodeCommandPacket(data) ?: return null
            
            // 检查是否包含车辆数据字段
            val jsonObject = gson.fromJson(json, JsonObject::class.java)
            if (!jsonObject.has(FIELD_SPEED) && !jsonObject.has(FIELD_RPM)) {
                // 不是车辆数据包，静默返回null
                return null
            }
            
            return parseJson(json)?.takeIf { validateData(it) }
            
        } catch (e: Exception) {
            // 静默处理异常
            return null
        }
    }
}
