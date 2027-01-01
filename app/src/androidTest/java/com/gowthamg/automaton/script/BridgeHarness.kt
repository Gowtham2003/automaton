package com.gowthamg.automaton.script

import androidx.test.platform.app.InstrumentationRegistry
import com.gowthamg.automaton.engine.TriggerManager
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.store.StorageStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** The methods a script's functions ask the bridge for, read from what is put around every script. */
val BRIDGE_METHODS: Set<String> =
    Regex("__call\\(\\s*'([\\w.]+)'").findAll(PREAMBLE_PREFIX).map { it.groupValues[1] }.toSet()

/**
 * Runs [script] in the real sandbox. What would reach the user is added to [reached] instead,
 * and what a toast or notification says to [details].
 */
fun runBridgeScript(
    script: String,
    permissions: Permissions? = null,
    reached: MutableList<String> = mutableListOf(),
    details: MutableList<String> = mutableListOf(),
    /** What keeps questions from being shown, if anything. */
    askError: String? = null
): List<JsBridge.OutputLine> = runBlocking {
    withContext(Dispatchers.Main) {
        val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
        val manager = TriggerManager(
            InstrumentationRegistry.getInstrumentation().targetContext, scope,
            onToast = { msg, _ -> reached.add("toast"); details.add("toast:$msg") },
            onNotify = { title, body, _, _ -> reached.add("notify"); details.add("notify:$title|$body") },
            onRemoveNotification = { reached.add("removeNotification") },
            onAlarm = { _, _ -> reached.add("alarm") },
            onAsk = { _, _, _, _ -> reached.add("ask"); askError?.let { error(it) }; null },
            onAskText = { _, _, _ -> reached.add("askText"); null }
        )
        try {
            manager.runScript(script, storageOwner = StorageStore.EDITOR, permissions = permissions)
        } finally {
            manager.close()
            scope.cancel()
        }
    }
}
