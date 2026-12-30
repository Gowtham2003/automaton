package com.gowthamg.automaton.script

import com.gowthamg.automaton.Access
import com.gowthamg.automaton.Permission
import com.gowthamg.automaton.Permissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.sync.Semaphore
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Who may use a function. Scripts written in the app pass every gate. */
sealed interface Gate {
    /** Any script, for the stated reason. */
    data class Free(val reason: String) : Gate
    data class Needs(val permission: Permission) : Gate
    /** The function checks each address itself, including every redirect. Only fetch. */
    data object ByAddress : Gate
    data object OwnScriptsOnly : Gate
}

/** How often one run may use the functions of a [group], which share the count. */
data class Limit(val group: String, val max: Int)

/** A function has been used as often as one run may. */
class LimitExceededException(message: String) : Exception(message)

/**
 * A function scripts can use. [Dispatcher] checks [gate] before [read] sees the arguments, and counts the use
 * against [limit] once they have been read.
 */
sealed class ScriptFunction<A>(val name: String, val gate: Gate, val access: Access?, val limit: Limit?) {
    abstract fun read(args: Args): A
}

/** Returns nothing to the script. Runs at once, so commands keep their order. */
abstract class Command<A>(name: String, gate: Gate, access: Access? = null, limit: Limit? = null) :
    ScriptFunction<A>(name, gate, access, limit) {
    abstract fun perform(run: RunContext, args: A)
}

/** The script gets an answer. */
abstract class Call<A>(name: String, gate: Gate, access: Access? = null, limit: Limit? = null) :
    ScriptFunction<A>(name, gate, access, limit) {
    /** Whether a failure also fails the run when the script doesn't look at the result. */
    open val failsRun: Boolean = false
    abstract suspend fun answer(run: RunContext, args: A): JSONObject
}

/** What one run may touch. */
class RunContext(
    val phone: Phone,
    /** Null if the script isn't restricted. */
    val permissions: Permissions?,
    val storage: ScriptStorage?,
    val scope: CoroutineScope,
    /** Completes when the script has finished. */
    val ended: Deferred<Unit>,
    val output: (String) -> Unit
) {
    /** Requests are sent only this many at a time; the others wait. */
    val fetches = Semaphore(MAX_FETCHES_AT_ONCE)

    // Calls are counted on several threads
    private val uses = ConcurrentHashMap<String, AtomicInteger>()

    /** Counts a use against [limit], and says whether the run may still have it. */
    fun use(limit: Limit): Boolean = uses.computeIfAbsent(limit.group) { AtomicInteger() }.incrementAndGet() <= limit.max

    private companion object {
        const val MAX_FETCHES_AT_ONCE = 6
    }
}
