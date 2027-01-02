package com.gowthamg.automaton.engine

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Condition
import com.gowthamg.automaton.model.EVENT_MANUAL
import com.gowthamg.automaton.model.SCREEN_EVENTS
import com.gowthamg.automaton.model.SkipReason
import com.gowthamg.automaton.model.Trigger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class FiringTest {

    private val routine = Automation(id = "a", name = "Lamp", triggers = listOf(Trigger.Manual), script = "")
    private val charger = Condition.Charger(connected = true)

    private var unmet: Condition? = null
    private var stored: Automation? = routine
    private val ran = mutableListOf<String>()
    private val skips = mutableListOf<SkipReason>()
    private val told = mutableListOf<String>()

    /** Runs end when this does. */
    private var gate = CompletableDeferred(Unit)

    /** Condition checks end when this does. */
    private var checked = CompletableDeferred(Unit)

    private val firing = Firing(
        unmetCondition = {
            checked.await()
            unmet
        },
        current = { stored },
        skipped = { _, skip -> skips.add(skip.reason) },
        tell = { told.add(it) },
        run = { automation, cause ->
            gate.await()
            ran.add("${automation.name} ${cause.event}")
        }
    )

    private fun cause(event: String) = Cause(event, "test", JSONObject(), triggeredAt = 1)

    private val screenOn = SCREEN_EVENTS.first()

    private suspend fun fire(event: String) = firing.fire(routine, cause(event))

    /** Fires the events while the first run is still going, then lets it end. [meanwhile] happens before that. */
    private fun whileRunning(vararg events: String, meanwhile: () -> Unit = {}) = runBlocking {
        gate = CompletableDeferred()
        coroutineScope {
            events.forEach { launch(start = CoroutineStart.UNDISPATCHED) { fire(it) } }
            meanwhile()
            gate.complete(Unit)
        }
    }

    @Test
    fun `an unmet condition skips a trigger, but not what the user starts`() = runBlocking {
        unmet = charger
        fire("network")
        assertEquals(listOf<SkipReason>(SkipReason.NotMet(charger)), skips)
        assertEquals(emptyList<String>(), told)
        assertEquals(emptyList<String>(), ran)
        fire(EVENT_MANUAL)
        assertEquals(listOf("Lamp $EVENT_MANUAL"), ran)
    }

    @Test
    fun `the user hears why a tag they tapped did nothing`() = runBlocking {
        unmet = charger
        fire(Trigger.Nfc("", "").displayName)
        assertEquals(listOf("Lamp: its conditions aren't met"), told)
    }

    @Test
    fun `a screen trigger doesn't wait for a run that is still going`() {
        whileRunning(screenOn, screenOn)
        assertEquals(listOf<SkipReason>(SkipReason.StillRunning), skips)
        assertEquals(1, ran.size)
    }

    @Test
    fun `other triggers wait their turn, and the user is told`() {
        whileRunning("network", EVENT_MANUAL)
        assertEquals(listOf("Lamp network", "Lamp $EVENT_MANUAL"), ran)
        assertEquals(listOf("Lamp will run after its current run"), told)
    }

    @Test
    fun `a waiting run uses the routine as it is when its turn comes`() {
        whileRunning("network", "network") { stored = routine.copy(name = "Fan") }
        assertEquals(listOf("Lamp network", "Fan network"), ran)
    }

    @Test
    fun `a waiting run is dropped if the routine was deleted or turned off`() {
        whileRunning("network", "network") { stored = null }
        assertEquals(1, ran.size)
        ran.clear()
        stored = routine.copy(enabled = false)
        whileRunning("network", "network")
        assertEquals(1, ran.size)
        ran.clear()
        // Started by hand, it runs even though it is off
        whileRunning("network", EVENT_MANUAL)
        assertEquals(2, ran.size)
    }

    @Test
    fun `only so many runs can wait`() {
        whileRunning(*Array(Firing.MAX_WAITING_RUNS + 2) { "network" })
        assertEquals(listOf<SkipReason>(SkipReason.QueueFull), skips)
        assertEquals(Firing.MAX_WAITING_RUNS + 1, ran.size)
    }

    @Test
    fun `an end waits for the run that is going on`() = runBlocking {
        gate = CompletableDeferred()
        coroutineScope {
            launch(start = CoroutineStart.UNDISPATCHED) { fire("network") }
            launch(start = CoroutineStart.UNDISPATCHED) { firing.end("a") { ran.add("end") } }
            assertEquals(emptyList<String>(), ran)
            gate.complete(Unit)
        }
        assertEquals(listOf("Lamp network", "end"), ran)
    }

    @Test
    fun `an end waits for a start that is still checking conditions`() = runBlocking {
        checked = CompletableDeferred()
        coroutineScope {
            launch(start = CoroutineStart.UNDISPATCHED) { fire("network") }
            launch(start = CoroutineStart.UNDISPATCHED) { firing.end("a") { ran.add("end") } }
            assertEquals(emptyList<String>(), ran)
            checked.complete(Unit)
        }
        assertEquals(listOf("Lamp network", "end"), ran)
    }

}
