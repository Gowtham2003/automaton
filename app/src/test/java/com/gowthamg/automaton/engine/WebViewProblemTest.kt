package com.gowthamg.automaton.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class WebViewProblemTest {
    @Test fun namesTheVersionThePhoneHas() {
        assertEquals(
            "This script can't run yet. Scripts run in Android System WebView, and the one on this phone " +
                "(version 113.0.5672.136) is too old. Update \"Android System WebView\" in your app store, then run it again.",
            webViewProblem("113.0.5672.136")
        )
    }

    @Test fun leavesOutAVersionThatCannotBeRead() {
        assertEquals(
            "This script can't run yet. Scripts run in Android System WebView, and the one on this phone is too " +
                "old. Update \"Android System WebView\" in your app store, then run it again.",
            webViewProblem(null)
        )
    }
}
