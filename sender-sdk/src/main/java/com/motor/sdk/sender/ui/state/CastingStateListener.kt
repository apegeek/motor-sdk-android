package com.motor.sdk.sender.ui.state

/**
 * Listener interface for casting state changes
 */
interface CastingStateListener {
    /**
     * Called when the casting state changes
     * @param state The new casting state
     */
    fun onCastingStateChanged(state: CastingState)
}
