package com.motor.sdk.receiver.vehicle

/**
 * 车辆数据模型
 * 需求: 10.1, 10.2
 */
data class VehicleData(
    val speed: Float,           // 车速 (km/h)
    val rpm: Int,               // 转速 (转/分钟)
    val fuelLevel: Float,       // 油量 (百分比 0-100)
    val temperature: Float,     // 温度 (摄氏度)
    val timestamp: Long = System.currentTimeMillis()  // 时间戳
) {
    companion object {
        // 数据范围常量
        const val MIN_SPEED = 0f
        const val MAX_SPEED = 300f  // 最大车速 300 km/h
        
        const val MIN_RPM = 0
        const val MAX_RPM = 15000  // 最大转速 15000 rpm
        
        const val MIN_FUEL_LEVEL = 0f
        const val MAX_FUEL_LEVEL = 100f
        
        const val MIN_TEMPERATURE = -40f
        const val MAX_TEMPERATURE = 150f  // 发动机温度范围
        
        /**
         * 创建默认车辆数据（全部为0）
         */
        fun default(): VehicleData {
            return VehicleData(
                speed = 0f,
                rpm = 0,
                fuelLevel = 0f,
                temperature = 0f
            )
        }
    }
    
    /**
     * 验证数据是否在有效范围内
     */
    fun isValid(): Boolean {
        return speed in MIN_SPEED..MAX_SPEED &&
               rpm in MIN_RPM..MAX_RPM &&
               fuelLevel in MIN_FUEL_LEVEL..MAX_FUEL_LEVEL &&
               temperature in MIN_TEMPERATURE..MAX_TEMPERATURE
    }
    
    /**
     * 转换为JSON字符串
     */
    fun toJson(): String {
        return """{"speed":$speed,"rpm":$rpm,"fuelLevel":$fuelLevel,"temperature":$temperature,"timestamp":$timestamp}"""
    }
}
