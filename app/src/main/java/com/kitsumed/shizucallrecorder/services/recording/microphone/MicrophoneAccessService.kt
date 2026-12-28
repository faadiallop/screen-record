package com.kitsumed.shizucallrecorder.services.recording.microphone

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager

/**
 * FORK: does nothing by itself. While the user has it turned on, Android lets this app hear the microphone next to
 * another app that is using it, such as a browser in a video chat, without taking the microphone from that app.
 *
 * It asks for no events and cannot read the screen (see res/xml/microphone_access_service.xml).
 * Rule: AudioPolicyService::updateActiveClients_l(), the `isA11yUid` branch,
 * https://cs.android.com/android/platform/superproject/+/android17-release:frameworks/av/services/audiopolicy/service/AudioPolicyService.cpp
 */
class MicrophoneAccessService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    companion object {
        fun isTurnedOn(context: Context): Boolean =
            context.getSystemService(AccessibilityManager::class.java)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any {
                    val service = it.resolveInfo?.serviceInfo
                    service?.packageName == context.packageName && service.name == MicrophoneAccessService::class.java.name
                }
    }
}
