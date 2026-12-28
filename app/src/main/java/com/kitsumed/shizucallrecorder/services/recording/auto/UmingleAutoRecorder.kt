package com.kitsumed.shizucallrecorder.services.recording.auto

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo
import com.kitsumed.shizucallrecorder.services.recording.RecordingForegroundService
import com.kitsumed.shizucallrecorder.services.recording.RecordingNotificationHelper
import com.kitsumed.shizucallrecorder.utils.AppLogger

/**
 * FORK: starts a recording when a camera turns on while Umingle is open in Firefox.
 *
 * It looks at the screen only while a camera is in use and nothing has been started for it yet, only when Firefox is
 * in front, and only for the site's name outside the web page. Nothing it sees is kept or logged.
 *
 * [RecordingForegroundService] ends the recording by itself when the camera stays off.
 */
class UmingleAutoRecorder(private val service: AccessibilityService) {
    private val handler = Handler(Looper.getMainLooper())
    private val camera = CameraSessionWatcher(service, onStarted = ::onCameraOn, onEnded = ::onCameraOff)

    /** Set once a recording was started or offered, so that one the user stops does not start again by itself. */
    private var isDone = false
    private var checksLeft = 0
    private val check = Runnable { checkRepeatedly() }

    fun start() = camera.start()

    fun stop() {
        handler.removeCallbacks(check)
        camera.stop()
        isDone = false
    }

    /** Call this when something in Firefox changed. */
    fun onBrowserChanged() {
        if (!camera.isCameraOn || isDone || !isUmingleInFront()) return
        isDone = true
        handler.removeCallbacks(check)
        AppLogger.i("Umingle is open and a camera is on. Starting a recording.")
        try {
            service.startForegroundService(RecordingForegroundService.umingleIntent(service, isAutomatic = true))
        } catch (e: Exception) { // Android may refuse to start a service from the background.
            AppLogger.w("Android refused the automatic recording. Offering it as a notification instead.", e)
            RecordingNotificationHelper(service).showRecordUmingleNotification()
        }
    }

    private fun onCameraOn() {
        checksLeft = MAX_CHECKS
        handler.removeCallbacks(check)
        checkRepeatedly()
    }

    private fun onCameraOff() {
        handler.removeCallbacks(check)
        isDone = false
        RecordingNotificationHelper(service).cancelRecordUmingleNotification()
    }

    /** Firefox may report no change after the camera turns on, so look a few more times. */
    private fun checkRepeatedly() {
        onBrowserChanged()
        if (!isDone && --checksLeft > 0) handler.postDelayed(check, CHECK_INTERVAL_MS)
    }

    private fun isUmingleInFront(): Boolean = runCatching {
        val root = service.rootInActiveWindow ?: return false
        if (root.packageName?.toString() !in BROWSERS) return false
        root.findAccessibilityNodeInfosByText(UmingleAddress.SITE).orEmpty().any { node ->
            (UmingleAddress.matches(node.text) || UmingleAddress.matches(node.contentDescription)) && !node.isInWebPage()
        }
    }.getOrDefault(false)

    private fun AccessibilityNodeInfo.isInWebPage(): Boolean =
        generateSequence(this) { it.parent }.any { it.className?.toString() == WEB_PAGE_CLASS }

    companion object {
        val BROWSERS = arrayOf("org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix")
        private const val WEB_PAGE_CLASS = "android.webkit.WebView" // Firefox reports its pages under this name too.
        private const val CHECK_INTERVAL_MS = 1_000L
        private const val MAX_CHECKS = 60
    }
}
