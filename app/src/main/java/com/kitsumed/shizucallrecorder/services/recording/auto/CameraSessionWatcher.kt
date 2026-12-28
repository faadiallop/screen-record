package com.kitsumed.shizucallrecorder.services.recording.auto

import android.content.Context
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import com.kitsumed.shizucallrecorder.utils.AppLogger

/**
 * FORK: tells when any app starts using a camera, and when no camera has been used for [END_DELAY_MS].
 *
 * It needs no permission and gives no access to the camera. Everything runs on the main thread.
 */
class CameraSessionWatcher(
    context: Context,
    private val onStarted: () -> Unit = {},
    private val onEnded: () -> Unit,
) {
    private val cameraManager = context.applicationContext.getSystemService(CameraManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var isRegistered = false
    private var session = CameraSession()

    val isCameraOn: Boolean
        get() = session.isOn

    private val endSession = Runnable { if (session.endIfUnused()) onEnded() }

    private val availabilityCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraUnavailable(cameraId: String) {
            val isNew = session.onCameraInUse(cameraId)
            handler.removeCallbacks(endSession)
            if (isNew) onStarted()
        }

        override fun onCameraAvailable(cameraId: String) {
            session.onCameraFree(cameraId)
            scheduleEnd()
        }
    }

    /** @param isCameraOn Whether a session is already going on. It then ends if no camera turns out to be in use. */
    fun start(isCameraOn: Boolean = false) {
        if (isRegistered) return
        val manager = cameraManager ?: return
        session = CameraSession(isCameraOn)
        runCatching {
            manager.registerAvailabilityCallback(availabilityCallback, handler)
            isRegistered = true
            scheduleEnd()
        }.onFailure { AppLogger.w("Failed to watch the cameras for automatic recording.", it) }
    }

    fun stop() {
        if (!isRegistered) return
        isRegistered = false
        handler.removeCallbacks(endSession)
        runCatching { cameraManager?.unregisterAvailabilityCallback(availabilityCallback) }
        session = CameraSession()
    }

    private fun scheduleEnd() {
        if (!session.isEnding) return
        handler.removeCallbacks(endSession)
        handler.postDelayed(endSession, END_DELAY_MS)
    }

    private companion object {
        const val END_DELAY_MS = 15_000L
    }
}
