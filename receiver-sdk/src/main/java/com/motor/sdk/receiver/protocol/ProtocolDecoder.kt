package com.motor.sdk.receiver.protocol

import android.util.Log
import com.motor.sdk.receiver.model.VideoFrame
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 协议解码器
 * 负责解析符合协议规范的数据包
 */
class ProtocolDecoder {
    
    companion object {
        private const val TAG = "ProtocolDecoder"
    }
    
    /**
     * 解码指令包
     * 格式: Header("EY") + Length(4字节大端) + JSON Payload
     * 
     * @param data 原始字节数据
     * @return JSON字符串，解析失败返回null
     */
    fun decodeCommandPacket(data: ByteArray): String? {
        try {
            // 验证最小长度
            if (data.size < Protocol.COMMAND_HEADER_SIZE + Protocol.COMMAND_LENGTH_SIZE) {
                Log.e(TAG, "Command packet too short: ${data.size} bytes")
                return null
            }
            
            // 验证Header
            if (data[0] != Protocol.COMMAND_HEADER[0] || data[1] != Protocol.COMMAND_HEADER[1]) {
                Log.e(TAG, "Invalid command header: ${data[0].toHex()} ${data[1].toHex()}")
                return null
            }
            
            // 读取Length (大端序)
            val length = ByteBuffer.wrap(data, 2, 4)
                .order(ByteOrder.BIG_ENDIAN)
                .int
            
            // 验证长度
            if (length < 0 || length > Protocol.MAX_PACKET_SIZE) {
                Log.e(TAG, "Invalid payload length: $length")
                return null
            }
            
            val expectedSize = Protocol.COMMAND_HEADER_SIZE + Protocol.COMMAND_LENGTH_SIZE + length
            if (data.size < expectedSize) {
                Log.e(TAG, "Incomplete packet: expected $expectedSize, got ${data.size}")
                return null
            }
            
            // 提取JSON Payload
            val jsonBytes = data.copyOfRange(6, 6 + length)
            return String(jsonBytes, Charsets.UTF_8)
            
        } catch (e: Exception) {
            Log.e(TAG, "Error decoding command packet", e)
            return null
        }
    }
    
    /**
     * 解码视频包
     * 格式: Sync Word(0xAA 0xBB 0xCC) + Type(1字节) + Reserved(4字节) + BodyLength(4字节小端) + Body
     * 
     * @param data 原始字节数据
     * @return VideoFrame对象，解析失败返回null
     */
    fun decodeVideoPacket(data: ByteArray): VideoFrame? {
        try {
            // 验证最小长度
            if (data.size < Protocol.VIDEO_HEADER_SIZE) {
                Log.e(TAG, "Video packet too short: ${data.size} bytes")
                return null
            }
            
            // 验证Sync Word
            if (data[0] != Protocol.VIDEO_SYNC_WORD[0] ||
                data[1] != Protocol.VIDEO_SYNC_WORD[1] ||
                data[2] != Protocol.VIDEO_SYNC_WORD[2]) {
                Log.e(TAG, "Invalid video sync word")
                return null
            }
            
            // 读取Type
            val type = data[3]

            val bodyLength = ByteBuffer.wrap(data, 8, 4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .int

            if (bodyLength < 0 || bodyLength > Protocol.MAX_PACKET_SIZE) {
                Log.e(TAG, "Invalid body length: $bodyLength")
                return null
            }

            val expectedSize = Protocol.VIDEO_HEADER_SIZE + bodyLength
            if (data.size < expectedSize) {
                Log.e(TAG, "Incomplete video packet: expected $expectedSize, got ${data.size}")
                return null
            }

            val body = if (bodyLength == 0) ByteArray(0) else data.copyOfRange(12, 12 + bodyLength)

            return when (type) {
                Protocol.VIDEO_TYPE_DATA -> {
                    if (body.size < Protocol.VIDEO_BODY_TIMESTAMP_SIZE) {
                        Log.e(TAG, "Video data body too short: ${body.size} bytes")
                        null
                    } else {
                        val timestamp = ByteBuffer.wrap(body, 0, 4)
                            .order(ByteOrder.LITTLE_ENDIAN)
                            .int
                            .toLong()
                        val nalu = body.copyOfRange(4, body.size)
                        VideoFrame(nalu, timestamp, type)
                    }
                }
                else -> VideoFrame(body, 0L, type)
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Error decoding video packet", e)
            return null
        }
    }
    
    /**
     * 在字节流中搜索Sync Word
     * 
     * @param buffer 字节缓冲区
     * @param offset 起始偏移量
     * @return Sync Word的位置，未找到返回-1
     */
    fun findSyncWord(buffer: ByteArray, offset: Int = 0): Int {
        if (offset < 0 || offset >= buffer.size) {
            return -1
        }
        
        val syncWord = Protocol.VIDEO_SYNC_WORD
        val maxSearchPos = buffer.size - syncWord.size
        
        for (i in offset..maxSearchPos) {
            var found = true
            for (j in syncWord.indices) {
                if (buffer[i + j] != syncWord[j]) {
                    found = false
                    break
                }
            }
            if (found) {
                return i
            }
        }
        
        return -1
    }
    
    /**
     * 在字节流中搜索心跳包的Sync Word
     * 
     * @param buffer 字节缓冲区
     * @param offset 起始偏移量
     * @return Sync Word的位置，未找到返回-1
     */
    fun findHeartbeatSyncWord(buffer: ByteArray, offset: Int = 0): Int {
        if (offset < 0 || offset >= buffer.size) {
            return -1
        }
        
        val syncWord = Protocol.HEARTBEAT_SYNC_WORD
        val maxSearchPos = buffer.size - syncWord.size
        
        for (i in offset..maxSearchPos) {
            var found = true
            for (j in syncWord.indices) {
                if (buffer[i + j] != syncWord[j]) {
                    found = false
                    break
                }
            }
            if (found) {
                return i
            }
        }
        
        return -1
    }
}

/**
 * Byte扩展函数：转换为十六进制字符串
 */
private fun Byte.toHex(): String = String.format("0x%02X", this)
