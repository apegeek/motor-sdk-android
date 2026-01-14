package com.motor.sdk.sender.streaming

import android.content.Intent
import com.motor.sdk.sender.capture.ScreenCaptureManager
import com.motor.sdk.sender.connection.ConnectionManager
import com.motor.sdk.sender.encoder.H264Encoder
import com.motor.sdk.sender.model.ErrorCode
import com.motor.sdk.sender.model.SDKError
import io.mockk.*
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.junit.Test
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import com.motor.sdk.sender.network.VideoChannel

@RunWith(RobolectricTestRunner::class)
class SessionResourcePropertyTest {

    @Test
    fun `stopSession should clean up resources`() {
        repeat(50) {
            val context = RuntimeEnvironment.getApplication()
            val screenCaptureManager = mockk<ScreenCaptureManager>(relaxed = true)
            val connectionManager = mockk<ConnectionManager>(relaxed = true)

            val encoder = mockk<H264Encoder>(relaxed = true)
            val videoChannel = mockk<VideoChannel>(relaxed = true)
            val callback = mockk<SessionCallback>(relaxed = true)

            val sessionManager = StreamingSessionManager(context, screenCaptureManager, connectionManager)

            setPrivateField(sessionManager, "encoder", encoder)
            setPrivateField(sessionManager, "videoChannel", videoChannel)
            setPrivateField(sessionManager, "sessionCallback", callback)
            setPrivateField(sessionManager, "sessionState", SessionState.ACTIVE)

            sessionManager.stopSession()

            verify { screenCaptureManager.stopCapture() }
            verify { encoder.stop() }
            verify { encoder.release() }
            verify { videoChannel.close() }
            verify { callback.onSessionStopped() }

            assertEquals(SessionState.IDLE, sessionManager.getSessionState())
        }
    }

    @Test
    fun `handleSessionError should clean up resources`() {
        repeat(50) {
            val context = RuntimeEnvironment.getApplication()
            val screenCaptureManager = mockk<ScreenCaptureManager>(relaxed = true)
            val connectionManager = mockk<ConnectionManager>(relaxed = true)

            val encoder = mockk<H264Encoder>(relaxed = true)
            val videoChannel = mockk<VideoChannel>(relaxed = true)
            val callback = mockk<SessionCallback>(relaxed = true)

            val sessionManager = StreamingSessionManager(context, screenCaptureManager, connectionManager)

            setPrivateField(sessionManager, "encoder", encoder)
            setPrivateField(sessionManager, "videoChannel", videoChannel)
            setPrivateField(sessionManager, "sessionCallback", callback)
            setPrivateField(sessionManager, "sessionState", SessionState.ACTIVE)

            val error = SDKError(code = ErrorCode.CONNECTION_LOST, message = "test")
            invokePrivateMethod(sessionManager, "handleSessionError", error)

            verify { screenCaptureManager.stopCapture() }
            verify { encoder.stop() }
            verify { encoder.release() }
            verify { videoChannel.close() }
            verify { callback.onSessionFailed(error) }

            assertEquals(SessionState.IDLE, sessionManager.getSessionState())
        }
    }

    @Test
    fun `release should be idempotent and clean up resources`() {
        repeat(50) {
            val context = RuntimeEnvironment.getApplication()
            val screenCaptureManager = mockk<ScreenCaptureManager>(relaxed = true)
            val connectionManager = mockk<ConnectionManager>(relaxed = true)

            val encoder = mockk<H264Encoder>(relaxed = true)
            val videoChannel = mockk<VideoChannel>(relaxed = true)
            val callback = mockk<SessionCallback>(relaxed = true)

            val sessionManager = StreamingSessionManager(context, screenCaptureManager, connectionManager)

            setPrivateField(sessionManager, "encoder", encoder)
            setPrivateField(sessionManager, "videoChannel", videoChannel)
            setPrivateField(sessionManager, "sessionCallback", callback)
            setPrivateField(sessionManager, "sessionState", SessionState.ACTIVE)

            sessionManager.release()
            sessionManager.release()

            verify(atLeast = 1) { screenCaptureManager.stopCapture() }
            verify(atLeast = 1) { encoder.stop() }
            verify(atLeast = 1) { encoder.release() }
            verify(atLeast = 1) { videoChannel.close() }

            assertEquals(SessionState.IDLE, sessionManager.getSessionState())
        }
    }

    private fun setPrivateField(target: Any, fieldName: String, value: Any?) {
        val field = target.javaClass.getDeclaredField(fieldName)
        field.isAccessible = true
        field.set(target, value)
    }

    private fun invokePrivateMethod(target: Any, methodName: String, arg: Any) {
        val method = target.javaClass.getDeclaredMethod(methodName, arg.javaClass)
        method.isAccessible = true
        method.invoke(target, arg)
    }
}
