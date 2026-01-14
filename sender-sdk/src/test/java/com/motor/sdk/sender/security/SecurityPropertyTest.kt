package com.motor.sdk.sender.security

import android.content.Context
import com.motor.sdk.sender.model.ErrorCode
import com.motor.sdk.sender.model.SDKError
import com.motor.sdk.sender.model.SDKException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.*
import io.kotest.property.checkAll
import io.mockk.mockk

/**
 * 安全功能属性测试
 * 
 * **属性33**: Wi-Fi密码加密传输
 * **验证需求: 19.1**
 * 
 * **属性34**: 数据包长度验证
 * **验证需求: 19.3**
 * 
 * Feature: motor-sdk, Property 33: Wi-Fi密码加密传输
 * Feature: motor-sdk, Property 34: 数据包长度验证
 */
class SecurityPropertyTest : StringSpec({
    
    lateinit var securityManager: SecurityManager
    
    beforeTest {
        securityManager = SecurityManager(mockk<Context>(relaxed = true))
    }
    
    "Property 33: Wi-Fi密码加密传输 - 加密后不应该是明文" {
        checkAll(100, Arb.string(8..64)) { password ->
            // 加密密码
            val encrypted = securityManager.encryptWiFiPassword(password)
            
            // 验证加密后的密码不等于原始密码
            encrypted shouldNotBe password
            
            // 验证加密后的密码不包含原始密码（防止简单编码）
            if (password.length > 4) {
                encrypted.contains(password) shouldBe false
            }
        }
    }
    
    "Property 33: Wi-Fi密码加密传输 - 往返一致性" {
        checkAll(100, Arb.string(1..128)) { password ->
            // 加密密码
            val encrypted = securityManager.encryptWiFiPassword(password)
            
            // 解密密码
            val decrypted = securityManager.decryptWiFiPassword(encrypted)
            
            // 验证解密后的密码等于原始密码
            decrypted shouldBe password
        }
    }
    
    "Property 33: Wi-Fi密码加密传输 - 相同密码每次加密结果不同（使用随机IV）" {
        checkAll(50, Arb.string(8..32)) { password ->
            // 多次加密同一个密码
            val encrypted1 = securityManager.encryptWiFiPassword(password)
            val encrypted2 = securityManager.encryptWiFiPassword(password)
            
            // 验证每次加密结果不同（因为使用了随机IV）
            encrypted1 shouldNotBe encrypted2
            
            // 但解密后应该都等于原始密码
            securityManager.decryptWiFiPassword(encrypted1) shouldBe password
            securityManager.decryptWiFiPassword(encrypted2) shouldBe password
        }
    }
    
    "Property 33: Wi-Fi密码加密传输 - 空密码处理" {
        // 空密码也应该能正确加密和解密
        val password = ""
        val encrypted = securityManager.encryptWiFiPassword(password)
        val decrypted = securityManager.decryptWiFiPassword(encrypted)
        
        decrypted shouldBe password
    }
    
    "Property 33: Wi-Fi密码加密传输 - 特殊字符密码" {
        val specialPasswords = listOf(
            "!@#$%^&*()",
            "密码123",
            "пароль",
            "🔒🔑",
            "a\nb\tc"
        )
        
        specialPasswords.forEach { password ->
            val encrypted = securityManager.encryptWiFiPassword(password)
            val decrypted = securityManager.decryptWiFiPassword(encrypted)
            
            decrypted shouldBe password
        }
    }
    
    "Property 34: 数据包长度验证 - 有效长度范围" {
        // 生成0到10MB之间的随机长度
        checkAll(100, Arb.int(0..10 * 1024 * 1024)) { length ->
            // 验证长度应该通过
            val result = securityManager.validatePacketLength(length)
            result shouldBe true
        }
    }
    
    "Property 34: 数据包长度验证 - 负数长度应该抛出异常" {
        checkAll(100, Arb.int(Int.MIN_VALUE..-1)) { length ->
            // 验证负数长度应该抛出异常
            val exception = shouldThrow<SDKException> {
                securityManager.validatePacketLength(length)
            }
            
            exception.code shouldBe ErrorCode.PROTOCOL_INVALID_LENGTH
        }
    }
    
    "Property 34: 数据包长度验证 - 超大长度应该抛出异常" {
        // 生成超过10MB的随机长度
        checkAll(100, Arb.int(10 * 1024 * 1024 + 1..Int.MAX_VALUE)) { length ->
            // 验证超大长度应该抛出异常
            val exception = shouldThrow<SDKException> {
                securityManager.validatePacketLength(length)
            }
            
            exception.code shouldBe ErrorCode.PROTOCOL_BUFFER_OVERFLOW
        }
    }
    
    "Property 34: 数据包长度验证 - 边界值测试" {
        // 测试边界值
        val boundaryValues = listOf(
            0,                          // 最小有效值
            1,                          // 最小正数
            10 * 1024 * 1024,          // 最大有效值
            10 * 1024 * 1024 - 1       // 最大有效值-1
        )
        
        boundaryValues.forEach { length ->
            val result = securityManager.validatePacketLength(length)
            result shouldBe true
        }
        
        // 测试无效边界值
        val invalidBoundaryValues = listOf(
            -1,                         // 最大无效负数
            10 * 1024 * 1024 + 1       // 最小无效正数
        )
        
        invalidBoundaryValues.forEach { length ->
            shouldThrow<SDKException> {
                securityManager.validatePacketLength(length)
            }
        }
    }
    
    "Property: MAC地址验证 - 有效格式" {
        val validMacAddresses = listOf(
            "00:11:22:33:44:55",
            "AA:BB:CC:DD:EE:FF",
            "00-11-22-33-44-55",
            "aa:bb:cc:dd:ee:ff",
            "A0:B1:C2:D3:E4:F5"
        )
        
        validMacAddresses.forEach { mac ->
            val result = securityManager.validateMacAddress(mac)
            result shouldBe true
        }
    }
    
    "Property: MAC地址验证 - 无效格式" {
        val invalidMacAddresses = listOf(
            "00:11:22:33:44",           // 太短
            "00:11:22:33:44:55:66",     // 太长
            "00:11:22:33:44:GG",        // 无效字符
            "00-11:22-33:44-55",        // 混合分隔符
            "001122334455",             // 无分隔符
            ""                          // 空字符串
        )
        
        invalidMacAddresses.forEach { mac ->
            val result = securityManager.validateMacAddress(mac)
            result shouldBe false
        }
    }
    
    "Property: 设备密钥验证 - 有效长度" {
        checkAll(100, Arb.string(8..64)) { key ->
            val result = securityManager.validateDeviceKey(key)
            result shouldBe true
        }
    }
    
    "Property: 设备密钥验证 - 无效长度" {
        // 太短的密钥
        checkAll(50, Arb.string(0..7)) { key ->
            val result = securityManager.validateDeviceKey(key)
            result shouldBe false
        }
        
        // 太长的密钥
        checkAll(50, Arb.string(65..100)) { key ->
            val result = securityManager.validateDeviceKey(key)
            result shouldBe false
        }
    }
    
    "Property: 敏感数据加密往返一致性" {
        checkAll(100, Arb.string(1..256)) { data ->
            // 加密数据
            val encrypted = securityManager.encryptSensitiveData(data)
            
            // 验证加密后不等于原始数据
            encrypted shouldNotBe data
            
            // 解密数据
            val decrypted = securityManager.decryptSensitiveData(encrypted)
            
            // 验证解密后等于原始数据
            decrypted shouldBe data
        }
    }
})
