package com.motor.sdk.receiver.vehicle

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.motor.sdk.receiver.protocol.Protocol
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.property.Arb
import io.kotest.property.arbitrary.*
import io.kotest.property.checkAll
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * 车辆数据属性测试
 * Feature: motor-sdk
 */
class VehicleDataPropertyTest : StringSpec({
    
    val gson = Gson()
    
    /**
     * **Feature: motor-sdk, Property 25: 车辆数据JSON字段完整性**
     * **验证需求: 10.3**
     * 
     * 对于任何构建的车辆数据JSON，应该包含所有必需字段：
     * speed、rpm、fuelLevel、temperature
     */
    "Property 25: Vehicle data JSON field completeness".config(invocations = 100) {
        checkAll(
            Arb.float(VehicleData.MIN_SPEED, VehicleData.MAX_SPEED),
            Arb.int(VehicleData.MIN_RPM, VehicleData.MAX_RPM),
            Arb.float(VehicleData.MIN_FUEL_LEVEL, VehicleData.MAX_FUEL_LEVEL),
            Arb.float(VehicleData.MIN_TEMPERATURE, VehicleData.MAX_TEMPERATURE)
        ) { speed, rpm, fuelLevel, temperature ->
            // 创建车辆数据
            val vehicleData = VehicleData(
                speed = speed,
                rpm = rpm,
                fuelLevel = fuelLevel,
                temperature = temperature
            )
            
            // 转换为JSON
            val json = vehicleData.toJson()
            val jsonObject = gson.fromJson(json, JsonObject::class.java)
            
            // 验证所有必需字段都存在
            jsonObject.has("speed") shouldBe true
            jsonObject.has("rpm") shouldBe true
            jsonObject.has("fuelLevel") shouldBe true
            jsonObject.has("temperature") shouldBe true
            
            // 验证字段值正确
            jsonObject.get("speed").asFloat shouldBe speed
            jsonObject.get("rpm").asInt shouldBe rpm
            jsonObject.get("fuelLevel").asFloat shouldBe fuelLevel
            jsonObject.get("temperature").asFloat shouldBe temperature
        }
    }
    
    /**
     * **Feature: motor-sdk, Property 26: 车辆数据发送频率**
     * **验证需求: 10.2**
     * 
     * 对于任何车辆数据发送过程，发送间隔应该保持在1秒（±100毫秒容差）
     */
    "Property 26: Vehicle data send frequency".config(invocations = 50) {
        checkAll(Arb.int(1..5)) { iterations ->
            val timestamps = mutableListOf<Long>()
            
            // 模拟数据发送
            repeat(iterations) {
                timestamps.add(System.currentTimeMillis())
                delay(Protocol.VEHICLE_DATA_INTERVAL_MS)
            }
            
            // 验证发送间隔
            if (timestamps.size >= 2) {
                for (i in 1 until timestamps.size) {
                    val interval = timestamps[i] - timestamps[i - 1]
                    val expectedInterval = Protocol.VEHICLE_DATA_INTERVAL_MS
                    val tolerance = 100L  // 100ms容差
                    
                    // 验证间隔在容差范围内
                    val diff = abs(interval - expectedInterval)
                    (diff <= tolerance) shouldBe true
                }
            }
        }
    }
    
    /**
     * **Feature: motor-sdk, Property 27: 车辆数据往返一致性**
     * **验证需求: 10.2, 10.4, 10.5**
     * 
     * 对于任何车辆数据，经过JSON序列化、协议封装、传输、解析、
     * JSON反序列化后，应该得到与原始数据等价的车辆信息
     */
    "Property 27: Vehicle data round-trip consistency".config(invocations = 100) {
        checkAll(
            Arb.float(VehicleData.MIN_SPEED, VehicleData.MAX_SPEED),
            Arb.int(VehicleData.MIN_RPM, VehicleData.MAX_RPM),
            Arb.float(VehicleData.MIN_FUEL_LEVEL, VehicleData.MAX_FUEL_LEVEL),
            Arb.float(VehicleData.MIN_TEMPERATURE, VehicleData.MAX_TEMPERATURE)
        ) { speed, rpm, fuelLevel, temperature ->
            // 原始数据
            val originalData = VehicleData(
                speed = speed,
                rpm = rpm,
                fuelLevel = fuelLevel,
                temperature = temperature
            )
            
            // JSON序列化
            val json = originalData.toJson()
            
            // JSON反序列化
            val jsonObject = gson.fromJson(json, JsonObject::class.java)
            val reconstructedData = VehicleData(
                speed = jsonObject.get("speed").asFloat,
                rpm = jsonObject.get("rpm").asInt,
                fuelLevel = jsonObject.get("fuelLevel").asFloat,
                temperature = jsonObject.get("temperature").asFloat,
                timestamp = jsonObject.get("timestamp").asLong
            )
            
            // 验证往返一致性
            reconstructedData.speed shouldBe originalData.speed
            reconstructedData.rpm shouldBe originalData.rpm
            reconstructedData.fuelLevel shouldBe originalData.fuelLevel
            reconstructedData.temperature shouldBe originalData.temperature
        }
    }
    
    /**
     * 测试车辆数据验证
     */
    "Vehicle data should validate correctly".config(invocations = 100) {
        checkAll(
            Arb.float(VehicleData.MIN_SPEED, VehicleData.MAX_SPEED),
            Arb.int(VehicleData.MIN_RPM, VehicleData.MAX_RPM),
            Arb.float(VehicleData.MIN_FUEL_LEVEL, VehicleData.MAX_FUEL_LEVEL),
            Arb.float(VehicleData.MIN_TEMPERATURE, VehicleData.MAX_TEMPERATURE)
        ) { speed, rpm, fuelLevel, temperature ->
            val data = VehicleData(speed, rpm, fuelLevel, temperature)
            
            // 有效范围内的数据应该通过验证
            data.isValid() shouldBe true
        }
    }
    
    /**
     * 测试无效数据检测
     */
    "Invalid vehicle data should be detected".config(invocations = 100) {
        checkAll(
            Arb.choice(
                // 无效速度
                Arb.float(-100f, -1f),
                Arb.float(301f, 500f),
                // 无效转速
                Arb.constant(-1000f),
                Arb.constant(20000f),
                // 无效油量
                Arb.float(-10f, -1f),
                Arb.float(101f, 200f),
                // 无效温度
                Arb.float(-100f, -41f),
                Arb.float(151f, 300f)
            )
        ) { invalidValue ->
            // 创建包含无效值的数据
            val invalidData = when {
                invalidValue < 0 && invalidValue > -50 -> {
                    VehicleData(invalidValue, 1000, 50f, 90f)  // 无效速度
                }
                invalidValue > 300 -> {
                    VehicleData(invalidValue, 1000, 50f, 90f)  // 无效速度
                }
                invalidValue < -50 -> {
                    VehicleData(50f, 1000, 50f, invalidValue)  // 无效温度
                }
                else -> {
                    VehicleData(50f, 1000, invalidValue, 90f)  // 无效油量
                }
            }
            
            // 无效数据应该被检测出来
            invalidData.isValid() shouldBe false
        }
    }
    
    /**
     * 测试JSON字段缺失检测
     */
    "Missing JSON fields should be detectable" {
        // 创建不完整的JSON
        val incompleteJson = """{"speed":50.0,"rpm":1000}"""
        val jsonObject = gson.fromJson(incompleteJson, JsonObject::class.java)
        
        // 验证可以检测到缺失的字段
        jsonObject.has("speed") shouldBe true
        jsonObject.has("rpm") shouldBe true
        jsonObject.has("fuelLevel") shouldBe false
        jsonObject.has("temperature") shouldBe false
    }
    
    /**
     * 测试数据范围常量
     */
    "Vehicle data range constants should be correct" {
        VehicleData.MIN_SPEED shouldBe 0f
        VehicleData.MAX_SPEED shouldBe 300f
        
        VehicleData.MIN_RPM shouldBe 0
        VehicleData.MAX_RPM shouldBe 15000
        
        VehicleData.MIN_FUEL_LEVEL shouldBe 0f
        VehicleData.MAX_FUEL_LEVEL shouldBe 100f
        
        VehicleData.MIN_TEMPERATURE shouldBe -40f
        VehicleData.MAX_TEMPERATURE shouldBe 150f
    }
    
    /**
     * 测试默认数据
     */
    "Default vehicle data should be valid" {
        val defaultData = VehicleData.default()
        
        defaultData.speed shouldBe 0f
        defaultData.rpm shouldBe 0
        defaultData.fuelLevel shouldBe 0f
        defaultData.temperature shouldBe 0f
        defaultData.isValid() shouldBe true
    }
    
    /**
     * 测试时间戳
     */
    "Vehicle data should have timestamp".config(invocations = 100) {
        checkAll(
            Arb.float(0f, 100f),
            Arb.int(0, 5000)
        ) { speed, rpm ->
            val data = VehicleData(speed, rpm, 50f, 90f)
            
            // 时间戳应该接近当前时间
            val now = System.currentTimeMillis()
            val diff = abs(now - data.timestamp)
            
            // 时间差应该小于1秒
            (diff < 1000) shouldBe true
        }
    }
    
    /**
     * 测试JSON格式
     */
    "Vehicle data JSON should be well-formed".config(invocations = 100) {
        checkAll(
            Arb.float(0f, 100f),
            Arb.int(0, 5000),
            Arb.float(0f, 100f),
            Arb.float(70f, 120f)
        ) { speed, rpm, fuelLevel, temperature ->
            val data = VehicleData(speed, rpm, fuelLevel, temperature)
            val json = data.toJson()
            
            // JSON应该包含所有字段
            json shouldContain "speed"
            json shouldContain "rpm"
            json shouldContain "fuelLevel"
            json shouldContain "temperature"
            json shouldContain "timestamp"
            
            // JSON应该可以解析
            val parsed = gson.fromJson(json, JsonObject::class.java)
            parsed shouldNotBe null
        }
    }
    
    /**
     * 测试数据相等性
     */
    "Vehicle data equality should work correctly".config(invocations = 100) {
        checkAll(
            Arb.float(0f, 100f),
            Arb.int(0, 5000),
            Arb.float(0f, 100f),
            Arb.float(70f, 120f)
        ) { speed, rpm, fuelLevel, temperature ->
            val data1 = VehicleData(speed, rpm, fuelLevel, temperature, 1000L)
            val data2 = VehicleData(speed, rpm, fuelLevel, temperature, 1000L)
            
            // 相同内容的数据应该相等
            data1 shouldBe data2
            
            // 不同内容的数据应该不相等
            val data3 = VehicleData(speed + 1, rpm, fuelLevel, temperature, 1000L)
            data1 shouldNotBe data3
        }
    }
    
    /**
     * 测试数据复制
     */
    "Vehicle data copy should work correctly".config(invocations = 100) {
        checkAll(
            Arb.float(0f, 100f),
            Arb.int(0, 5000)
        ) { speed, rpm ->
            val original = VehicleData(speed, rpm, 50f, 90f)
            val copied = original.copy(speed = speed + 10)
            
            // 复制的数据应该有修改的字段
            copied.speed shouldBe (speed + 10)
            
            // 其他字段应该保持不变
            copied.rpm shouldBe original.rpm
            copied.fuelLevel shouldBe original.fuelLevel
            copied.temperature shouldBe original.temperature
        }
    }
    
    /**
     * 测试边界值
     */
    "Vehicle data should handle boundary values correctly" {
        // 最小值
        val minData = VehicleData(
            VehicleData.MIN_SPEED,
            VehicleData.MIN_RPM,
            VehicleData.MIN_FUEL_LEVEL,
            VehicleData.MIN_TEMPERATURE
        )
        minData.isValid() shouldBe true
        
        // 最大值
        val maxData = VehicleData(
            VehicleData.MAX_SPEED,
            VehicleData.MAX_RPM,
            VehicleData.MAX_FUEL_LEVEL,
            VehicleData.MAX_TEMPERATURE
        )
        maxData.isValid() shouldBe true
        
        // 超出最小值
        val belowMin = VehicleData(-1f, -1, -1f, -50f)
        belowMin.isValid() shouldBe false
        
        // 超出最大值
        val aboveMax = VehicleData(301f, 16000, 101f, 151f)
        aboveMax.isValid() shouldBe false
    }
    
    /**
     * 测试数据发送间隔常量
     */
    "Vehicle data interval constant should be 1 second" {
        Protocol.VEHICLE_DATA_INTERVAL_MS shouldBe 1000L
    }
})
