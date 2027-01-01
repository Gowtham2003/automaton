package com.gowthamg.automaton.triggers

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

/** How long a change has to last before it counts, since connections drop and return briefly. */
internal const val SETTLE_MS = 2_000L

/**
 * Acts once things have been quiet for [SETTLE_MS]: each call starts the wait again. Main-thread only.
 * [launch] starts a coroutine that keeps the phone awake for at most the time it is given.
 */
internal class Settling(
    private val launch: (maxMs: Long, block: suspend CoroutineScope.() -> Unit) -> Job,
    private val wait: suspend () -> Unit = { delay(SETTLE_MS) }
) {
    private var job: Job? = null

    fun after(block: () -> Unit) {
        job?.cancel()
        job = launch(SETTLE_MS + LOAD_WAKE_MS) {
            wait()
            block()
        }
    }

    fun cancel() {
        job?.cancel()
    }

    /** Returns once nothing is waiting to settle. */
    suspend fun await() {
        while (job?.isActive == true) job?.join()
    }
}

/**
 * A reading that is reported when it has settled on something else than was reported before. [initial] is what
 * is already so, which isn't a change.
 */
internal class SettledValue<T>(initial: T, private val settling: Settling) {
    private var latest = initial
    private val changes = ChangeDetector(initial)

    fun report(value: T, onChange: (old: T, new: T) -> Unit) {
        if (value == latest) return
        latest = value
        settling.after {
            val old = changes.last
            if (changes.update(value)) onChange(old, value)
        }
    }

    fun cancel() = settling.cancel()
}
