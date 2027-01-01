package com.gowthamg.automaton.script

import com.gowthamg.automaton.model.contains
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ArgsTest {

    private fun args(value: Any) = Args(JSONObject().put("k", value))
    private val none = Args(JSONObject())

    private fun refused(message: String, read: () -> Unit) =
        assertEquals(message, assertThrows(IllegalArgumentException::class.java) { read() }.message)

    @Test fun textTakesStringsNumbersAndBooleans() {
        assertEquals("a", args("a").text("k"))
        assertEquals("5", args(5).text("k"))
        assertEquals("1.5", args(1.5).text("k"))
        assertEquals("true", args(true).text("k"))
    }

    @Test fun textRefusesTheRest() {
        for (read in listOf(none, args(JSONObject.NULL), args(JSONObject()), args(JSONArray()))) {
            refused("\"k\" must be text") { read.text("k") }
        }
    }

    @Test fun anyTextTakesAnythingPresent() {
        assertEquals("a", args("a").anyText("k"))
        assertEquals("1", args(1).anyText("k"))
        assertEquals("false", args(false).anyText("k"))
        assertEquals("null", args(JSONObject.NULL).anyText("k"))
        assertEquals("""{"a":1}""", args(JSONObject().put("a", 1)).anyText("k"))
        assertEquals("[1]", args(JSONArray().put(1)).anyText("k"))
        refused("\"k\" is missing") { none.anyText("k") }
    }

    @Test fun longTakesNumbersAndNumericText() {
        assertEquals(10L, args(10).long("k"))
        assertEquals(1L, args(1.9).long("k"))
        assertEquals(10L, args("10").long("k"))
        assertEquals(1L, args("1.5").long("k"))
        // As Android's getLong does
        assertEquals(0L, args("NaN").long("k"))
        assertEquals(Long.MAX_VALUE, args("Infinity").long("k"))
        for (read in listOf(none, args("a"), args(true), args(JSONObject.NULL), args(JSONObject()))) {
            refused("\"k\" must be a number") { read.long("k") }
        }
    }

    @Test fun numberOrFallsBackOnWhatIsNotANumber() {
        assertEquals(33.7, args(33.7).numberOr("k", -1.0), 0.0)
        assertEquals(50.0, args("50").numberOr("k", -1.0), 0.0)
        for (read in listOf(none, args("a"), args(true), args(JSONObject.NULL))) {
            assertEquals(-1.0, read.numberOr("k", -1.0), 0.0)
        }
    }

    @Test fun flagTakesBooleansAndTheirText() {
        assertEquals(true, args(true).flag("k"))
        assertEquals(false, args(false).flag("k"))
        assertEquals(true, args("TRUE").flag("k"))
        assertEquals(false, args("False").flag("k"))
        for (read in listOf(none, args(1), args("yes"), args(JSONObject.NULL))) {
            refused("\"k\" must be true or false") { read.flag("k") }
        }
    }

    @Test fun valueIsAsItCame() {
        assertEquals("auto", args("auto").value("k"))
        assertEquals(5, args(5).value("k"))
        assertEquals(JSONObject.NULL, args(JSONObject.NULL).value("k"))
        assertNull(none.value("k"))
    }

    @Test fun objectOrNullIgnoresOtherValues() {
        assertEquals(1, args(JSONObject().put("a", 1)).objectOrNull("k")?.getInt("a"))
        for (read in listOf(none, args("a"), args(JSONArray()), args(JSONObject.NULL))) {
            assertNull(read.objectOrNull("k"))
        }
    }

    @Test fun arrayTakesOnlyArrays() {
        assertEquals(1, args(JSONArray().put("a")).array("k").length())
        for (read in listOf(none, args("[]"), args(JSONObject()), args(JSONObject.NULL))) {
            refused("\"k\" must be a list") { read.array("k") }
        }
    }

    @Test fun finishRefusesWhatNothingRead() {
        val args = Args(JSONObject("""{"a":1,"b":2}"""))
        args.long("a")
        val error = assertThrows(IllegalArgumentException::class.java) { args.finish() }
        assertTrue(error.message!!.contains("\"b\""))
        args.long("b")
        args.finish()
    }
}
