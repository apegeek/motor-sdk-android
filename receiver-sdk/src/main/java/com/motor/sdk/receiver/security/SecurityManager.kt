package com.motor.sdk.receiver.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.motor.sdk.receiver.model.ErrorCode
import com.motor.sdk.receiver.model.SDKError
import com.motor.sdk.receiver.model.SDKException
import com.motor.sdk.receiver.util.SDKLogger
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 安全管理器
 * 需求: 19.1, 19.2, 19.3, 19.4
 * 
 * 功能:
 * - Wi-Fi密码加密传输
 * - 设备MAC和密钥验证
 * - 数据包长度验证
 * - 敏感信息加密存储
 */
class SecurityManager(private val context: Context) {
    
    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "MotorSDK_Key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128
        private const val IV_LENGTH = 12
        
        // 数据包最大长度限制（10MB）
        // 需求: 19.3
        private const val MAX_PACKET_LENGTH = 10 * 1024 * 1024
        
        // MAC地址正则表达式
        private val MAC_ADDRESS_PATTERN = Regex("^([0-9A-Fa-f]{2}[:-]){5}([0-9A-Fa-f]{2})$")
    }
    
    private val keyStore: KeyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply {
        load(null)
    }
    
    init {
        // 初始化密钥
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            generateKey()
        }
    }
    
    /**
     * 加密Wi-Fi密码
     * 需求: 19.1
     * 
     * @param password 明文密码
     * @return 加密后的密码（Base64编码）
     * @throws SDKError 加密失败时抛出
     */
    fun encryptWiFiPassword(password: String): String {
        try {
            val secretKey = getSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            
            val iv = cipher.iv
            val encryptedBytes = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
            
            // 将IV和加密数据组合
            val combined = iv + encryptedBytes
            
            val encrypted = Base64.encodeToString(combined, Base64.NO_WRAP)
            SDKLogger.d("SecurityManager", "Wi-Fi密码已加密")
            return encrypted
        } catch (e: Exception) {
            SDKLogger.e("SecurityManager", "Wi-Fi密码加密失败", e)
            throw SDKException(
                SDKError(
                    code = ErrorCode.ENCRYPTION_FAILED,
                    message = "Wi-Fi密码加密失败: ${e.message}",
                    cause = e
                )
            )
        }
    }
    
    /**
     * 解密Wi-Fi密码
     * 需求: 19.1
     * 
     * @param encryptedPassword 加密的密码（Base64编码）
     * @return 明文密码
     * @throws SDKError 解密失败时抛出
     */
    fun decryptWiFiPassword(encryptedPassword: String): String {
        try {
            val secretKey = getSecretKey()
            val combined = Base64.decode(encryptedPassword, Base64.NO_WRAP)
            
            // 分离IV和加密数据
            val iv = combined.copyOfRange(0, IV_LENGTH)
            val encryptedBytes = combined.copyOfRange(IV_LENGTH, combined.size)
            
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
            
            val decryptedBytes = cipher.doFinal(encryptedBytes)
            val decrypted = String(decryptedBytes, Charsets.UTF_8)
            
            SDKLogger.d("SecurityManager", "Wi-Fi密码已解密")
            return decrypted
        } catch (e: Exception) {
            SDKLogger.e("SecurityManager", "Wi-Fi密码解密失败", e)
            throw SDKException(
                SDKError(
                    code = ErrorCode.DECRYPTION_FAILED,
                    message = "Wi-Fi密码解密失败: ${e.message}",
                    cause = e
                )
            )
        }
    }
    
    /**
     * 验证MAC地址格式
     * 需求: 19.2
     * 
     * @param macAddress MAC地址字符串
     * @return true表示格式有效
     */
    fun validateMacAddress(macAddress: String): Boolean {
        val isValid = MAC_ADDRESS_PATTERN.matches(macAddress)
        if (!isValid) {
            SDKLogger.w("SecurityManager", "无效的MAC地址格式: $macAddress")
        }
        return isValid
    }
    
    /**
     * 验证设备密钥
     * 需求: 19.2
     * 
     * @param key 设备密钥
     * @return true表示密钥有效
     */
    fun validateDeviceKey(key: String): Boolean {
        // 密钥长度应该在8-64字符之间
        val isValid = key.length in 8..64
        if (!isValid) {
            SDKLogger.w("SecurityManager", "无效的设备密钥长度: ${key.length}")
        }
        return isValid
    }
    
    /**
     * 验证设备MAC地址和密钥
     * 需求: 19.2
     * 
     * @param macAddress MAC地址
     * @param key 设备密钥
     * @return true表示验证通过
     * @throws SDKError 验证失败时抛出
     */
    fun validateDevice(macAddress: String, key: String): Boolean {
        if (!validateMacAddress(macAddress)) {
            throw SDKException(
                SDKError(
                    code = ErrorCode.INVALID_MAC_ADDRESS,
                    message = "无效的MAC地址: $macAddress"
                )
            )
        }
        
        if (!validateDeviceKey(key)) {
            throw SDKException(
                SDKError(
                    code = ErrorCode.INVALID_KEY,
                    message = "无效的设备密钥"
                )
            )
        }
        
        SDKLogger.i("SecurityManager", "设备验证通过")
        return true
    }
    
    /**
     * 验证数据包长度
     * 需求: 19.3
     * 
     * @param length 声明的数据包长度
     * @return true表示长度有效
     * @throws SDKError 长度超出限制时抛出
     */
    fun validatePacketLength(length: Int): Boolean {
        if (length < 0) {
            SDKLogger.e("SecurityManager", "数据包长度为负数: $length")
            throw SDKException(
                SDKError(
                    code = ErrorCode.PROTOCOL_INVALID_LENGTH,
                    message = "数据包长度为负数: $length"
                )
            )
        }
        
        if (length > MAX_PACKET_LENGTH) {
            SDKLogger.e("SecurityManager", "数据包长度超出限制: $length > $MAX_PACKET_LENGTH")
            throw SDKException(
                SDKError(
                    code = ErrorCode.PROTOCOL_BUFFER_OVERFLOW,
                    message = "数据包长度超出限制: $length 字节（最大 $MAX_PACKET_LENGTH 字节）"
                )
            )
        }
        
        return true
    }
    
    /**
     * 加密敏感数据
     * 需求: 19.4
     * 
     * @param data 明文数据
     * @return 加密后的数据（Base64编码）
     * @throws SDKError 加密失败时抛出
     */
    fun encryptSensitiveData(data: String): String {
        try {
            val secretKey = getSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            
            val iv = cipher.iv
            val encryptedBytes = cipher.doFinal(data.toByteArray(Charsets.UTF_8))
            
            // 将IV和加密数据组合
            val combined = iv + encryptedBytes
            
            val encrypted = Base64.encodeToString(combined, Base64.NO_WRAP)
            SDKLogger.d("SecurityManager", "敏感数据已加密")
            return encrypted
        } catch (e: Exception) {
            SDKLogger.e("SecurityManager", "敏感数据加密失败", e)
            throw SDKException(
                SDKError(
                    code = ErrorCode.ENCRYPTION_FAILED,
                    message = "敏感数据加密失败: ${e.message}",
                    cause = e
                )
            )
        }
    }
    
    /**
     * 解密敏感数据
     * 需求: 19.4
     * 
     * @param encryptedData 加密的数据（Base64编码）
     * @return 明文数据
     * @throws SDKError 解密失败时抛出
     */
    fun decryptSensitiveData(encryptedData: String): String {
        try {
            val secretKey = getSecretKey()
            val combined = Base64.decode(encryptedData, Base64.NO_WRAP)
            
            // 分离IV和加密数据
            val iv = combined.copyOfRange(0, IV_LENGTH)
            val encryptedBytes = combined.copyOfRange(IV_LENGTH, combined.size)
            
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
            
            val decryptedBytes = cipher.doFinal(encryptedBytes)
            val decrypted = String(decryptedBytes, Charsets.UTF_8)
            
            SDKLogger.d("SecurityManager", "敏感数据已解密")
            return decrypted
        } catch (e: Exception) {
            SDKLogger.e("SecurityManager", "敏感数据解密失败", e)
            throw SDKException(
                SDKError(
                    code = ErrorCode.DECRYPTION_FAILED,
                    message = "敏感数据解密失败: ${e.message}",
                    cause = e
                )
            )
        }
    }
    
    /**
     * 记录安全日志
     * 需求: 19.5
     * 
     * @param event 安全事件
     * @param details 详细信息
     */
    fun logSecurityEvent(event: String, details: String) {
        SDKLogger.i("SecurityManager", "安全事件: $event - $details")
    }
    
    /**
     * 检测异常连接请求
     * 需求: 19.5
     * 
     * @param macAddress 连接设备的MAC地址
     * @param key 连接设备的密钥
     * @return true表示连接请求正常
     */
    fun detectAbnormalConnection(macAddress: String, key: String): Boolean {
        try {
            // 验证MAC地址和密钥
            validateDevice(macAddress, key)
            
            // 这里可以添加更多的异常检测逻辑
            // 例如：检查连接频率、黑名单等
            
            logSecurityEvent("连接请求", "MAC: $macAddress")
            return true
        } catch (e: SDKException) {
            logSecurityEvent("异常连接请求", "MAC: $macAddress, 原因: ${e.error.message}")
            return false
        }
    }
    
    // 私有辅助方法
    
    private fun generateKey() {
        try {
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                KEYSTORE_PROVIDER
            )
            
            val keyGenParameterSpec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            
            keyGenerator.init(keyGenParameterSpec)
            keyGenerator.generateKey()
            
            SDKLogger.i("SecurityManager", "密钥生成成功")
        } catch (e: Exception) {
            SDKLogger.e("SecurityManager", "密钥生成失败", e)
            throw SDKException(
                SDKError(
                    code = ErrorCode.ENCRYPTION_FAILED,
                    message = "密钥生成失败: ${e.message}",
                    cause = e
                )
            )
        }
    }
    
    private fun getSecretKey(): SecretKey {
        return keyStore.getKey(KEY_ALIAS, null) as SecretKey
    }
}
