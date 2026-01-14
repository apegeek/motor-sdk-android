package com.motor.sdk.sender.ui.main

import android.os.Bundle
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.motor.sdk.sender.R
import com.motor.sdk.sender.ui.fragments.link.LinkFragment
import com.motor.sdk.sender.ui.fragments.navigation.NavigationFragment
import com.motor.sdk.sender.ui.fragments.settings.SettingsFragment
import com.motor.sdk.sender.ui.state.CastingStateManager

/**
 * SDK主界面
 * 包含底部导航栏和三个Fragment: 连接、导航、设置
 * 
 * Requirements: 5.1, 5.2
 */
class MainActivity : AppCompatActivity() {
    
    private lateinit var bottomNav: BottomNavigationView
    
    private val linkFragment by lazy {
        supportFragmentManager.findFragmentByTag("TAG_LINK") as? LinkFragment ?: LinkFragment()
    }
    private val navigationFragment by lazy {
        supportFragmentManager.findFragmentByTag("TAG_NAV") as? NavigationFragment ?: NavigationFragment()
    }
    private val settingsFragment by lazy {
        supportFragmentManager.findFragmentByTag("TAG_SETTINGS") as? SettingsFragment ?: SettingsFragment()
    }
    
    private var currentFragment: Fragment? = null
    
