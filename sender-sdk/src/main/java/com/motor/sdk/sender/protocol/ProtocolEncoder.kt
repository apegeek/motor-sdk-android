package com.motor.sdk.sender.protocol

import com.motor.sdk.sender.model.Location
import com.motor.sdk.sender.model.TBTNavigation
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * 协议编码器
 * 基于竞品bdSDK协议实现
 * 
 * 数据包格式：
 * Header(3字节) + Func(1字节) + Reserved(4字节) + Length(4字节) + Body(变长)
 * 0xAA 0xBB 0xCC + FuncCode + 0x00000000 + BodyLength + BodyData
 */
class ProtocolEncoder {
    
    companion object {
        // 包头固定值
        private const val HEADER_BYTE_1: Byte = 0xAA.toByte()
        private const val HEADER_BYTE_2: Byte = 0xBB.toByte()
        private const val HEADER_BYTE_3: Byte = 0xCC.toByte()
        
        // 功能码定义
        private const val FUNC_VIDEO_DATA: Byte = 0x00
        private const val FUNC_AUDIO_DATA: Byte = 0x01
        private const val FUNC_WIFI_SSID: Byte = 0x02
        private const val FUNC_WIFI_PASSWORD: Byte = 0x03
        private const val FUNC_MIRROR_START: Byte = 0x04
        private const val FUNC_MIRROR_STOP: Byte = 0x05
        private const val FUNC_WIDTH_HEIGHT: Byte = 0x06
        private const val FUNC_ACK: Byte = 0x0F
        
        // 包头大小
        private const val PACKET_HEADER_SIZE = 12  // 3 + 1 + 4 + 4
        
        // 投屏开始时间（用于计算相对时间戳）
        private var mirrorStartTime: Long = 0L
    }
    
    /**
     * 制作数据包
     * 
     * @param funcCode 功能码
     * @param body Body数据
     * @return 完整数据包
     */
    private fun makePackage(funcCode: Byte, body: ByteArray): ByteArray {
        val packageBytes = ByteArray(PACKET_HEADER_SIZE + body.size)
        
        // Header (3字节)
        packageBytes[0] = HEADER_BYTE_1
        packageBytes[1] = HEADER_BYTE_2
        packageBytes[2] = HEADER_BYTE_3
        
        // Func Code (1字节)
        packageBytes[3] = funcCode
        
        // Reserved (4字节)
        packageBytes[4] = 0x00
        packageBytes[5] = 0x00
        packageBytes[6] = 0x00
        packageBytes[7] = 0x00

        // Body Length (4字节，小端序)
        if (body.isNotEmpty()) {
            val bodyLenBytes = intTo4BytesLittleEndian(body.size)
            System.arraycopy(bodyLenBytes, 0, packageBytes, 8, 4)
            
            // Body Data
            System.arraycopy(body, 0, packageBytes, 12, body.size)
        }
        
        return packageBytes
    }
    
    /**
     * 编码投屏开始指令
     * 
     * Body格式: [宽度(2字节)] [高度(2字节)]
     * 宽高会排序：小值在前，大值在后 (参考 bdSDK)
     * 
     * @param width 屏幕宽度
     * @param height 屏幕高度
     * @return 数据包
     */
    fun encodeStartMirrorCommand(
        width: Int = Protocol.VIDEO_WIDTH,
        height: Int = Protocol.VIDEO_HEIGHT
    ): ByteArray {
        // 记录投屏开始时间
        mirrorStartTime = System.currentTimeMillis()
        
        // bdSDK logic: Sort width/height (min, max)
        val sortedWidth = min(width, height)
        val sortedHeight = max(width, height)
        
        val widthBytes = intTo2BytesLittleEndian(sortedWidth)
        val heightBytes = intTo2BytesLittleEndian(sortedHeight)
        
        val bodyBytes = ByteArray(4)
        System.arraycopy(widthBytes, 0, bodyBytes, 0, 2)
        System.arraycopy(heightBytes, 0, bodyBytes, 2, 2)

        val packet = makePackage(FUNC_MIRROR_START, bodyBytes)
        
        // 打印16进制用于调试（使用SDKLogger）
        com.motor.sdk.sender.util.SDKLogger.i("ProtocolEncoder", "🔍 START_MIRROR包内容(16进制): ${toHexString(packet)}")
        com.motor.sdk.sender.util.SDKLogger.i("ProtocolEncoder", "🔍 分辨率: ${sortedWidth}x${sortedHeight}")
        
        return packet
    }
    
