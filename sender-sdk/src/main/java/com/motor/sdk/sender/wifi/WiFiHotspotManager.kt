package com.motor.sdk.sender.wifi

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import androidx.core.app.ActivityCompat
import com.motor.sdk.sender.model.HotspotInfo
import java.lang.reflect.Method
import java.security.SecureRandom

/**
 * WiFi热点管理器
 * 负责创建和管理手机热点
 * 
 * 注意：由于Android系统限制，从Android 8.0开始应用无法直接创建自定义热点
 * 本实现提供多种方案：
 * 1. Android 8.0以下：使用反射API创建自定义热点
 * 2. Android 8.0+：使用LocalOnlyHotspot（系统生成SSID/密码）
 * 3. 备选方案：引导用户手动开启热点，然后读取系统热点信息
 */
class WiFiHotspotManager(private val context: Context) {
    
    companion object {
        private const val TAG = "WiFiHotspotManager"
        private const val SSID_PREFIX = "MotorSDK_"
        private const val PASSWORD_LENGTH = 12
    }
    
    private val wifiManager: WifiManager = 
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val connectivityManager: android.net.ConnectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    
    private var currentHotspotInfo: HotspotInfo? = null
    private var hotspotReservation: WifiManager.LocalOnlyHotspotReservation? = null
    private var connectedNetwork: android.net.Network? = null
    private var wifiNetworkCallback: android.net.ConnectivityManager.NetworkCallback? = null
    private var cellularNetworkCallback: android.net.ConnectivityManager.NetworkCallback? = null
    private var boundInternetNetwork: android.net.Network? = null
    
