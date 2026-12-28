package com.kitsumed.shizucallrecorder.services.recording.auto

/**
 * FORK: joins camera uses that follow each other closely into one session, so that a short interruption, such as
 * moving on to the next person, does not end it.
 *
 * @param isOn Whether a session is already going on.
 */
class CameraSession(isOn: Boolean = false) {
    var isOn = isOn
        private set

    private val camerasInUse = mutableSetOf<String>()

    /** Whether the session ends unless a camera is used again soon. */
    val isEnding: Boolean
        get() = isOn && camerasInUse.isEmpty()

    /** Returns true if this starts a new session. */
    fun onCameraInUse(cameraId: String): Boolean {
        camerasInUse += cameraId
        val isNew = !isOn
        isOn = true
        return isNew
    }

    fun onCameraFree(cameraId: String) {
        camerasInUse -= cameraId
    }

    /** Call this once the session has been ending for long enough. Returns true if it is now over. */
    fun endIfUnused(): Boolean {
        if (!isEnding) return false
        isOn = false
        return true
    }
}
