package com.gowthamg.automaton.engine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunQueueTest {
    private val queue = RunQueue(maxWaiting = 2)
    private val log = mutableListOf<String>()

    /** A run that lasts until [end] is completed. Started straight away, up to where it has to wait. */
    private fun CoroutineScope.start(key: String, name: String, end: CompletableDeferred<Unit>) =
        launch(start = CoroutineStart.UNDISPATCHED) {
            val accepted = queue.run(key) { waited ->
                log += if (waited) "$name after waiting" else name
                end.await()
                log += "$name done"
            }
            if (!accepted) log += "$name dropped"
        }

    @Test fun runsOfOneRoutineTakeTurnsInOrder() = runBlocking {
        val end = CompletableDeferred<Unit>()
        val runs = listOf(start("a", "1", end), start("a", "2", end), start("a", "3", end))
        assertEquals(listOf("1"), log)
        end.complete(Unit)
        runs.joinAll()
        assertEquals(listOf("1", "1 done", "2 after waiting", "2 done", "3 after waiting", "3 done"), log)
    }

    @Test fun differentRoutinesDontWaitForEachOther() = runBlocking {
        val end = CompletableDeferred<Unit>()
        val runs = listOf(start("a", "a", end), start("b", "b", end))
        assertEquals(listOf("a", "b"), log)
        end.complete(Unit)
        runs.joinAll()
    }

    @Test fun aRunBeyondTheLimitIsDropped() = runBlocking {
        val end = CompletableDeferred<Unit>()
        val runs = (1..4).map { start("a", "$it", end) }
        assertEquals(listOf("1", "4 dropped"), log)
        end.complete(Unit)
        runs.joinAll()
        assertTrue("2 done" in log && "3 done" in log)
    }

    @Test fun aRoutineIsBusyWhileItHasRuns() = runBlocking {
        val end = CompletableDeferred<Unit>()
        assertFalse(queue.isBusy("a"))
        val run = start("a", "1", end)
        assertTrue(queue.isBusy("a"))
        end.complete(Unit)
        run.join()
        assertFalse(queue.isBusy("a"))
    }

    @Test fun cancelledRunsFreeTheirPlaces() = runBlocking {
        val end = CompletableDeferred<Unit>()
        val first = start("a", "1", end)
        val second = start("a", "2", end)
        second.cancelAndJoin()
        first.cancelAndJoin()
        assertFalse(queue.isBusy("a"))
    }
}
