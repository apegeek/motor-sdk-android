package com.motor.sdk.receiver.vehicle

import android.util.Log
import com.motor.sdk.receiver.protocol.Protocol
import kotlinx.coroutines.*
import kotlin.random.Random

/**
 * 车辆数据读取器
 * 负责读取车辆数据（CAN总线或系统API）
 * 需求: 10.1, 10.2
 */
class VehicleDataReader {
    
    companion object {
        private const val TAG = "VehicleDataReader"
    }
    
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var readJob: Job? = null
    
    private var isReading = false
    private var callback: VehicleDataCallback? = null
    
    private var currentData = VehicleData.default()
    
    // 数据源接口（可以替换为实际的CAN总线或系统API）
    private var dataSource: VehicleDataSource? = null
    
    /**
     * 启动数据读取
     */
    fun startReading(
        interval: Long = Protocol.VEHICLE_DATA_INTERVAL_MS,
        callback: VehicleDataCallback
    ) {
        if (isReading) {
            Log.w(TAG, "Already reading vehicle data")
            return
        }
        
        this.callback = callback
        isReading = true
        
        Log.d(TAG, "Starting vehicle data reading with interval: ${interval}ms")
        
        readJob = scope.launch {
            while (isActive && isReading) {
                try {
                    // 读取车辆数据
                    val data = readVehicleData()
                    
                    // 验证数据
                    if (data.isValid()) {
                        currentData = data
                        callback.onDataRead(data)
                    } else {
                        Log.w(TAG, "Invalid vehicle data: $data")
                        callback.onError(VehicleDataError.INVALID_DATA)
                    }
                    
                } catch (e: Exception) {
                    Log.e(TAG, "Error reading vehicle data", e)
                    callback.onError(VehicleDataError.READ_FAILED)
                }
                
                // 等待指定间隔
                delay(interval)
            }
        }
    }
    
    /**
     * 停止数据读取
     */
    fun stopReading() {
        if (!isReading) {
            return
        }
        
        Log.d(TAG, "Stopping vehicle data reading")
        
        isReading = false
        readJob?.cancel()
        readJob = null
    }
    
    /**
     * 读取车辆数据
     * 
     * 注意：这是一个模拟实现。在实际应用中，应该：
     * 1. 通过CAN总线读取数据（使用Android Car API或自定义HAL）
     * 2. 通过系统API读取数据（如果仪表系统提供）
     * 3. 通过串口或其他硬件接口读取
     */
    private fun readVehicleData(): VehicleData {
        // 如果设置了数据源，使用数据源
        val source = dataSource
        if (source != null) {
            return source.readData()
        }
        
        // 否则使用模拟数据（用于测试）
        return generateSimulatedData()
    }
    
    /**
     * 生成模拟数据（用于测试）
     */
    private fun generateSimulatedData(): VehicleData {
        // 生成随机但合理的车辆数据
        val speed = Random.nextFloat() * 120f  // 0-120 km/h
        val rpm = Random.nextInt(800, 6000)    // 800-6000 rpm
        val fuelLevel = Random.nextFloat() * 100f  // 0-100%
        val temperature = Random.nextFloat() * 50f + 70f  // 70-120°C
        
        return VehicleData(
            speed = speed,
            rpm = rpm,
            fuelLevel = fuelLevel,
            temperature = temperature
        )
    }
    
    /**
     * 获取当前车辆数据
     */
    fun getCurrentData(): VehicleData {
        return currentData
    }
    
    /**
     * 设置数据源
     * 允许注入自定义的数据源实现
     */
    fun setDataSource(source: VehicleDataSource) {
        this.dataSource = source
    }
    
    /**
     * 检查是否正在读取
     */
    fun isReading(): Boolean = isReading
    
    /**
     * 释放资源
     */
    fun release() {
        stopReading()
        scope.cancel()
    }
}

/**
 * 车辆数据源接口
 * 允许实现不同的数据读取方式
 */
interface VehicleDataSource {
    /**
     * 读取车辆数据
     */
    fun readData(): VehicleData
}

/**
 * 车辆数据回调
 */
interface VehicleDataCallback {
    /**
     * 数据读取成功
     */
    fun onDataRead(data: VehicleData)
    
    /**
     * 读取错误
     */
    fun onError(error: VehicleDataError)
}

/**
 * 车辆数据错误类型
 */
enum class VehicleDataError {
    READ_FAILED,      // 读取失败
    INVALID_DATA,     // 数据无效
    SOURCE_NOT_AVAILABLE  // 数据源不可用
}
