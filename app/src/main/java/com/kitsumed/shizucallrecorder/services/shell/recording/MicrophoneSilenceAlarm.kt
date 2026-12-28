package com.kitsumed.shizucallrecorder.services.shell.recording

/**
 * FORK: decides when to tell the user that the microphone went silent, once per silence, and when it is back.
 *
 * @param blocksBeforeAlarm How many silent blocks in a row count as a dead microphone.
 * @param onChange Called with true when the alarm starts and with false when sound returns.
 */
class MicrophoneSilenceAlarm(
    private val blocksBeforeAlarm: Long,
    private val onChange: (isSilent: Boolean) -> Unit,
) {
    private var silentBlocks = 0L

    fun onBlock(isSilent: Boolean) {
        if (isSilent) {
            silentBlocks++
            if (silentBlocks == blocksBeforeAlarm) onChange(true)
        } else {
            val wasAlarming = silentBlocks >= blocksBeforeAlarm
            silentBlocks = 0L
            if (wasAlarming) onChange(false)
        }
    }
}
