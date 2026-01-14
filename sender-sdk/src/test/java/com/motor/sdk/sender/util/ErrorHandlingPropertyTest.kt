package com.motor.sdk.sender.util

import com.motor.sdk.sender.model.ErrorCode
import com.motor.sdk.sender.model.SDKError
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.property.Arb
import io.kotest.property.arbitrary.*
import io.kotest.property.checkAll

/**
 * 错误处理属性测试
 * 
 * **属性32**: 错误日志记录完整性
 * **验证需求: 14.1, 14.2, 14.3**
 * 
 * Feature: motor-sdk, Property 32: 错误日志记录完整性
 */
class ErrorHandlingPropertyTest : StringSpec({
    
    beforeTest {
        // 清除日志历史
        SDKLogger.clearLogHistory()
        SDKLogger.clearErrorHistory()
        SDKLogger.debugMode = true
    }
    
    afterTest {
        SDKLogger.debugMode = false
    }
    
    "Property 32: 错误日志记录完整性 - 网络错误" {
        // 生成随机网络错误码
        val networkErrorCodes = listOf(
            ErrorCode.TCP_CONNECTION_REFUSED,
            ErrorCode.TCP_CONNECTION_TIMEOUT,
            ErrorCode.TCP_CONNECTION_FAILED,
            ErrorCode.TCP_NETWORK_UNREACHABLE,
            ErrorCode.TCP_SEND_FAILED,
            ErrorCode.TCP_RECEIVE_FAILED
        )
        
        checkAll(100, Arb.element(networkErrorCodes), Arb.string(1..100)) { errorCode, message ->
            // 清除历史
            SDKLogger.clearErrorHistory()
            
            // 记录网络错误
            SDKLogger.logNetworkError(errorCode, message)
            
            // 验证错误历史中有记录
            val errorHistory = SDKLogger.getErrorHistory()
            errorHistory.size shouldBe 1
            
            // 验证错误日志包含所有必需字段
            val errorEntry = errorHistory.first()
            errorEntry.errorCode shouldBe errorCode
            errorEntry.message shouldBe message
            errorEntry.errorType shouldBe SDKLogger.ErrorType.NETWORK_ERROR
            errorEntry.timestamp shouldNotBe 0L
            
            // 验证toString包含关键信息
            val logString = errorEntry.toString()
            logString shouldContain errorCode.code.toString()
            logString shouldContain message
            logString shouldContain "NETWORK_ERROR"
        }
    }
    
    "Property 32: 错误日志记录完整性 - 协议错误" {
        // 生成随机协议错误码
        val protocolErrorCodes = listOf(
            ErrorCode.PROTOCOL_PARSE_ERROR,
            ErrorCode.PROTOCOL_ENCODE_ERROR,
            ErrorCode.PROTOCOL_INVALID_HEADER,
            ErrorCode.PROTOCOL_INVALID_LENGTH,
            ErrorCode.PROTOCOL_BUFFER_OVERFLOW,
            ErrorCode.JSON_PARSE_ERROR,
            ErrorCode.JSON_ENCODE_ERROR
        )
        
        checkAll(100, Arb.element(protocolErrorCodes), Arb.string(1..100)) { errorCode, message ->
            // 清除历史
            SDKLogger.clearErrorHistory()
            
            // 记录协议错误
            SDKLogger.logProtocolError(errorCode, message)
            
            // 验证错误历史中有记录
            val errorHistory = SDKLogger.getErrorHistory()
            errorHistory.size shouldBe 1
            
            // 验证错误日志包含所有必需字段
            val errorEntry = errorHistory.first()
            errorEntry.errorCode shouldBe errorCode
            errorEntry.message shouldBe message
            errorEntry.errorType shouldBe SDKLogger.ErrorType.PROTOCOL_ERROR
            errorEntry.timestamp shouldNotBe 0L
            
            // 验证toString包含关键信息
            val logString = errorEntry.toString()
            logString shouldContain errorCode.code.toString()
            logString shouldContain message
            logString shouldContain "PROTOCOL_ERROR"
        }
    }
    
    "Property 32: 错误日志记录完整性 - 编解码错误" {
        // 生成随机编解码错误码
        val codecErrorCodes = listOf(
            ErrorCode.ENCODER_INITIALIZATION_FAILED,
            ErrorCode.ENCODER_ENCODE_FAILED,
            ErrorCode.ENCODER_NOT_SUPPORTED,
            ErrorCode.ENCODER_RESOURCE_EXHAUSTED,
            ErrorCode.DECODER_INITIALIZATION_FAILED,
            ErrorCode.DECODER_DECODE_FAILED,
            ErrorCode.DECODER_NOT_SUPPORTED,
            ErrorCode.DECODER_CONTINUOUS_FAILURE
        )
        
        checkAll(100, Arb.element(codecErrorCodes), Arb.string(1..100)) { errorCode, message ->
            // 清除历史
            SDKLogger.clearErrorHistory()
            
            // 记录编解码错误
            SDKLogger.logCodecError(errorCode, message)
            
            // 验证错误历史中有记录
            val errorHistory = SDKLogger.getErrorHistory()
            errorHistory.size shouldBe 1
            
            // 验证错误日志包含所有必需字段
            val errorEntry = errorHistory.first()
            errorEntry.errorCode shouldBe errorCode
            errorEntry.message shouldBe message
            errorEntry.errorType shouldBe SDKLogger.ErrorType.CODEC_ERROR
            errorEntry.timestamp shouldNotBe 0L
            
            // 验证toString包含关键信息
            val logString = errorEntry.toString()
            logString shouldContain errorCode.code.toString()
            logString shouldContain message
            logString shouldContain "CODEC_ERROR"
        }
    }
    
    "Property 32: 错误日志记录完整性 - SDKError对象" {
        // 生成随机错误码
        val allErrorCodes = ErrorCode.values().toList()
        
        checkAll(100, Arb.element(allErrorCodes), Arb.string(1..100)) { errorCode, message ->
            // 清除历史
            SDKLogger.clearErrorHistory()
            
            // 创建SDKError并记录
            val sdkError = SDKError(
                code = errorCode,
                message = message
            )
            SDKLogger.logError(sdkError)
            
            // 验证错误历史中有记录
            val errorHistory = SDKLogger.getErrorHistory()
            errorHistory.size shouldBe 1
            
            // 验证错误日志包含所有必需字段
            val errorEntry = errorHistory.first()
            errorEntry.errorCode shouldBe errorCode
            errorEntry.message shouldBe message
            errorEntry.timestamp shouldNotBe 0L
            
            // 验证toString包含关键信息
            val logString = errorEntry.toString()
            logString shouldContain errorCode.code.toString()
            logString shouldContain message
        }
    }
    
    "Property 32: 错误日志记录完整性 - 带详细信息和异常" {
        val errorCodes = listOf(
            ErrorCode.TCP_CONNECTION_FAILED,
            ErrorCode.PROTOCOL_PARSE_ERROR,
            ErrorCode.ENCODER_ENCODE_FAILED
        )
        
        checkAll(100, Arb.element(errorCodes), Arb.string(1..100), Arb.string(1..200)) { errorCode, message, details ->
            // 清除历史
            SDKLogger.clearErrorHistory()
            
            // 创建异常
            val exception = RuntimeException("Test exception")
            
            // 记录带详细信息和异常的错误
            SDKLogger.logNetworkError(errorCode, message, details, exception)
            
            // 验证错误历史中有记录
            val errorHistory = SDKLogger.getErrorHistory()
            errorHistory.size shouldBe 1
            
            // 验证错误日志包含所有必需字段
            val errorEntry = errorHistory.first()
            errorEntry.errorCode shouldBe errorCode
            errorEntry.message shouldBe message
            errorEntry.details shouldBe details
            errorEntry.cause shouldBe exception
            errorEntry.timestamp shouldNotBe 0L
            
            // 验证toString包含所有信息
            val logString = errorEntry.toString()
            logString shouldContain errorCode.code.toString()
            logString shouldContain message
            logString shouldContain details
            logString shouldContain "Test exception"
        }
    }
    
    "Property 32: 错误日志记录完整性 - 时间戳准确性" {
        checkAll(100, Arb.element(ErrorCode.values().toList()), Arb.string(1..100)) { errorCode, message ->
            // 清除历史
            SDKLogger.clearErrorHistory()
            
            // 记录错误前的时间戳
            val beforeTimestamp = System.currentTimeMillis()
            
            // 记录错误
            val sdkError = SDKError(code = errorCode, message = message)
            SDKLogger.logError(sdkError)
            
            // 记录错误后的时间戳
            val afterTimestamp = System.currentTimeMillis()
            
            // 验证错误时间戳在合理范围内
            val errorHistory = SDKLogger.getErrorHistory()
            val errorEntry = errorHistory.first()
            
            (errorEntry.timestamp >= beforeTimestamp) shouldBe true
            (errorEntry.timestamp <= afterTimestamp) shouldBe true
        }
    }
    
    "Property 32: 错误日志记录完整性 - 多个错误记录" {
        checkAll(50, Arb.list(Arb.element(ErrorCode.values().toList()), 1..10)) { errorCodes ->
            // 清除历史
            SDKLogger.clearErrorHistory()
            
            // 记录多个错误
            errorCodes.forEach { errorCode ->
                val sdkError = SDKError(code = errorCode, message = "Error: ${errorCode.name}")
                SDKLogger.logError(sdkError)
            }
            
            // 验证所有错误都被记录
            val errorHistory = SDKLogger.getErrorHistory()
            errorHistory.size shouldBe errorCodes.size
            
            // 验证每个错误都有完整的字段
            errorHistory.forEachIndexed { index, errorEntry ->
                errorEntry.errorCode shouldBe errorCodes[index]
                errorEntry.message shouldContain errorCodes[index].name
                errorEntry.timestamp shouldNotBe 0L
            }
        }
    }
})
