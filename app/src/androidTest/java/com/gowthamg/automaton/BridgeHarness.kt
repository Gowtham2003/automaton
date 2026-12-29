package com.gowthamg.automaton

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** The methods a script's functions ask the bridge for, read from what is put around every script. */
val BRIDGE_METHODS: Set<String> =
    Regex("__(?:call|send)\\('(\\w+)'").findAll(TriggerManager.PREAMBLE_PREFIX).map { it.groupValues[1] }.toSet()

/** Runs [script] in the real sandbox. What would reach the user is added to [reached] instead. */
fun runBridgeScript(
    script: String,
    permissions: Permissions? = null,
    reached: MutableList<String> = mutableListOf()
): List<JsBridge.OutputLine> = runBlocking {
    withContext(Dispatchers.Main) {
        val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
        val manager = TriggerManager(
            InstrumentationRegistry.getInstrumentation().targetContext, scope,
            onToast = { _, _ -> reached.add("toast") },
            onNotify = { _, _ -> reached.add("notify") },
            onAlarm = { _, _ -> reached.add("alarm") },
            onAsk = { _, _, _, _ -> reached.add("ask"); null },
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
