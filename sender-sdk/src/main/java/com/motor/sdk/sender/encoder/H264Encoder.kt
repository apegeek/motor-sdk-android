package com.motor.sdk.sender.encoder

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.util.Log
import android.view.Surface
import com.motor.sdk.sender.protocol.Protocol
import java.nio.ByteBuffer

/**
 * H.264编码器
 */
class H264Encoder {
    
    companion object {
        private const val TAG = "H264Encoder"
        private const val TIMEOUT_US = 200000L  // 200ms，和bdSDK一致
    }
    
    private var mediaCodec: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var bufferInfo: MediaCodec.BufferInfo? = null
    
    private var callback: EncoderCallback? = null
    private var isEncoding = false
    
    // SPS/PPS缓存
    private var sps: ByteArray? = null
    private var pps: ByteArray? = null
    
    fun initialize(
        width: Int = Protocol.VIDEO_WIDTH,
        height: Int = Protocol.VIDEO_HEIGHT,
        fps: Int = Protocol.VIDEO_FPS,
        bitrate: Int = Protocol.VIDEO_BITRATE,
        callback: EncoderCallback
    ): Surface? {
        this.callback = callback
        
        try {
            // 关键修复：确保分辨率是16的倍数（MediaCodec要求）
            val alignedWidth = (width + 15) / 16 * 16
            val alignedHeight = (height + 15) / 16 * 16
            
            Log.i(TAG, "Original resolution: ${width}x$height")
            Log.i(TAG, "Aligned resolution: ${alignedWidth}x$alignedHeight")
            
            // 创建MediaFormat - 完全按照bdSDK的方式
            // ✅ 关键修复：不设置Profile和Level，让MediaCodec自动选择（和bdSDK一样）
            val format = MediaFormat.createVideoFormat(Protocol.VIDEO_MIME_TYPE, alignedWidth, alignedHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                
                // ❌ 移除Profile/Level强制设置，让MediaCodec自动选择
                // bdSDK没有设置这两个参数，我们也不设置
                // setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
                // setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel31)
                
                Log.d(TAG, "Using MediaCodec default Profile/Level (same as bdSDK)")
            }
            
            // 选择编码器 - 使用硬件编码器（和之前能工作的版本一样）
            val codecName = selectCodec(Protocol.VIDEO_MIME_TYPE)
            if (codecName != null) {
                Log.d(TAG, "Using codec: $codecName")
                mediaCodec = MediaCodec.createByCodecName(codecName)
            } else {
                Log.d(TAG, "Using default codec")
                mediaCodec = MediaCodec.createEncoderByType(Protocol.VIDEO_MIME_TYPE)
            }
            
            // 配置编码器
            mediaCodec?.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            
            // 创建输入Surface
            inputSurface = mediaCodec?.createInputSurface()
            
            // 创建BufferInfo
            bufferInfo = MediaCodec.BufferInfo()
            
            // 启动编码器
            mediaCodec?.start()
            isEncoding = true
            
            Log.d(TAG, "✅ Encoder initialized: ${alignedWidth}x$alignedHeight, $fps fps, $bitrate bps")
            
            return inputSurface
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to initialize encoder", e)
            callback.onError(EncoderError.INIT_FAILED)
            return null
        }
    }
    
