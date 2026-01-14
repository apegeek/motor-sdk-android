package com.motor.sdk.sender.protocol

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.*
import io.kotest.property.checkAll
import com.google.gson.JsonParser
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 协议编码器属性测试
 * 使用Kotest Property Testing验证编码器的正确性属性
 */
class ProtocolEncoderPropertyTest : StringSpec({
    
    val encoder = ProtocolEncoder()
    
    /**
     * **Feature: motor-sdk, Property 10: 指令包封装格式正确性**
     * **验证需求: 5.1**
     * 
     * 对于任何JSON指令数据，封装后的数据包应该包含正确的Header（"EY"）、
     * Length字段（大端序）和完整的JSON Payload
     */
    "Property 10: 指令包封装格式正确性" {
        checkAll(100, Arb.string(1..1000)) { jsonContent ->
            val json = """{"data":"$jsonContent"}"""
            val packet = encoder.encodeCommandPacket(json)
            
            // 验证最小长度
            packet.size shouldNotBe 0
            packet.size shouldBe (2 + 4 + 4 + json.toByteArray(Charsets.UTF_8).size)
            
            // 验证Header "EY"
            packet[0] shouldBe 0x45.toByte() // 'E'
            packet[1] shouldBe 0x59.toByte() // 'Y'
            
            // 验证Length字段（大端序）
            val buffer = ByteBuffer.wrap(packet, 2, 4)
            buffer.order(ByteOrder.BIG_ENDIAN)
            val length = buffer.int
            
            // 验证JSON Payload完整性
            val jsonBytes = json.toByteArray(Charsets.UTF_8)
            length shouldBe jsonBytes.size
            
            val streamLenBuffer = ByteBuffer.wrap(packet, 6, 4).order(ByteOrder.BIG_ENDIAN)
            streamLenBuffer.int shouldBe 0

            val payloadStart = 10
            val extractedJson = packet.copyOfRange(payloadStart, payloadStart + length)
            extractedJson shouldBe jsonBytes
        }
    }
    
    /**
     * **Feature: motor-sdk, Property 11: 指令包长度字段准确性**
     * **验证需求: 5.2**
     * 
     * 对于任何指令包，Length字段的值应该精确等于JSON Payload的字节长度
     */
    "Property 11: 指令包长度字段准确性" {
        checkAll(100, Arb.string(0..5000)) { content ->
            val json = if (content.isEmpty()) "{}" else """{"msg":"$content"}"""
            val packet = encoder.encodeCommandPacket(json)
            
            // 读取Length字段
            val buffer = ByteBuffer.wrap(packet, 2, 4)
            buffer.order(ByteOrder.BIG_ENDIAN)
            val declaredLength = buffer.int
            
            // 计算实际JSON字节长度
            val actualLength = json.toByteArray(Charsets.UTF_8).size
            
            // 验证长度字段准确性
            declaredLength shouldBe actualLength
            
            // 验证总包长度
            packet.size shouldBe (10 + actualLength)
        }
    }
    
    /**
     * **Feature: motor-sdk, Property 14: 视频包封装格式正确性**
     * **验证需求: 6.1**
     * 
     * 对于任何H.264 NALU数据，封装后的数据包应该包含正确的Sync Word（0xAA 0xBB 0xCC）、
     * Type、PayloadSize（小端序）、Timestamp和完整的NALU数据
     */
    "Property 14: 视频包封装格式正确性" {
        checkAll(100, 
            Arb.byteArray(Arb.int(1..10000), Arb.byte()),
            Arb.int(1..Int.MAX_VALUE)  // Timestamp > 0 to avoid relative time calculation
        ) { nalu, timestamp ->
            val packet = encoder.encodeVideoPacket(nalu, timestamp.toLong())
            
            // 验证最小长度
            packet.size shouldBe (12 + 4 + nalu.size)
            
            // 验证Sync Word
            packet[0] shouldBe 0xAA.toByte()
            packet[1] shouldBe 0xBB.toByte()
            packet[2] shouldBe 0xCC.toByte()
            
            // 验证Type
            packet[3] shouldBe Protocol.VIDEO_TYPE_DATA
            
            packet[4] shouldBe 0x00.toByte()
            packet[5] shouldBe 0x00.toByte()
            packet[6] shouldBe 0x00.toByte()
            packet[7] shouldBe 0x00.toByte()

            val buffer = ByteBuffer.wrap(packet, 8, 4).order(ByteOrder.LITTLE_ENDIAN)
            val bodyLength = buffer.int
            bodyLength shouldBe (4 + nalu.size)

            val extractedTimestamp = ByteBuffer.wrap(packet, 12, 4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .int
            extractedTimestamp shouldBe timestamp
            
            // 验证NALU数据完整性
            val extractedNalu = packet.copyOfRange(16, 16 + nalu.size)
            extractedNalu shouldBe nalu
        }
    }
    
    /**
     * **Feature: motor-sdk, Property 15: 视频包长度字段准确性**
     * **验证需求: 6.2**
     * 
     * 对于任何视频包，PayloadSize字段的值应该精确等于H.264 NALU的字节长度
     */
    "Property 15: 视频包长度字段准确性" {
        checkAll(100, 
            Arb.byteArray(Arb.int(0..20000), Arb.byte()),
            Arb.int(0..Int.MAX_VALUE)
        ) { nalu, timestamp ->
            val packet = encoder.encodeVideoPacket(nalu, timestamp.toLong())
            
            // 读取PayloadSize字段（小端序）
            val buffer = ByteBuffer.wrap(packet, 8, 4)
            buffer.order(ByteOrder.LITTLE_ENDIAN)
            val declaredSize = buffer.int
            
            // 验证PayloadSize准确性
            declaredSize shouldBe (4 + nalu.size)
            
            // 验证总包长度
            packet.size shouldBe (12 + 4 + nalu.size)
        }
    }
    
    /**
     * **Feature: motor-sdk, Property 8: 心跳包格式正确性**
     * **验证需求: 4.2**
     * 
     * 对于任何发送的心跳包，应该包含正确的Header（0xAF 0xBB 0xCC）、
     * Function Code（0x0F）和JSON Payload（{"EYLINKheart": "Mapheart"}）
     */
    "Property 8: 心跳包格式正确性" {
        checkAll(100, Arb.constant(Unit)) { _ ->
            val packet = encoder.encodeHeartbeat()
            
            // 验证Sync Word
            packet[0] shouldBe 0xAF.toByte()
            packet[1] shouldBe 0xBB.toByte()
            packet[2] shouldBe 0xCC.toByte()
            
            // 验证Function Code
            packet[3] shouldBe 0x0F.toByte()
            
            // 验证Reserved字段（4字节全0）
            packet[4] shouldBe 0x00.toByte()
            packet[5] shouldBe 0x00.toByte()
            packet[6] shouldBe 0x00.toByte()
            packet[7] shouldBe 0x00.toByte()
            
            // 验证Length字段（小端序）
            val buffer = ByteBuffer.wrap(packet, 8, 4)
            buffer.order(ByteOrder.LITTLE_ENDIAN)
            val length = buffer.int
            
            // 验证JSON Payload
            val expectedJson = Protocol.HEARTBEAT_JSON_MAP
            val expectedBytes = expectedJson.toByteArray(Charsets.UTF_8)
            length shouldBe expectedBytes.size
            
            val extractedJson = packet.copyOfRange(12, 12 + length)
            extractedJson shouldBe expectedBytes
            
            // 验证JSON内容可解析
            val jsonStr = String(extractedJson, Charsets.UTF_8)
            val jsonObj = JsonParser.parseString(jsonStr).asJsonObject
            jsonObj.get("EYLINKheart").asString shouldBe "Mapheart"
        }
    }
    
    /**
     * 测试自定义心跳JSON
     */
    "心跳包支持自定义JSON" {
        checkAll(100, Arb.string(1..500)) { customContent ->
            val customJson = """{"custom":"$customContent"}"""
            val packet = encoder.encodeHeartbeat(customJson)
            
            // 验证基本格式
            packet[0] shouldBe 0xAF.toByte()
            packet[1] shouldBe 0xBB.toByte()
            packet[2] shouldBe 0xCC.toByte()
            packet[3] shouldBe 0x0F.toByte()
            
            // 验证自定义JSON
            val buffer = ByteBuffer.wrap(packet, 8, 4)
            buffer.order(ByteOrder.LITTLE_ENDIAN)
            val length = buffer.int
            
            val extractedJson = String(packet.copyOfRange(12, 12 + length), Charsets.UTF_8)
            extractedJson shouldBe customJson
        }
    }
    
    /**
     * 测试投屏开始指令格式
     */
    "投屏开始指令格式正确" {
        val packet = encoder.encodeStartMirrorCommand()
        
        // 验证长度（12字节Header + 4字节Body = 16字节）
        packet.size shouldBe 16
        
        // 验证Sync Word
        packet[0] shouldBe 0xAA.toByte()
        packet[1] shouldBe 0xBB.toByte()
        packet[2] shouldBe 0xCC.toByte()
        
        // 验证Type为0x04
        packet[3] shouldBe Protocol.VIDEO_TYPE_START_MIRROR
        
        // 验证Reserved为0
        val reservedBuffer = ByteBuffer.wrap(packet, 4, 4)
        reservedBuffer.order(ByteOrder.LITTLE_ENDIAN)
        reservedBuffer.int shouldBe 0
        
        // 验证PayloadSize为4
        val lengthBuffer = ByteBuffer.wrap(packet, 8, 4)
        lengthBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val payloadSize = lengthBuffer.int
        payloadSize shouldBe 4
        
        // 验证Body内容 (默认 VIDEO_WIDTH x VIDEO_HEIGHT)
        // 注意：bdSDK 要求宽在前(较小值)，高在后(较大值)
        val bodyBuffer = ByteBuffer.wrap(packet, 12, 4)
        bodyBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val width = bodyBuffer.short.toInt() and 0xFFFF
        val height = bodyBuffer.short.toInt() and 0xFFFF
        
        val expectedMin = kotlin.math.min(Protocol.VIDEO_WIDTH, Protocol.VIDEO_HEIGHT)
        val expectedMax = kotlin.math.max(Protocol.VIDEO_WIDTH, Protocol.VIDEO_HEIGHT)
        
        width shouldBe expectedMin
        height shouldBe expectedMax
    }
    
    /**
     * Property: StartMirror command sorts width/height as min/max
     */
    "Property: StartMirror command sorts width/height as min/max" {
        checkAll(100, Arb.int(100..2000), Arb.int(100..2000)) { w, h ->
             val packet = encoder.encodeStartMirrorCommand(w, h)
             val bodyBuffer = ByteBuffer.wrap(packet, 12, 4).order(ByteOrder.LITTLE_ENDIAN)
             val width = bodyBuffer.short.toInt() and 0xFFFF
             val height = bodyBuffer.short.toInt() and 0xFFFF
             
             width shouldBe kotlin.math.min(w, h)
             height shouldBe kotlin.math.max(w, h)
        }
    }
    
    /**
     * 测试投屏停止指令格式
     */
    "投屏停止指令格式正确" {
        val packet = encoder.encodeStopMirrorCommand()
        
        // 验证长度（12字节）
        packet.size shouldBe 12
        
        // 验证Sync Word
        packet[0] shouldBe 0xAA.toByte()
        packet[1] shouldBe 0xBB.toByte()
        packet[2] shouldBe 0xCC.toByte()
        
        // 验证Type为0x05
        packet[3] shouldBe Protocol.VIDEO_TYPE_STOP_MIRROR
        
        // 验证Reserved为0
        val reservedBuffer = ByteBuffer.wrap(packet, 4, 4)
        reservedBuffer.order(ByteOrder.LITTLE_ENDIAN)
        reservedBuffer.int shouldBe 0
        
        // 验证PayloadSize为0
        val lengthBuffer = ByteBuffer.wrap(packet, 8, 4)
        lengthBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val payloadSize = lengthBuffer.int
        payloadSize shouldBe 0
    }
})