    /**
     * 编码投屏停止指令
     * 
     * @return 数据包
     */
    fun encodeStopMirrorCommand(): ByteArray {
        return makePackage(FUNC_MIRROR_STOP, ByteArray(0))
    }
    
    /**
     * 编码屏幕宽高数据包
     * 
     * Body格式: [宽度(2字节)] [高度(2字节)]
     * 
     * @param width 屏幕宽度
     * @param height 屏幕高度
     * @return 数据包
     */
    fun encodeWidthHeight(width: Int, height: Int): ByteArray {
        // bdSDK logic: Sort width/height (min, max) to ensure consistent orientation
        val sortedWidth = min(width, height)
        val sortedHeight = max(width, height)
        
        val widthBytes = intTo2BytesLittleEndian(sortedWidth)
        val heightBytes = intTo2BytesLittleEndian(sortedHeight)
        
        val bodyBytes = ByteArray(4)
        System.arraycopy(widthBytes, 0, bodyBytes, 0, 2)
        System.arraycopy(heightBytes, 0, bodyBytes, 2, 2)
        
        return makePackage(FUNC_WIDTH_HEIGHT, bodyBytes)
    }
    
    /**
     * 编码视频数据包
     * 
     * Body格式: [时间戳(4字节)] [H264 NALU数据]
     * 时间戳 = 当前时间 - 投屏开始时间（毫秒）
     * 
     * @param nalu H.264 NALU数据
     * @param timestampMs 绝对时间戳（毫秒），如果为0则使用当前时间
     * @return 数据包
     */
    fun encodeVideoPacket(nalu: ByteArray, timestampMs: Long = 0): ByteArray {
        val relativeTime = if (timestampMs > 0) {
            // 如果传入的是绝对时间（大于2000年），则计算相对时间
            if (timestampMs > 946656000000L) { // 2000-01-01
                if (mirrorStartTime == 0L) {
                    mirrorStartTime = timestampMs
                }
                (timestampMs - mirrorStartTime).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
            } else {
                // 否则认为是相对时间
                timestampMs.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
            }
        } else {
            val currentTime = System.currentTimeMillis()
            if (mirrorStartTime == 0L) {
                mirrorStartTime = currentTime
            }
            (currentTime - mirrorStartTime).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
        }

        val timestampBytes = intTo4BytesLittleEndian(relativeTime)
        val body = ByteArray(timestampBytes.size + nalu.size)
        System.arraycopy(timestampBytes, 0, body, 0, timestampBytes.size)
        System.arraycopy(nalu, 0, body, timestampBytes.size, nalu.size)

        return makePackage(FUNC_VIDEO_DATA, body)
    }
    
    /**
     * 编码音频数据包
     * 
     * @param audioData 音频数据
     * @return 数据包
     */
    fun encodeAudioPacket(audioData: ByteArray): ByteArray {
        return makePackage(FUNC_AUDIO_DATA, audioData)
    }
    
    /**
     * 编码WiFi SSID数据包
     * 
     * @param ssid WiFi SSID
     * @return 数据包
     */
    fun encodeWifiSsid(ssid: String): ByteArray {
        return makePackage(FUNC_WIFI_SSID, ssid.toByteArray(Charsets.UTF_8))
    }
    
    /**
     * 编码WiFi密码数据包
     * 
     * @param password WiFi密码
     * @return 数据包
     */
    fun encodeWifiPassword(password: String): ByteArray {
        return makePackage(FUNC_WIFI_PASSWORD, password.toByteArray(Charsets.UTF_8))
    }
    
    /**
     * Int转2字节（大端序）
     */
    private fun intTo2Bytes(value: Int): ByteArray {
        return byteArrayOf(
            (value shr 8 and 0xFF).toByte(),
            (value and 0xFF).toByte()
        )
    }
    
    /**
     * Int转4字节（大端序）
     */
    private fun intTo4Bytes(value: Int): ByteArray {
        return byteArrayOf(
            (value shr 24 and 0xFF).toByte(),
            (value shr 16 and 0xFF).toByte(),
            (value shr 8 and 0xFF).toByte(),
            (value and 0xFF).toByte()
        )
    }

    private fun intTo2BytesLittleEndian(value: Int): ByteArray {
        return byteArrayOf(
            (value and 0xFF).toByte(),
            (value shr 8 and 0xFF).toByte()
        )
    }

    private fun intTo4BytesLittleEndian(value: Int): ByteArray {
        return byteArrayOf(
            (value and 0xFF).toByte(),
            (value shr 8 and 0xFF).toByte(),
            (value shr 16 and 0xFF).toByte(),
            (value shr 24 and 0xFF).toByte()
        )
    }
    
