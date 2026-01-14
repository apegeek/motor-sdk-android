package com.motor.sdk.sender.protocol

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ProtocolEncoderTest : StringSpec({

    "encodeStartMirrorCommand should preserve width and height order (min, max)" {
        val encoder = ProtocolEncoder()
        val width = 1280
        val height = 720
        
        // Encode
        val packet = encoder.encodeStartMirrorCommand(width, height)
        
        // Check Header (size 12)
        // 0-2: AA BB CC
        // 3: 04 (FUNC_MIRROR_START)
        // 4-7: Reserved
        // 8-11: Length (4 bytes, little endian) -> 4
        
        // Check Body (starts at index 12)
        // 12-13: Width (little endian)
        // 14-15: Height (little endian)
        
        val bodyStart = 12
        val encodedWidth = ByteBuffer.wrap(packet, bodyStart, 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .short.toInt()
            
        val encodedHeight = ByteBuffer.wrap(packet, bodyStart + 2, 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .short.toInt()
            
        // Now it should be sorted (min, max)
        encodedWidth shouldBe 720
        encodedHeight shouldBe 1280
    }
    
    "encodeStartMirrorCommand should preserve portrait order (already sorted)" {
        val encoder = ProtocolEncoder()
        val width = 720
        val height = 1280
        
        // Encode
        val packet = encoder.encodeStartMirrorCommand(width, height)
        
        val bodyStart = 12
        val encodedWidth = ByteBuffer.wrap(packet, bodyStart, 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .short.toInt()
            
        val encodedHeight = ByteBuffer.wrap(packet, bodyStart + 2, 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .short.toInt()
            
        // Now it should match input (already min, max)
        encodedWidth shouldBe width
        encodedHeight shouldBe height
    }
})
