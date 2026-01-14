package com.motor.sdk.sender.ui.fragments.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.cardview.widget.CardView
import androidx.fragment.app.Fragment
import com.motor.sdk.sender.R

/**
 * Settings Fragment
 * Optimized with new UI design: Profile card, App Settings, System info
 */
class SettingsFragment : Fragment() {

    private lateinit var btnBack: View
    private lateinit var cardProfile: CardView
    private lateinit var ivAvatar: ImageView
    private lateinit var tvUsername: TextView
    private lateinit var tvUserId: TextView
    
    private lateinit var itemCastSettings: View
    private lateinit var itemNavSettings: View
    private lateinit var itemConnectionSettings: View
    
    private lateinit var itemAbout: View
    private lateinit var tvVersion: TextView
    private lateinit var btnLogout: View

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_settings, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        initViews(view)
        setupListeners()
        updateInfo()
    }

    private fun initViews(view: View) {
        btnBack = view.findViewById(R.id.btn_back)
        cardProfile = view.findViewById(R.id.card_profile)
        ivAvatar = view.findViewById(R.id.iv_avatar)
        tvUsername = view.findViewById(R.id.tv_username)
        tvUserId = view.findViewById(R.id.tv_user_id)
        
        itemCastSettings = view.findViewById(R.id.item_cast_settings)
        itemNavSettings = view.findViewById(R.id.item_nav_settings)
        itemConnectionSettings = view.findViewById(R.id.item_connection_settings)
        
        itemAbout = view.findViewById(R.id.item_about)
        tvVersion = view.findViewById(R.id.tv_version)
        btnLogout = view.findViewById(R.id.btn_logout)
    }

    private fun setupListeners() {
        btnBack.setOnClickListener {
            activity?.onBackPressed()
        }
        
        cardProfile.setOnClickListener {
            Toast.makeText(context, "个人信息", Toast.LENGTH_SHORT).show()
        }
        
        itemCastSettings.setOnClickListener {
            Toast.makeText(context, "投屏设置", Toast.LENGTH_SHORT).show()
        }
        
        itemNavSettings.setOnClickListener {
             Toast.makeText(context, "导航偏好", Toast.LENGTH_SHORT).show()
        }
        
        itemConnectionSettings.setOnClickListener {
             Toast.makeText(context, "连接管理", Toast.LENGTH_SHORT).show()
        }
        
        itemAbout.setOnClickListener {
             Toast.makeText(context, "关于我们", Toast.LENGTH_SHORT).show()
        }
        
        btnLogout.setOnClickListener {
             Toast.makeText(context, "正在退出...", Toast.LENGTH_SHORT).show()
             // TODO: Implement actual logout logic
        }
    }

    private fun updateInfo() {
        // Update version info dynamically if needed
        try {
            val packageInfo = context?.packageManager?.getPackageInfo(context?.packageName ?: "", 0)
            val versionName = packageInfo?.versionName
            // val versionCode = packageInfo?.versionCode
            // tvVersion.text = "版本 $versionName" 
            // Keeping design hardcoded value for now to match pixel-perfect requirement
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    override fun onResume() {
        super.onResume()
        // Force Portrait orientation for Settings page
        activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
}
