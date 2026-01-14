package com.motor.sdk.sender.util

import android.util.Log
import com.motor.sdk.sender.model.ErrorCode
import com.motor.sdk.sender.model.SDKError
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * SDK统一日志记录器
 * 需求: 14.1, 14.2, 14.3, 14.6
 * 
 * 功能:
 * - 统一的日志记录接口
 * - 错误日志记录和管理
 * - 调试模式详细日志输出
 * - 日志历史记录
 */
object SDKLogger {
    
    private const val TAG = "MotorSDK-Sender"
    private const val MAX_LOG_HISTORY = 1000
    
    /**
     * 调试模式标志
     * 在调试模式下，会输出详细的协议数据包内容
     */
    var debugMode: Boolean = false
    
    /**
     * 日志历史记录
     */
    private val logHistory = ConcurrentLinkedQueue<LogEntry>()
    
    /**
     * 错误历史记录
     */
    private val errorHistory = ConcurrentLinkedQueue<ErrorLogEntry>()
    
    /**
     * 日志条目
     */
    data class LogEntry(
        val timestamp: Long,
        val level: LogLevel,
        val tag: String,
        val message: String,
        val throwable: Throwable? = null
    ) {
        override fun toString(): String {
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())
            val timeStr = dateFormat.format(Date(timestamp))
            return "[$timeStr] [$level] [$tag] $message${if (throwable != null) "\n${throwable.stackTraceToString()}" else ""}"
        }
    }
    
    /**
     * 错误日志条目
     * 需求: 14.1, 14.2, 14.3
     */
    data class ErrorLogEntry(
        val timestamp: Long,
        val errorCode: ErrorCode,
        val message: String,
        val errorType: ErrorType,
        val details: String? = null,
        val cause: Throwable? = null
    ) {
        override fun toString(): String {
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())
            val timeStr = dateFormat.format(Date(timestamp))
            return "[$timeStr] [ERROR] [$errorType] [${errorCode.code}] $message${if (details != null) "\nDetails: $details" else ""}${if (cause != null) "\nCause: ${cause.message}" else ""}"
        }
    }
    
    /**
     * 日志级别
     */
    enum class LogLevel {
        VERBOSE, DEBUG, INFO, WARN, ERROR
    }
    
    /**
     * 错误类型
     * 需求: 14.1, 14.2, 14.3
     */
    enum class ErrorType {
        NETWORK_ERROR,      // 网络连接错误
        PROTOCOL_ERROR,     // 协议解析错误
        CODEC_ERROR,        // 编解码错误
        BLE_ERROR,          // BLE错误
        WIFI_ERROR,         // Wi-Fi错误
        CONNECTION_ERROR,   // 连接管理错误
        STREAMING_ERROR,    // 投屏错误
        NAVIGATION_ERROR,   // 导航错误
        SECURITY_ERROR,     // 安全错误
        RESOURCE_ERROR,     // 资源错误
        UNKNOWN_ERROR       // 未知错误
    }
    
    /**
     * 记录详细日志（Verbose级别）
     */
    fun v(tag: String, message: String, throwable: Throwable? = null) {
        if (debugMode) {
            Log.v(TAG, "[$tag] $message", throwable)
            addLogEntry(LogLevel.VERBOSE, tag, message, throwable)
        }
    }
    
    /**
     * 记录调试日志（Debug级别）
     */
    fun d(tag: String, message: String, throwable: Throwable? = null) {
        if (debugMode) {
            Log.d(TAG, "[$tag] $message", throwable)
            addLogEntry(LogLevel.DEBUG, tag, message, throwable)
        }
    }
    
    /**
     * 记录信息日志（Info级别）
     */
    fun i(tag: String, message: String, throwable: Throwable? = null) {
        Log.i(TAG, "[$tag] $message", throwable)
        addLogEntry(LogLevel.INFO, tag, message, throwable)
    }
    
    /**
     * 记录警告日志（Warn级别）
     */
    fun w(tag: String, message: String, throwable: Throwable? = null) {
        Log.w(TAG, "[$tag] $message", throwable)
        addLogEntry(LogLevel.WARN, tag, message, throwable)
    }
    
    /**
     * 记录错误日志（Error级别）
     */
    fun e(tag: String, message: String, throwable: Throwable? = null) {
        Log.e(TAG, "[$tag] $message", throwable)
        addLogEntry(LogLevel.ERROR, tag, message, throwable)
    }
    
    /**
     * 记录SDK错误
     * 需求: 14.1, 14.2, 14.3
     * 
     * @param error SDK错误对象
     */
    fun logError(error: SDKError) {
        val errorType = getErrorType(error.code)
        val errorEntry = ErrorLogEntry(
            timestamp = error.timestamp,
            errorCode = error.code,
            message = error.message,
            errorType = errorType,
            details = null,
            cause = error.cause
        )
        
        addErrorEntry(errorEntry)
        e("Error", errorEntry.toString(), error.cause)
    }
    
    /**
     * 记录网络错误
     * 需求: 14.1
     */
    fun logNetworkError(errorCode: ErrorCode, message: String, details: String? = null, cause: Throwable? = null) {
        val errorEntry = ErrorLogEntry(
            timestamp = System.currentTimeMillis(),
            errorCode = errorCode,
            message = message,
            errorType = ErrorType.NETWORK_ERROR,
            details = details,
            cause = cause
        )
        addErrorEntry(errorEntry)
        e("NetworkError", errorEntry.toString(), cause)
    }
    
    /**
     * 记录协议错误
     * 需求: 14.2
     */
    fun logProtocolError(errorCode: ErrorCode, message: String, details: String? = null, cause: Throwable? = null) {
        val errorEntry = ErrorLogEntry(
            timestamp = System.currentTimeMillis(),
            errorCode = errorCode,
            message = message,
            errorType = ErrorType.PROTOCOL_ERROR,
            details = details,
            cause = cause
        )
        addErrorEntry(errorEntry)
        e("ProtocolError", errorEntry.toString(), cause)
    }
    
    /**
     * 记录编解码错误
     * 需求: 14.3
     */
    fun logCodecError(errorCode: ErrorCode, message: String, details: String? = null, cause: Throwable? = null) {
        val errorEntry = ErrorLogEntry(
            timestamp = System.currentTimeMillis(),
            errorCode = errorCode,
            message = message,
            errorType = ErrorType.CODEC_ERROR,
            details = details,
            cause = cause
        )
        addErrorEntry(errorEntry)
        e("CodecError", errorEntry.toString(), cause)
    }
    
    /**
     * 记录协议数据包（仅在调试模式下）
     * 需求: 14.6
     */
    fun logPacket(tag: String, direction: String, packet: ByteArray) {
        if (debugMode) {
            val hexString = packet.joinToString(" ") { "%02X".format(it) }
            d(tag, "$direction Packet (${packet.size} bytes): $hexString")
        }
    }
    
    /**
     * 获取日志历史
     */
    fun getLogHistory(): List<LogEntry> {
        return logHistory.toList()
    }
    
    /**
     * 获取错误历史
     */
    fun getErrorHistory(): List<ErrorLogEntry> {
        return errorHistory.toList()
    }
    
    /**
     * 清除日志历史
     */
    fun clearLogHistory() {
        logHistory.clear()
    }
    
    /**
     * 清除错误历史
     */
    fun clearErrorHistory() {
        errorHistory.clear()
    }
    
    /**
     * 导出日志到字符串
     */
    fun exportLogs(): String {
        val sb = StringBuilder()
        sb.appendLine("=== Motor SDK Sender Logs ===")
        sb.appendLine("Generated at: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())}")
        sb.appendLine()
        
        sb.appendLine("--- Error History (${errorHistory.size}) ---")
        errorHistory.forEach { sb.appendLine(it.toString()) }
        sb.appendLine()
        
        sb.appendLine("--- Log History (${logHistory.size}) ---")
        logHistory.forEach { sb.appendLine(it.toString()) }
        
        return sb.toString()
    }
    
    // 私有辅助方法
    
    private fun addLogEntry(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        val entry = LogEntry(System.currentTimeMillis(), level, tag, message, throwable)
        logHistory.offer(entry)
        
        // 限制历史记录大小
        while (logHistory.size > MAX_LOG_HISTORY) {
            logHistory.poll()
        }
    }
    
    private fun addErrorEntry(entry: ErrorLogEntry) {
        errorHistory.offer(entry)
        
        // 限制历史记录大小
        while (errorHistory.size > MAX_LOG_HISTORY) {
            errorHistory.poll()
        }
    }
    
    private fun getErrorType(errorCode: ErrorCode): ErrorType {
        return when (errorCode.code) {
            in 1100..1199 -> ErrorType.BLE_ERROR
            in 1200..1299 -> ErrorType.WIFI_ERROR
            in 1300..1399 -> ErrorType.NETWORK_ERROR
            in 1400..1499 -> ErrorType.CONNECTION_ERROR
            in 1500..1599 -> ErrorType.PROTOCOL_ERROR
            in 1600..1699, in 1700..1799 -> ErrorType.CODEC_ERROR
            in 1800..1899, in 1900..1999 -> ErrorType.STREAMING_ERROR
            in 2000..2099 -> ErrorType.NAVIGATION_ERROR
            in 2200..2299 -> ErrorType.SECURITY_ERROR
            in 2300..2399 -> ErrorType.RESOURCE_ERROR
            else -> ErrorType.UNKNOWN_ERROR
        }
    }
}
