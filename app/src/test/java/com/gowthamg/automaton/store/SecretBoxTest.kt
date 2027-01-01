package com.gowthamg.automaton.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import javax.crypto.KeyGenerator

/** Uses an ordinary key; the Android Keystore isn't available on the JVM. */
class SecretBoxTest {

    private fun box(): SecretBox {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return SecretBox { key }
    }

    @Test
    fun `secrets survive a round trip and never encrypt the same way twice`() {
        val box = box()
        val encrypted = box.encrypt("pässword")
        assertEquals("pässword", box.decrypt(encrypted))
        assertNotEquals(encrypted, box.encrypt("pässword"))
    }

    @Test
    fun `unreadable secrets are null`() {
        val box = box()
        assertNull(box.decrypt(box().encrypt("other key")))
        assertNull(box.decrypt("AAAA"))
        assertNull(box.decrypt("not base64!"))
    }
}
