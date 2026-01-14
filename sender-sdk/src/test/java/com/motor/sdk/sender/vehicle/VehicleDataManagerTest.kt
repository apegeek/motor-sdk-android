package com.motor.sdk.sender.vehicle

import com.motor.sdk.sender.model.VehicleData
import com.motor.sdk.sender.network.CommandChannel
import com.motor.sdk.sender.network.CommandChannelCallback
import com.motor.sdk.sender.network.NetworkError
import com.motor.sdk.sender.network.VehicleDataCallback as NetworkVehicleDataCallback
import io.mockk.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * 车辆数据管理器单元测试
 */
class VehicleDataManagerTest {
    
    private lateinit var commandChannel: CommandChannel
    private lateinit var manager: VehicleDataManager
    private lateinit var capturedCallback: NetworkVehicleDataCallback
    
    @Before
    fun setup() {
        commandChannel = mockk(relaxed = true)
        
        // 捕获设置的回调
        every { commandChannel.setVehicleDataCallback(any()) } answers {
            capturedCallback = firstArg()
        }
        
        manager = VehicleDataManager(commandChannel)
        
        // 验证回调已设置
        verify { commandChannel.setVehicleDataCallback(any()) }
    }
    
    @Test
    fun `test register callback`() {
        val callback = mockk<VehicleDataCallback>(relaxed = true)
        
        manager.registerCallback(callback)
        
        assertEquals(1, manager.getCallbackCount())
        assertTrue(manager.hasCallbacks())
    }
    
    @Test
    fun `test register multiple callbacks`() {
        val callback1 = mockk<VehicleDataCallback>(relaxed = true)
        val callback2 = mockk<VehicleDataCallback>(relaxed = true)
        
        manager.registerCallback(callback1)
        manager.registerCallback(callback2)
        
        assertEquals(2, manager.getCallbackCount())
    }
    
    @Test
    fun `test register same callback twice`() {
        val callback = mockk<VehicleDataCallback>(relaxed = true)
        
        manager.registerCallback(callback)
        manager.registerCallback(callback)
        
        // 应该只注册一次
        assertEquals(1, manager.getCallbackCount())
    }
    
    @Test
    fun `test unregister callback`() {
        val callback = mockk<VehicleDataCallback>(relaxed = true)
        
        manager.registerCallback(callback)
        assertEquals(1, manager.getCallbackCount())
        
        manager.unregisterCallback(callback)
        assertEquals(0, manager.getCallbackCount())
        assertFalse(manager.hasCallbacks())
    }
    
    @Test
    fun `test unregister all callbacks`() {
        val callback1 = mockk<VehicleDataCallback>(relaxed = true)
        val callback2 = mockk<VehicleDataCallback>(relaxed = true)
        
        manager.registerCallback(callback1)
        manager.registerCallback(callback2)
        assertEquals(2, manager.getCallbackCount())
        
        manager.unregisterAllCallbacks()
        assertEquals(0, manager.getCallbackCount())
    }
    
    @Test
    fun `test vehicle data dispatch`() {
        val callback1 = mockk<VehicleDataCallback>(relaxed = true)
        val callback2 = mockk<VehicleDataCallback>(relaxed = true)
        
        manager.registerCallback(callback1)
        manager.registerCallback(callback2)
        
        // 模拟接收车辆数据
        val vehicleData = VehicleData(
            speed = 60.5f,
            rpm = 3000,
            fuelLevel = 75.0f,
            temperature = 85.0f
        )
        
        capturedCallback.onVehicleDataReceived(vehicleData)
        
        // 验证两个回调都被调用
        verify { callback1.onVehicleDataReceived(vehicleData) }
        verify { callback2.onVehicleDataReceived(vehicleData) }
    }
    
    @Test
    fun `test latest data storage`() {
        val vehicleData = VehicleData(
            speed = 60.5f,
            rpm = 3000,
            fuelLevel = 75.0f,
            temperature = 85.0f
        )
        
        // 初始应该为null
        assertNull(manager.getLatestData())
        
        // 接收数据
        capturedCallback.onVehicleDataReceived(vehicleData)
        
        // 应该保存最新数据
        val latest = manager.getLatestData()
        assertNotNull(latest)
        assertEquals(vehicleData, latest)
    }
    
    @Test
    fun `test callback receives latest data on registration`() {
        // 先接收一些数据
        val vehicleData = VehicleData(
            speed = 60.5f,
            rpm = 3000,
            fuelLevel = 75.0f,
            temperature = 85.0f
        )
        
        capturedCallback.onVehicleDataReceived(vehicleData)
        
        // 然后注册新回调
        val callback = mockk<VehicleDataCallback>(relaxed = true)
        manager.registerCallback(callback)
        
        // 新回调应该立即收到最新数据
        verify { callback.onVehicleDataReceived(vehicleData) }
    }
    
    @Test
    fun `test callback exception handling`() {
        val callback1 = mockk<VehicleDataCallback>(relaxed = true)
        val callback2 = mockk<VehicleDataCallback>(relaxed = true)
        
        // callback1抛出异常
        every { callback1.onVehicleDataReceived(any()) } throws RuntimeException("Test exception")
        
        manager.registerCallback(callback1)
        manager.registerCallback(callback2)
        
        val vehicleData = VehicleData(
            speed = 60.5f,
            rpm = 3000,
            fuelLevel = 75.0f,
            temperature = 85.0f
        )
        
        // 即使callback1抛出异常，callback2也应该被调用
        capturedCallback.onVehicleDataReceived(vehicleData)
        
        verify { callback1.onVehicleDataReceived(vehicleData) }
        verify { callback2.onVehicleDataReceived(vehicleData) }
    }
    
    @Test
    fun `test latest data update`() {
        val data1 = VehicleData(60.5f, 3000, 75.0f, 85.0f)
        val data2 = VehicleData(80.0f, 4000, 70.0f, 90.0f)
        
        capturedCallback.onVehicleDataReceived(data1)
        assertEquals(data1, manager.getLatestData())
        
        capturedCallback.onVehicleDataReceived(data2)
        assertEquals(data2, manager.getLatestData())
    }
}
