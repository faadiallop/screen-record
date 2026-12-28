package com.kitsumed.shizucallrecorder.services.recording.microphone

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.services.recording.auto.UmingleAutoRecorder

/**
 * FORK: while the user has it turned on, Android lets this app hear the microphone next to another app that is using
 * it, such as a browser in a video chat, without taking the microphone from that app.
 * Rule: AudioPolicyService::updateActiveClients_l(), the `isA11yUid` branch,
 * https://cs.android.com/android/platform/superproject/+/android17-release:frameworks/av/services/audiopolicy/service/AudioPolicyService.cpp
 *
 * If the user also turned on automatic recording, it lets [UmingleAutoRecorder] recognize Umingle in Firefox.
 * Otherwise it asks for no events and looks at nothing.
 */
class MicrophoneAccessService : AccessibilityService() {
    private var autoRecorder: UmingleAutoRecorder? = null

    override fun onServiceConnected() {
        connected = this
        applySettings()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        autoRecorder?.onBrowserChanged()
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (connected === this) connected = null
        autoRecorder?.stop()
        autoRecorder = null
        super.onDestroy()
    }

    private fun applySettings() {
        val isWanted = AppPreferences(this).isAutoRecordUmingleEnabled()
        serviceInfo = serviceInfo?.apply {
            eventTypes = if (!isWanted) 0
            else AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            packageNames = UmingleAutoRecorder.BROWSERS
            notificationTimeout = 500
        } ?: return
        if (isWanted && autoRecorder == null) {
            autoRecorder = UmingleAutoRecorder(this).also { it.start() }
        } else if (!isWanted) {
            autoRecorder?.stop()
            autoRecorder = null
        }
    }

    companion object {
        /** The running service, if any. Only used on the main thread. */
        private var connected: MicrophoneAccessService? = null

        /** Call this after the automatic recording setting changed. */
        fun onSettingsChanged() {
            connected?.applySettings()
        }

        fun isTurnedOn(context: Context): Boolean =
            context.getSystemService(AccessibilityManager::class.java)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any {
                    val service = it.resolveInfo?.serviceInfo
                    service?.packageName == context.packageName && service.name == MicrophoneAccessService::class.java.name
                }
    }
}