    // Casting state manager instance - shared across all fragments
    private val castingStateManager = CastingStateManager()
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main_sdk)
        
        initViews()
        
        if (savedInstanceState != null) {
            // Restore currentFragment
            currentFragment = supportFragmentManager.fragments.firstOrNull { it.isVisible }
        } else {
            // Initial setup: Add NavigationFragment FIRST (bottom layer), then LinkFragment (top layer)
            // We do NOT hide NavigationFragment. Instead, we rely on LinkFragment covering it.
            // LinkFragment has alpha=0.99f to force system to render the underlying NavigationFragment.
            val transaction = supportFragmentManager.beginTransaction()
            
            if (!navigationFragment.isAdded) {
                transaction.add(R.id.fragment_container, navigationFragment, "TAG_NAV")
                // Start in background mode (hides UI buttons but keeps map rendering)
                navigationFragment.enterBackgroundCastingMode()
            }
            
            if (!linkFragment.isAdded) {
                transaction.add(R.id.fragment_container, linkFragment, "TAG_LINK")
            }
            
            transaction.commit()
            // Ensure LinkFragment is on top after commit
            supportFragmentManager.executePendingTransactions()
            findViewById<android.view.ViewGroup>(R.id.fragment_container)?.bringChildToFront(linkFragment.view)
            
            currentFragment = linkFragment
            
            // 应用导航配置
            com.motor.sdk.sender.ui.SenderUI.currentNavConfig?.let { config ->
                navigationFragment.updateConfig(config)
            }
        }
    }
    
    private fun initViews() {
        bottomNav = findViewById(R.id.bottom_navigation)
        
        // Disable default icon tint to show original icon colors
        bottomNav.itemIconTintList = null
        
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_link -> {
                    showFragment(linkFragment)
                    true
                }
                R.id.nav_navigation -> {
                    val sdk = com.motor.sdk.sender.ui.SenderUI.getSDKInstance()
                    if (sdk?.isConnected() == true) {
                        showFragment(navigationFragment)
                        true
                    } else {
                        android.widget.Toast.makeText(this, "请先连接仪表", android.widget.Toast.LENGTH_SHORT).show()
                        false
                    }
                }
                R.id.nav_settings -> {
                    showFragment(settingsFragment)
                    true
                }
                else -> false
            }
        }
    }
    
    private fun showFragment(fragment: Fragment) {
        if (fragment == currentFragment) return
        
        val transaction = supportFragmentManager.beginTransaction()
        
        if (fragment == linkFragment) {
            // Show Link. 
            // Put Navigation into Background Mode (Transparent, non-interactive)
            if (settingsFragment.isAdded) transaction.hide(settingsFragment)
            
            transaction.show(linkFragment)
            // Do not hide NavigationFragment, just make it transparent
            if (navigationFragment.isAdded) {
                navigationFragment.enterBackgroundCastingMode()
                transaction.show(navigationFragment) // Ensure it's "shown" to system
            }
            // Ensure LinkFragment is on top (since we want it to cover the map)
            transaction.runOnCommit {
                 findViewById<android.view.ViewGroup>(R.id.fragment_container)?.bringChildToFront(linkFragment.view)
            }

        } else if (fragment == navigationFragment) {
            // Show Nav (Normal Mode). 
            // LinkFragment can stay shown behind (or hide it).
            if (linkFragment.isAdded) transaction.hide(linkFragment) // Hide link to avoid overdraw if Nav is opaque
            if (settingsFragment.isAdded) transaction.hide(settingsFragment)
            
            transaction.show(navigationFragment)
            navigationFragment.exitBackgroundCastingMode()
            // Ensure NavigationFragment is on top
            transaction.runOnCommit {
                 findViewById<android.view.ViewGroup>(R.id.fragment_container)?.bringChildToFront(navigationFragment.view)
            }

        } else if (fragment == settingsFragment) {
            // Show Settings. Hide Link. 
            // Keep Nav in background mode if it was there? Or hide it?
            // If we hide Nav, casting stops. So we should keep Nav shown but transparent if casting is active.
            // For simplicity, let's treat Settings as full screen covering everything.
            // But if Nav is on top (added last), Settings needs to be on top of Nav.
            // We need to manage Z-order or just rely on add order. 
            // If Nav was added last, it is on top. Settings needs to be added AFTER Nav? 
            // Or use elevation.
            
            if (linkFragment.isAdded) transaction.hide(linkFragment)
            
            // If we are casting, we want Nav to keep rendering.
            if (navigationFragment.isAdded) {
                navigationFragment.enterBackgroundCastingMode()
                transaction.show(navigationFragment)
            }
            
            if (!settingsFragment.isAdded) {
                transaction.add(R.id.fragment_container, settingsFragment, "TAG_SETTINGS")
            } else {
                transaction.show(settingsFragment)
            }
            // Ensure Settings is brought to front
            transaction.runOnCommit {
                 findViewById<android.view.ViewGroup>(R.id.fragment_container)?.bringChildToFront(settingsFragment.view)
            }
        }
        
        transaction.commit()
        currentFragment = fragment
    }
    
    /**
     * Starts map casting in background mode
     * Ensures NavigationFragment is ready and instructs it to start casting
     */
    fun startBackgroundMapCasting() {
        // Ensure Nav is in background mode
        navigationFragment.enterBackgroundCastingMode()
        
        // No need to "show" explicitly if it's already added and not hidden (since we removed the hide logic)
        // But if user navigated away and back, it might be hidden?
        // Let's check showFragment logic.
        
        navigationFragment.startMapCasting()
    }

    /**
     * Gets the CastingStateManager instance
     * This allows fragments to access the shared casting state manager
     * 
     * @return The CastingStateManager instance
     * Requirements: 5.1, 5.2
     */
    fun getCastingStateManager(): CastingStateManager {
        return castingStateManager
    }
    
    /**
     * Switches to the navigation tab programmatically
     * This is called when screen casting starts to automatically show the navigation view
     * 
     * Requirements: 2.2
     */
    fun switchToNavigationTab() {
        bottomNav.selectedItemId = R.id.nav_navigation
    }

    /**
     * Switches to the link tab programmatically
     */
    fun switchToLinkTab() {
        bottomNav.selectedItemId = R.id.nav_link
    }
    
    override fun onBackPressed() {
        // 双击退出
        if (System.currentTimeMillis() - lastBackTime > 2000) {
            android.widget.Toast.makeText(this, "再按一次退出", android.widget.Toast.LENGTH_SHORT).show()
            lastBackTime = System.currentTimeMillis()
        } else {
            super.onBackPressed()
        }
    }
    
    companion object {
        private var lastBackTime = 0L
    }
}
