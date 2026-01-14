package com.motor.sdk.sender.model

/**
 * SDK异常类
 * 用于抛出SDK相关的异常
 */
class SDKException(
    val error: SDKError
) : Exception(error.message, error.cause) {
    
    val code: ErrorCode
        get() = error.code
    
    override fun toString(): String {
        return "SDKException: $error"
    }
}
