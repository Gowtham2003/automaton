package com.gowthamg.automaton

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
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33)
class QuestionsTest {

    @Test
    fun answeringNeedsTheUnlockedPhone() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(Questions.CHANNEL_ID, "Questions", NotificationManager.IMPORTANCE_HIGH)
        )
        val asking = launch(Dispatchers.Main) {
            Questions(context).ask("Locked?", "", listOf("Yes", "No"), 60_000)
        }
        val shown = withTimeout(5_000) {
            var found = notifications.activeNotifications.firstOrNull { it.notification.channelId == Questions.CHANNEL_ID }
            while (found == null) {
                delay(100)
                found = notifications.activeNotifications.firstOrNull { it.notification.channelId == Questions.CHANNEL_ID }
            }
            found
        }
        assertEquals(listOf(true, true), shown.notification.actions.map { it.isAuthenticationRequired })
        asking.cancelAndJoin()
    }
}
