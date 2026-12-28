package com.kitsumed.shizucallrecorder.services.recording.auto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UmingleAddressTest {
    @Test
    fun umingleIsRecognized() {
        listOf(
            "umingle.com", "https://umingle.com/", "www.umingle.com/video?x=1", "Umingle.com",
            "umingle.com. Search or enter address",
        ).forEach { assertTrue(it, UmingleAddress.matches(it)) }
    }

    @Test
    fun otherSitesAreNot() {
        listOf(
            null, "", "umingle", "notumingle.com", "umingle.com.example.org", "umingle.community",
            "https://example.org/umingle.com", "search for umingle.com",
        ).forEach { assertFalse("$it", UmingleAddress.matches(it)) }
    }
}
