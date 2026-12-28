package com.kitsumed.shizucallrecorder.services.recording.auto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraSessionTest {
    @Test
    fun aShortInterruptionDoesNotStartASecondSession() {
        val session = CameraSession()
        assertTrue(session.onCameraInUse("1"))
        session.onCameraFree("1")
        assertTrue(session.isEnding)

        assertFalse(session.onCameraInUse("1"))
        assertFalse(session.endIfUnused())
        assertTrue(session.isOn)
    }

    @Test
    fun aSessionEndsOnceAndCanStartAgain() {
        val session = CameraSession()
        session.onCameraInUse("1")
        session.onCameraFree("1")

        assertEquals(listOf(true, false), List(2) { session.endIfUnused() })
        assertTrue(session.onCameraInUse("1"))
    }

    @Test
    fun switchingCamerasKeepsTheSession() {
        val session = CameraSession()
        session.onCameraInUse("1")
        session.onCameraInUse("0")
        session.onCameraFree("1")
        assertFalse(session.isEnding)
    }

    @Test
    fun freeCamerasDoNotStartAnything() {
        val session = CameraSession()
        session.onCameraFree("0")
        assertFalse(session.isEnding)
        assertFalse(session.isOn)
    }

    @Test
    fun aSessionAssumedToBeOnEndsIfNoCameraIsInUse() {
        val session = CameraSession(isOn = true)
        assertTrue(session.isEnding)
        assertTrue(session.endIfUnused())
    }
}
