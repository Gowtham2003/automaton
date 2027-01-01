package com.gowthamg.automaton.script

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** URL in the sandbox against the data of web-platform-tests (assets/wpt), which browsers are tested with.
 *  The data is url/resources/ at commit 2aa891eb3024f058cba64dd21b947b49320ecafd. */
@RunWith(AndroidJUnit4::class)
class WebPlatformUrlTest {

    /**
     * Runs [check] on each entry of [cases], which is read from `tests` in [file], and asserts that all of [total]
     * pass. [check] is JavaScript that says whether the entry `t` does.
     */
    private fun run(file: String, total: Int, check: String, cases: String = "tests.filter((t) => typeof t === 'object')") {
        val data = InstrumentationRegistry.getInstrumentation().context.assets.open("wpt/$file")
            .bufferedReader().use { it.readText() }
        val lines = runBridgeScript(
            """
            const tests = $data;
            const cases = $cases;
            const failed = cases.filter((t) => { try { return !($check); } catch (e) { return true; } });
            console.log('passed ' + (cases.length - failed.length) + ' of ' + cases.length);
            failed.slice(0, 5).forEach((t) => console.log(JSON.stringify(t)));
            """
        )
        assertEquals(listOf(JsBridge.OutputLine("passed $total of $total", false)), lines)
    }

    @Test
    fun parsing() = run(
        "urltestdata.json", 987,
        """
        (() => {
            let url;
            try { url = new URL(t.input, t.base ?? undefined); } catch (e) { return !!t.failure; }
            return !t.failure && ['href', 'protocol', 'username', 'password', 'host', 'hostname', 'port', 'pathname',
                'search', 'hash'].every((key) => url[key] === t[key]);
        })()
        """
    )

    @Test
    fun setters() = run(
        "setters_tests.json", 284,
        """
        (() => {
            const url = new URL(t.href);
            url[t.property] = t.new_value;
            return Object.entries(t.expected).every(([key, value]) => url[key] === value);
        })()
        """,
        cases = "Object.entries(tests).filter(([name]) => name !== 'comment')" +
            ".flatMap(([property, list]) => list.map((c) => ({ ...c, property })))"
    )

    @Test
    fun internationalDomains() = run(
        "toascii.json", 87,
        """
        (() => {
            let url;
            try { url = new URL('https://' + t.input + '/x'); } catch (e) { return t.output === null; }
            return url.hostname === t.output;
        })()
        """
    )
}
