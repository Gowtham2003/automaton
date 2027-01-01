package com.gowthamg.automaton.script

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The wrappers of the functions that compute, and of the list of storage keys, in the real sandbox. */
@RunWith(AndroidJUnit4::class)
class ScriptHelpersTest {

    @Test
    fun eachFunctionGivesItsValue() {
        val lines = runBridgeScript(
            """
            await atm.storage.set('b', 1); await atm.storage.set('a', 2);
            console.log((await atm.storage.keys()).filter((k) => k === 'a' || k === 'b').join());
            console.log(await atm.base64.encode('foobar'));
            console.log(await atm.base64.decode('Zm9vYmFy'));
            console.log(await atm.crypto.hash('abc'));
            console.log(await atm.crypto.hmac('what do ya want for nothing?', { key: 'Jefe' }));
            console.log((await atm.crypto.randomBytes(8)).length);
            console.log((await atm.crypto.randomUUID()).length);
            await atm.storage.delete('a'); await atm.storage.delete('b');
            """
        )
        assertEquals(emptyList<JsBridge.OutputLine>(), lines.filter { it.isError })
        assertEquals(
            listOf(
                "a,b", "Zm9vYmFy", "foobar",
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
                "16", "36"
            ),
            lines.map { it.text }
        )
    }

    // An option the wrapper's default replaced would give the default's value
    @Test
    fun optionsReplaceTheDefaults() {
        val lines = runBridgeScript(
            """
            const message = 'what do ya want for nothing?';
            console.log(await atm.base64.encode('??', { urlSafe: true }));
            console.log(await atm.crypto.hash('abc', { algorithm: 'sha1' }));
            console.log(await atm.crypto.hash('abc', { encoding: 'base64' }));
            console.log(await atm.crypto.hmac(message, { key: 'Jefe', algorithm: 'sha1' }));
            console.log(await atm.crypto.hmac(message, { key: 'Jefe', encoding: 'base64url' }));
            console.log(await atm.crypto.hmac(message, { key: '4a656665', keyEncoding: 'hex' }));
            console.log(await atm.crypto.hmac(message, { key: 'SmVmZQ==', keyEncoding: 'base64' }));
            console.log(/^[A-Za-z0-9+\/]{11}=$/.test(await atm.crypto.randomBytes(8, { encoding: 'base64' })));
            """
        )
        assertEquals(emptyList<JsBridge.OutputLine>(), lines.filter { it.isError })
        assertEquals(
            listOf(
                "Pz8",
                "a9993e364706816aba3e25717850c26c9cd0d89d",
                "ungWv48Bz+pBQUDeXa4iI7ADYaOWF3qctBD/YfIAFa0=",
                "effcdf6ae5eb2fa2d27416d5f184df9c259a7c79",
                "W9zBRr9gdU5qBCQmCJV1x1oAPwidJzmDnexYuWTsOEM",
                "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
                "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
                "true"
            ),
            lines.map { it.text }
        )
    }

    @Test
    fun signingWithoutOptionsSaysTheKeyIsMissing() {
        val lines = runBridgeScript("await atm.crypto.hmac('m');")
        assertEquals(listOf(JsBridge.OutputLine("\"key\" must be text", true)), lines.filter { it.isError })
    }
}
