package com.gowthamg.automaton

import com.gowthamg.automaton.script.base64Decode
import com.gowthamg.automaton.script.base64Encode
import com.gowthamg.automaton.script.hashOf
import com.gowthamg.automaton.script.hmacOf
import com.gowthamg.automaton.script.randomBytes
import com.gowthamg.automaton.script.usesWebApis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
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

    private val message = "what do ya want for nothing?"
    private fun problem(block: () -> Unit) = assertThrows(IllegalArgumentException::class.java) { block() }.message

    @Test fun hashesMatchThePublishedValues() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", hashOf("abc", "sha256", "hex"))
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", hashOf("abc", "sha1", "hex"))
        assertEquals(
            "ddaf35a193617abacc417349ae20413112e6fa4e89a97ea20a9eeee64b55d39a" +
                "2192992a274fc1a836ba3c23a3feebbd454d4423643ce80e2a9ac94fa54ca49f",
            hashOf("abc", "sha512", "hex")
        )
        assertEquals("900150983cd24fb0d6963f7d28e17f72", hashOf("abc", "md5", "hex"))
    }

    @Test fun signaturesMatchThePublishedValues() {
        fun sign(algorithm: String, encoding: String = "hex") = hmacOf(message, "Jefe", "text", algorithm, encoding)
        assertEquals("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843", sign("sha256"))
        assertEquals("effcdf6ae5eb2fa2d27416d5f184df9c259a7c79", sign("sha1"))
        assertEquals(
            "164b7a7bfcf819e2e395fbe73b56e0a387bd64222e831fd610270cd7ea250554" +
                "9758bf75c05a994a6d034f65f8f0e6fdcaeab1a34d4a6b4b636e070a38bce737",
            sign("sha512")
        )
        assertEquals("W9zBRr9gdU5qBCQmCJV1x1oAPwidJzmDnexYuWTsOEM=", sign("sha256", "base64"))
        assertEquals("W9zBRr9gdU5qBCQmCJV1x1oAPwidJzmDnexYuWTsOEM", sign("sha256", "base64url"))
    }

    @Test fun aKeyCanBeHexOrBase64AndASignatureCanBeTheNextKey() {
        val first = hmacOf(message, "4a656665", "hex", "sha256", "hex")
        assertEquals(hmacOf(message, "Jefe", "text", "sha256", "hex"), first)
        assertEquals(first, hmacOf(message, "SmVmZQ==", "base64", "sha256", "hex"))
        assertEquals(
            "11280dd92cc105a086b244b6ec0dc12a8b07f897a25d0b386bc3af1a19a2f1c5",
            hmacOf("next", first, "hex", "sha256", "hex")
        )
    }

    @Test fun randomBytesHaveTheAskedLengthAndDiffer() {
        assertTrue(Regex("[0-9a-f]{32}").matches(randomBytes(16, "hex")))
        assertEquals(2048, randomBytes(1024, "hex").length)
        assertEquals(4, randomBytes(3, "base64").length)
        assertNotEquals(randomBytes(16, "hex"), randomBytes(16, "hex"))
        listOf(0L, 1025L, -1L).forEach { count ->
            assertEquals("\"count\" must be from 1 to 1024", problem { randomBytes(count, "hex") })
        }
    }

    // The expected values are from Python's hashlib and hmac, over the UTF-8 bytes
    @Test fun whatIsNotAsciiIsHashedAndSignedAsUtf8() {
        val text = "héllo 😀"
        assertEquals("a53c56966616f0ec3ed9db7ea07a6034430149528bbaba8966c284f9373669c2", hashOf(text, "sha256", "hex"))
        assertEquals("628b3695e32b5f3b3789dcd4fe8100e5dba231da", hashOf(text, "sha1", "hex"))
        assertEquals("207dd4f0cd7a4f13b4932646cd1f8f2b", hashOf(text, "md5", "hex"))
        assertEquals(
            "8d92a467b911fbfc56844ffbd48c6a89ce7db9ed23e7fb64de7fafeac84d2ac3",
            hmacOf(text, text, "text", "sha256", "hex")
        )
    }

    @Test fun theWebApisAreLoadedForAScriptThatNamesOne() {
        listOf(
            "new URL(a)", "new URLSearchParams()", "atob('x')", "window.btoa", "e instanceof DOMException",
            "const f = btoa;", "URL.canParse(x)"
        ).forEach { assertTrue(it, usesWebApis(it)) }
        listOf(
            "", "atm.apps.openUrl(url)", "atm.crypto.randomUUID()", "const myURL = 1, URLs = 2", "atm.base64.encode(a)",
            "const _atob = 1, btoa2 = 2, \$URL = 3"
        ).forEach { assertFalse(it, usesWebApis(it)) }
    }

    @Test fun badSigningArgumentsAreRefused() {
        fun sign(key: String = "k", keyEncoding: String = "text", algorithm: String = "sha256", encoding: String = "hex") =
            problem { hmacOf("m", key, keyEncoding, algorithm, encoding) }
        assertEquals("\"key\" can't be empty", sign(key = ""))
        assertEquals("\"key\" isn't valid hex", sign(key = "abc", keyEncoding = "hex"))
        assertEquals("\"key\" isn't valid hex", sign(key = "zz", keyEncoding = "hex"))
        assertEquals("\"key\" isn't valid Base64", sign(key = "!!", keyEncoding = "base64"))
        assertEquals("\"keyEncoding\" must be \"text\", \"hex\" or \"base64\"", sign(keyEncoding = "utf8"))
        assertEquals("\"algorithm\" must be \"sha256\", \"sha1\" or \"sha512\"", sign(algorithm = "md5"))
        assertEquals("\"encoding\" must be \"hex\", \"base64\" or \"base64url\"", sign(encoding = "binary"))
        assertEquals("\"algorithm\" must be \"sha256\", \"sha1\", \"sha512\" or \"md5\"", problem { hashOf("a", "sha2", "hex") })
    }
}
