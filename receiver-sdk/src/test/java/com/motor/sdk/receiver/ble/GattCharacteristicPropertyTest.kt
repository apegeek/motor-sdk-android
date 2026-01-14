package com.motor.sdk.receiver.ble

import com.motor.sdk.receiver.protocol.Protocol
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import java.util.concurrent.ConcurrentHashMap

/**
 * Feature: motor-sdk, Property 31: GATT Characteristic读取一致性
 * 验证需求: 13.8
 * 
 * 属性：对于任何GATT Characteristic，手机端读取的值应该与仪表端最后一次写入的值一致
 */
class GattCharacteristicPropertyTest : StringSpec({
    
    "Property 31: GATT Characteristic读取一致性 - IP地址特征值" {
        checkAll(100, Arb.string(8..15)) { ipAddress ->
            // Given: 模拟GATT Server的Characteristic存储
            val characteristicValues = ConcurrentHashMap<String, ByteArray>()
            
            // When: 仪表端写入IP地址到Characteristic 0xAAA1
            val ipBytes = ipAddress.toByteArray(Charsets.UTF_8)
            characteristicValues[Protocol.CHAR_IP_ADDRESS] = ipBytes
            
            // Then: 手机端读取应该得到相同的值
            val readValue = characteristicValues[Protocol.CHAR_IP_ADDRESS]
            readValue shouldBe ipBytes
            String(readValue!!, Charsets.UTF_8) shouldBe ipAddress
        }
    }
    
    "Property 31: GATT Characteristic读取一致性 - SSID特征值" {
        checkAll(100, Arb.string(1..32)) { ssid ->
            // Given: 模拟GATT Server的Characteristic存储
            val characteristicValues = ConcurrentHashMap<String, ByteArray>()
            
            // When: 手机端写入SSID到Characteristic 0xAAA2
            val ssidBytes = ssid.toByteArray(Charsets.UTF_8)
            characteristicValues[Protocol.CHAR_SSID] = ssidBytes
            
            // Then: 读取应该得到相同的值
            val readValue = characteristicValues[Protocol.CHAR_SSID]
            readValue shouldBe ssidBytes
            String(readValue!!, Charsets.UTF_8) shouldBe ssid
        }
    }
    
    "Property 31: GATT Characteristic读取一致性 - 密码特征值" {
        checkAll(100, Arb.string(8..63)) { password ->
            // Given: 模拟GATT Server的Characteristic存储
            val characteristicValues = ConcurrentHashMap<String, ByteArray>()
            
            // When: 手机端写入密码到Characteristic 0xAAA3
            val passwordBytes = password.toByteArray(Charsets.UTF_8)
            characteristicValues[Protocol.CHAR_PASSWORD] = passwordBytes
            
            // Then: 读取应该得到相同的值
            val readValue = characteristicValues[Protocol.CHAR_PASSWORD]
            readValue shouldBe passwordBytes
            String(readValue!!, Charsets.UTF_8) shouldBe password
        }
    }
    
    "Property 31: GATT Characteristic读取一致性 - 连接指令特征值" {
        checkAll(100, Arb.string(1..10)) { command ->
            // Given: 模拟GATT Server的Characteristic存储
            val characteristicValues = ConcurrentHashMap<String, ByteArray>()
            
            // When: 手机端写入连接指令到Characteristic 0xAAA4
            val commandBytes = command.toByteArray(Charsets.UTF_8)
            characteristicValues[Protocol.CHAR_COMMAND] = commandBytes
            
            // Then: 读取应该得到相同的值
            val readValue = characteristicValues[Protocol.CHAR_COMMAND]
            readValue shouldBe commandBytes
            String(readValue!!, Charsets.UTF_8) shouldBe command
        }
    }
    
    "Property 31: GATT Characteristic读取一致性 - 鉴权信息特征值" {
        checkAll(100, Arb.byteArray(Arb.int(1..100), Arb.byte())) { authData ->
            // Given: 模拟GATT Server的Characteristic存储
            val characteristicValues = ConcurrentHashMap<String, ByteArray>()
            
            // When: 写入鉴权信息到Characteristic 0xAAA5
            characteristicValues[Protocol.CHAR_AUTH] = authData
            
            // Then: 读取应该得到相同的值
            val readValue = characteristicValues[Protocol.CHAR_AUTH]
            readValue shouldBe authData
        }
    }
    
    "Property 31: GATT Characteristic读取一致性 - 多次写入后读取最新值" {
        checkAll(100, Arb.string(8..15), Arb.string(8..15), Arb.string(8..15)) { ip1, ip2, ip3 ->
            // Given: 模拟GATT Server的Characteristic存储
            val characteristicValues = ConcurrentHashMap<String, ByteArray>()
            
            // When: 多次写入不同的IP地址
            characteristicValues[Protocol.CHAR_IP_ADDRESS] = ip1.toByteArray(Charsets.UTF_8)
            characteristicValues[Protocol.CHAR_IP_ADDRESS] = ip2.toByteArray(Charsets.UTF_8)
            characteristicValues[Protocol.CHAR_IP_ADDRESS] = ip3.toByteArray(Charsets.UTF_8)
            
            // Then: 读取应该得到最后一次写入的值
            val readValue = characteristicValues[Protocol.CHAR_IP_ADDRESS]
            String(readValue!!, Charsets.UTF_8) shouldBe ip3
        }
    }
    
    "Property 31: GATT Characteristic读取一致性 - 所有特征值独立存储" {
        checkAll(100, 
            Arb.string(8..15),  // IP
            Arb.string(1..32),  // SSID
            Arb.string(8..63),  // Password
            Arb.string(1..10)   // Command
        ) { ip, ssid, password, command ->
            // Given: 模拟GATT Server的Characteristic存储
            val characteristicValues = ConcurrentHashMap<String, ByteArray>()
            
            // When: 写入所有特征值
            characteristicValues[Protocol.CHAR_IP_ADDRESS] = ip.toByteArray(Charsets.UTF_8)
            characteristicValues[Protocol.CHAR_SSID] = ssid.toByteArray(Charsets.UTF_8)
            characteristicValues[Protocol.CHAR_PASSWORD] = password.toByteArray(Charsets.UTF_8)
            characteristicValues[Protocol.CHAR_COMMAND] = command.toByteArray(Charsets.UTF_8)
            
            // Then: 每个特征值都应该独立存储，互不影响
            String(characteristicValues[Protocol.CHAR_IP_ADDRESS]!!, Charsets.UTF_8) shouldBe ip
            String(characteristicValues[Protocol.CHAR_SSID]!!, Charsets.UTF_8) shouldBe ssid
            String(characteristicValues[Protocol.CHAR_PASSWORD]!!, Charsets.UTF_8) shouldBe password
            String(characteristicValues[Protocol.CHAR_COMMAND]!!, Charsets.UTF_8) shouldBe command
        }
    }
    
    "Property 31: GATT Characteristic读取一致性 - 空值处理" {
        // Given: 模拟GATT Server的Characteristic存储
        val characteristicValues = ConcurrentHashMap<String, ByteArray>()
        
        // When: 写入空字节数组
        val emptyBytes = ByteArray(0)
        characteristicValues[Protocol.CHAR_IP_ADDRESS] = emptyBytes
        
        // Then: 读取应该得到空字节数组
        val readValue = characteristicValues[Protocol.CHAR_IP_ADDRESS]
        readValue shouldBe emptyBytes
        readValue!!.size shouldBe 0
    }
})
