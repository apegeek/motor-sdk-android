package com.motor.sdk.receiver.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 协议编码器
 * 负责将数据封装成符合协议规范的数据包
 */
class ProtocolEncoder {
    
    /**
     * 编码指令包
     * 格式: Header("EY") + Length(4字节大端) + JSON Payload
     * 
     * @param json JSON字符串
     * @return 编码后的字节数组
     */
    fun encodeCommandPacket(json: String): ByteArray {
        val jsonBytes = json.toByteArray(Charsets.UTF_8)
        val totalSize = Protocol.COMMAND_HEADER_SIZE + Protocol.COMMAND_LENGTH_SIZE + jsonBytes.size
        
        val buffer = ByteBuffer.allocate(totalSize)
        
        // 写入Header "EY"
        buffer.put(Protocol.COMMAND_HEADER)
        
        // 写入Length (大端序)
        buffer.order(ByteOrder.BIG_ENDIAN)
        buffer.putInt(jsonBytes.size)
        
        // 写入JSON Payload
        buffer.put(jsonBytes)
        
        return buffer.array()
    }
    
    /**
     * 编码视频包
     * 格式: Sync Word(0xAA 0xBB 0xCC) + Type(1字节) + Reserved(4字节) + BodyLength(4字节小端) + Body
     * 
     * @param nalu H.264 NALU数据
     * @param timestamp 时间戳（毫秒）
     * @param type 视频包类型
     * @return 编码后的字节数组
     */
    fun encodeVideoPacket(nalu: ByteArray, timestamp: Long, type: Byte = Protocol.VIDEO_TYPE_DATA): ByteArray {
        val timestampBytes = ByteBuffer.allocate(4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(timestamp.toInt())
            .array()

        val body = ByteArray(timestampBytes.size + nalu.size)
        System.arraycopy(timestampBytes, 0, body, 0, timestampBytes.size)
        System.arraycopy(nalu, 0, body, timestampBytes.size, nalu.size)

        val totalSize = Protocol.VIDEO_HEADER_SIZE + body.size
        
        val buffer = ByteBuffer.allocate(totalSize)
        
        // 写入Sync Word
        buffer.put(Protocol.VIDEO_SYNC_WORD)
        
        // 写入Type
        buffer.put(type)
        
        buffer.put(byteArrayOf(0x00, 0x00, 0x00, 0x00))

        // 写入BodyLength (小端序)
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(body.size)

        // 写入Body
        buffer.put(body)
        
        return buffer.array()
    }
    
    /**
     * 编码心跳包
     * 格式: Sync Word(0xAF 0xBB 0xCC) + Func(0x0F) + Reserved(4字节) + Length(4字节小端) + JSON Payload
     * 
     * @param json 心跳JSON字符串，默认为"Mapheart"
     * @return 编码后的字节数组
     */
    fun encodeHeartbeat(json: String = Protocol.HEARTBEAT_JSON_MAP): ByteArray {
        val jsonBytes = json.toByteArray(Charsets.UTF_8)
        val totalSize = Protocol.HEARTBEAT_HEADER_SIZE + jsonBytes.size
        
        val buffer = ByteBuffer.allocate(totalSize)
        
        // 写入Sync Word
        buffer.put(Protocol.HEARTBEAT_SYNC_WORD)
        
        // 写入Function Code
        buffer.put(Protocol.HEARTBEAT_FUNC_CODE)
        
        // 写入Reserved
        buffer.put(Protocol.HEARTBEAT_RESERVED)
        
        // 写入Length (小端序)
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(jsonBytes.size)
        
        // 写入JSON Payload
        buffer.put(jsonBytes)
        
        return buffer.array()
    }
}

/**
 * 字节序转换工具
 */
object ByteOrderUtils {
    
    /**
     * 将Int转换为大端序字节数组
     */
    fun intToBigEndian(value: Int): ByteArray {
        return ByteBuffer.allocate(4)
            .order(ByteOrder.BIG_ENDIAN)
            .putInt(value)
            .array()
    }
    
    /**
     * 将Int转换为小端序字节数组
     */
    fun intToLittleEndian(value: Int): ByteArray {
        return ByteBuffer.allocate(4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(value)
            .array()
    }
    
    /**
     * 从大端序字节数组读取Int
     */
    fun bigEndianToInt(bytes: ByteArray, offset: Int = 0): Int {
        return ByteBuffer.wrap(bytes, offset, 4)
            .order(ByteOrder.BIG_ENDIAN)
            .int
    }
    
    /**
     * 从小端序字节数组读取Int
     */
    fun littleEndianToInt(bytes: ByteArray, offset: Int = 0): Int {
        return ByteBuffer.wrap(bytes, offset, 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .int
    }
}
