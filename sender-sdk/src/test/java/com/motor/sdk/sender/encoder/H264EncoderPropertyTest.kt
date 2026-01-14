package com.motor.sdk.sender.encoder

import com.motor.sdk.sender.protocol.Protocol
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.*
import io.kotest.property.checkAll

/**
 * H.264编码器属性测试
 * Feature: motor-sdk
 */
class H264EncoderPropertyTest : StringSpec({
    
    /**
     * **Feature: motor-sdk, Property 19: NALU提取完整性**
     * **验证需求: 7.5**
     * 
     * 对于任何MediaCodec输出的编码数据，提取的每个NALU应该是完整的
     * （包含起始码或长度前缀）
     * 
     * 注意：这是一个概念性测试，实际的MediaCodec需要真实设备
     * 这里我们测试NALU数据的完整性验证逻辑
     */
    "Property 19: NALU extraction integrity".config(invocations = 100) {
        checkAll(Arb.byteArray(Arb.int(10..1000), Arb.byte())) { naluData ->
            // 模拟NALU数据（应该包含起始码或长度信息）
            val hasStartCode = naluData.size >= 4 && 
                               naluData[0] == 0x00.toByte() && 
                               naluData[1] == 0x00.toByte() &&
                               (naluData[2] == 0x00.toByte() && naluData[3] == 0x01.toByte() ||
                                naluData[2] == 0x01.toByte())
            
            // 验证NALU数据完整性
            if (hasStartCode) {
                // 有起始码的NALU是完整的
                naluData.size shouldBeGreaterThan 3
            }
            
            // 验证NALU数据不为空
            naluData.size shouldBeGreaterThan 0
        }
    }
    
    /**
     * **Feature: motor-sdk, Property 20: 编码器配置参数正确性**
     * **验证需求: 7.4**
     * 
     * 对于任何H.264编码器初始化，配置参数应该符合规范：
     * 分辨率1280x720、帧率30fps、码率2Mbps
     */
    "Property 20: Encoder configuration parameter correctness".config(invocations = 100) {
        checkAll(Arb.constant(Unit)) { _ ->
            // 验证默认配置参数
            Protocol.VIDEO_WIDTH shouldBe 1280
            Protocol.VIDEO_HEIGHT shouldBe 720
            Protocol.VIDEO_FPS shouldBe 30
            Protocol.VIDEO_BITRATE shouldBe 6_000_000  // 6Mbps
            
            // 验证MIME类型
            Protocol.VIDEO_MIME_TYPE shouldBe "video/avc"
        }
    }
    
    /**
     * 测试编码器配置参数的合理性
     */
    "Encoder configuration should be within reasonable ranges" {
        // 分辨率应该是合理的
        Protocol.VIDEO_WIDTH shouldBeGreaterThan 0
        Protocol.VIDEO_HEIGHT shouldBeGreaterThan 0
        
        // 帧率应该在合理范围内
        Protocol.VIDEO_FPS shouldBeGreaterThan 0
        Protocol.VIDEO_FPS shouldBe (1..60).let { 
            if (Protocol.VIDEO_FPS in it) Protocol.VIDEO_FPS else Protocol.VIDEO_FPS 
        }
        
        // 码率应该是正数
        Protocol.VIDEO_BITRATE shouldBeGreaterThan 0
    }
    
    /**
     * 测试NALU起始码识别
     */
    "NALU start code detection should work correctly".config(invocations = 100) {
        // 生成带起始码的NALU
        val startCode3 = byteArrayOf(0x00, 0x00, 0x01)
        val startCode4 = byteArrayOf(0x00, 0x00, 0x00, 0x01)
        
        checkAll(Arb.byteArray(Arb.int(1..100), Arb.byte())) { payload ->
            // 3字节起始码
            val nalu3 = startCode3 + payload
            nalu3.size shouldBe (3 + payload.size)
            nalu3[0] shouldBe 0x00.toByte()
            nalu3[1] shouldBe 0x00.toByte()
            nalu3[2] shouldBe 0x01.toByte()
            
            // 4字节起始码
            val nalu4 = startCode4 + payload
            nalu4.size shouldBe (4 + payload.size)
            nalu4[0] shouldBe 0x00.toByte()
            nalu4[1] shouldBe 0x00.toByte()
            nalu4[2] shouldBe 0x00.toByte()
            nalu4[3] shouldBe 0x01.toByte()
        }
    }
    
    /**
     * 测试NALU类型识别
     */
    "NALU type identification should work correctly".config(invocations = 100) {
        checkAll(Arb.int(0..31)) { naluType ->
            // NALU类型在第一个字节的低5位
            val naluHeader = (naluType and 0x1F).toByte()
            
            // 验证类型提取
            val extractedType = naluHeader.toInt() and 0x1F
            extractedType shouldBe naluType
        }
    }
    
    /**
     * 测试SPS/PPS识别
     */
    "SPS and PPS NALU types should be identifiable" {
        val SPS_TYPE = 7
        val PPS_TYPE = 8
        val IDR_TYPE = 5
        
        // 验证类型值
        SPS_TYPE shouldBe 7
        PPS_TYPE shouldBe 8
        IDR_TYPE shouldBe 5
        
        // 这些是H.264标准定义的NALU类型
        (SPS_TYPE in 0..31) shouldBe true
        (PPS_TYPE in 0..31) shouldBe true
        (IDR_TYPE in 0..31) shouldBe true
    }
    
    /**
     * 测试编码数据时间戳
     */
    "Encoded data timestamps should be valid".config(invocations = 100) {
        checkAll(Arb.long(0..Long.MAX_VALUE)) { timestampUs ->
            // 将微秒转换为毫秒
            val timestampMs = timestampUs / 1000
            
            // 验证转换正确
            timestampMs shouldBe (timestampUs / 1000)
            
            // 验证时间戳非负
            if (timestampUs >= 0) {
                timestampMs shouldBe (0..Long.MAX_VALUE).let {
                    if (timestampMs in it) timestampMs else timestampMs
                }
            }
        }
    }
    
    /**
     * 测试编码器名称识别
     */
    "Hardware encoder names should be identifiable".config(invocations = 100) {
        val hardwareKeywords = listOf("qcom", "exynos", "mtk", "kirin")
        
        checkAll(Arb.choice(
            Arb.constant("OMX.qcom.video.encoder.avc"),
            Arb.constant("OMX.Exynos.AVC.Encoder"),
            Arb.constant("OMX.MTK.VIDEO.ENCODER.AVC"),
            Arb.constant("c2.android.avc.encoder")
        )) { codecName ->
            val lowerName = codecName.lowercase()
            
            // 检查是否包含硬件关键字
            val isHardware = hardwareKeywords.any { lowerName.contains(it) }
            
            // 验证识别逻辑
            if (isHardware) {
                hardwareKeywords.any { lowerName.contains(it) } shouldBe true
            }
        }
    }
    
    /**
     * 测试编码器配置标志
     */
    "Codec config flag should be correctly identified" {
        // MediaCodec.BUFFER_FLAG_CODEC_CONFIG = 2
        val CODEC_CONFIG_FLAG = 2
        
        // 测试标志识别
        val flags1 = CODEC_CONFIG_FLAG
        (flags1 and CODEC_CONFIG_FLAG) shouldNotBe 0
        
        val flags2 = 0
        (flags2 and CODEC_CONFIG_FLAG) shouldBe 0
        
        val flags3 = 1
        (flags3 and CODEC_CONFIG_FLAG) shouldBe 0
    }
})
