package com.motor.sdk.sender.model

/**
 * 设备信息
 * 从二维码扫描获取的设备连接信息
 */
data class DeviceInfo(
    /** 设备ID（必需） */
    val deviceId: String,
    
    /** IP地址（必需） */
    val ip: String,
    
    /** MAC地址（可选） */
    val mac: String? = null,
    
    /** WiFi SSID（可选） */
    val ssid: String? = null,
    
    /** WiFi密码（可选） */
    val password: String? = null,
    
    /** 设备名称（可选） */
    val deviceName: String? = null,
    
    /** 认证密钥（可选） */
    val key: String? = null
) {
    /**
     * 检查是否包含完整的连接信息
     */
    fun isComplete(): Boolean {
        return deviceId.isNotEmpty() && ip.isNotEmpty()
    }
    
    /**
     * 检查是否包含WiFi信息
     */
    fun hasWiFiInfo(): Boolean {
        return !ssid.isNullOrEmpty() && !password.isNullOrEmpty()
    }
    
    override fun toString(): String {
        return buildString {
            append("DeviceInfo(")
            append("deviceId='$deviceId', ")
            append("ip='$ip'")
            if (mac != null) append(", mac='$mac'")
            if (deviceName != null) append(", name='$deviceName'")
            if (ssid != null) append(", ssid='$ssid'")
            if (password != null) append(", pwd='***'") // 隐藏密码
            if (key != null) append(", key='${key.take(8)}...'") // 只显示前8位
            append(")")
        }
    }
    
    companion object {
        private const val TAG = "DeviceInfo"
        
        /**
         * 从二维码内容解析设备信息
         * 
         * 支持的二维码格式:
         * 1. HTTP URL: http://xxx?device=xxx&IP=192.168.1.100&ssid=xxx&pwd=xxx&key=xxx
         * 2. motor://connect?deviceId=xxx&ip=192.168.1.100&ssid=xxx&password=xxx
         * 3. JSON格式: {"deviceId":"xxx","ip":"192.168.1.100",...}
         * 4. 简单格式: deviceId,ip,ssid,password
         * 5. IP地址格式: 192.168.1.100 (自动生成deviceId)
         * 
         * @param qrCode 二维码内容
         * @return DeviceInfo对象，解析失败返回null
         */
        fun fromQRCode(qrCode: String): DeviceInfo? {
            android.util.Log.d(TAG, "解析二维码: $qrCode")
            
            return try {
                when {
                    // 格式1: HTTP/HTTPS URL (支持你的格式)
                    qrCode.startsWith("http://") || qrCode.startsWith("https://") -> {
                        parseHttpUrl(qrCode)
                    }
                    // 格式2: motor://connect协议
                    qrCode.startsWith("motor://connect") -> {
                        parseMotorProtocol(qrCode)
                    }
                    // 格式3: JSON格式
                    qrCode.trim().startsWith("{") -> {
                        parseJson(qrCode)
                    }
                    // 格式4: 逗号分隔格式
                    qrCode.contains(",") -> {
                        parseCsv(qrCode)
                    }
                    // 格式5: 纯IP地址
                    qrCode.matches(Regex("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}")) -> {
                        parseIpOnly(qrCode)
                    }
                    // 其他格式，尝试作为IP处理
                    else -> {
                        android.util.Log.w(TAG, "未知的二维码格式，尝试作为IP处理")
                        parseIpOnly(qrCode.trim())
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "解析二维码失败", e)
                null
            }
        }
        
        /**
         * 解析HTTP URL格式的二维码
         * 格式: http://xxx?device=xxx&IP=192.168.1.100&ssid=xxx&pwd=xxx&key=xxx
         */
        private fun parseHttpUrl(qrCode: String): DeviceInfo? {
            val uri = android.net.Uri.parse(qrCode)
            
            // 支持多种参数名称
            val deviceId = uri.getQueryParameter("device") 
                ?: uri.getQueryParameter("deviceId") 
                ?: return null
                
            val ip = uri.getQueryParameter("IP")  // 大写IP
                ?: uri.getQueryParameter("ip")     // 小写ip
                ?: return null
                
            val mac = uri.getQueryParameter("mac")
            val ssid = uri.getQueryParameter("ssid")
            
            // 支持pwd和password两种参数名
            val password = uri.getQueryParameter("pwd") 
                ?: uri.getQueryParameter("password")
                
            val deviceName = uri.getQueryParameter("name")
            val key = uri.getQueryParameter("key")
            
            android.util.Log.d(TAG, "HTTP URL解析成功: deviceId=$deviceId, ip=$ip, ssid=$ssid, key=${key?.take(8)}...")
            
            return DeviceInfo(
                deviceId = deviceId,
                ip = ip,
                mac = mac,
                ssid = ssid,
                password = password,
                deviceName = deviceName,
                key = key
            )
        }
        
        private fun parseMotorProtocol(qrCode: String): DeviceInfo? {
            val uri = android.net.Uri.parse(qrCode)
            val deviceId = uri.getQueryParameter("deviceId") ?: return null
            val ip = uri.getQueryParameter("ip") ?: return null
            val mac = uri.getQueryParameter("mac")
            val ssid = uri.getQueryParameter("ssid")
            val password = uri.getQueryParameter("password")
            val deviceName = uri.getQueryParameter("name")
            val key = uri.getQueryParameter("key")
            
            return DeviceInfo(
                deviceId = deviceId,
                ip = ip,
                mac = mac,
                ssid = ssid,
                password = password,
                deviceName = deviceName,
                key = key
            )
        }
        
        private fun parseJson(qrCode: String): DeviceInfo? {
            // 简单的JSON解析（不依赖第三方库）
            val json = qrCode.trim()
            val deviceId = extractJsonValue(json, "deviceId") ?: return null
            val ip = extractJsonValue(json, "ip") ?: return null
            val mac = extractJsonValue(json, "mac")
            val ssid = extractJsonValue(json, "ssid")
            val password = extractJsonValue(json, "password")
            val deviceName = extractJsonValue(json, "name") ?: extractJsonValue(json, "deviceName")
            val key = extractJsonValue(json, "key")
            
            return DeviceInfo(
                deviceId = deviceId,
                ip = ip,
                mac = mac,
                ssid = ssid,
                password = password,
                deviceName = deviceName,
                key = key
            )
        }
        
        private fun extractJsonValue(json: String, key: String): String? {
            val pattern = "\"$key\"\\s*:\\s*\"([^\"]*)\""
            val regex = Regex(pattern)
            return regex.find(json)?.groupValues?.get(1)
        }
        
        private fun parseCsv(qrCode: String): DeviceInfo? {
            val parts = qrCode.split(",").map { it.trim() }
            if (parts.size < 2) return null
            
            val deviceId = parts.getOrNull(0) ?: return null
            val ip = parts.getOrNull(1) ?: return null
            val ssid = parts.getOrNull(2)
            val password = parts.getOrNull(3)
            val mac = parts.getOrNull(4)
            
            return DeviceInfo(
                deviceId = deviceId,
                ip = ip,
                mac = mac,
                ssid = ssid,
                password = password
            )
        }
        
        private fun parseIpOnly(ip: String): DeviceInfo? {
            if (ip.isEmpty()) return null
            
            // 使用IP作为deviceId
            return DeviceInfo(
                deviceId = "device_${ip.replace(".", "_")}",
                ip = ip
            )
        }
    }
}