    /**
     * 合并字节数组
     */
    private fun mergeByteArray(vararg arrays: ByteArray): ByteArray {
        val totalLength = arrays.sumOf { it.size }
        val result = ByteArray(totalLength)
        var offset = 0
        for (array in arrays) {
            System.arraycopy(array, 0, result, offset, array.size)
            offset += array.size
        }
        return result
    }
    
    /**
     * 字节数组转16进制字符串（用于调试）
     */
    private fun toHexString(bytes: ByteArray): String {
        return bytes.joinToString(" ") { "%02X".format(it) }
    }
    
    /**
     * 重置投屏开始时间（用于测试）
     */
    fun resetMirrorStartTime() {
        mirrorStartTime = 0L
    }

    fun resetMirrorStartTime(startTimeMs: Long) {
        mirrorStartTime = startTimeMs
    }
    
    // ==================== 导航相关协议 ====================
    
    /**
     * 导航功能码枚举
     */
    enum class NaviFunc(val headerByte: Byte) {
        START_NAVI(0xAB.toByte()),      // 开始导航
        END_NAVI(0xAC.toByte()),        // 结束导航
        ARRIVE(0xAD.toByte()),          // 到达目的地
        KILL(0xAE.toByte()),            // 终止导航
        JSON(0xAF.toByte())             // JSON数据
    }
    
    /**
     * 制作导航数据包
     * 
     * 格式: Header(3字节) + Func(1字节) + Reserved(4字节) + Length(4字节) + Body(变长)
     * Header固定为 0xAA 0xBB 0xCC
     * FuncCode 为导航功能码 (0xAB, 0xAC, ...)
     * 
     * @param funcCode 功能码 (unused, overridden by naviFunc)
     * @param naviFunc 导航功能码
     * @param body Body数据
     * @return 完整数据包
     */
    private fun makeNavigationPackage(funcCode: Byte, naviFunc: NaviFunc, body: ByteArray): ByteArray {
        val packageBytes = ByteArray(PACKET_HEADER_SIZE + body.size)
        
        // Header (3字节) - 使用标准EY协议头
        packageBytes[0] = HEADER_BYTE_1
        packageBytes[1] = HEADER_BYTE_2
        packageBytes[2] = HEADER_BYTE_3
        
        // Func Code (1字节) - 使用NaviFunc作为功能码
        packageBytes[3] = naviFunc.headerByte
        
        // Reserved (4字节)
        packageBytes[4] = 0x00
        packageBytes[5] = 0x00
        packageBytes[6] = 0x00
        packageBytes[7] = 0x00
        
        // Body Length (4字节，小端序)
        if (body.isNotEmpty()) {
            val bodyLenBytes = intTo4BytesLittleEndian(body.size)
            System.arraycopy(bodyLenBytes, 0, packageBytes, 8, 4)
            
            // Body Data
            System.arraycopy(body, 0, packageBytes, 12, body.size)
        }
        
        return packageBytes
    }
    
    /**
     * 编码导航JSON数据包
     * 
     * @param json JSON字符串
     * @return 数据包
     */
    fun encodeNavigationJson(json: String): ByteArray {
        val jsonBytes = json.toByteArray(Charsets.UTF_8)
        return makeNavigationPackage(0x0F, NaviFunc.JSON, jsonBytes)  // 0x0F = JSON功能码
    }
    
    /**
     * 编码TBT导航数据
     * 
     * @param tbtData TBT导航数据
     * @return 数据包
     */
    fun encodeTBTNavigation(tbtData: TBTNavigation): ByteArray {
        val json = JSONObject().apply {
            put("type", "tbt")
            put("roadName", tbtData.roadName)
            put("distance", tbtData.distance)
            put("turnIcon", tbtData.turnIcon)
            put("nextRoadName", tbtData.nextRoadName)
        }
        return encodeNavigationJson(json.toString())
    }
    
    /**
     * 编码路线数据
     * 
     * @param points 路线坐标点列表
     * @return 数据包
     */
    fun encodeRoute(points: List<Location>): ByteArray {
        val json = JSONObject().apply {
            put("type", "route")
            val pointsArray = JSONArray()
            points.forEach { point ->
                pointsArray.put(JSONObject().apply {
                    put("lat", point.latitude)
                    put("lng", point.longitude)
                })
            }
            put("points", pointsArray)
        }
        return encodeNavigationJson(json.toString())
    }
    
