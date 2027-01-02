package com.gowthamg.automaton.engine

import android.app.NotificationManager
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gowthamg.automaton.model.Held
import com.gowthamg.automaton.model.PhoneSetting
import com.gowthamg.automaton.phone.AndroidPhoneStates
import com.gowthamg.automaton.store.HeldSaver
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Android 10 to 13 change Do Not Disturb a moment after being asked to. */
@RunWith(AndroidJUnit4::class)
class PutBackDndTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val notifications = context.getSystemService(NotificationManager::class.java)

    @Before
    fun allow() {
        ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand("cmd notification allow_dnd ${context.packageName}")
        ).use { it.readBytes() }
        Thread.sleep(1_000)
        notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        Thread.sleep(1_000)
    }

    @Test
    fun whatTurnedDoNotDisturbOnTurnsItOffAgain() {
        val saver = object : HeldSaver {
            override var held = Held()
        }
        val putBack = PutBack(saver, AndroidPhoneStates(context), System::currentTimeMillis, { 0 })
        var report: PutBackReport? = null
        instrumentation.runOnMainSync {
            putBack.recorder("a").record(PhoneSetting.DO_NOT_DISTURB) {
                notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            }
            report = putBack.release("a")
        }
        Thread.sleep(1_000)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, notifications.currentInterruptionFilter)
        assertEquals(emptyList<PhoneSetting>(), report!!.failed + report!!.leftAlone)
    }
}
