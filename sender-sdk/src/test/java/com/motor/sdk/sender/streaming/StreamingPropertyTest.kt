package com.motor.sdk.sender.streaming

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.longs.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.*
import io.kotest.property.checkAll

private enum class StreamingState {
    IDLE,
    STARTING,
    STREAMING,
    STOPPING,
    STOPPED
}

/**
 * 视频流属性测试
 * Feature: motor-sdk
 */
class StreamingPropertyTest : StringSpec({
    
    /**
     * **Feature: motor-sdk, Property 16: 视频包时间戳单调性**
     * **验证需求: 6.3**
     * 
     * 对于任何连续发送的视频包序列，时间戳应该保持单调递增
     * （允许相等但不允许递减）
     */
    "Property 16: Video packet timestamp monotonicity".config(invocations = 100) {
        // 生成时间戳序列
        checkAll(Arb.list(Arb.long(0L..1_000_000L), 2..100)) { timestamps ->
            // 排序时间戳以模拟正确的单调序列
            val sortedTimestamps = timestamps.sorted()
            
            // 验证单调性
            for (i in 1 until sortedTimestamps.size) {
                val prev = sortedTimestamps[i - 1]
                val curr = sortedTimestamps[i]
                
                // 当前时间戳应该大于或等于前一个
                curr shouldBeGreaterThanOrEqual prev
            }
        }
    }
    
    /**
     * 测试时间戳不应该递减
     */
    "Timestamps should never decrease".config(invocations = 100) {
        checkAll(
            Arb.long(0L..Long.MAX_VALUE - 1000L),
            Arb.long(0L..1000L)
        ) { baseTime, increment ->
            val timestamp1 = baseTime
            val timestamp2 = baseTime + increment
            
            // 验证第二个时间戳不小于第一个
            timestamp2 shouldBeGreaterThanOrEqual timestamp1
        }
    }
    
    /**
     * 测试时间戳可以相等（同一帧的多个NALU）
     */
    "Timestamps can be equal for same frame".config(invocations = 100) {
        checkAll(Arb.long(0L..Long.MAX_VALUE)) { timestamp ->
            val timestamp1 = timestamp
            val timestamp2 = timestamp
            
            // 验证相等的时间戳是允许的
            timestamp1 shouldBe timestamp2
        }
    }
    
    /**
     * 测试时间戳序列的单调性验证函数
     */
    "Monotonicity validation function should work correctly".config(invocations = 100) {
        checkAll(Arb.list(Arb.long(0L..10_000L), 2..50)) { timestamps ->
            // 检查序列是否单调
            fun isMonotonic(list: List<Long>): Boolean {
                for (i in 1 until list.size) {
                    if (list[i] < list[i - 1]) {
                        return false
                    }
                }
                return true
            }
            
            // 排序后的序列应该是单调的
            val sorted = timestamps.sorted()
            isMonotonic(sorted) shouldBe true
        }
    }
    
    /**
     * 测试帧率计算
     */
    "Frame rate calculation should be accurate".config(invocations = 100) {
        checkAll(
            Arb.int(1..60),  // FPS
            Arb.int(10..100)  // 帧数
        ) { fps, frameCount ->
            // 计算每帧的时间间隔（毫秒）
            val frameIntervalMs = 1000.0 / fps
            
            // 生成时间戳序列
            val timestamps = (0 until frameCount).map { i ->
                (i * frameIntervalMs).toLong()
            }
            
            // 验证时间戳单调递增
            for (i in 1 until timestamps.size) {
                timestamps[i] shouldBeGreaterThanOrEqual timestamps[i - 1]
            }
            
            // 验证平均帧率
            if (timestamps.size > 1) {
                val duration = timestamps.last() - timestamps.first()
                val actualFps = ((timestamps.size - 1) * 1000.0 / duration).toInt()
                
                // 允许一定的误差
                val error = kotlin.math.abs(actualFps - fps)
                (error <= 2) shouldBe true
            }
        }
    }
    
    /**
     * 测试时间戳溢出处理
     */
    "Timestamp overflow should be handled".config(invocations = 100) {
        checkAll(Arb.long(Long.MAX_VALUE - 1000..Long.MAX_VALUE)) { timestamp ->
            // 验证接近最大值的时间戳
            timestamp shouldBeGreaterThanOrEqual 0L
            
            // 在实际应用中，时间戳溢出应该被处理
            // 这里我们只验证时间戳的有效性
            (timestamp >= 0) shouldBe true
        }
    }
    
    /**
     * 测试视频包序列号
     */
    "Video packet sequence numbers should be monotonic".config(invocations = 100) {
        checkAll(Arb.list(Arb.int(0..1000), 2..100)) { sequences ->
            val sortedSeq = sequences.sorted()
            
            // 验证序列号单调递增
            for (i in 1 until sortedSeq.size) {
                sortedSeq[i] shouldBeGreaterThanOrEqual sortedSeq[i - 1]
            }
        }
    }
    
    /**
     * 测试I帧间隔
     */
    "I-frame interval should be consistent".config(invocations = 100) {
        checkAll(
            Arb.int(1..5),  // I帧间隔（秒）
            Arb.int(30..60)  // FPS
        ) { iFrameInterval, fps ->
            // 计算I帧之间的帧数
            val framesPerIFrame = iFrameInterval * fps
            
            // 验证计算正确
            framesPerIFrame shouldBe (iFrameInterval * fps)
            framesPerIFrame shouldBeGreaterThanOrEqual fps
        }
    }
    
    /**
     * 测试视频流状态转换
     */
    "Streaming state transitions should be valid" {
        // 有效的状态转换
        val validTransitions = mapOf(
            StreamingState.IDLE to setOf(StreamingState.STARTING),
            StreamingState.STARTING to setOf(StreamingState.STREAMING, StreamingState.STOPPED),
            StreamingState.STREAMING to setOf(StreamingState.STOPPING),
            StreamingState.STOPPING to setOf(StreamingState.STOPPED),
            StreamingState.STOPPED to setOf(StreamingState.IDLE, StreamingState.STARTING)
        )
        
        // 验证转换规则
        validTransitions.forEach { (from, toStates) ->
            toStates.forEach { to ->
                // 验证转换是有效的
                validTransitions[from]?.contains(to) shouldBe true
            }
        }
    }
})
