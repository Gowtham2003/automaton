package com.gowthamg.automaton

import android.content.Context
import android.os.SystemClock
import androidx.javascriptengine.EvaluationFailedException
import androidx.javascriptengine.IsolateStartupParameters
import androidx.javascriptengine.IsolateTerminatedException
import androidx.javascriptengine.JavaScriptConsoleCallback
import androidx.javascriptengine.JavaScriptIsolate
import androidx.javascriptengine.JavaScriptSandbox
import androidx.javascriptengine.MemoryLimitExceededException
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
    private val isAppForeground: () -> Boolean,
    private val onToast: ((msg: String, byUser: Boolean) -> Unit)?,
    private val onNotify: ((title: String, body: String) -> Unit)?,
    private val onAlarm: ((title: String, body: String) -> Unit)?,
    private val onAsk: (suspend (question: String, text: String, buttons: List<String>, maxMs: Long) -> String?)?,
    private val onAskText: (suspend (question: String, text: String, maxMs: Long) -> String?)?,
    private val onWidgetText: (automationId: String, text: String) -> Unit,
    private val onRunRoutine: (wanted: String, chain: List<String>) -> Unit,
    private val decrypt: (String) -> String?
) {
    private val scriptActions = ScriptActions(context)

    // The library allows one sandbox per process, so creating it must be serialized
    private val sandboxMutex = Mutex()
    private var jsSandbox: JavaScriptSandbox? = null

    /** Runs an automation's script with its settings and permissions. [chain] is as in [routineToRun]. */
    suspend fun run(automation: Automation, contextJson: JSONObject, chain: List<String>): List<JsBridge.OutputLine> {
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
            chain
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
        chain: List<String> = emptyList()
    ): List<JsBridge.OutputLine> {
        val ctx = contextJson ?: JSONObject()
            .put("event", EVENT_MANUAL)
            .put("data", JSONObject())
            .put("settings", JSONObject())
            .put("appForeground", isAppForeground())
        val contextPrefix = "var context = $ctx;\n"

        return try {
            val (sandbox, isolate) = openIsolate()
            isolate.use {
                val byUser = ctx.optString("event") in SEEN_EVENTS
                val endsAt = SystemClock.elapsedRealtime() + TIMEOUT_MS
                val phone = AndroidPhone(
                    context, scope, scriptActions, onToast?.let { show -> { msg -> show(msg, byUser) } },
                    onNotify, onAlarm,
                    // The Playground has no widget
                    onWidgetText = if (storageOwner == StorageStore.EDITOR) null
                        else { text -> onWidgetText(storageOwner, text) },
                    onRunRoutine = { wanted -> onRunRoutine(wanted, chain) },
                    onAsk = onAsk?.let { ask ->
                        { question, text, buttons ->
                            ask(question, text, buttons, endsAt - SystemClock.elapsedRealtime() - NO_ANSWER_MS)
                        }
                    },
                    onAskText = onAskText?.let { ask ->
                        { question, text ->
                            ask(question, text, endsAt - SystemClock.elapsedRealtime() - NO_ANSWER_MS)
                        }
                    },
                    logRoutine = if (storageOwner == StorageStore.EDITOR) PLAYGROUND else storageOwner
                )
                val bridge = JsBridge(scope, phone, StorageStore(context, storageOwner), permissions)

                try {
                    if (!sandbox.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_MESSAGE_PORTS)) {
                        return@use errorLines("MessagePort not supported on this device")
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

                    // Calls the script didn't await still finish, as part of the run and within its time
                    val timedOut = withTimeoutOrNull(TIMEOUT_MS) {
                        bridge.awaitDone()
                        if (failure == null) bridge.awaitCalls()
                    } == null
                    evalJob.cancel()
                    bridge.cancelCalls()
                    port.close()

                    // Withdraws a question that is still open
                    bridge.forceComplete()

                    if (timedOut) return@use errorLines("Script timed out after 5 minutes")

                    failure?.let { bridge.appendError(failureText(it, userCode, actions)) }
                    val lines = bridge.getLines()
                    lines.ifEmpty { listOf(JsBridge.OutputLine(NO_OUTPUT, false)) }
                } finally {
                    bridge.cancelCalls()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorLines(e.message ?: "Unknown error")
        }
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
        check(JavaScriptSandbox.isSupported()) { "JavaScript sandbox not supported on this device" }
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

    private fun errorLines(msg: String) = listOf(JsBridge.OutputLine(msg, true))

    companion object {
        /** The longest a script may run. */
        const val TIMEOUT_MS = 5 * 60_000L
        private const val SYNTAX_TIMEOUT_MS = 5_000L
        /** Far more than a script needs, such as for the largest response fetch() accepts. */
        private const val MAX_HEAP_MB = 128
        private const val NO_ANSWER_MS = 20_000L  // left for a script to carry on without an answer

        val PREAMBLE_PREFIX = """
(async () => {
    const __port = await android.getNamedPort("bridge");
    const __pending = {};
    let __nextId = 0;

    __port.onmessage = (event) => {
        const msg = JSON.parse(event.data);
        const resolve = __pending[msg.id];
        if (resolve) { resolve(msg.result); delete __pending[msg.id]; }
    };

    function __call(method, args) {
        return new Promise((resolve) => {
            const id = __nextId++;
            __pending[id] = resolve;
            __port.postMessage(JSON.stringify({ id, method, args }));
        });
    }

    async function fetch(url, opts)  { return __call('fetch', { url, opts: opts || {} }); }
    async function getDeviceInfo()   { return __call('getDeviceInfo', {}); }
    async function sleep(ms)         { return __call('sleep', { ms }); }
    async function speak(text)       { return __call('speak', { text: String(text) }); }
    async function setWallpaper(url, screen = 'both') { return __call('setWallpaper', { url: String(url), screen: String(screen) }); }
    async function ask(question, buttons = ['Yes', 'No'], text = '') {
        const r = await __call('ask', { question: String(question), buttons: [].concat(buttons).map(String), text: String(text) });
        return r.answer ?? null;
    }
    async function askText(question, text = '') {
        const r = await __call('askText', { question: String(question), text: String(text) });
        return r.answer ?? null;
    }

    async function getNowPlaying() {
        const r = await __call('getNowPlaying', {});
        return r.nowPlaying ?? null;
    }

    function __send(method, args) { __port.postMessage(JSON.stringify({ id: -1, method, args })); }
    function toast(msg)           { __send('toast', { msg: String(msg) }); }
    function vibrate(ms)          { __send('vibrate', { ms: ms || 300 }); }
    function notify(title, body)  { __send('notify', { title: String(title), body: String(body) }); }
    function alarm(title = 'Alarm', body = '') { __send('alarm', { title: String(title), body: String(body) }); }
    function mediaControl(action) { __send('mediaControl', { action: String(action) }); }
    function setVolume(percent, stream = 'media') { __send('setVolume', { percent: Number(percent), stream: String(stream) }); }
    function setSoundMode(mode)   { __send('setSoundMode', { mode: String(mode) }); }
    function setDoNotDisturb(on = true) { __send('setDoNotDisturb', { on: Boolean(on) }); }
    function torch(on = true)     { __send('torch', { on: Boolean(on) }); }
    function setBrightness(value) { __send('setBrightness', { value: value === 'auto' ? 'auto' : Number(value) }); }
    function setScreenTimeout(seconds) { __send('setScreenTimeout', { seconds: Number(seconds) }); }
    function copyText(text)       { __send('copyText', { text: String(text) }); }
    function openUrl(url)         { __send('openUrl', { url: String(url) }); }
    function runRoutine(routine)  { __send('runRoutine', { routine: String(routine) }); }
    function openApp(app)         { __send('openApp', { app: String(app) }); }
    function showOnWidget(text = '') { __send('showOnWidget', { text: String(text) }); }
    const storage = {
        get: async (key) => { const r = await __call('storageGet', { key }); return r.value !== undefined ? r.value : null; },
        set: async (key, value) => __call('storageSet', { key, value: String(value) })
    };

    try {
        await (async () => {
""".trimIndent() + "\n"

        val PREAMBLE_SUFFIX = """
        })();
    } catch (e) {
        console.error(e.message || String(e));
    } finally {
        __port.postMessage(JSON.stringify({ id: -1, method: '__done', args: {} }));
    }
})();""".trimIndent()
    }
}
