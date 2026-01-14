package com.motor.sdk.sender.ui.settings

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.motor.sdk.sender.SenderSDK
import com.motor.sdk.sender.model.MapProvider

/**
 * 设置Activity
 */
class SettingsActivity : AppCompatActivity() {
    
    private lateinit var sdk: SenderSDK
    
    private lateinit var spinnerMapProvider: Spinner
    private lateinit var etApiKey: EditText
    private lateinit var btnSave: Button
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        sdk = SenderSDK.getInstance(this)
        
        setupSimpleUI()
    }
    
    private fun setupSimpleUI() {
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        
        // 地图提供商
        layout.addView(android.widget.TextView(this).apply {
            text = "地图提供商"
            textSize = 16f
        })
        
        spinnerMapProvider = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SettingsActivity,
                android.R.layout.simple_spinner_item,
                arrayOf("高德地图", "百度地图")
            ).also {
                it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
        }
        layout.addView(spinnerMapProvider)
        
        // API Key
        layout.addView(android.widget.TextView(this).apply {
            text = "API Key"
            textSize = 16f
            setPadding(0, 32, 0, 8)
        })
        
        etApiKey = EditText(this).apply {
            hint = "请输入地图API Key"
        }
        layout.addView(etApiKey)
        
        // 保存按钮
        btnSave = Button(this).apply {
            text = "保存并初始化"
            setOnClickListener {
                saveSettings()
            }
        }
        layout.addView(btnSave)
        
        setContentView(layout)
    }
    
    private fun saveSettings() {
        val apiKey = etApiKey.text.toString()
        if (apiKey.isEmpty()) {
            Toast.makeText(this, "请输入API Key", Toast.LENGTH_SHORT).show()
            return
        }
        
        val provider = if (spinnerMapProvider.selectedItemPosition == 0) {
            MapProvider.AMAP
        } else {
            MapProvider.BAIDU
        }
        
        sdk.initialize(provider, apiKey, object : SenderSDK.InitializationCallback {
            override fun onInitialized() {
                runOnUiThread {
                    Toast.makeText(this@SettingsActivity, "初始化成功", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            
            override fun onInitializationFailed(error: com.motor.sdk.sender.model.SDKError) {
                runOnUiThread {
                    Toast.makeText(this@SettingsActivity, "初始化失败: ${error.message}", Toast.LENGTH_LONG).show()
                }
            }
        })
    }
}
