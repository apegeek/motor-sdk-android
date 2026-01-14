package com.motor.sdk.sender.ui.permission

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.motor.sdk.sender.R

/**
 * 权限请求Activity
 * 逐个请求所需权限，完成后返回结果
 */
class PermissionActivity : AppCompatActivity() {
    
    private lateinit var permissionIcon: ImageView
    private lateinit var permissionTitle: TextView
    private lateinit var permissionDesc: TextView
    private lateinit var permissionNextBtn: Button
    
    private val permissionsToRequest = mutableListOf<String>()
    private var currentPermissionIndex = 0
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_permission)
        
        initViews()
        setupPermissions()
        checkNextPermission()
    }
    
    private fun initViews() {
        permissionIcon = findViewById(R.id.permission_icon)
        permissionTitle = findViewById(R.id.permission_title)
        permissionDesc = findViewById(R.id.permission_desc)
        permissionNextBtn = findViewById(R.id.permission_next_btn)
        
        permissionNextBtn.setOnClickListener {
            requestCurrentPermission()
        }
    }
    
    private fun setupPermissions() {
        // 03: Location
        permissionsToRequest.add(Manifest.permission.ACCESS_FINE_LOCATION)
        
        // 04: Phone State
        permissionsToRequest.add(Manifest.permission.READ_PHONE_STATE)
        
        // 05: Contacts
        permissionsToRequest.add(Manifest.permission.READ_CONTACTS)
        
        // 06: Call Log
        permissionsToRequest.add(Manifest.permission.READ_CALL_LOG)
        
        // 07: System Alert Window (Overlay)
        permissionsToRequest.add(Manifest.permission.SYSTEM_ALERT_WINDOW)
        
        // Keep other permissions just in case, but after the main flow
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionsToRequest.add(Manifest.permission.BLUETOOTH_SCAN)
            permissionsToRequest.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }
    
    private fun checkNextPermission() {
        if (currentPermissionIndex >= permissionsToRequest.size) {
            // All done
            setResult(RESULT_OK)
            finish()
            return
        }
        
        val permission = permissionsToRequest[currentPermissionIndex]
        
        if (isPermissionGranted(permission)) {
            // Already granted, skip to next
            currentPermissionIndex++
            checkNextPermission()
        } else {
            // Need to request, show UI
            showPermissionUI(permission)
        }
    }
    
    private fun isPermissionGranted(permission: String): Boolean {
        if (permission == Manifest.permission.SYSTEM_ALERT_WINDOW) {
            return Settings.canDrawOverlays(this)
        }
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }
    
    private fun showPermissionUI(permission: String) {
        when (permission) {
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION -> {
                permissionIcon.setImageResource(android.R.drawable.ic_dialog_map)
                permissionTitle.text = "位置权限"
                permissionDesc.text = "确定定位您的当前位置，为您呈现完整的地图信息"
            }
            Manifest.permission.READ_PHONE_STATE -> {
                permissionIcon.setImageResource(android.R.drawable.ic_menu_call)
                permissionTitle.text = "获取手机信息"
                permissionDesc.text = "获取您的手机信号、电量等相关信息"
            }
            Manifest.permission.READ_CONTACTS -> {
                permissionIcon.setImageResource(android.R.drawable.ic_menu_my_calendar)
                permissionTitle.text = "通讯录"
                permissionDesc.text = "读取联系人信息，为您提供电话功能"
            }
            Manifest.permission.READ_CALL_LOG -> {
                permissionIcon.setImageResource(android.R.drawable.ic_menu_call)
                permissionTitle.text = "通话记录"
                permissionDesc.text = "读取通话记录，为您提供最近通话功能"
            }
            Manifest.permission.SYSTEM_ALERT_WINDOW -> {
                // Using a generic icon if specific one isn't available, or ic_popup_sync if available
                permissionIcon.setImageResource(android.R.drawable.ic_menu_view) 
                permissionTitle.text = "悬浮窗"
                permissionDesc.text = "开启悬浮窗权限，可使用息屏导航功能"
            }
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT -> {
                permissionIcon.setImageResource(android.R.drawable.stat_sys_data_bluetooth)
                permissionTitle.text = "蓝牙权限"
                permissionDesc.text = "用于通过蓝牙连接设备"
            }
            else -> {
                permissionIcon.setImageResource(android.R.drawable.ic_dialog_info)
                permissionTitle.text = "应用权限"
                permissionDesc.text = "为了正常使用功能，需要您授予此权限"
            }
        }
    }
    
    private fun requestCurrentPermission() {
        if (currentPermissionIndex < permissionsToRequest.size) {
            val permission = permissionsToRequest[currentPermissionIndex]
            
            if (permission == Manifest.permission.SYSTEM_ALERT_WINDOW) {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                intent.data = Uri.parse("package:$packageName")
                startActivity(intent)
            } else {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(permission),
                    REQUEST_CODE_PERMISSION
                )
            }
        }
    }
    
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        
        if (requestCode == REQUEST_CODE_PERMISSION) {
            // Move to next permission regardless of result (or could retry)
            currentPermissionIndex++
            checkNextPermission()
        }
    }
    
    override fun onResume() {
        super.onResume()
        
        // Re-check current permission status when returning from settings
        // This handles SYSTEM_ALERT_WINDOW and other manual setting changes
        if (currentPermissionIndex < permissionsToRequest.size) {
            val permission = permissionsToRequest[currentPermissionIndex]
            
            if (isPermissionGranted(permission)) {
                // Permission granted, move to next
                currentPermissionIndex++
                checkNextPermission()
            } else if (permission == Manifest.permission.SYSTEM_ALERT_WINDOW) {
                // For System Alert Window, sometimes there is a delay in the system updating the status.
                // We add a delayed check to be safe.
                permissionNextBtn.postDelayed({
                    if (!isFinishing && currentPermissionIndex < permissionsToRequest.size) {
                        if (isPermissionGranted(permissionsToRequest[currentPermissionIndex])) {
                            currentPermissionIndex++
                            checkNextPermission()
                        }
                    }
                }, 500)
            }
        }
    }
    
    companion object {
        private const val REQUEST_CODE_PERMISSION = 1001
    }
}
