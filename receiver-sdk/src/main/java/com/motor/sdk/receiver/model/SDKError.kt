package com.motor.sdk.receiver.model

/**
 * SDK错误信息类
 * 封装错误码、错误消息和原始异常
 */
data class SDKError(
    /**
     * 错误码
     */
    val code: ErrorCode,
    
    /**
     * 错误消息
     */
    val message: String,
    
    /**
     * 原始异常（可选）
     */
    val cause: Throwable? = null,
    
    /**
     * 时间戳
     */
    val timestamp: Long = System.currentTimeMillis()
) {
    override fun toString(): String {
        return "SDKError(code=$code, message='$message', timestamp=$timestamp${if (cause != null) ", cause=${cause.message}" else ""})"
    }
}

class SDKException(val error: SDKError) : RuntimeException(error.message, error.cause)
