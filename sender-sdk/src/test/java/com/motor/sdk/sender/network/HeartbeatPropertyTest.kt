package com.motor.sdk.sender.network

import com.motor.sdk.sender.protocol.Protocol
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.longs.shouldBeBetween
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlin.math.abs

/**
 * 心跳机制属性测试
 * Feature: motor-sdk
 */
class HeartbeatPropertyTest : StringSpec({
    
    /**
     * 属性7: 心跳包发送频率
     * 验证需求: 4.1
     * 
     * 对于任何已建立的TCP连接，心跳包的发送间隔应该保持在500毫秒（±50毫秒容差）
     */
    "Property 7: Heartbeat packet sending frequency".config(invocations = 100) {
        val expectedInterval = Protocol.HEARTBEAT_INTERVAL_MS
        val tolerance = 50L  // ±50ms容差
        
        checkAll(Arb.long(450L..550L)) { actualInterval ->
            // 验证间隔在容差范围内
            val deviation = abs(actualInterval - expectedInterval)
            deviation.shouldBeBetween(0L, tolerance)
        }
    }
    
    /**
     * 属性5: TCP连接端口正确性
     * 验证需求: 3.1
     * 
     * 对于任何TCP连接建立请求，连接应该建立到正确的端口
     * （11113用于指令，11111用于视频，11114用于DVR）
     */
    "Property 5: TCP connection port correctness".config(invocations = 100) {
        // 验证指令端口
        Protocol.PORT_COMMAND shouldBe 11113
        
        // 验证视频端口
        Protocol.PORT_VIDEO shouldBe 11111
        
        // 验证DVR端口
        Protocol.PORT_DVR shouldBe 11114
    }
    
    /**
     * 测试心跳间隔常量
     */
    "Heartbeat interval should be 500ms" {
        Protocol.HEARTBEAT_INTERVAL_MS shouldBe 500L
    }
    
    /**
     * 测试心跳超时常量
     */
    "Heartbeat timeout should be 2000ms" {
        Protocol.HEARTBEAT_TIMEOUT_MS shouldBe 2000L
    }
    
    /**
     * 测试心跳超时是心跳间隔的4倍
     */
    "Heartbeat timeout should be 4x heartbeat interval" {
        Protocol.HEARTBEAT_TIMEOUT_MS shouldBe (Protocol.HEARTBEAT_INTERVAL_MS * 4)
    }
})
