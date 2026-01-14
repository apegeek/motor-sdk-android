package com.motor.sdk.sender.vehicle

import com.motor.sdk.sender.protocol.ProtocolEncoder
import com.google.gson.JsonObject
import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * 车辆数据接收器单元测试
 */
class VehicleDataReceiverTest {
    
    private lateinit var receiver: VehicleDataReceiver
    private lateinit var encoder: ProtocolEncoder
    private val gson = Gson()
    
    @Before
    fun setup() {
        receiver = VehicleDataReceiver()
        encoder = ProtocolEncoder()
    }
    
    @Test
    fun `test valid vehicle data parsing`() {
        // 构建有效的车辆数据JSON
        val json = JsonObject().apply {
            addProperty("speed", 60.5f)
            addProperty("rpm", 3000)
            addProperty("fuelLevel", 75.0f)
            addProperty("temperature", 85.0f)
        }
        
        // 编码为协议包
        val packet = encoder.encodeCommandPacket(gson.toJson(json))
        
        // 解析
        val vehicleData = receiver.processReceivedData(packet)
        
        // 验证
        assertNotNull(vehicleData)
        assertEquals(60.5f, vehicleData!!.speed, 0.01f)
        assertEquals(3000, vehicleData.rpm)
        assertEquals(75.0f, vehicleData.fuelLevel, 0.01f)
        assertEquals(85.0f, vehicleData.temperature, 0.01f)
    }
    
    @Test
    fun `test missing required field`() {
        // 构建缺少字段的JSON
        val json = JsonObject().apply {
            addProperty("speed", 60.5f)
            addProperty("rpm", 3000)
            // 缺少 fuelLevel 和 temperature
        }
        
        val packet = encoder.encodeCommandPacket(gson.toJson(json))
        val vehicleData = receiver.processReceivedData(packet)
        
        // 应该返回null
        assertNull(vehicleData)
    }
    
    @Test
    fun `test invalid speed range`() {
        // 构建速度超出范围的JSON
        val json = JsonObject().apply {
            addProperty("speed", 500.0f)  // 超过最大值300
            addProperty("rpm", 3000)
            addProperty("fuelLevel", 75.0f)
            addProperty("temperature", 85.0f)
        }
        
        val packet = encoder.encodeCommandPacket(gson.toJson(json))
        val vehicleData = receiver.processReceivedData(packet)
        
        // 应该返回null
        assertNull(vehicleData)
    }
    
    @Test
    fun `test invalid rpm range`() {
        // 构建转速超出范围的JSON
        val json = JsonObject().apply {
            addProperty("speed", 60.5f)
            addProperty("rpm", 25000)  // 超过最大值20000
            addProperty("fuelLevel", 75.0f)
            addProperty("temperature", 85.0f)
        }
        
        val packet = encoder.encodeCommandPacket(gson.toJson(json))
        val vehicleData = receiver.processReceivedData(packet)
        
        // 应该返回null
        assertNull(vehicleData)
    }
    
    @Test
    fun `test invalid fuel level range`() {
        // 构建油量超出范围的JSON
        val json = JsonObject().apply {
            addProperty("speed", 60.5f)
            addProperty("rpm", 3000)
            addProperty("fuelLevel", 150.0f)  // 超过最大值100
            addProperty("temperature", 85.0f)
        }
        
        val packet = encoder.encodeCommandPacket(gson.toJson(json))
        val vehicleData = receiver.processReceivedData(packet)
        
        // 应该返回null
        assertNull(vehicleData)
    }
    
    @Test
    fun `test invalid temperature range`() {
        // 构建温度超出范围的JSON
        val json = JsonObject().apply {
            addProperty("speed", 60.5f)
            addProperty("rpm", 3000)
            addProperty("fuelLevel", 75.0f)
            addProperty("temperature", 200.0f)  // 超过最大值150
        }
        
        val packet = encoder.encodeCommandPacket(gson.toJson(json))
        val vehicleData = receiver.processReceivedData(packet)
        
        // 应该返回null
        assertNull(vehicleData)
    }
    
    @Test
    fun `test invalid packet format`() {
        // 构建无效的数据包
        val invalidPacket = byteArrayOf(0x00, 0x01, 0x02, 0x03)
        val vehicleData = receiver.processReceivedData(invalidPacket)
        
        // 应该返回null
        assertNull(vehicleData)
    }
    
    @Test
    fun `test tryExtractVehicleData with non-vehicle data`() {
        // 构建非车辆数据的JSON（例如TBT导航数据）
        val json = JsonObject().apply {
            addProperty("roadName", "Main Street")
            addProperty("distance", 500)
        }
        
        val packet = encoder.encodeCommandPacket(gson.toJson(json))
        val vehicleData = receiver.tryExtractVehicleData(packet)
        
        // 应该返回null（不是车辆数据）
        assertNull(vehicleData)
    }
    
    @Test
    fun `test boundary values`() {
        // 测试边界值
        val json = JsonObject().apply {
            addProperty("speed", 0.0f)  // 最小值
            addProperty("rpm", 0)  // 最小值
            addProperty("fuelLevel", 0.0f)  // 最小值
            addProperty("temperature", -40.0f)  // 最小值
        }
        
        val packet = encoder.encodeCommandPacket(gson.toJson(json))
        val vehicleData = receiver.processReceivedData(packet)
        
        // 应该成功解析
        assertNotNull(vehicleData)
        assertEquals(0.0f, vehicleData!!.speed, 0.01f)
        assertEquals(0, vehicleData.rpm)
        assertEquals(0.0f, vehicleData.fuelLevel, 0.01f)
        assertEquals(-40.0f, vehicleData.temperature, 0.01f)
    }
}
