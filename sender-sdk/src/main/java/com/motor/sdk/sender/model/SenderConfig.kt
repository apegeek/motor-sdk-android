package com.motor.sdk.sender.model

/**
 * 发送端配置
 * 来自车机的配置参数 (Func Code 4 / Command Channel JSON)
 */
data class SenderConfig(
    val portraitWidth: Int,
    val portraitHeight: Int,
    val landscapeWidth: Int,
    val landscapeHeight: Int,
    val frameRate: Int,
    val bitRate: Int
) {
    override fun toString(): String {
        return "SenderConfig(P=${portraitWidth}x${portraitHeight}, L=${landscapeWidth}x${landscapeHeight}, FPS=$frameRate, BR=$bitRate)"
    }
}
