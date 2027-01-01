package com.gowthamg.automaton.script

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class WebApisAssetTest {

    // Unit tests run in app/
    @Test fun theAssetIsMadeFromTheVersionThatIsAskedFor() {
        val wanted = JSONObject(File("../tools/web-apis/package.json").readText())
            .getJSONObject("dependencies").getString("core-js")
        val made = File("src/main/assets/web-apis.js").useLines { it.first() }
        assertEquals(
            "web-apis.js is out of date: see tools/web-apis/build.mjs",
            wanted, Regex("core-js ([\\d.]+) ").find(made)?.groupValues?.get(1)
        )
    }
}