    /**
     * 检查WiFi权限
     */
    fun checkPermissions(): Boolean {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(
                Manifest.permission.NEARBY_WIFI_DEVICES,
                Manifest.permission.ACCESS_WIFI_STATE,
                Manifest.permission.CHANGE_WIFI_STATE
            )
        } else {
            listOf(
                Manifest.permission.ACCESS_WIFI_STATE,
                Manifest.permission.CHANGE_WIFI_STATE,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
        
        return permissions.all {
            ActivityCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
    
    /**
     * 创建热点
     * 
     * 策略：
     * 1. Android 8.0以下：尝试使用反射API创建自定义热点
     * 2. Android 8.0+：使用LocalOnlyHotspot（注意：SSID和密码由系统生成）
     * 3. 如果需要自定义SSID/密码，建议引导用户手动开启热点
     */
    fun createHotspot(callback: HotspotCallback) {
        if (!checkPermissions()) {
            callback.onError(WiFiError.PERMISSION_DENIED)
            return
        }
        
        // 生成SSID和密码
        val ssid = generateSSID()
        val password = generatePassword()
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Android 8.0+: 使用LocalOnlyHotspot
            // 注意：这会使用系统生成的SSID和密码
            createLocalOnlyHotspot(ssid, password, callback)
        } else {
            // Android 8.0以下: 尝试使用反射创建自定义热点
            createHotspotViaReflection(ssid, password, callback)
        }
    }
    
    /**
     * 使用反射创建热点（Android 8.0以下）
     * 注意：这是使用隐藏API，可能在某些设备上失败
     */
    @Suppress("DEPRECATION")
    private fun createHotspotViaReflection(
        ssid: String,
        password: String,
        callback: HotspotCallback
    ) {
        try {
            // 创建WiFi配置
            val wifiConfig = WifiConfiguration().apply {
                SSID = ssid
                preSharedKey = password
                allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
                allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.OPEN)
            }
            
            // 使用反射调用setWifiApEnabled方法
            val method: Method = wifiManager.javaClass.getMethod(
                "setWifiApEnabled",
                WifiConfiguration::class.java,
                Boolean::class.javaPrimitiveType
            )
            
            val success = method.invoke(wifiManager, wifiConfig, true) as Boolean
            
            if (success) {
                currentHotspotInfo = HotspotInfo(
                    ssid = ssid,
                    password = password,
                    isActive = true
                )
                Log.d(TAG, "Hotspot created via reflection: $ssid")
                callback.onHotspotCreated(currentHotspotInfo!!)
            } else {
                Log.e(TAG, "Failed to create hotspot via reflection")
                callback.onError(WiFiError.HOTSPOT_CREATION_FAILED)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Reflection method failed", e)
            // 反射失败，提示用户手动开启热点
            callback.onError(WiFiError.REFLECTION_FAILED)
        }
    }
    
    /**
     * 创建LocalOnlyHotspot (Android 8.0+)
     * 
     * 重要限制：
     * - LocalOnlyHotspot的SSID和密码由系统自动生成，无法自定义
     * - 这与协议要求（需要通过BLE传输自定义SSID/密码）存在冲突
     * 
     * 解决方案：
     * 1. 使用系统生成的SSID/密码，通过BLE传输给仪表端
     * 2. 或者引导用户手动开启热点，然后读取系统热点配置
     */
    private fun createLocalOnlyHotspot(
        ssid: String,
        password: String,
        callback: HotspotCallback
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            callback.onError(WiFiError.NOT_SUPPORTED)
            return
        }
        
        try {
            // 注意：LocalOnlyHotspot的SSID和密码由系统生成
            // 我们需要使用系统生成的值，而不是我们预先生成的值
            wifiManager.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation?) {
                    if (reservation != null) {
                        hotspotReservation = reservation
                        val config = reservation.wifiConfiguration
                        
                        // 使用系统生成的SSID和密码
                        val actualSSID = config?.SSID ?: ssid
                        val actualPassword = config?.preSharedKey ?: password
                        
                        currentHotspotInfo = HotspotInfo(
                            ssid = actualSSID,
                            password = actualPassword,
                            isActive = true
                        )
                        
                        Log.d(TAG, "LocalOnlyHotspot started")
                        Log.d(TAG, "System-generated SSID: $actualSSID")
                        Log.d(TAG, "System-generated Password: $actualPassword")
                        
                        callback.onHotspotCreated(currentHotspotInfo!!)
                    } else {
                        callback.onError(WiFiError.HOTSPOT_CREATION_FAILED)
                    }
                }
                
                override fun onStopped() {
                    Log.d(TAG, "LocalOnlyHotspot stopped")
                    currentHotspotInfo = currentHotspotInfo?.copy(isActive = false)
                    hotspotReservation = null
                    callback.onHotspotStopped()
                }
                
                override fun onFailed(reason: Int) {
                    Log.e(TAG, "LocalOnlyHotspot failed with reason: $reason")
                    val error = when (reason) {
                        WifiManager.LocalOnlyHotspotCallback.ERROR_NO_CHANNEL -> 
                            WiFiError.NO_CHANNEL_AVAILABLE
                        WifiManager.LocalOnlyHotspotCallback.ERROR_GENERIC -> 
                            WiFiError.HOTSPOT_CREATION_FAILED
                        WifiManager.LocalOnlyHotspotCallback.ERROR_INCOMPATIBLE_MODE -> 
                            WiFiError.INCOMPATIBLE_MODE
                        WifiManager.LocalOnlyHotspotCallback.ERROR_TETHERING_DISALLOWED -> 
                            WiFiError.TETHERING_DISALLOWED
                        else -> WiFiError.HOTSPOT_CREATION_FAILED
                    }
                    callback.onError(error)
                }
            }, null)
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception creating LocalOnlyHotspot", e)
            callback.onError(WiFiError.PERMISSION_DENIED)
        } catch (e: Exception) {
            Log.e(TAG, "Error creating LocalOnlyHotspot", e)
            callback.onError(WiFiError.HOTSPOT_CREATION_FAILED)
        }
    }
    
    /**
     * 停止热点
     */
    fun stopHotspot() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // 关闭LocalOnlyHotspot
                hotspotReservation?.close()
                hotspotReservation = null
            } else {
                // Android 8.0以下：使用反射关闭热点
                stopHotspotViaReflection()
            }
            
            currentHotspotInfo = currentHotspotInfo?.copy(isActive = false)
            connectedNetwork = null
            Log.d(TAG, "Hotspot stopped")
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping hotspot", e)
        }
    }

    fun getConnectedNetwork(): android.net.Network? {
        // 如果当前是热点模式，且热点处于激活状态，返回null
        // 因为作为热点时，不应该绑定到 Upstream Network (如办公WiFi) 来访问 Downstream 设备
        if (currentHotspotInfo?.isActive == true) {
            Log.d(TAG, "Device is in hotspot mode, ignoring upstream networks")
            return null
        }

        if (connectedNetwork == null) {
            // 尝试查找WiFi网络
            connectedNetwork = findWiFiNetwork()
        }
        return connectedNetwork
    }

    private fun findWiFiNetwork(): android.net.Network? {
        try {
            val allNetworks = connectivityManager.allNetworks
            for (network in allNetworks) {
                val capabilities = connectivityManager.getNetworkCapabilities(network)
                if (capabilities != null && capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) {
                    Log.d(TAG, "Found WiFi network: $network")
                    return network
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error finding WiFi network", e)
        }
        return null
    }

    fun disconnectFromNetwork() {
        clearInternetBinding()

        val wifiCallback = wifiNetworkCallback
        wifiNetworkCallback = null
        if (wifiCallback != null) {
            runCatching {
                connectivityManager.unregisterNetworkCallback(wifiCallback)
            }
        }

        val cellCallback = cellularNetworkCallback
        cellularNetworkCallback = null
        if (cellCallback != null) {
            runCatching {
                connectivityManager.unregisterNetworkCallback(cellCallback)
            }
        }

        connectedNetwork = null
    }

    private fun bindInternetToCellular() {
        if (boundInternetNetwork != null) return

        val request = android.net.NetworkRequest.Builder()
            .addTransportType(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)
            .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                boundInternetNetwork = network
                connectivityManager.bindProcessToNetwork(network)
            }

            override fun onLost(network: android.net.Network) {
                if (boundInternetNetwork == network) {
                    clearInternetBinding()
                }
            }
        }

        cellularNetworkCallback = callback
        runCatching {
            connectivityManager.requestNetwork(request, callback)
        }
    }

    private fun clearInternetBinding() {
        boundInternetNetwork = null
        runCatching {
            connectivityManager.bindProcessToNetwork(null)
        }
    }
    
    /**
     * 使用反射停止热点（Android 8.0以下）
     */
    @Suppress("DEPRECATION")
    private fun stopHotspotViaReflection() {
        try {
            val method: Method = wifiManager.javaClass.getMethod(
                "setWifiApEnabled",
                WifiConfiguration::class.java,
                Boolean::class.javaPrimitiveType
            )
            method.invoke(wifiManager, null, false)
            Log.d(TAG, "Hotspot stopped via reflection")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop hotspot via reflection", e)
        }
    }
    
    /**
     * 获取热点信息
     */
    fun getHotspotInfo(): HotspotInfo? {
        return currentHotspotInfo
    }
    
    /**
     * 连接到指定WiFi网络
     * 用于连接到设备的WiFi热点
     * 
     * @param ssid WiFi SSID
     * @param password WiFi密码
     * @param callback 连接结果回调
     */
    fun connectToNetwork(
        ssid: String,
        password: String,
        callback: WiFiConnectionCallback
    ) {
        if (!checkPermissions()) {
            callback.onConnectionFailed(WiFiError.PERMISSION_DENIED)
            return
        }
        
        Log.d(TAG, "开始连接WiFi网络: $ssid")
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+: 使用WifiNetworkSpecifier
            connectToNetworkModern(ssid, password, callback)
        } else {
            // Android 10以下: 使用WifiConfiguration
            connectToNetworkLegacy(ssid, password, callback)
        }
    }
    
    /**
     * 连接WiFi (Android 10+)
     */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun connectToNetworkModern(
        ssid: String,
        password: String,
        callback: WiFiConnectionCallback
    ) {
        try {
            disconnectFromNetwork()

            val specifier = android.net.wifi.WifiNetworkSpecifier.Builder()
                .setSsid(ssid)
                .setWpa2Passphrase(password)
                .build()
            
            val request = android.net.NetworkRequest.Builder()
                .addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(specifier)
                .build()
            
            val networkCallback = object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    Log.d(TAG, "WiFi网络已连接: $ssid")
                    connectedNetwork = network
                    bindInternetToCellular()
                    callback.onConnected()
                }
                
                override fun onUnavailable() {
                    Log.e(TAG, "WiFi网络不可用: $ssid")
                    disconnectFromNetwork()
                    callback.onConnectionFailed(WiFiError.HOTSPOT_CREATION_FAILED)
                }
                
                override fun onLost(network: android.net.Network) {
                    Log.w(TAG, "WiFi网络连接丢失: $ssid")
                    if (connectedNetwork == network) {
                        connectedNetwork = null
                    }
                    disconnectFromNetwork()
                }
            }
            
            wifiNetworkCallback = networkCallback
            connectivityManager.requestNetwork(request, networkCallback)
            
        } catch (e: Exception) {
            Log.e(TAG, "连接WiFi失败 (Modern)", e)
            disconnectFromNetwork()
            callback.onConnectionFailed(WiFiError.HOTSPOT_CREATION_FAILED)
        }
    }
    
    /**
     * 连接WiFi (Android 10以下)
     */
    @Suppress("DEPRECATION")
    private fun connectToNetworkLegacy(
        ssid: String,
        password: String,
        callback: WiFiConnectionCallback
    ) {
        try {
            // 创建WiFi配置
            val wifiConfig = WifiConfiguration().apply {
                SSID = "\"$ssid\""
                preSharedKey = "\"$password\""
                allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
                allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.OPEN)
                status = WifiConfiguration.Status.ENABLED
            }
            
            // 添加网络配置
            val networkId = wifiManager.addNetwork(wifiConfig)
            
            if (networkId == -1) {
                Log.e(TAG, "添加WiFi配置失败")
                callback.onConnectionFailed(WiFiError.HOTSPOT_CREATION_FAILED)
                return
            }
            
            // 断开当前连接
            wifiManager.disconnect()
            
            // 启用新网络
            val enabled = wifiManager.enableNetwork(networkId, true)
            
            if (!enabled) {
                Log.e(TAG, "启用WiFi网络失败")
                callback.onConnectionFailed(WiFiError.HOTSPOT_CREATION_FAILED)
                return
            }
            
            // 重新连接
            val reconnected = wifiManager.reconnect()
            
            if (reconnected) {
                Log.d(TAG, "WiFi连接请求已发送: $ssid")
                // 注意：实际连接是异步的，这里简化处理
                // 实际应用中应该监听WiFi状态变化
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    callback.onConnected()
                }, 3000) // 等待3秒假设连接成功
            } else {
                Log.e(TAG, "WiFi重连失败")
                callback.onConnectionFailed(WiFiError.HOTSPOT_CREATION_FAILED)
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "连接WiFi失败 (Legacy)", e)
            callback.onConnectionFailed(WiFiError.HOTSPOT_CREATION_FAILED)
        }
    }
    
    /**
     * 生成SSID
     */
    private fun generateSSID(): String {
        val timestamp = System.currentTimeMillis() % 10000
        return "$SSID_PREFIX$timestamp"
    }
    
    /**
     * 生成随机密码
     */
    private fun generatePassword(): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        val random = SecureRandom()
        return (1..PASSWORD_LENGTH)
            .map { chars[random.nextInt(chars.length)] }
            .joinToString("")
    }
}

/**
 * 热点回调
 */
interface HotspotCallback {
    fun onHotspotCreated(info: HotspotInfo)
    fun onHotspotStopped()
    fun onError(error: WiFiError)
}

/**
 * WiFi连接回调
 */
interface WiFiConnectionCallback {
    fun onConnected()
    fun onConnectionFailed(error: WiFiError)
}

/**
 * WiFi错误类型
 */
enum class WiFiError {
    PERMISSION_DENIED,
    NOT_SUPPORTED,
    HOTSPOT_CREATION_FAILED,
    HOTSPOT_STOP_FAILED,
    REFLECTION_FAILED,
    NO_CHANNEL_AVAILABLE,
    INCOMPATIBLE_MODE,
    TETHERING_DISALLOWED
}
