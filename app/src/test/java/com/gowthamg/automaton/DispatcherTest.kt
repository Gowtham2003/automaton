package com.gowthamg.automaton

import com.gowthamg.automaton.script.Args
import com.gowthamg.automaton.script.Call
import com.gowthamg.automaton.script.Command
import com.gowthamg.automaton.script.Dispatcher
import com.gowthamg.automaton.script.Gate
import com.gowthamg.automaton.script.Phone
import com.gowthamg.automaton.script.RunContext
import com.gowthamg.automaton.script.UnknownFunctionException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class DispatcherTest {

    private var reads = 0
    private val performed = mutableListOf<String>()

    private inner class Say(name: String, gate: Gate) : Command<String>(name, gate) {
        override fun read(args: Args): String { reads++; return args.text("text") }
        override fun perform(run: RunContext, args: String) { performed += args }
    }

    private inner class Echo : Call<String>("echo", Gate.Needs(Permission.NOTIFY)) {
        override val failsRun = true
        override fun read(args: Args): String { reads++; return args.text("text") }
        override suspend fun answer(run: RunContext, args: String) = JSONObject().put("said", args)
    }

    private val dispatcher = Dispatcher(listOf(
        Say("say", Gate.Needs(Permission.NOTIFY)),
        Say("free", Gate.Free("harmless")),
        Say("fetch", Gate.ByAddress),
        Say("own", Gate.OwnScriptsOnly),
        Echo()
    ))

    private fun run(permissions: Permissions?) = RunContext(
        // These functions never reach the phone
        Proxy.newProxyInstance(Phone::class.java.classLoader, arrayOf(Phone::class.java)) { _, method, _ ->
            error("${method.name} wasn't expected")
        } as Phone,
        permissions, null, CoroutineScope(Dispatchers.Unconfined), CompletableDeferred(), {}
    )

    private fun args() = JSONObject().put("text", "hi")

    private inline fun <reified T : Throwable> refused(message: String, noinline block: () -> Unit) =
        assertEquals(message, assertThrows(T::class.java) { block() }.message)

    @Test fun refusesWithoutThePermissionBeforeReading() {
        val run = run(Permissions())
        refused<PermissionDeniedException>("say() needs the \"notify\" permission") {
            dispatcher.command(run, "say", JSONObject())
        }
        refused<PermissionDeniedException>("echo() needs the \"notify\" permission") {
            runBlocking { dispatcher.call(run, "echo", JSONObject()) }
        }
        assertEquals(0, reads)
        assertEquals(emptyList<String>(), performed)
    }

    @Test fun runsWithThePermission() {
        val run = run(Permissions(granted = setOf(Permission.NOTIFY)))
        dispatcher.command(run, "say", args())
        dispatcher.command(run, "free", args())
        dispatcher.command(run, "fetch", args())
        assertEquals(listOf("hi", "hi", "hi"), performed)
        assertEquals("hi", runBlocking { dispatcher.call(run, "echo", args()) }.getString("said"))
    }

    @Test fun unrestrictedScriptsPassEveryGate() {
        val run = run(null)
        listOf("say", "free", "fetch", "own").forEach { dispatcher.command(run, it, args()) }
        assertEquals(4, performed.size)
        assertEquals("hi", runBlocking { dispatcher.call(run, "echo", args()) }.getString("said"))
    }

    @Test fun unknownNameAndWrongWayAreRefused() {
        val run = run(null)
        refused<UnknownFunctionException>("Unknown method: nope") { dispatcher.command(run, "nope", args()) }
        refused<UnknownFunctionException>("Unknown method: nope") {
            runBlocking { dispatcher.call(run, "nope", args()) }
        }
        refused<UnknownFunctionException>("echo() was sent the wrong way") { dispatcher.command(run, "echo", args()) }
        refused<UnknownFunctionException>("say() was sent the wrong way") {
            runBlocking { dispatcher.call(run, "say", args()) }
        }
        assertEquals(0, reads)
    }

    @Test fun ownScriptsOnlyRefusesPlugins() {
        val run = run(Permissions(granted = Permission.entries.toSet()))
        refused<PermissionDeniedException>("own() isn't allowed in plugins") { dispatcher.command(run, "own", args()) }
        assertEquals(0, reads)
    }

    @Test fun anArgumentNothingReadsStopsTheRun() {
        assertThrows(IllegalArgumentException::class.java) {
            dispatcher.command(run(null), "say", args().put("extra", 1))
        }
        assertEquals(emptyList<String>(), performed)
    }

    @Test fun onlyCallsCanFailTheRunOnTheirOwn() {
        assertTrue(dispatcher.failsRun("echo"))
        assertFalse(dispatcher.failsRun("say"))
        assertFalse(dispatcher.failsRun("nope"))
    }

    @Test fun twoFunctionsCantShareAName() {
        assertThrows(IllegalArgumentException::class.java) {
            Dispatcher(listOf(Say("say", Gate.Free("harmless")), Say("say", Gate.OwnScriptsOnly)))
        }
    }

    @Test fun onlyFetchChecksAddressesItself() {
        assertThrows(IllegalArgumentException::class.java) { Dispatcher(listOf(Say("say", Gate.ByAddress))) }
    }
}
