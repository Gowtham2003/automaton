package com.gowthamg.automaton

import com.gowthamg.automaton.script.base64Decode
import com.gowthamg.automaton.script.base64Encode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class HelpersTest {

    @Test fun encodesAndDecodesTheStandardVectors() {
        listOf("" to "", "f" to "Zg==", "fo" to "Zm8=", "foo" to "Zm9v", "foobar" to "Zm9vYmFy", "héllo 😀" to "aMOpbGxvIPCfmIA=")
            .forEach { (text, data) ->
                assertEquals(data, base64Encode(text.toByteArray(), false))
                assertEquals(text, base64Decode(data))
            }
    }

    @Test fun theUrlSafeAlphabetHasNoPadding() {
        assertEquals("Pz8_", base64Encode("???".toByteArray(), true))
        assertEquals("Pz8", base64Encode("??".toByteArray(), true))
    }

    @Test fun decodingTakesBothAlphabetsAndLineBreaks() {
        listOf("Pj4+", "Pj4-").forEach { assertEquals(">>>", base64Decode(it)) }
        assertEquals("??", base64Decode("Pz8"))
        assertEquals("foobar", base64Decode("Zm9v\r\nYm Fy\n"))
    }

    @Test fun whatIsNotBase64OrTextIsRefused() {
        fun problem(data: String) = assertThrows(IllegalArgumentException::class.java) { base64Decode(data) }.message
        listOf("!!!!", "Z", "Zg=").forEach { assertEquals(it, "\"data\" isn't valid Base64", problem(it)) }
        assertEquals("\"data\" isn't UTF-8 text", problem("/w=="))
    }
}
