package com.motor.sdk.receiver.model

/**
 * 视频帧数据模型
 * @param nalu H.264 NALU数据
 * @param timestamp 时间戳（毫秒）
 * @param type 帧类型
 */
data class VideoFrame(
    val nalu: ByteArray,
    val timestamp: Long,
    val type: Byte
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as VideoFrame

        if (!nalu.contentEquals(other.nalu)) return false
        if (timestamp != other.timestamp) return false
        if (type != other.type) return false

        return true
    }

    override fun hashCode(): Int {
        var result = nalu.contentHashCode()
        result = 31 * result + timestamp.hashCode()
        result = 31 * result + type.hashCode()
        return result
    }
}
