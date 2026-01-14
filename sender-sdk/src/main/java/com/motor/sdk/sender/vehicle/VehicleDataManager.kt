package com.motor.sdk.sender.vehicle

import android.util.Log
import com.motor.sdk.sender.model.VehicleData
import com.motor.sdk.sender.network.CommandChannel
import com.motor.sdk.sender.network.VehicleDataCallback as NetworkVehicleDataCallback
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 车辆数据管理器
 * 负责管理车辆数据回调的注册、注销和分发
 * 需求: 10.5, 16.7
 */
class VehicleDataManager(
    private val commandChannel: CommandChannel
) {
    
    companion object {
        private const val TAG = "VehicleDataManager"
    }
    
    // 使用线程安全的列表存储回调
    private val callbacks = CopyOnWriteArrayList<VehicleDataCallback>()
    
    // 最新的车辆数据
    @Volatile
    private var latestData: VehicleData? = null
    
    init {
        // 注册CommandChannel的车辆数据回调
        commandChannel.setVehicleDataCallback(object : NetworkVehicleDataCallback {
            override fun onVehicleDataReceived(data: VehicleData) {
                handleVehicleData(data)
            }
        })
    }
    
    /**
     * 注册车辆数据回调
     * 
     * @param callback 回调接口
     */
    fun registerCallback(callback: VehicleDataCallback) {
        if (!callbacks.contains(callback)) {
            callbacks.add(callback)
            Log.d(TAG, "Callback registered, total: ${callbacks.size}")
            
            // 如果有最新数据，立即回调
            latestData?.let {
                callback.onVehicleDataReceived(it)
            }
        }
    }
    
    /**
     * 注销车辆数据回调
     * 
     * @param callback 回调接口
     */
    fun unregisterCallback(callback: VehicleDataCallback) {
        if (callbacks.remove(callback)) {
            Log.d(TAG, "Callback unregistered, remaining: ${callbacks.size}")
        }
    }
    
    /**
     * 注销所有回调
     */
    fun unregisterAllCallbacks() {
        val count = callbacks.size
        callbacks.clear()
        Log.d(TAG, "All callbacks unregistered, count: $count")
    }
    
    /**
     * 获取最新的车辆数据
     * 
     * @return 最新的车辆数据，如果还没有接收到数据则返回null
     */
    fun getLatestData(): VehicleData? {
        return latestData
    }
    
    /**
     * 处理接收到的车辆数据
     */
    private fun handleVehicleData(data: VehicleData) {
        // 保存最新数据
        latestData = data
        
        Log.d(TAG, "Vehicle data received: $data, dispatching to ${callbacks.size} callbacks")
        
        // 分发到所有注册的回调
        for (callback in callbacks) {
            try {
                callback.onVehicleDataReceived(data)
            } catch (e: Exception) {
                Log.e(TAG, "Error in callback", e)
            }
        }
    }
    
    /**
     * 检查是否有注册的回调
     */
    fun hasCallbacks(): Boolean {
        return callbacks.isNotEmpty()
    }
    
    /**
     * 获取注册的回调数量
     */
    fun getCallbackCount(): Int {
        return callbacks.size
    }
}

/**
 * 车辆数据回调接口
 * App层实现此接口以接收车辆数据
 * 需求: 10.5, 16.7
 */
interface VehicleDataCallback {
    /**
     * 接收到车辆数据
     * 
     * @param data 车辆数据
     */
    fun onVehicleDataReceived(data: VehicleData)
}
