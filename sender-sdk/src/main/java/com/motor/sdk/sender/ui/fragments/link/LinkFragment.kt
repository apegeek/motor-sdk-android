package com.motor.sdk.sender.ui.fragments.link

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.cardview.widget.CardView
import androidx.fragment.app.Fragment
import com.motor.sdk.sender.R
import com.motor.sdk.sender.SenderSDK
import com.motor.sdk.sender.model.SDKError
import com.motor.sdk.sender.ui.SenderUI
import com.motor.sdk.sender.ui.main.MainActivity
import com.motor.sdk.sender.ui.state.CastingState
import com.motor.sdk.sender.ui.state.CastingStateListener

/**
 * 智慧互联首页 Fragment
 * 提供设备连接状态展示、功能入口和设备切换
 */
class LinkFragment : Fragment(), CastingStateListener {
    
    private lateinit var statusTag: TextView
    private lateinit var deviceNameTV: TextView
    
    private lateinit var groupDisconnected: androidx.constraintlayout.widget.Group
    private lateinit var groupConnected: androidx.constraintlayout.widget.Group
    
    private lateinit var btnScan: Button
    private lateinit var btnSwitchDevice: Button
    
    // Connected UI elements
    private lateinit var optimizationCard: View
    private lateinit var locationCard: View
    private lateinit var gridFunction1: CardView // Lock Screen (Hidden/Removed in new UI)
    private lateinit var gridFunction2: CardView // Screen Cast
    private lateinit var cardSearch: CardView
    private lateinit var cardAutoConnect: CardView
    private lateinit var switchAutoConnect: Switch
    
    private var pendingNavigationSwitch = false
    
