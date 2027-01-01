package com.gowthamg.automaton.plugin

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The packages built from the repository's plugins/ folder and bundled with the app. */
object OfficialPlugins {
    private const val FOLDER = "plugins"

    suspend fun load(context: Context): List<AutomatonPackage> = withContext(Dispatchers.IO) {
        context.assets.list(FOLDER).orEmpty().mapNotNull { file ->
            try {
                context.assets.open("$FOLDER/$file").use { AutomatonPackage.read(it) }
            } catch (e: InvalidPackageException) {
                Log.e("Automaton", "Official plugin $file can't be read", e)
                null
            }
        }.sortedBy { it.name }
    }
}
