package com.gowthamg.automaton.triggers

import android.content.Context
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Wake lock allowance for loading, sandbox startup etc. */
internal const val LOAD_WAKE_MS = 30_000L

/** A foreground service doesn't keep the CPU on, so hold a wake lock while [block] runs. */
internal fun CoroutineScope.launchAwake(context: Context, maxMs: Long, block: suspend CoroutineScope.() -> Unit): Job {
    val wakeLock = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Automaton:automation")
        .apply { setReferenceCounted(false); acquire(maxMs) }
    return launch(block = block).apply { invokeOnCompletion { wakeLock.release() } }
}
