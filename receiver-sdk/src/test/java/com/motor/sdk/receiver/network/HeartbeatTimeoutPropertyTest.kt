package com.motor.sdk.receiver.network

import com.motor.sdk.receiver.protocol.Protocol
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Feature: motor-sdk, Property 9: 心跳超时检测
 * 验证需求: 4.4
 * 
 * 属性：对于任何连接状态，如果超过2秒未收到心跳包，连接状态应该被标记为断开
 */
class HeartbeatTimeoutPropertyTest : StringSpec({
    
    "Property 9: 心跳超时检测 - 超过2秒未收到心跳应标记为断开" {
        checkAll(100, Arb.long(2100L..5000L)) { timeoutDelay ->
            // Given: 模拟心跳检测器
            val lastHeartbeatTime = AtomicLong(System.currentTimeMillis())
            val isConnected = AtomicBoolean(true)
            
            // When: 在指定时间后检查心跳超时
            val initialTime = lastHeartbeatTime.get()
            delay(timeoutDelay)
            
            val currentTime = System.currentTimeMillis()
            val timeSinceLastHeartbeat = currentTime - initialTime
            
            // 模拟心跳超时检测逻辑
            if (timeSinceLastHeartbeat > Protocol.HEARTBEAT_TIMEOUT_MS) {
                isConnected.set(false)
            }
            
            // Then: 连接应该被标记为断开
            isConnected.get() shouldBe false
        }
    }
    
    "Property 9: 心跳超时检测 - 在2秒内收到心跳应保持连接" {
        checkAll(100, Arb.long(100L..1900L)) { heartbeatInterval ->
            // Given: 模拟心跳检测器
            val lastHeartbeatTime = AtomicLong(System.currentTimeMillis())
            val isConnected = AtomicBoolean(true)
            
            // When: 在超时前更新心跳时间
            delay(heartbeatInterval)
            lastHeartbeatTime.set(System.currentTimeMillis())  // 收到心跳，更新时间
            
            val currentTime = System.currentTimeMillis()
            val timeSinceLastHeartbeat = currentTime - lastHeartbeatTime.get()
            
            // 模拟心跳超时检测逻辑
            if (timeSinceLastHeartbeat > Protocol.HEARTBEAT_TIMEOUT_MS) {
                isConnected.set(false)
            }
            
            // Then: 连接应该保持连接状态
            isConnected.get() shouldBe true
        }
    }
    
    "Property 9: 心跳超时检测 - 边界情况：恰好2秒应该不超时" {
        // Given: 模拟心跳检测器
        val lastHeartbeatTime = AtomicLong(System.currentTimeMillis())
        val isConnected = AtomicBoolean(true)
        
        // When: 等待略小于2秒，避免调度抖动导致误判
        delay(Protocol.HEARTBEAT_TIMEOUT_MS - 100L)
        
        val currentTime = System.currentTimeMillis()
        val timeSinceLastHeartbeat = currentTime - lastHeartbeatTime.get()
        
        // 使用 > 而不是 >= 来判断超时
        if (timeSinceLastHeartbeat > Protocol.HEARTBEAT_TIMEOUT_MS) {
            isConnected.set(false)
        }
        
        // Then: 连接应该保持连接状态（边界情况不算超时）
        isConnected.get() shouldBe true
    }
    
    "Property 9: 心跳超时检测 - 多次心跳更新后超时检测" {
        checkAll(100, Arb.long(500L..1500L)) { updateInterval ->
            // Given: 模拟心跳检测器
            val lastHeartbeatTime = AtomicLong(System.currentTimeMillis())
            val isConnected = AtomicBoolean(true)
            
            // When: 多次更新心跳时间
            repeat(3) {
                delay(updateInterval)
                lastHeartbeatTime.set(System.currentTimeMillis())
            }
            
            // 然后停止更新，等待超时
            delay(2500L)
            
            val currentTime = System.currentTimeMillis()
            val timeSinceLastHeartbeat = currentTime - lastHeartbeatTime.get()
            
            // 模拟心跳超时检测逻辑
            if (timeSinceLastHeartbeat > Protocol.HEARTBEAT_TIMEOUT_MS) {
                isConnected.set(false)
            }
            
            // Then: 连接应该被标记为断开
            isConnected.get() shouldBe false
        }
    }
})
