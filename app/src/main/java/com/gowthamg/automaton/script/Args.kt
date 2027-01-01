package com.gowthamg.automaton.script

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * What a script passed to a function, which may be anything. The readers check the types themselves:
 * Android's `org.json` and the one in JVM tests convert differently. A value of the wrong type is an
 * [IllegalArgumentException].
 */
class Args(private val json: JSONObject) {

    private val read = mutableSetOf<String>()

    /** A string, number or boolean, as text. */
    fun text(key: String): String = when (val value = value(key)) {
        is String, is Number, is Boolean -> value.toString()
        else -> refuse(key, "must be text")
    }

    /** Only a string: a number or boolean would be written as Kotlin does, not as the script does. */
    fun string(key: String): String = value(key) as? String ?: refuse(key, "must be text")

    /** [text], refused if it is longer than [max] characters. */
    fun textUpTo(key: String, max: Int): String =
        text(key).also { checkLength(key, it, max) }

    /** [string], refused if it is longer than [max] characters. */
    fun stringUpTo(key: String, max: Int): String = string(key).also { checkLength(key, it, max) }

    private fun checkLength(key: String, text: String, max: Int) {
        if (text.length > max) refuse(key, "can be at most ${"%,d".format(Locale.US, max)} characters")
    }

    /** A value as the preamble wrote it in JSON, which it leaves out if JSON can't hold it. */
    fun json(key: String): String = value(key) as? String ?: refuse(key, "must be something JSON can hold")

    /** Whatever is there, as text, so JSON null is "null". */
    fun anyText(key: String): String = value(key)?.toString() ?: refuse(key, "is missing")

    /** A number or numeric text, truncated as Android's `getLong` does. */
    fun long(key: String): Long = when (val value = value(key)) {
        is Number -> value.toLong()
        is String -> value.toDoubleOrNull()?.toLong()
        else -> null
    } ?: refuse(key, "must be a number")

    /** A number or numeric text, or [default] instead of refusing, as Android's `optDouble` does. */
    fun numberOr(key: String, default: Double): Double = when (val value = value(key)) {
        is Number -> value.toDouble()
        is String -> value.toDoubleOrNull() ?: default
        else -> default
    }

    /** A boolean, or "true" or "false" in any case. */
    fun flag(key: String): Boolean {
        val value = value(key)
        return when {
            value is Boolean -> value
            value is String && value.equals("true", ignoreCase = true) -> true
            value is String && value.equals("false", ignoreCase = true) -> false
            else -> refuse(key, "must be true or false")
        }
    }

    /** The value as it came, or null if there is none. */
    fun value(key: String): Any? {
        read += key
        return json.opt(key)
    }

    /** Null for anything but an object. */
    fun objectOrNull(key: String): JSONObject? = value(key) as? JSONObject

    fun array(key: String): JSONArray = value(key) as? JSONArray ?: refuse(key, "must be a list")

    /** Refuses keys that nothing read. */
    fun finish() {
        val unknown = json.keys().asSequence().filter { it !in read }.toList()
        require(unknown.isEmpty()) { "Unknown argument: ${unknown.joinToString { "\"$it\"" }}" }
    }

    private fun refuse(key: String, problem: String): Nothing = throw IllegalArgumentException("\"$key\" $problem")
}
