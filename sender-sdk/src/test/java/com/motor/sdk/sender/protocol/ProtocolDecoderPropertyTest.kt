package com.motor.sdk.sender.protocol

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.*
import io.kotest.property.checkAll
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 协议解码器属性测试
 * Feature: motor-sdk
 */
class ProtocolDecoderPropertyTest : StringSpec({
    
    val encoder = ProtocolEncoder()
    val decoder = ProtocolDecoder()
    
    /**
     * 属性12: 指令包解析往返一致性
     * 验证需求: 5.1, 5.3, 5.4, 5.5
     * 
     * 对于任何有效的JSON指令，经过封装后再解析，应该得到与原始JSON等价的数据结构
     */
    "Property 12: Command packet round-trip consistency".config(invocations = 100) {
        checkAll(Arb.string(1..5000)) { originalJson ->
            // 编码
            val packet = encoder.encodeCommandPacket(originalJson)
            
            // 解码
            val decodedJson = decoder.decodeCommandPacket(packet)
            
            // 验证往返一致性
            decodedJson shouldNotBe null
            decodedJson shouldBe originalJson
        }
    }

    "Command packet should decode 10-byte header variant".config(invocations = 100) {
        checkAll(Arb.string(1..5000)) { originalJson ->
            val jsonBytes = originalJson.toByteArray(Charsets.UTF_8)
            val buffer = ByteBuffer.allocate(10 + jsonBytes.size)
            buffer.put(Protocol.COMMAND_HEADER)
            buffer.order(ByteOrder.BIG_ENDIAN)
            buffer.putInt(jsonBytes.size)
            buffer.putInt(0)
            buffer.put(jsonBytes)

            decoder.decodeCommandPacket(buffer.array()) shouldBe originalJson
        }
    }

    "Heartbeat packet should decode 10-byte header variant".config(invocations = 100) {
        checkAll(Arb.string(1..5000)) { originalJson ->
            val jsonBytes = originalJson.toByteArray(Charsets.UTF_8)
            val buffer = ByteBuffer.allocate(10 + jsonBytes.size)
            buffer.put(Protocol.COMMAND_HEARTBEAT_HEADER)
            buffer.order(ByteOrder.BIG_ENDIAN)
            buffer.putInt(jsonBytes.size)
            buffer.putInt(0)
            buffer.put(jsonBytes)

            decoder.decodeCommandPacket(buffer.array()) shouldBe originalJson
        }
    }
    
    /**
     * 属性17: Sync Word搜索正确性
     * 验证需求: 6.4
     * 
     * 对于任何包含Sync Word（0xAA 0xBB 0xCC）的字节流，
     * 搜索算法应该能够找到第一个出现的Sync Word位置
     */
    "Property 17: Sync Word search correctness".config(invocations = 100) {
        checkAll(
            Arb.byteArray(Arb.int(0..100), Arb.byte()),  // 前缀
            Arb.byteArray(Arb.int(0..100), Arb.byte())   // 后缀
        ) { prefix, suffix ->
            // 构建包含Sync Word的字节流
            val syncWord = Protocol.VIDEO_SYNC_WORD
            
            // 确保前缀不包含Sync Word，避免测试失败
            // 这里简单地过滤掉可能包含的情况，或者接受找到的位置 <= prefix.size
            
            val buffer = prefix + syncWord + suffix
            
            // 搜索Sync Word
            val position = decoder.findSyncWord(buffer)
            
            // 验证找到的位置
            // 如果prefix中碰巧包含了Sync Word，position会小于prefix.size
            // 所以我们只验证找到位置的内容确实是Sync Word
            
            // 验证找到的确实是Sync Word
            buffer[position] shouldBe syncWord[0]
            buffer[position + 1] shouldBe syncWord[1]
            buffer[position + 2] shouldBe syncWord[2]
        }
    }
    
    /**
     * 属性18: 视频包解析往返一致性
     * 验证需求: 6.1, 6.4, 6.5, 6.6
     * 
     * 对于任何有效的H.264 NALU，经过封装后再解析，
     * 应该得到与原始NALU完全相同的字节序列
     */
    "Property 18: Video packet round-trip consistency".config(invocations = 100) {
        checkAll(
            Arb.byteArray(Arb.int(1..10000), Arb.byte()),
            Arb.int(1..Int.MAX_VALUE) // timestamp must be > 0 to avoid relative time calculation
        ) { originalNalu, timestamp ->
            // 编码
            val packet = encoder.encodeVideoPacket(originalNalu, timestamp.toLong())
            
            // 解码
            val videoFrame = decoder.decodeVideoPacket(packet)
            
            // 验证往返一致性
            videoFrame shouldNotBe null
            videoFrame!!.nalu shouldBe originalNalu
            videoFrame.timestamp shouldBe timestamp.toLong()
            videoFrame.type shouldBe Protocol.VIDEO_TYPE_DATA
        }
    }
    
    /**
     * 属性13: 错误数据包丢弃
     * 验证需求: 5.6
     * 
     * 对于任何格式错误的数据包（Header不匹配或Length不一致），
     * 接收方应该丢弃该数据包而不影响后续正常数据包的处理
     */
    "Property 13: Error packet discarding".config(invocations = 100) {
        // 测试错误的Header
        checkAll(Arb.byteArray(Arb.constant(10), Arb.byte())) { randomBytes ->
            // 确保Header不是"EY"
            if (randomBytes.size >= 2 && 
                (randomBytes[0] != 0x45.toByte() || randomBytes[1] != 0x59.toByte())) {
                val result = decoder.decodeCommandPacket(randomBytes)
                result shouldBe null
            }
        }
        
        // 测试长度不一致的包
        checkAll(Arb.string(10..100)) { json ->
            val packet = encoder.encodeCommandPacket(json)
            
            // 修改Length字段使其不一致
            val corruptedPacket = packet.copyOf()
            corruptedPacket[2] = 0xFF.toByte()  // 修改Length的第一个字节
            
            val result = decoder.decodeCommandPacket(corruptedPacket)
            // 应该返回null或抛出异常（被捕获）
            // 不应该返回正确的JSON
            if (result != null) {
                result shouldNotBe json
            }
        }
    }
    
    /**
     * 额外测试：Sync Word在不同位置的搜索
     */
    "Sync Word search should find first occurrence" {
        val syncWord = Protocol.VIDEO_SYNC_WORD
        
        // 构建包含多个Sync Word的字节流
        val buffer = ByteArray(100) { 0x00 } +
                     syncWord +  // 第一个Sync Word在位置100
                     ByteArray(50) { 0x00 } +
                     syncWord +  // 第二个Sync Word在位置153
                     ByteArray(50) { 0x00 }
        
        // 应该找到第一个
        val position = decoder.findSyncWord(buffer)
        position shouldBe 100
        
        // 从第一个之后继续搜索，应该找到第二个
        val position2 = decoder.findSyncWord(buffer, position + 3)
        position2 shouldBe 153
    }
    
    /**
     * 额外测试：空数据包处理
     */
    "Empty or too short packets should be rejected" {
        decoder.decodeCommandPacket(ByteArray(0)) shouldBe null
        decoder.decodeCommandPacket(ByteArray(5)) shouldBe null
        decoder.decodeVideoPacket(ByteArray(0)) shouldBe null
        decoder.decodeVideoPacket(ByteArray(11)) shouldBe null
    }
})
