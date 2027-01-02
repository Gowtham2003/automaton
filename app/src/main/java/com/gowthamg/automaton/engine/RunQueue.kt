package com.gowthamg.automaton.engine

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Lets runs with the same key take turns, in the order they came, while others go on. At most [maxWaiting]
 * wait for each key. Not thread-safe: use it from one thread.
 */
class RunQueue(private val maxWaiting: Int) {
    private class Line {
        val turn = Mutex()

        /** The runs in this line, including the one whose turn it is. */
        var size = 0
    }

    private val lines = mutableMapOf<String, Line>()

    /** Whether a run with this key is in progress or waiting. */
    fun isBusy(key: String) = key in lines

    /**
     * Calls [block] when it is its turn, telling it whether it had to wait. Returns false straight away,
     * without calling it, if too many are waiting.
     */
    suspend fun run(
        key: String,
        /** False for what is never turned away, however many wait. */
        limit: Boolean = true,
        /** Called once its place in the line is taken. */
        onJoined: () -> Unit = {},
        block: suspend (waited: Boolean) -> Unit
    ): Boolean {
        val line = lines.getOrPut(key, ::Line)
        if (limit && line.size > maxWaiting) return false
        val waited = line.size > 0
        line.size++
        onJoined()
        try {
            line.turn.withLock { block(waited) }
        } finally {
            if (--line.size == 0) lines.remove(key)
        }
        return true
    }
}