    /**
     * 编码开始导航指令
     * 
     * @return 数据包
     */
    fun encodeStartNavigation(): ByteArray {
        return makeNavigationPackage(0x0F, NaviFunc.START_NAVI, ByteArray(0))
    }
    
    /**
     * 编码结束导航指令
     * 
     * @return 数据包
     */
    fun encodeEndNavigation(): ByteArray {
        return makeNavigationPackage(0x0F, NaviFunc.END_NAVI, ByteArray(0))
    }
    
    /**
     * 编码到达目的地指令
     * 
     * @return 数据包
     */
    fun encodeArriveDestination(): ByteArray {
        return makeNavigationPackage(0x0F, NaviFunc.ARRIVE, ByteArray(0))
    }
    
    /**
     * 编码终止导航指令
     * 
     * @return 数据包
     */
    fun encodeKillNavigation(): ByteArray {
        return makeNavigationPackage(0x0F, NaviFunc.KILL, ByteArray(0))
    }
    
    // ==================== 兼容旧协议（用于车辆数据等） ====================
    
    /**
     * 编码指令包（旧协议，用于车辆数据等）
     * 格式: Header("EY") + Length(4字节大端) + JSON Payload
     * 
     * @param json JSON字符串
     * @return 编码后的字节数组
     */
    fun encodeCommandPacket(json: String): ByteArray {
        val jsonBytes = json.toByteArray(Charsets.UTF_8)
        val headerBytes = Protocol.COMMAND_HEADER
        val totalSize = headerBytes.size + 4 + 4 + jsonBytes.size
        
        val result = ByteArray(totalSize)
        var offset = 0
        
        // Header
        System.arraycopy(headerBytes, 0, result, offset, headerBytes.size)
        offset += headerBytes.size
        
        // JSON Length (大端序)
        val jsonLengthBytes = intTo4Bytes(jsonBytes.size)
        System.arraycopy(jsonLengthBytes, 0, result, offset, 4)
        offset += 4

        val streamLengthBytes = intTo4Bytes(0)
        System.arraycopy(streamLengthBytes, 0, result, offset, 4)
        offset += 4
        
        // 写入JSON Payload
        System.arraycopy(jsonBytes, 0, result, offset, jsonBytes.size)
        
        return result
    }
    
    fun encodeHeartbeat(json: String = Protocol.HEARTBEAT_JSON_MAP): ByteArray {
        val jsonBytes = json.toByteArray(Charsets.UTF_8)
        val packet = ByteArray(Protocol.HEARTBEAT_HEADER_SIZE + jsonBytes.size)

        packet[0] = Protocol.HEARTBEAT_SYNC_WORD[0]
        packet[1] = Protocol.HEARTBEAT_SYNC_WORD[1]
        packet[2] = Protocol.HEARTBEAT_SYNC_WORD[2]

        packet[3] = Protocol.HEARTBEAT_FUNC_CODE

        packet[4] = Protocol.HEARTBEAT_RESERVED[0]
        packet[5] = Protocol.HEARTBEAT_RESERVED[1]
        packet[6] = Protocol.HEARTBEAT_RESERVED[2]
        packet[7] = Protocol.HEARTBEAT_RESERVED[3]

        val lengthBytes = intTo4BytesLittleEndian(jsonBytes.size)
        System.arraycopy(lengthBytes, 0, packet, 8, 4)
        System.arraycopy(jsonBytes, 0, packet, 12, jsonBytes.size)

        return packet
    }
}

/**
 * 字节序转换工具
 */
object ByteOrderUtils {
    
    /**
     * 将Int转换为大端序字节数组（4字节）
     */
    fun intToBigEndian(value: Int): ByteArray {
        return ByteBuffer.allocate(4)
            .order(ByteOrder.BIG_ENDIAN)
            .putInt(value)
            .array()
    }
    
    /**
     * 将Int转换为小端序字节数组（4字节）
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
    
    /**
     * 将Short转换为大端序字节数组（2字节）
     */
    fun shortToBigEndian(value: Short): ByteArray {
        return ByteBuffer.allocate(2)
            .order(ByteOrder.BIG_ENDIAN)
            .putShort(value)
            .array()
    }
    
    /**
     * 从大端序字节数组读取Short
     */
    fun bigEndianToShort(bytes: ByteArray, offset: Int = 0): Short {
        return ByteBuffer.wrap(bytes, offset, 2)
            .order(ByteOrder.BIG_ENDIAN)
            .short
    }
}