    /**
     * 编码一帧视频
     */
    fun encodeFrame() {
        if (!isEncoding) {
            return
        }
        
        val codec = mediaCodec ?: return
        val info = bufferInfo ?: return
        
        try {
            // 使用dequeueOutputBuffer轮询模式，和bdSDK完全一致
            val outputIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            
            when {
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    // 输出格式改变，提取SPS/PPS
                    Log.i(TAG, "✅ OUTPUT_FORMAT_CHANGED - extracting SPS/PPS")
                    extractAndSendSpsPps(codec.outputFormat)
                    // 注意：不要return，继续下一次循环
                }
                
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    // 没有可用数据，稍后重试
                    // bdSDK在这里sleep 10ms
                    Thread.sleep(10)
                }
                
                outputIndex >= 0 -> {
                    // 有可用的输出buffer
                    val outputBuffer = codec.getOutputBuffer(outputIndex)
                    
                    if (outputBuffer != null) {
                        // 跳过CODEC_CONFIG标志的buffer（SPS/PPS已经在FORMAT_CHANGED时发送）
                        // 和bdSDK一样：if (this.mBufferInfo.flags == 2) { this.mBufferInfo.size = 0; }
                        if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                            Log.d(TAG, "Skipping CODEC_CONFIG buffer (size=${info.size})")
                            info.size = 0  // 设置size为0，跳过这个buffer
                        }
                        
                        if (info.size > 0) {
                            // 提取数据
                            outputBuffer.position(info.offset)
                            outputBuffer.limit(info.offset + info.size)
                            
                            val data = ByteArray(info.size)
                            outputBuffer.get(data)
                            
                            // 确保有start code（关键修复！）
                            val dataWithStartCode = ensureStartCode(data)
                            
                            // 获取NALU类型用于日志
                            val naluType = getNaluType(dataWithStartCode)
                            val naluTypeStr = when(naluType) {
                                5 -> "IDR"
                                7 -> "SPS"
                                8 -> "PPS"
                                1 -> "P"
                                else -> "type$naluType"
                            }
                            
                            var finalData = dataWithStartCode
                            
                            val nowMs = System.currentTimeMillis()

                            // 如果是IDR帧，确保发送SPS和PPS (作为独立的数据包发送，而不是合并)
                            // bdSDK是分别发送SPS, PPS, IDR作为独立的UDP包
                            // 这样可以避免单个UDP包过大导致被丢弃
                            if (naluType == 5 && sps != null && pps != null) {
                                Log.i(TAG, "🔄 Resending SPS/PPS before IDR frame (separate packets)")
                                callback?.onEncodedData(sps!!, nowMs)
                                callback?.onEncodedData(pps!!, nowMs)
                            }
                            
                            Log.d(TAG, "✅ Encoded frame: $naluTypeStr, size=${finalData.size}")
                            
                            // 发送数据
                            callback?.onEncodedData(finalData, nowMs)
                        }
                    }
                    
                    // 释放buffer
                    codec.releaseOutputBuffer(outputIndex, false)
                }
                
