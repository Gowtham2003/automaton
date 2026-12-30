package com.gowthamg.automaton

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A broken official plugin would silently be missing from Explore. */
class OfficialPluginsTest {

    private val folders = File("../plugins").listFiles { file -> file.isDirectory }.orEmpty()

    private fun read(folder: File): AutomatonPackage {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            folder.listFiles().orEmpty().forEach {
                zip.putNextEntry(ZipEntry(it.name))
                zip.write(it.readBytes())
            }
        }
        return AutomatonPackage.read(bytes.toByteArray().inputStream())
    }

    @Test
    fun `every official plugin is valid`() {
        assertTrue(folders.isNotEmpty())
        val plugins = folders.map { read(it) }
        plugins.forEach { plugin ->
            assertEquals(plugin.name, emptyList<String>(), plugin.warnings)
            assertTrue(plugin.name, plugin.info.id.startsWith("com.gowthamg.automaton."))
            assertTrue(plugin.name, plugin.info.summary.isNotEmpty())
            assertTrue(plugin.name, plugin.info.description.isNotEmpty())
            // Reading notifications always warns, and its trigger can't do without
            val others = plugin.permissions.copy(granted = plugin.permissions.granted - Permission.READ_NOTIFICATIONS)
            assertTrue(plugin.name, others.summarize(plugin.settings).none { it.isWarning })
        }
        assertEquals(plugins.size, plugins.distinctBy { it.info.id }.size)
    }
}
