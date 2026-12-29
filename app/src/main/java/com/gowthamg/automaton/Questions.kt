package com.gowthamg.automaton

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray

/** Android shows no more than this in a notification. */
private const val MAX_BUTTONS = 3

/** The labels a script passed to `ask`. */
fun questionButtons(labels: JSONArray): List<String> {
    val buttons = List(labels.length()) { labels.optString(it).trim() }
    require(buttons.size in 1..MAX_BUTTONS) { "ask() needs 1 to $MAX_BUTTONS buttons" }
    require(buttons.none { it.isEmpty() }) { "ask() can't have an empty button" }
    return buttons
}

/** Longer than any answer someone types in a notification. */
private const val MAX_REPLY = 1_000

/** A typed reply as the script gets it, or null if nothing was written. */
fun replyText(typed: CharSequence?): String? {
    val text = typed?.toString()?.trim().orEmpty().take(MAX_REPLY)
    // Cutting between the two halves of an emoji would leave a broken character
    return (if (text.lastOrNull()?.isHighSurrogate() == true) text.dropLast(1) else text).ifEmpty { null }
}

/** Asks the user something for a script, in a notification with answer buttons or a reply field. Main thread only. */
class Questions(private val context: Context) {

    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val open = mutableMapOf<Int, CompletableDeferred<String?>>()
    /** Replied to, so their notifications are removed a moment later. */
    private val replied = mutableSetOf<Int>()
    private val handler = Handler(Looper.getMainLooper())

    /**
     * Returns the button that was tapped, or null if the question was dismissed or not answered in
     * [maxMs]. Removes the notification if it is cancelled.
     */
    suspend fun ask(question: String, text: String, buttons: List<String>, maxMs: Long): String? =
        post("ask", maxMs) { id ->
            notification(id, question, text, maxMs, buttons.mapIndexed { index, label ->
                Notification.Action.Builder(null, label, answerIntent(id, index + 1, label))
            })
        }

    /** Like [ask], but returns what the user typed as a reply. */
    suspend fun askText(question: String, text: String, maxMs: Long): String? =
        post("askText", maxMs) { id ->
            val reply = Notification.Action.Builder(null, "Reply", replyIntent(id))
                .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Reply").build())
            notification(id, question, text, maxMs, listOf(reply))
        }

    private suspend fun post(function: String, maxMs: Long, build: (id: Int) -> Notification): String? {
        check(canShowNotification()) { "$function() needs notifications, which are turned off for Automaton" }
        if (maxMs <= 0) return null
        val id = AutomationService.nextNotificationId()
        val answer = CompletableDeferred<String?>()
        open[id] = answer
        try {
            notifications.notify(id, build(id))
            return withTimeoutOrNull(maxMs) { answer.await() }
        } finally {
            open.remove(id)
            if (id !in replied) notifications.cancel(id)
        }
    }

    /** Handles a tap on a button, a reply or a dismissal. Returns whether the script was still waiting for it. */
    fun answer(intent: Intent): Boolean {
        val id = intent.getIntExtra(EXTRA_ID, -1)
        val answer = open[id]
        val reply = typedReply(intent)
        if (reply != null && canShowNotification()) {
            // Android shows a spinner and ignores cancel() until the replied-to notification is posted again,
            // and a cancel() straight after that would drop the new one instead
            replied.add(id)
            notifications.notify(id, replySent())
            handler.postDelayed({ notifications.cancel(id); replied.remove(id) }, REPLIED_MS)
        } else if (answer == null) {
            // Left over from before Android stopped Automaton
            notifications.cancel(id)
        }
        answer?.complete(if (reply != null) replyText(reply) else intent.getStringExtra(EXTRA_ANSWER))
        return answer != null
    }

    /** Whether the intent holds an answer, rather than only saying the question was dismissed. */
    fun isAnswer(intent: Intent) = intent.hasExtra(EXTRA_ANSWER) || typedReply(intent) != null

    private fun typedReply(intent: Intent) = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)

    private fun replySent() = builder()
        .setContentTitle("Reply sent")
        .setOnlyAlertOnce(true)
        .setTimeoutAfter(REPLIED_MS)
        .build()

    private fun builder() = Notification.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(context.getColor(R.color.brand_green))

    private fun canShowNotification() = notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE

    private fun notification(
        id: Int, question: String, text: String, maxMs: Long, actions: List<Notification.Action.Builder>
    ) =
        builder()
            .setContentTitle(question)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setDeleteIntent(answerIntent(id, 0, null))
            // In case Android stops Automaton before the script ends
            .setTimeoutAfter(maxMs)
            .apply {
                actions.forEach { action ->
                    // Otherwise anyone holding the locked phone could answer. Android 10 and 11 can't ask for this.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) action.setAuthenticationRequired(true)
                    addAction(action.build())
                }
            }
            .build()

    /** Extras don't tell pending intents apart, so each [slot] of a notification has its own request code. */
    private fun answerIntent(id: Int, slot: Int, answer: String?): PendingIntent = PendingIntent.getForegroundService(
        context, requestCode(id, slot), intent(id).putExtra(EXTRA_ANSWER, answer),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Mutable, because Android adds the reply to it. It names the service, so nothing else can receive it. */
    private fun replyIntent(id: Int): PendingIntent = PendingIntent.getForegroundService(
        context, requestCode(id, 1), intent(id),
        PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
    )

    private fun requestCode(id: Int, slot: Int) = id * (MAX_BUTTONS + 1) + slot

    private fun intent(id: Int) = Intent(context, AutomationService::class.java)
        .setAction(AutomationService.ACTION_ANSWER)
        .putExtra(EXTRA_ID, id)

    companion object {
        const val CHANNEL_ID = "questions"
        const val EXTRA_ANSWER = "answer"
        private const val EXTRA_ID = "question_id"
        private const val KEY_REPLY = "reply"
        private const val REPLIED_MS = 1_000L
    }
}
