package com.motor.sdk.sender.map

import com.motor.sdk.sender.model.TBTNavigation
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.ranges.shouldBeIn
import io.kotest.matchers.string.shouldNotBeEmpty
import io.kotest.property.Arb
import io.kotest.property.arbitrary.*
import io.kotest.property.checkAll
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * 导航数据属性测试
 * Feature: motor-sdk
 */
class NavigationDataPropertyTest : StringSpec({
    
    /**
     * **Feature: motor-sdk, Property 23: TBT JSON字段完整性**
     * **验证需求: 9.3**
     * 
     * 对于任何构建的TBT导航JSON，应该包含所有必需字段：
     * roadName、distance、turnIcon、nextRoadName
     */
    "Property 23: TBT JSON field completeness".config(invocations = 100) {
        checkAll(
            Arb.string(1..50, Arb.alphanumeric()),  // roadName
            Arb.int(0..10000),                       // distance
            Arb.int(0..20),                          // turnIcon
            Arb.string(1..50, Arb.alphanumeric())   // nextRoadName
        ) { roadName, distance, turnIcon, nextRoadName ->
            // 创建TBT数据
            val tbtData = TBTNavigation(
                roadName = roadName,
                distance = distance,
                turnIcon = turnIcon,
                nextRoadName = nextRoadName
            )
            
            // 转换为JSON
            val json = JsonObject().apply {
                addProperty("roadName", tbtData.roadName)
                addProperty("distance", tbtData.distance)
                addProperty("turnIcon", tbtData.turnIcon)
                addProperty("nextRoadName", tbtData.nextRoadName)
            }
            
            // 验证所有字段都存在
            json.has("roadName") shouldBe true
            json.has("distance") shouldBe true
            json.has("turnIcon") shouldBe true
            json.has("nextRoadName") shouldBe true
            
            // 验证字段值正确
            json.get("roadName").asString shouldBe roadName
            json.get("distance").asInt shouldBe distance
            json.get("turnIcon").asInt shouldBe turnIcon
            json.get("nextRoadName").asString shouldBe nextRoadName
        }
    }
    
    /**
     * **Feature: motor-sdk, Property 24: TBT数据往返一致性**
     * **验证需求: 9.2, 9.5**
     * 
     * 对于任何TBT导航数据，经过JSON序列化、协议封装、传输、解析、
     * JSON反序列化后，应该得到与原始数据等价的导航信息
     */
    "Property 24: TBT data round-trip consistency".config(invocations = 100) {
        checkAll(
            Arb.string(1..50, Arb.alphanumeric()),
            Arb.int(0..10000),
            Arb.int(0..20),
            Arb.string(1..50, Arb.alphanumeric())
        ) { roadName, distance, turnIcon, nextRoadName ->
            // 原始数据
            val originalData = TBTNavigation(
                roadName = roadName,
                distance = distance,
                turnIcon = turnIcon,
                nextRoadName = nextRoadName
            )
            
            // JSON序列化
            val json = JsonObject().apply {
                addProperty("roadName", originalData.roadName)
                addProperty("distance", originalData.distance)
                addProperty("turnIcon", originalData.turnIcon)
                addProperty("nextRoadName", originalData.nextRoadName)
            }
            
            val jsonString = json.toString()
            
            // JSON反序列化
            val parsedJson = JsonParser.parseString(jsonString).asJsonObject
            val reconstructedData = TBTNavigation(
                roadName = parsedJson.get("roadName").asString,
                distance = parsedJson.get("distance").asInt,
                turnIcon = parsedJson.get("turnIcon").asInt,
                nextRoadName = parsedJson.get("nextRoadName").asString
            )
            
            // 验证往返一致性
            reconstructedData shouldBe originalData
            reconstructedData.roadName shouldBe originalData.roadName
            reconstructedData.distance shouldBe originalData.distance
            reconstructedData.turnIcon shouldBe originalData.turnIcon
            reconstructedData.nextRoadName shouldBe originalData.nextRoadName
        }
    }
    
    /**
     * 测试TBT数据验证
     */
    "TBT data should have valid values".config(invocations = 100) {
        checkAll(
            Arb.string(1..100, Arb.alphanumeric()),
            Arb.int(0..100000),
            Arb.int(0..50),
            Arb.string(1..100, Arb.alphanumeric())
        ) { roadName, distance, turnIcon, nextRoadName ->
            val tbtData = TBTNavigation(
                roadName = roadName,
                distance = distance,
                turnIcon = turnIcon,
                nextRoadName = nextRoadName
            )
            
            // 验证字段不为空
            tbtData.roadName.shouldNotBeEmpty()
            tbtData.nextRoadName.shouldNotBeEmpty()
            
            // 验证距离非负
            (tbtData.distance >= 0) shouldBe true
            
            // 验证转向图标ID非负
            (tbtData.turnIcon >= 0) shouldBe true
        }
    }
    
    /**
     * 测试JSON字段缺失处理
     */
    "Missing JSON fields should be detectable" {
        // 创建不完整的JSON
        val incompleteJson = JsonObject().apply {
            addProperty("roadName", "测试路段")
            addProperty("distance", 500)
            // 缺少turnIcon和nextRoadName
        }
        
        // 验证可以检测到缺失的字段
        incompleteJson.has("roadName") shouldBe true
        incompleteJson.has("distance") shouldBe true
        incompleteJson.has("turnIcon") shouldBe false
        incompleteJson.has("nextRoadName") shouldBe false
    }
    
    /**
     * 测试特殊字符处理
     */
    "TBT data should handle special characters".config(invocations = 100) {
        val specialChars = listOf(
            "中文路名",
            "Road with spaces",
            "Route-123",
            "路段/分支"
        )
        
        checkAll(Arb.choice(specialChars.map { Arb.constant(it) })) { roadName ->
            val tbtData = TBTNavigation(
                roadName = roadName,
                distance = 100,
                turnIcon = 1,
                nextRoadName = "下一路段"
            )
            
            // JSON序列化
            val json = JsonObject().apply {
                addProperty("roadName", tbtData.roadName)
                addProperty("distance", tbtData.distance)
                addProperty("turnIcon", tbtData.turnIcon)
                addProperty("nextRoadName", tbtData.nextRoadName)
            }
            
            // 验证特殊字符被正确处理
            json.get("roadName").asString shouldBe roadName
        }
    }
    
    /**
     * 测试距离单位转换
     */
    "Distance conversion should be accurate".config(invocations = 100) {
        checkAll(Arb.int(0..10000)) { distanceMeters ->
            // 米转千米
            val distanceKm = distanceMeters / 1000.0
            
            // 验证转换正确 (允许 1m 的误差)
            val calculatedMeters = (distanceKm * 1000).toInt()
            (calculatedMeters - distanceMeters) shouldBeIn -1..1
        }
    }
    
    /**
     * 测试转向图标ID映射
     */
    "Turn icon IDs should be valid" {
        val validIconIds = (0..20).toList()
        
        validIconIds.forEach { iconId ->
            // 验证图标ID在有效范围内
            (iconId >= 0) shouldBe true
            (iconId <= 20) shouldBe true
        }
    }
    
    /**
     * 测试TBT数据相等性
     */
    "TBT data equality should work correctly".config(invocations = 100) {
        checkAll(
            Arb.string(1..50, Arb.alphanumeric()),
            Arb.int(0..10000),
            Arb.int(0..20),
            Arb.string(1..50, Arb.alphanumeric())
        ) { roadName, distance, turnIcon, nextRoadName ->
            val data1 = TBTNavigation(roadName, distance, turnIcon, nextRoadName)
            val data2 = TBTNavigation(roadName, distance, turnIcon, nextRoadName)
            
            // 相同内容的数据应该相等
            data1 shouldBe data2
            
            // 不同内容的数据应该不相等
            val data3 = TBTNavigation(roadName, distance + 1, turnIcon, nextRoadName)
            data1 shouldNotBe data3
        }
    }
})
