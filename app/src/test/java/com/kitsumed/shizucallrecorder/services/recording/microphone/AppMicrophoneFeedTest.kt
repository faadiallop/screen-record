package com.kitsumed.shizucallrecorder.services.recording.microphone

import android.media.MediaRecorder
import com.kitsumed.shizucallrecorder.data.recording.CapturePlan
import com.kitsumed.shizucallrecorder.data.recording.RecordingCodec
import com.kitsumed.shizucallrecorder.data.recording.RecordingPlan
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppMicrophoneFeedTest {
    private val microphone = CapturePlan.AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION)

    private fun plan(primary: CapturePlan, secondary: CapturePlan?) = RecordingPlan(
        primary = primary,
        secondary = secondary,
        isAudioChannelSplitEnabled = false,
        codec = RecordingCodec.entries.first(),
        bitrate = 32_000,
    )

    @Test
    fun replacesTheMicrophoneNextToThePlayback() {
        assertTrue(AppMicrophoneFeed.canReplaceMicrophoneOf(plan(microphone, CapturePlan.AudioPlayback)))
    }

    @Test
    fun needsThePlaybackToPaceTheRecording() {
        assertFalse(AppMicrophoneFeed.canReplaceMicrophoneOf(plan(microphone, null)))
    }

    @Test
    fun leavesARecordingWithoutTheMicrophoneAlone() {
        val speaker = CapturePlan.AudioRecord(MediaRecorder.AudioSource.REMOTE_SUBMIX)

        assertFalse(AppMicrophoneFeed.canReplaceMicrophoneOf(plan(speaker, CapturePlan.AudioPlayback)))
    }
}
