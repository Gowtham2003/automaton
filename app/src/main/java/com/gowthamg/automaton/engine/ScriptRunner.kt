package com.gowthamg.automaton.engine

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.webkit.WebView
import androidx.javascriptengine.EvaluationFailedException
import androidx.javascriptengine.EvaluationResultSizeLimitExceededException
import androidx.javascriptengine.IsolateStartupParameters
import androidx.javascriptengine.IsolateTerminatedException
import androidx.javascriptengine.JavaScriptConsoleCallback
import androidx.javascriptengine.JavaScriptIsolate
import androidx.javascriptengine.JavaScriptSandbox
import androidx.javascriptengine.MemoryLimitExceededException
import com.gowthamg.automaton.log.Logs
import com.gowthamg.automaton.log.PLAYGROUND
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.EVENT_MANUAL
import com.gowthamg.automaton.model.NO_OUTPUT
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.SEEN_EVENTS
import com.gowthamg.automaton.model.SettingType
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.effectiveSettings
import com.gowthamg.automaton.model.opensOnlyByTap
import com.gowthamg.automaton.model.scriptType
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.model.triggerInput
import com.gowthamg.automaton.model.waitingAfterAskMs
import com.gowthamg.automaton.phone.AndroidPhone
import com.gowthamg.automaton.phone.AndroidOpener
import com.gowthamg.automaton.phone.AndroidScreen
import com.gowthamg.automaton.phone.AndroidSound
import com.gowthamg.automaton.phone.ChangeRecorder
import com.gowthamg.automaton.phone.RecordingScreen
import com.gowthamg.automaton.phone.RecordingSound
import com.gowthamg.automaton.phone.RunHost
import com.gowthamg.automaton.phone.RunMessages
import com.gowthamg.automaton.plugin.InvalidPackageException
import com.gowthamg.automaton.script.JsBridge
import com.gowthamg.automaton.script.PREAMBLE_PREFIX
import com.gowthamg.automaton.script.PREAMBLE_SUFFIX
import com.gowthamg.automaton.script.WEB_APIS_ASSET
import com.gowthamg.automaton.script.blockCode
import com.gowthamg.automaton.script.describeMistake
import com.gowthamg.automaton.script.syntaxMistake
import com.gowthamg.automaton.script.usesWebApis
import com.gowthamg.automaton.store.StorageStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Runs scripts in the JavaScript sandbox, with the script API around them. Main-thread only, like
 * [TriggerManager], which passes on what reaches the rest of the app.
 */
