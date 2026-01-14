package com.motor.sdk.sender.ui.connection

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.motor.sdk.sender.SenderSDK
import com.motor.sdk.sender.model.ConnectionState
import com.motor.sdk.sender.model.DeviceInfo
import com.motor.sdk.sender.model.SDKError
import com.motor.sdk.sender.ui.SenderUI

/**
 * 设备连接Activity
 * 提供二维码扫描、BLE扫描、手动输入等连接方式
 */
class DeviceConnectionActivity : AppCompatActivity() {
    
    private lateinit var sdk: SenderSDK
    private var deviceInfo: DeviceInfo? = null
    
    // 权限请求
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            // 权限已授予，继续操作
            startQRCodeScanner()
        } else {
            Toast.makeText(this, "需要相机和位置权限才能扫描设备", Toast.LENGTH_LONG).show()
        }
    }
    
    // Permission Activity Launcher
    private val permissionActivityLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            deviceInfo?.let { connectToDevice(it) }
        } else {
            Toast.makeText(this, "需要授予相关权限才能连接", Toast.LENGTH_SHORT).show()
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        sdk = SenderSDK.getInstance(this)
        
        // 简单UI：直接启动二维码扫描
        checkPermissionsAndStartScanner()
    }
    
    private fun checkPermissionsAndStartScanner() {
        val permissions = mutableListOf<String>()
        
        // 相机权限
        permissions.add(Manifest.permission.CAMERA)
        
        // 位置权限（WiFi连接需要）
        permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        
        // WiFi权限
        permissions.add(Manifest.permission.ACCESS_WIFI_STATE)
        permissions.add(Manifest.permission.CHANGE_WIFI_STATE)
        
        // Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        
        // 检查权限
        val permissionsToRequest = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        
        if (permissionsToRequest.isNotEmpty()) {
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            startQRCodeScanner()
        }
    }
    
    private fun startQRCodeScanner() {
        // 启动二维码扫描Fragment
        supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, QRCodeScanFragment.newInstance())
            .commit()
    }
    
    /**
     * 处理扫描到的二维码
     */
    fun onQRCodeScanned(qrCode: String) {
        // 解析二维码
        deviceInfo = parseQRCode(qrCode)
        
        if (deviceInfo != null) {
            // 开始连接前先检查权限
            val intent = android.content.Intent(this, com.motor.sdk.sender.ui.permission.PermissionActivity::class.java)
            permissionActivityLauncher.launch(intent)
        } else {
            Toast.makeText(this, "二维码格式错误", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun parseQRCode(qrCode: String): DeviceInfo? {
        try {
            val uri = android.net.Uri.parse(qrCode)
            
            val ip = uri.getQueryParameter("IP") ?: uri.getQueryParameter("ip")
            val deviceId = uri.getQueryParameter("device") ?: uri.getQueryParameter("id")
            val mac = uri.getQueryParameter("mac") ?: uri.getQueryParameter("MAC")
            val ssid = uri.getQueryParameter("ssid") ?: uri.getQueryParameter("SSID")
            val password = uri.getQueryParameter("pwd") ?: uri.getQueryParameter("password")
            val deviceName = uri.getQueryParameter("name")
            val key = uri.getQueryParameter("key")
            
            if (ip != null && deviceId != null) {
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
        } catch (e: Exception) {
            e.printStackTrace()
        }
        
        return null
    }
    
    private fun connectToDevice(deviceInfo: DeviceInfo) {
        // Show Connecting UI
        val connectingFragment = ConnectingFragment.newInstance(deviceInfo.deviceName ?: "设备")
        supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, connectingFragment)
            .commit()
            
        // Toast.makeText(this, "正在连接到 ${deviceInfo.deviceName ?: deviceInfo.deviceId}...", Toast.LENGTH_SHORT).show()
        
        sdk.connectWithDeviceInfo(deviceInfo, object : SenderSDK.ConnectionCallback {
            override fun onConnectionStateChanged(state: ConnectionState) {
                runOnUiThread {
                    when (state) {
                        ConnectionState.WIFI_CONNECTING -> {
                            connectingFragment.updateStatus("正在连接WiFi...")
                        }
                        ConnectionState.TCP_CONNECTING -> {
                            connectingFragment.updateStatus("正在建立TCP连接...")
                        }
                        else -> {}
                    }
                }
            }
            
            override fun onConnected() {
                runOnUiThread {
                    connectingFragment.updateStatus("连接成功！")
                    
                    // Delay slightly to show success message
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        // 返回结果
                        setResult(SenderUI.RESULT_DEVICE_CONNECTED)
                        finish()
                    }, 500)
                }
            }
            
            override fun onDisconnected() {
                runOnUiThread {
                    Toast.makeText(this@DeviceConnectionActivity, "连接断开", Toast.LENGTH_SHORT).show()
                }
            }
            
            override fun onConnectionFailed(error: SDKError) {
                runOnUiThread {
                    androidx.appcompat.app.AlertDialog.Builder(this@DeviceConnectionActivity)
                        .setTitle("连接失败")
                        .setMessage("错误: ${error.message}\n\n请确保您已连接到设备WiFi，或者设备已开启热点。")
                        .setPositiveButton("重试") { _, _ ->
                            connectToDevice(deviceInfo)
                        }
                        .setNegativeButton("取消") { _, _ ->
                            startQRCodeScanner()
                        }
                        .setCancelable(false)
                        .show()
                }
            }
        })
    }
}
