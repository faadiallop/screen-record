package com.kitsumed.shizucallrecorder.services.shell.recording

import org.junit.Assert.assertEquals
import org.junit.Test

class MicrophoneSilenceAlarmTest {
    private val changes = mutableListOf<Boolean>()
    private val alarm = MicrophoneSilenceAlarm(blocksBeforeAlarm = 3) { changes += it }

    private fun silence(blocks: Int) = repeat(blocks) { alarm.onBlock(isSilent = true) }
    private fun sound() = alarm.onBlock(isSilent = false)

    @Test
    fun aShortSilenceIsNotReported() {
        silence(2)
        sound()
        silence(2)

        assertEquals(emptyList<Boolean>(), changes)
    }

    @Test
    fun aLongSilenceIsReportedOnce() {
        sound()
        silence(100)

        assertEquals(listOf(true), changes)
    }

    @Test
    fun reportsWhenTheSoundIsBackAndWarnsAgainNextTime() {
        silence(5)
        sound()
        sound()
        silence(3)

        assertEquals(listOf(true, false, true), changes)
    }
}