internal class ScriptRunner(
    private val context: Context,
    private val scope: CoroutineScope,
    private val host: RunHost,
    private val onWidgetText: (automationId: String, text: String) -> Unit,
    private val onRunRoutine: (wanted: String, chain: List<String>) -> Unit,
    private val decrypt: (String) -> String?
) {
    private val sound = AndroidSound(context)
    private val screen = AndroidScreen(context)
    private val opener = AndroidOpener(context)

    /** The source of [WEB_APIS_ASSET], read once. */
    private val webApis: String by lazy { context.assets.open(WEB_APIS_ASSET).bufferedReader().use { it.readText() } }

    // The library allows one sandbox per process, so creating it must be serialized
    private val sandboxMutex = Mutex()
    private var jsSandbox: JavaScriptSandbox? = null

    /** Runs an automation's script with its settings and permissions. [chain] is as in [routineToRun]. */
    suspend fun run(
        automation: Automation, contextJson: JSONObject, chain: List<String>, recorder: ChangeRecorder? = null
    ): List<JsBridge.OutputLine> {
        val values = withContext(Dispatchers.IO) { automation.effectiveSettings(decrypt) }
        val missing = automation.settings.filter { it.key !in values }
        if (missing.isNotEmpty()) return errorLines("Fill in these settings first: ${missing.joinToString { it.label }}")
        // A script may print a secret, or put it in a link
        val secrets = automation.settings.filter { it.type == SettingType.SECRET }
        Logs.get()?.hide(secrets.mapNotNull { values[it.key]?.toString() })
        return run(
            automation.script,
            contextJson.put("settings", JSONObject(values)),
            automation.id,
            automation.permissions?.resolve(values),
            automation.actions,
            chain,
            automation.opensWithoutTap,
            recorder
        )
    }

    /**
     * Null [permissions] leave the script unrestricted; always pass an automation's own. [actions] are what
     * [userCode] was generated from, if it was.
     */
    suspend fun run(
        userCode: String,
        contextJson: JSONObject? = null,
        storageOwner: String = StorageStore.EDITOR,
        permissions: Permissions? = null,
        actions: List<Action>? = null,
        chain: List<String> = emptyList(),
        opensWithoutTap: Boolean = false,
        recorder: ChangeRecorder? = null
    ): List<JsBridge.OutputLine> {
        val ctx = contextJson ?: JSONObject()
            .put(
                "trigger",
                triggerInput(Trigger.Manual.scriptType, EVENT_MANUAL, System.currentTimeMillis(), null, JSONObject())
            )
            .put("settings", JSONObject())
            .put("appOpen", host.isAppForeground)
        // Read by the preamble, which gives it to the script as atm.context
        val contextPrefix = "const __context = $ctx;\n"

        return try {
            val (sandbox, isolate) = openIsolate()
            isolate.use {
                val event = ctx.optJSONObject("trigger")?.optString("label")
                val byUser = event in SEEN_EVENTS
                val endsAt = SystemClock.elapsedRealtime() + TIMEOUT_MS
                val messages = RunMessages(
                    host, storageOwner, byUser,
                    answerTimeMs = { endsAt - SystemClock.elapsedRealtime() - NO_ANSWER_MS },
                    waitsAfterAskMs = actions?.waitingAfterAskMs() ?: 0
                )
                // The Playground has no widget
                val isPlayground = storageOwner == StorageStore.EDITOR
                // Made after the phone, which only calls it during the run
                lateinit var bridge: JsBridge
                val opening = AndroidOpener.Run(
                    onlyByTap = { link ->
                        opensOnlyByTap(permissions, opensWithoutTap, link, event, host.isAppForeground)
                    },
                    isAppForeground = { host.isAppForeground },
                    record = { bridge.appendOutput(it) }
                )
                val phone = AndroidPhone(
                    context, messages,
                    if (recorder == null) sound
                    else RecordingSound(sound, recorder, Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM),
                    if (recorder == null) screen else RecordingScreen(screen, recorder),
                    opener.forRun(opening),
                    onWidgetText = if (isPlayground) null else { text -> onWidgetText(storageOwner, text) },
                    onRunRoutine = { wanted -> onRunRoutine(wanted, chain) },
                    logRoutine = if (isPlayground) PLAYGROUND else storageOwner,
                    recorder = recorder
                )
                bridge = JsBridge(scope, phone, StorageStore(context, storageOwner), permissions)

                try {
                    if (!sandbox.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_MESSAGE_PORTS)) {
                        return@use errorLines(webViewProblem(webViewVersion()))
                    }

                    val port = isolate.createMessageChannel("bridge", context.mainExecutor, bridge)
                    bridge.bind(port)

                    if (sandbox.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_CONSOLE_MESSAGING)) {
                        isolate.setConsoleCallback(context.mainExecutor) { msg ->
                            when (msg.level) {
                                JavaScriptConsoleCallback.ConsoleMessage.LEVEL_ERROR ->
                                    bridge.appendError(msg.message)
                                JavaScriptConsoleCallback.ConsoleMessage.LEVEL_WARNING ->
                                    bridge.appendOutput("Warn: " + msg.message)
                                else ->
                                    bridge.appendOutput(msg.message)
                            }
                        }
                    }

                    if (usesWebApis(userCode)) {
                        // On its own, so that the script's line numbers stay as they are
                        val library = withContext(Dispatchers.IO) { webApis }
                        try {
                            isolate.evaluateJavaScriptAsync(library).await()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            // Said as for a failure while the script runs, not in the library's words
                            return@use errorLines(failureText(e, userCode, actions))
                        }
                    }

                    val evalFuture = isolate.evaluateJavaScriptAsync(
                        contextPrefix + PREAMBLE_PREFIX + userCode + PREAMBLE_SUFFIX
                    )

                    var failure: Throwable? = null
                    val evalJob = scope.launch {
                        try {
                            evalFuture.await()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failure = e
                            bridge.forceComplete()
                        }
                    }

                    // The script says it is done once no call is left, so this only waits for what commands started
                    val timedOut = withTimeoutOrNull(TIMEOUT_MS) {
                        bridge.awaitDone()
                        if (failure == null) bridge.awaitCalls()
                    } == null
                    evalJob.cancel()
                    bridge.close()
                    port.close()

                    // Withdraws a question that is still open
                    bridge.forceComplete()

                    if (timedOut) bridge.appendError("Script timed out after 5 minutes")

                    failure?.let { bridge.appendError(failureText(it, userCode, actions)) }
                    val lines = bridge.getLines()
                    lines.ifEmpty { listOf(JsBridge.OutputLine(NO_OUTPUT, false)) }
                } finally {
                    bridge.close()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorLines(e.message ?: "Unknown error")
        }
    }

    /**
     * Runs `linkModules` of tools/linker, which only reads the plugin's files. Takes its request and gives its
     * reply. Throws [InvalidPackageException].
     */
    suspend fun link(request: String): String = try {
        val library = withContext(Dispatchers.IO) { context.assets.open(LINKER_ASSET).bufferedReader().use { it.readText() } }
        withTimeoutOrNull(LINK_TIMEOUT_MS) {
            openIsolate().second.use { isolate ->
                isolate.evaluateJavaScriptAsync(library).await()
                isolate.evaluateJavaScriptAsync("linkModules(${JSONObject.quote(request)})").await()
            }
        } ?: throw InvalidPackageException("Joining the plugin's files took too long")
    } catch (e: CancellationException) {
        throw e
    } catch (e: InvalidPackageException) {
        throw e
    } catch (e: MemoryLimitExceededException) {
        throw InvalidPackageException(TOO_LARGE_TO_LINK)
    } catch (e: EvaluationResultSizeLimitExceededException) {
        throw InvalidPackageException(TOO_LARGE_TO_LINK)
    } catch (e: Exception) {
        val why = e.message.orEmpty().lineSequence().first()
        throw InvalidPackageException("The plugin's files couldn't be joined: $why")
    }

    /** What keeps [script] from being JavaScript, or null. It is only read, not run. Null too if that isn't possible. */
    suspend fun syntaxProblem(script: String): String? {
        // Line numbers would mean nothing in what several actions generate
        val problem = findMistake(script, withLine = false) ?: return null
        return blockCode(script)?.let { findMistake(it, withLine = true) } ?: problem
    }

    private suspend fun findMistake(code: String, withLine: Boolean): String? = try {
        withTimeoutOrNull(SYNTAX_TIMEOUT_MS) {
            openIsolate().second.use { isolate ->
                describeMistake(code, withLine) { script ->
                    try {
                        isolate.evaluateJavaScriptAsync(script).await()
                        null
                    } catch (e: EvaluationFailedException) {
                        syntaxMistake(e.message.orEmpty())
                    }
                }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** What to show when the sandbox couldn't run [code] to its end. Never shows the code Automaton puts around it. */
    private suspend fun failureText(error: Throwable, code: String, actions: List<Action>?): String {
        val message = error.message.orEmpty()
        val syntax = syntaxMistake(message)
        return when {
            error is MemoryLimitExceededException -> "The script used more than $MAX_HEAP_MB MB of memory"
            error is IsolateTerminatedException -> "The JavaScript sandbox stopped while the script was running"
            syntax != null -> {
                val found = if (actions == null) findMistake(code, withLine = true)
                else actions.filterIsInstance<Action.RunCode>()
                    .firstNotNullOfOrNull { syntaxProblem(listOf(it).toScript()) }
                "Mistake in the code: ${found ?: syntax.message}"
            }
            else -> message.lineSequence().first().ifEmpty { "Unknown error" }
        }
    }

    fun close() {
        jsSandbox?.close()
        jsSandbox = null
    }

    /**
     * The system can kill the sandbox process at any time, so probe it before handing out an
     * isolate and reconnect if it's gone. Probing first means user code is never run twice.
     */
    private suspend fun openIsolate(): Pair<JavaScriptSandbox, JavaScriptIsolate> = sandboxMutex.withLock {
        jsSandbox?.let { sandbox ->
            val isolate = sandbox.newIsolate()
            try {
                isolate.evaluateJavaScriptAsync("0").await()
                return@withLock sandbox to isolate
            } catch (e: IsolateTerminatedException) {
                // The sandbox can also die because of another script that ran out of memory
                sandbox.close()
                jsSandbox = null
            } catch (e: Exception) {
                isolate.close()
                throw e
            }
        }
        check(JavaScriptSandbox.isSupported()) { webViewProblem(webViewVersion()) }
        val sandbox = JavaScriptSandbox.createConnectedInstanceAsync(context).await()
        jsSandbox = sandbox
        sandbox to sandbox.newIsolate()
    }

    private fun JavaScriptSandbox.newIsolate(): JavaScriptIsolate {
        if (!isFeatureSupported(JavaScriptSandbox.JS_FEATURE_ISOLATE_MAX_HEAP_SIZE)) return createIsolate()
        val parameters = IsolateStartupParameters()
        parameters.maxHeapSizeBytes = MAX_HEAP_MB * 1024L * 1024
        return createIsolate(parameters)
    }

    private fun webViewVersion() = WebView.getCurrentWebViewPackage()?.versionName

    private fun errorLines(msg: String) = listOf(JsBridge.OutputLine(msg, true))

    companion object {
        /** The longest a script may run. */
        const val TIMEOUT_MS = 5 * 60_000L
        private const val SYNTAX_TIMEOUT_MS = 5_000L
        private const val LINK_TIMEOUT_MS = 10_000L
        private const val LINKER_ASSET = "linker.js"
        private const val TOO_LARGE_TO_LINK = "The joined script is too large for this phone"
        /** Far more than a script needs, such as for the largest response atm.http accepts. */
        private const val MAX_HEAP_MB = 128
        private const val NO_ANSWER_MS = 20_000L  // left for a script to carry on without an answer
    }
}

/** Why no script can run here: the phone's WebView, which has the sandbox, is too old. */
fun webViewProblem(version: String?): String {
    val which = version?.let { " (version $it)" }.orEmpty()
    return "This script can't run yet. Scripts run in Android System WebView, and the one on this phone$which is " +
        "too old. Update \"Android System WebView\" in your app store, then run it again."
}
