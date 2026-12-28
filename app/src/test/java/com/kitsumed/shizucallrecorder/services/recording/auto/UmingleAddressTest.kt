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
            " https://umingle.com/. Search or enter address",
            "Umingle: video chat https://umingle.com/video. Search or enter address",
        ).forEach { assertTrue(it, UmingleAddress.matches(it)) }
    }

    @Test
    fun otherSitesAreNot() {
        listOf(
            null, "", "umingle", "notumingle.com", "umingle.com.example.org", "umingle.community",
            "https://example.org/umingle.com", " https://example.org/?q=umingle.com. Search or enter address",
        ).forEach { assertFalse("$it", UmingleAddress.matches(it)) }
    }
}
