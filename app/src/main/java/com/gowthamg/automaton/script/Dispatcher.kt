package com.gowthamg.automaton.script

import com.gowthamg.automaton.model.PermissionDeniedException
import com.gowthamg.automaton.model.contains
import org.json.JSONObject

/** No function has this name, or it doesn't answer the way the script asked. */
class UnknownFunctionException(message: String) : Exception(message)

/** The only way to a function: looks it up, checks its gate, reads the arguments, counts the use, then runs it. */
class Dispatcher(functions: List<ScriptFunction<*>>) {

    private val byName = functions.associateBy { it.name }

    init {
        require(byName.size == functions.size) { "Two script functions have the same name" }
        // The gate lets everything through: only fetch checks what it reaches by itself
        require(functions.none { it.gate == Gate.ByAddress && it.name != "http.request" }) {
            "Only http.request may check addresses itself"
        }
    }

    fun command(run: RunContext, name: String, args: JSONObject) {
        val function = find(name) as? Command<*> ?: wrongWay(name)
        perform(function, run, args)
    }

    suspend fun call(run: RunContext, name: String, args: JSONObject): JSONObject {
        val function = find(name) as? Call<*> ?: wrongWay(name)
        return answer(function, run, args)
    }

    fun isCommand(name: String): Boolean = byName[name] is Command<*>

    private fun find(name: String) = byName[name] ?: throw UnknownFunctionException("Unknown method: $name")

    private fun wrongWay(name: String): Nothing = throw UnknownFunctionException("$name() was sent the wrong way")

    private fun <A> perform(function: Command<A>, run: RunContext, args: JSONObject) =
        function.perform(run, admit(function, run, args))

    private suspend fun <A> answer(function: Call<A>, run: RunContext, args: JSONObject) =
        function.answer(run, admit(function, run, args))

    /** The arguments for [function], if this run may use it. */
    private fun <A> admit(function: ScriptFunction<A>, run: RunContext, args: JSONObject): A {
        check(function, run)
        val reader = Args(args)
        val read = function.read(reader)
        reader.finish()
        function.limit?.let {
            if (!run.use(it)) throw LimitExceededException("${function.name}() can be used ${it.max} times in a run")
        }
        return read
    }

    private fun check(function: ScriptFunction<*>, run: RunContext) {
        val permissions = run.permissions ?: return
        when (val gate = function.gate) {
            is Gate.Free, Gate.ByAddress -> {}
            is Gate.Needs -> if (gate.permission !in permissions) {
                throw PermissionDeniedException("${function.name}() needs the \"${gate.permission.key}\" permission")
            }
            Gate.OwnScriptsOnly -> throw PermissionDeniedException("${function.name}() isn't allowed in plugins")
        }
    }
}
