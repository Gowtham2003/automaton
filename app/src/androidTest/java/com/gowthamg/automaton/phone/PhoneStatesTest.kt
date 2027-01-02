package com.gowthamg.automaton.phone

import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gowthamg.automaton.model.PhoneSetting
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneStatesTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val states = AndroidPhoneStates(context)

    private fun shell(command: String) = ParcelFileDescriptor
        .AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
        .use { it.readBytes() }

    @Before
    fun allow() {
        shell("cmd notification allow_dnd ${context.packageName}")
        shell("appops set ${context.packageName} WRITE_SETTINGS allow")
    }

    // Other tests expect the app to be without this access
    @After
    fun revoke() {
        shell("cmd notification disallow_dnd ${context.packageName}")
    }

    /** Writes [value], reads it back and puts the earlier one back. */
    private fun assertTakes(setting: PhoneSetting, value: String) {
        val before = checkNotNull(states.read(setting))
        try {
            states.write(setting, value)
            assertEquals(setting.name, value, states.read(setting))
        } finally {
            states.write(setting, before)
        }
    }

    @Test
    fun whatIsWrittenReadsBack() {
        assertTakes(PhoneSetting.SOUND_MODE, "vibrate")
        assertTakes(PhoneSetting.VOLUME_MEDIA, "3")
        assertTakes(PhoneSetting.VOLUME_ALARM, "4")
        assertTakes(PhoneSetting.BRIGHTNESS, "manual:128")
        assertTakes(PhoneSetting.SCREEN_TIMEOUT, "45000")
    }

    @Test
    fun automaticBrightnessIsOnlyTheMode() {
        val before = checkNotNull(states.read(PhoneSetting.BRIGHTNESS))
        try {
            states.write(PhoneSetting.BRIGHTNESS, "auto")
            assertEquals("auto", states.read(PhoneSetting.BRIGHTNESS))
        } finally {
            states.write(PhoneSetting.BRIGHTNESS, before)
        }
    }

    @Test
    fun whatCantBeReadIsNull() {
        assertNull(states.read(PhoneSetting.TORCH))
        assertNull(AndroidPhoneStates(context, sdk = 35).read(PhoneSetting.DO_NOT_DISTURB))
    }

    @Test
    fun doNotDisturbBelowAndroid15ReadsTheFilter() {
        assertEquals("off", AndroidPhoneStates(context, sdk = 34).read(PhoneSetting.DO_NOT_DISTURB))
    }
}
