package com.gowthamg.automaton.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33)
class QuestionsTest {

    @Test
    fun answeringNeedsTheUnlockedPhone() {
        val shown = notificationOf { ask("Locked?", "", listOf("Yes", "No"), 60_000) }
        assertEquals(listOf(true, true), shown.actions.map { it.isAuthenticationRequired })
    }

    @Test
    fun aReplyIsTypedOnTheUnlockedPhone() {
        val reply = notificationOf { askText("Name?", "", 60_000) }.actions.single()
        assertEquals(1, reply.remoteInputs.size)
        assertTrue(reply.isAuthenticationRequired)
    }

    /** The notification shown while [asking] waits for an answer. */
    private fun notificationOf(asking: suspend Questions.() -> Unit): Notification = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(Questions.CHANNEL_ID, "Questions", NotificationManager.IMPORTANCE_HIGH)
        )
        // The test before may still have its notification on the way out
        withTimeout(5_000) { while (notifications.activeNotifications.any { it.notification.channelId == Questions.CHANNEL_ID }) delay(100) }
        val job = launch(Dispatchers.Main) { Questions(context).asking() }
        val shown = withTimeout(5_000) {
            var found = notifications.activeNotifications.firstOrNull { it.notification.channelId == Questions.CHANNEL_ID }
            while (found == null) {
                delay(100)
                found = notifications.activeNotifications.firstOrNull { it.notification.channelId == Questions.CHANNEL_ID }
            }
            found
        }
        job.cancelAndJoin()
        shown.notification
    }
}
