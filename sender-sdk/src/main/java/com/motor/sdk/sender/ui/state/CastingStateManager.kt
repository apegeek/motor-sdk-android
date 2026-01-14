package com.motor.sdk.sender.ui.state

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Manages the global casting state and notifies listeners of state changes.
 * This class is thread-safe and can be accessed from multiple threads.
 * 
 * Requirements: 5.1, 5.2, 5.3, 5.4
 */
class CastingStateManager {
    
    // Use CopyOnWriteArrayList for thread-safe iteration without explicit synchronization
    private val listeners = CopyOnWriteArrayList<CastingStateListener>()
    
    // Volatile ensures visibility across threads
    @Volatile
    private var currentState: CastingState = CastingState.IDLE
    
    /**
     * Registers a listener to receive casting state change notifications
     * @param listener The listener to register
     */
    @Synchronized
    fun registerListener(listener: CastingStateListener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener)
        }
    }
    
    /**
     * Unregisters a previously registered listener
     * @param listener The listener to unregister
     */
    @Synchronized
    fun unregisterListener(listener: CastingStateListener) {
        listeners.remove(listener)
    }
    
    /**
     * Updates the casting state and notifies all registered listeners
     * This method is thread-safe and can be called from any thread
     * @param newState The new casting state
     */
    @Synchronized
    fun updateState(newState: CastingState) {
        if (currentState != newState) {
            currentState = newState
            notifyListeners(newState)
        }
    }
    
    /**
     * Gets the current casting state
     * @return The current casting state
     */
    fun getCurrentState(): CastingState {
        return currentState
    }
    
    /**
     * Notifies all registered listeners of a state change
     * @param state The new state to notify listeners about
     */
    private fun notifyListeners(state: CastingState) {
        // CopyOnWriteArrayList allows safe iteration even if listeners are added/removed during iteration
        for (listener in listeners) {
            try {
                listener.onCastingStateChanged(state)
            } catch (e: Exception) {
                // Log error but continue notifying other listeners
                android.util.Log.e(TAG, "Error notifying listener: ${e.message}", e)
            }
        }
    }
    
    /**
     * Clears all registered listeners
     * Useful for cleanup or testing
     */
    @Synchronized
    fun clearListeners() {
        listeners.clear()
    }
    
    /**
     * Gets the number of registered listeners
     * Useful for debugging and testing
     * @return The number of registered listeners
     */
    fun getListenerCount(): Int {
        return listeners.size
    }
    
    companion object {
        private const val TAG = "CastingStateManager"
    }
}
