package com.kitsumed.shizucallrecorder.data.call

import org.junit.Assert.assertTrue
import org.junit.Test

class ManualScreenRecordingTest {
    @Test
    fun manualRecordingAsksForTheOtherVoiceAndTheScreen() {
        val data = EnrichedCallData.manualScreenRecording("Screen recording")

        assertTrue("VoIP routing is what captures the other side", data.isCallAudioVoIpBased)
        assertTrue("video call is what records the screen", data.isVideoCall)
        assertTrue("manual is what adds the Stop button", data.isManual)
    }
}
