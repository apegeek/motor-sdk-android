package com.motor.sdk.sender.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.motor.sdk.sender.R

import android.content.pm.ServiceInfo

/**
 * 屏幕录制前台服务
 * Android 10+ (API 29+) 需要前台服务才能进行屏幕录制
 * Android 14+ (API 34+) 强制要求 foregroundServiceType="mediaProjection"
 */
class ScreenCaptureService : Service() {

    companion object {
        private const val CHANNEL_ID = "MotorSDK_Cast"
        private const val CHANNEL_NAME = "Cast Service"
        private const val NOTIFICATION_ID = 1024
        
        const val ACTION_START = "com.motor.sdk.sender.capture.ACTION_START"
        const val ACTION_STOP = "com.motor.sdk.sender.capture.ACTION_STOP"
        const val ACTION_READY = "com.motor.sdk.sender.capture.ACTION_READY"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(true)
            stopSelf()
            return START_NOT_STICKY
        }
        
        // 启动前台服务
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                startForeground(
                    NOTIFICATION_ID, 
                    createNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } catch (e: SecurityException) {
                // If permission is missing, fall back to generic foreground service
                // Note: This might crash on Android 14 strict mode, but it handles the race condition
                try {
                    startForeground(NOTIFICATION_ID, createNotification())
                } catch (e2: Exception) {
                    e2.printStackTrace()
                }
            }
        } else if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID, 
                createNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, createNotification())
        }
        
        sendBroadcast(Intent(ACTION_READY).apply {
            setPackage(packageName)
        })
        
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Running screen mirroring service"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(): Notification {
        // 尝试使用SDK内部资源，如果失败则使用系统资源
        val icon = try {
            R.drawable.ic_cast
        } catch (e: Exception) {
            android.R.drawable.ic_menu_camera
        }
        
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("正在投屏")
            .setContentText("Motor SDK正在将屏幕内容投射到仪表")
            .setSmallIcon(icon)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }
}
