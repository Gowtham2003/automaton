package com.gowthamg.automaton.plugin

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gowthamg.automaton.engine.TriggerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Plugins of several files, linked and run in the real sandbox. */
@RunWith(AndroidJUnit4::class)
class LinkerTest {

    private fun plugin(vararg scripts: Pair<String, String>): AutomatonPackage {
        val manifest = """{"format": 1, "id": "io.github.example.linked", "name": "Linked", "version": 1,
            "triggers": [{"type": "manual"}]}"""
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            (scripts.toList() + ("manifest.json" to manifest)).forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return AutomatonPackage.read(bytes.toByteArray().inputStream())
    }

    private fun <T> withManager(block: suspend (TriggerManager) -> T): T = runBlocking {
        withContext(Dispatchers.Main) {
            val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
            val manager = TriggerManager(InstrumentationRegistry.getInstrumentation().targetContext, scope)
            try {
                block(manager)
            } finally {
                manager.close()
                scope.cancel()
            }
        }
    }

    private fun run(plugin: AutomatonPackage) = withManager { manager ->
        manager.runScript(plugin.linked(manager::link).script, storageOwner = "linker-test").map { it.text }
    }

    @Test
    fun aPluginOfTwoFilesRuns() {
        val plugin = plugin(
            "main.js" to "import {hello} from './lib/hello.js';\nconsole.log(hello());",
            "lib/hello.js" to "export const hello = () => 'hi';"
        )
        assertEquals(listOf("hi"), run(plugin))
    }

    @Test
    fun aMissingFileIsRefused() {
        val error = runCatching { run(plugin("main.js" to "import './gone.js';")) }.exceptionOrNull()
        assertTrue(error.toString(), error is InvalidPackageException && "not in the package" in error.message!!)
    }

    @Test
    fun aLargePluginLinksOrIsRefused() {
        val big = "// ${"x".repeat(100)}\n".repeat(9_000) + "export const a = 'big';"
        val plugin = plugin("main.js" to "import {a} from './a.js';\nconsole.log(a);", "a.js" to big)
        val result = runCatching { run(plugin) }
        result.exceptionOrNull()?.let { assertTrue(it.toString(), it is InvalidPackageException) }
        result.getOrNull()?.let { assertEquals(listOf("big"), it) }
    }
}
