package com.motor.sdk.sender.ui.state

/**
 * Represents the current state of screen casting
 */
enum class CastingState {
    /** Not casting */
    IDLE,
    
    /** Starting casting session */
    STARTING,
    
    /** Actively casting */
    ACTIVE,
    
    /** Stopping casting session */
    STOPPING,
    
    /** Error occurred during casting */
    ERROR
}