                else -> {
                    // 其他情况（如INFO_OUTPUT_BUFFERS_CHANGED）
                    Log.d(TAG, "dequeueOutputBuffer returned: $outputIndex")
                }
            }
            
        } catch (e: Exception) {
            if (e is IllegalStateException) {
                // Ignore IllegalStateException when stopping
                if (!isEncoding) {
                    Log.d(TAG, "Encoder stopped during dequeueOutputBuffer")
                    return
                }
            }
            Log.e(TAG, "Error encoding frame", e)
        }
    }
    
    /**
     * 提取并发送SPS/PPS
     * 完全模仿bdSDK的addSpsPps()方法
     * 
     * 关键修复：确保SPS/PPS有start code (Annex-B格式)
     * 车机解码器需要标准的H.264 Annex-B格式
     */
    private fun extractAndSendSpsPps(format: MediaFormat) {
        try {
            // 🔍 检查MediaCodec实际选择的Profile/Level
            try {
                val profile = format.getInteger(MediaFormat.KEY_PROFILE)
                val level = format.getInteger(MediaFormat.KEY_LEVEL)
                Log.i(TAG, "🔍 MediaCodec selected Profile: $profile, Level: $level")
                
                // 对比常见的Profile值
                val profileName = when(profile) {
                    66 -> "Baseline (66)"
                    77 -> "Main (77)"
                    88 -> "Extended (88)"
                    100 -> "High (100)"
                    else -> "Unknown ($profile)"
                }
                Log.i(TAG, "🔍 Profile name: $profileName")
                
                // bdSDK通常使用Baseline Profile
                if (profile != 66) {
                    Log.w(TAG, "⚠️ Profile may not match bdSDK! bdSDK typically uses Baseline (66)")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not read Profile/Level from format: ${e.message}")
            }
            
            // 提取SPS (csd-0)
            val spsBuffer = format.getByteBuffer("csd-0")
            if (spsBuffer != null) {
                val rawSps = ByteArray(spsBuffer.remaining())
                spsBuffer.get(rawSps)
                
                // 🔍 调试：打印原始SPS
                Log.i(TAG, "🔍 Raw SPS from MediaCodec: ${rawSps.size} bytes")
                Log.i(TAG, "🔍 Raw SPS hex: ${toHexString(rawSps)}")
                
                // 检查是否已有start code
                val hasStartCode = (rawSps.size >= 4 && 
                    rawSps[0] == 0.toByte() && 
                    rawSps[1] == 0.toByte() && 
                    rawSps[2] == 0.toByte() && 
                    rawSps[3] == 1.toByte())
                
                sps = if (hasStartCode) {
                    Log.i(TAG, "✅ SPS already has 4-byte start code")
                    rawSps
                } else {
                    Log.i(TAG, "➕ Adding 4-byte start code to SPS")
                    val result = ByteArray(4 + rawSps.size)
                    result[0] = 0x00
                    result[1] = 0x00
                    result[2] = 0x00
                    result[3] = 0x01
                    System.arraycopy(rawSps, 0, result, 4, rawSps.size)
                    result
                }
                
                Log.i(TAG, "✅ Final SPS: ${sps!!.size} bytes")
                Log.i(TAG, "✅ Final SPS hex: ${toHexString(sps!!)}")
                
                // 立即发送SPS
                val nowMs = System.currentTimeMillis()
                callback?.onEncodedData(sps!!, nowMs)
            }
            
            // 提取PPS (csd-1)
            val ppsBuffer = format.getByteBuffer("csd-1")
            if (ppsBuffer != null) {
                val rawPps = ByteArray(ppsBuffer.remaining())
                ppsBuffer.get(rawPps)
                
                // 🔍 调试：打印原始PPS
                Log.i(TAG, "🔍 Raw PPS from MediaCodec: ${rawPps.size} bytes")
                Log.i(TAG, "🔍 Raw PPS hex: ${toHexString(rawPps)}")
                
                // 检查是否已有start code
                val hasStartCode = (rawPps.size >= 4 && 
                    rawPps[0] == 0.toByte() && 
                    rawPps[1] == 0.toByte() && 
                    rawPps[2] == 0.toByte() && 
                    rawPps[3] == 1.toByte())
                
                pps = if (hasStartCode) {
                    Log.i(TAG, "✅ PPS already has 4-byte start code")
                    rawPps
                } else {
                    Log.i(TAG, "➕ Adding 4-byte start code to PPS")
                    val result = ByteArray(4 + rawPps.size)
                    result[0] = 0x00
                    result[1] = 0x00
                    result[2] = 0x00
                    result[3] = 0x01
                    System.arraycopy(rawPps, 0, result, 4, rawPps.size)
                    result
                }
                
                Log.i(TAG, "✅ Final PPS: ${pps!!.size} bytes")
                Log.i(TAG, "✅ Final PPS hex: ${toHexString(pps!!)}")
                
                // 立即发送PPS
                val nowMs = System.currentTimeMillis()
                callback?.onEncodedData(pps!!, nowMs)
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Error extracting SPS/PPS", e)
        }
    }
    
    /**
     * 确保NALU有start code (Annex-B格式)
     * 车机解码器需要标准的H.264 Annex-B格式：0x00 0x00 0x00 0x01 + NALU
     */
    private fun ensureStartCode(nalu: ByteArray): ByteArray {
        // 检查是否已有4字节start code
        if (nalu.size >= 4 && 
            nalu[0] == 0.toByte() && 
            nalu[1] == 0.toByte() && 
            nalu[2] == 0.toByte() && 
            nalu[3] == 1.toByte()) {
            return nalu
        }
        
        // 检查是否已有3字节start code，如果有，转换为4字节
        if (nalu.size >= 3 && 
            nalu[0] == 0.toByte() && 
            nalu[1] == 0.toByte() && 
            nalu[2] == 1.toByte()) {
            
            val result = ByteArray(nalu.size + 1)
            result[0] = 0x00
            result[1] = 0x00
            result[2] = 0x00
            result[3] = 0x01
            System.arraycopy(nalu, 3, result, 4, nalu.size - 3)
            return result
        }
        
        // 添加4字节start code
        val result = ByteArray(4 + nalu.size)
        result[0] = 0x00
        result[1] = 0x00
        result[2] = 0x00
        result[3] = 0x01
        System.arraycopy(nalu, 0, result, 4, nalu.size)
        
        Log.d(TAG, "Added 4-byte start code to NALU")
        return result
    }
    
    /**
     * 获取NALU类型
     */
    private fun getNaluType(nalu: ByteArray): Int {
        var i = 0
        while (i + 4 <= nalu.size) {
            val startCodeLength = when {
                i + 4 <= nalu.size &&
                    nalu[i] == 0.toByte() &&
                    nalu[i + 1] == 0.toByte() &&
                    nalu[i + 2] == 0.toByte() &&
                    nalu[i + 3] == 1.toByte() -> 4
                i + 3 <= nalu.size &&
                    nalu[i] == 0.toByte() &&
                    nalu[i + 1] == 0.toByte() &&
                    nalu[i + 2] == 1.toByte() -> 3
                else -> 0
            }

            if (startCodeLength > 0) {
                val nalHeaderIndex = i + startCodeLength
                if (nalHeaderIndex < nalu.size) {
                    return nalu[nalHeaderIndex].toInt() and 0x1F
                }
            }
            i++
        }
        return -1
    }
    
    /**
     * 字节数组转16进制字符串（用于调试）
     */
    private fun toHexString(bytes: ByteArray): String {
        return bytes.joinToString(" ") { "%02X".format(it) }
    }
    
    private fun selectCodec(mimeType: String): String? {
        val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
        
        for (codecInfo in codecList.codecInfos) {
            if (!codecInfo.isEncoder) {
                continue
            }
            
            val types = codecInfo.supportedTypes
            for (type in types) {
                if (type.equals(mimeType, ignoreCase = true)) {
                    // 优先选择硬件编码器
                    if (isHardwareAccelerated(codecInfo)) {
                        return codecInfo.name
                    }
                }
            }
        }
        
        return null
    }
    
    /**
     * 检查是否是硬件加速编码器
     */
    private fun isHardwareAccelerated(codecInfo: MediaCodecInfo): Boolean {
        val name = codecInfo.name.lowercase()
        
        // 硬件编码器通常包含这些关键字
        return name.contains("qcom") ||  // Qualcomm
               name.contains("exynos") ||  // Samsung
               name.contains("mtk") ||  // MediaTek
               name.contains("kirin") ||  // Huawei
               name.contains("omx.google") && name.contains("hardware")
    }
    
    /**
     * 停止编码
     */
    fun stop() {
        isEncoding = false
        
        try {
            mediaCodec?.stop()
            Log.d(TAG, "Encoder stopped")
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping encoder", e)
        }
    }
    
    /**
     * 释放资源
     */
    fun release() {
        stop()
        
        try {
            inputSurface?.release()
            inputSurface = null
            
            mediaCodec?.release()
            mediaCodec = null
            
            bufferInfo = null
            sps = null
            pps = null
            
            Log.d(TAG, "Encoder released")
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing encoder", e)
        }
    }
    
    /**
     * 检查是否正在编码
     */
    fun isEncoding(): Boolean {
        return isEncoding
    }
    
    /**
     * 获取输入Surface
     */
    fun getInputSurface(): Surface? {
        return inputSurface
    }
}

/**
 * 编码器回调
 */
interface EncoderCallback {
    fun onEncodedData(nalu: ByteArray, timestampMs: Long)
    fun onError(error: EncoderError)
}

/**
 * 编码器错误类型
 */
enum class EncoderError {
    INIT_FAILED,
    ENCODE_FAILED,
    NOT_SUPPORTED
}