    // Permission launcher for Nearby Devices check
    private val permissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        // Handle results if needed
    }

    private val screenCaptureLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val castingStateManager = (activity as? MainActivity)?.getCastingStateManager()
        val data = result.data

        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val sdk = SenderUI.getSDKInstance()

            sdk?.startScreenMirroring(result.resultCode, data, object : SenderSDK.StreamingCallback {
                override fun onStreamingStarted() {
                    activity?.runOnUiThread {
                        castingStateManager?.updateState(CastingState.ACTIVE)
                        Toast.makeText(requireContext(), "投屏已启动", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onStreamingFailed(error: SDKError) {
                    activity?.runOnUiThread {
                        castingStateManager?.updateState(CastingState.ERROR)
                        Toast.makeText(
                            requireContext(),
                            "投屏启动失败: ${error.message}，正在断开重连...",
                            Toast.LENGTH_LONG
                        ).show()

                        val currentSdk = SenderUI.getSDKInstance()
                        currentSdk?.disconnect()
                        updateConnectionStatus()

                        Handler(Looper.getMainLooper()).postDelayed({
                            castingStateManager?.updateState(CastingState.IDLE)
                        }, 2000)
                    }
                }

                override fun onStreamingStopped() {
                    activity?.runOnUiThread {
                        castingStateManager?.updateState(CastingState.IDLE)
                    }
                }

                override fun onDurationWarning(durationMs: Long) {
                    activity?.runOnUiThread {
                        val hours = durationMs / (1000 * 60 * 60)
                        Toast.makeText(
                            requireContext(),
                            "投屏已持续 $hours 小时",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            })
        } else {
            castingStateManager?.updateState(CastingState.IDLE)
            Toast.makeText(
                requireContext(),
                "需要屏幕录制权限才能投屏",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_link, container, false)
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        // Slight transparency to force system to render the underlying map fragment (for background casting)
        view.alpha = 0.99f
        
        initViews(view)
        registerCastingStateListener()
        updateConnectionStatus()
        checkPermissions()
    }
    
    private fun checkPermissions() {
        val permissions = mutableListOf<String>()
        permissions.add(android.Manifest.permission.ACCESS_FINE_LOCATION)
        permissions.add(android.Manifest.permission.READ_PHONE_STATE)
        permissions.add(android.Manifest.permission.READ_CONTACTS)
        permissions.add(android.Manifest.permission.READ_CALL_LOG)
        
        // Filter out granted permissions
        val notGranted = permissions.filter {
            androidx.core.content.ContextCompat.checkSelfPermission(requireContext(), it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        
        if (notGranted.isNotEmpty()) {
             permissionLauncher.launch(notGranted.toTypedArray())
        }
        
        // Check overlay permission
        if (!android.provider.Settings.canDrawOverlays(requireContext())) {
            android.app.AlertDialog.Builder(requireContext())
                .setTitle("需要悬浮窗权限")
                .setMessage("投屏功能需要悬浮窗权限，请在设置中开启")
                .setPositiveButton("去开启") { _, _ ->
                    val intent = Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                    intent.data = android.net.Uri.parse("package:${requireContext().packageName}")
                    startActivity(intent)
                }
                .setNegativeButton("取消", null)
                .show()
        }
    }
    
    override fun onResume() {
        super.onResume()
        updateConnectionStatus()
        
        // Sync with current casting state
        val castingStateManager = (activity as? MainActivity)?.getCastingStateManager()
        val currentState = castingStateManager?.getCurrentState() ?: CastingState.IDLE
        onCastingStateChanged(currentState)
        
        // Check for Nearby Devices permission on Android 13+
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(requireContext(), android.Manifest.permission.NEARBY_WIFI_DEVICES) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                 permissionLauncher.launch(arrayOf(android.Manifest.permission.NEARBY_WIFI_DEVICES))
            }
        }
    }
    
    private fun initViews(view: View) {
        statusTag = view.findViewById(R.id.statusTag)
        deviceNameTV = view.findViewById(R.id.deviceNameTV)
        
        groupDisconnected = view.findViewById(R.id.groupDisconnected)
        groupConnected = view.findViewById(R.id.groupConnected)
        
        btnScan = view.findViewById(R.id.btnScan)
        btnSwitchDevice = view.findViewById(R.id.btnSwitchDevice)
        
        // Connected UI
        optimizationCard = view.findViewById(R.id.optimizationCard)
        locationCard = view.findViewById(R.id.locationCard)
        gridFunction1 = view.findViewById(R.id.gridFunction1)
        gridFunction2 = view.findViewById(R.id.gridFunction2)
        cardSearch = view.findViewById(R.id.cardSearch)
        cardAutoConnect = view.findViewById(R.id.cardAutoConnect)
        switchAutoConnect = view.findViewById(R.id.switchAutoConnect)
        
        // Scan to Connect
        btnScan.setOnClickListener {
            activity?.let {
                SenderUI.startDeviceConnection(it, 1001)
            }
        }
        
        // Switch Device / Disconnect
        btnSwitchDevice.setOnClickListener {
            val sdk = SenderUI.getSDKInstance()
            if (sdk?.isConnected() == true) {
                sdk.disconnect()
                updateConnectionStatus()
            }
            // Launch Scan immediately
            activity?.let {
                SenderUI.startDeviceConnection(it, 1001)
            }
        }
        
        // Lock Screen (Function 1)
        gridFunction1.setOnClickListener {
             Toast.makeText(context, "锁屏节能模式已开启", Toast.LENGTH_SHORT).show()
        }
        
        // Screen Cast (Function 2)
        gridFunction2.setOnClickListener {
            handleScreenCasting()
        }
        
        // Search Address
        cardSearch.setOnClickListener {
            (activity as? MainActivity)?.switchToNavigationTab()
        }
        
        // Optimization
        optimizationCard.setOnClickListener {
            Toast.makeText(context, "正在优化连接...", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun handleScreenCasting() {
        val sdk = SenderUI.getSDKInstance()
        if (sdk?.isConnected() == true) {
            // Already connected, toggle casting
            val castingStateManager = (activity as? MainActivity)?.getCastingStateManager()
            val currentState = castingStateManager?.getCurrentState() ?: CastingState.IDLE
            
            if (currentState == CastingState.IDLE) {
                startScreenCasting()
            } else {
                stopScreenCasting()
            }
        } else {
            // Not connected, start connection flow
            activity?.let {
                SenderUI.startDeviceConnection(it, 1001)
            }
        }
    }
    
    private fun updateConnectionStatus() {
        val sdk = SenderUI.getSDKInstance()
        val isConnected = sdk?.isConnected() == true
        
        if (isConnected) {
            statusTag.visibility = View.VISIBLE
            
            // Show device name only when connected
            deviceNameTV.visibility = View.VISIBLE
            val deviceId = sdk?.getConnectedDeviceId()
            
            // Format Device ID
            val displayName = if (!deviceId.isNullOrEmpty()) {
                "设备ID: ${deviceId.uppercase()}"
            } else {
                "设备ID: 8F2A-9X1B-7742" // Dummy default for design preview
            }
            deviceNameTV.text = displayName
            
            // Show connected UI
            groupDisconnected.visibility = View.GONE
            groupConnected.visibility = View.VISIBLE
            
            // Automatically start background casting when connected
            (activity as? MainActivity)?.startBackgroundMapCasting()
            
            // Check if we need to switch to Navigation tab (e.g. after scan)
            if (pendingNavigationSwitch) {
                pendingNavigationSwitch = false
            }
            
        } else {
            statusTag.visibility = View.INVISIBLE
            
            // Hide device name when disconnected
            deviceNameTV.visibility = View.INVISIBLE
            deviceNameTV.text = "" // Clear text
            
            // Show disconnected UI
            groupDisconnected.visibility = View.VISIBLE
            groupConnected.visibility = View.GONE
        }
    }
    
    private fun registerCastingStateListener() {
        val castingStateManager = (activity as? MainActivity)?.getCastingStateManager()
        castingStateManager?.registerListener(this)
    }
    
    /**
     * Starts screen casting
     * Requests screen capture permission if needed
     */
    private fun startScreenCasting() {
        // Check if already casting
        val castingStateManager = (activity as? MainActivity)?.getCastingStateManager()
        val currentState = castingStateManager?.getCurrentState() ?: CastingState.IDLE
        
        if (currentState != CastingState.IDLE) {
            if (currentState == CastingState.STARTING) {
                Toast.makeText(requireContext(), "正在启动中，请稍候...", Toast.LENGTH_SHORT).show()
            }
            return // Prevent duplicate start requests
        }
        
        // Update state to STARTING
        castingStateManager?.updateState(CastingState.STARTING)
        
        Toast.makeText(requireContext(), "正在请求投屏权限...", Toast.LENGTH_SHORT).show()
        
        // Request screen capture permission
        val mediaProjectionManager = requireContext().getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val intent = mediaProjectionManager.createScreenCaptureIntent()
        screenCaptureLauncher.launch(intent)
    }
    
    /**
     * Stops screen casting
     */
    private fun stopScreenCasting() {
        val castingStateManager = (activity as? MainActivity)?.getCastingStateManager()
        castingStateManager?.updateState(CastingState.STOPPING)
        
        val sdk = SenderUI.getSDKInstance()
        sdk?.stopScreenMirroring()
        
        // Update state to IDLE
        castingStateManager?.updateState(CastingState.IDLE)
        
        Toast.makeText(requireContext(), "投屏已停止", Toast.LENGTH_SHORT).show()
    }
    
    override fun onCastingStateChanged(state: CastingState) {
        // Handle state changes if needed (e.g., update UI)
        activity?.runOnUiThread {
            when (state) {
                CastingState.ACTIVE -> {
                    // Update UI to show Active state (e.g. change button text/color)
                    Toast.makeText(requireContext(), "投屏已连接", Toast.LENGTH_SHORT).show()
                }
                CastingState.ERROR -> {
                    // Error is handled in onStreamingFailed, but we ensure dialog is gone
                }
                else -> {}
            }
        }
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        val castingStateManager = (activity as? MainActivity)?.getCastingStateManager()
        castingStateManager?.unregisterListener(this)
    }
    
    
}
