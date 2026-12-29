package com.gowthamg.automaton

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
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

/** Asks the user something for a script, in a notification with a button for each answer. Main thread only. */
class Questions(private val context: Context) {

    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val open = mutableMapOf<Int, CompletableDeferred<String?>>()

    /**
     * Returns the button that was tapped, or null if the question was dismissed or not answered in
     * [maxMs]. Removes the notification if it is cancelled.
     */
    suspend fun ask(question: String, text: String, buttons: List<String>, maxMs: Long): String? {
        check(canShowNotification()) { "ask() needs notifications, which are turned off for Automaton" }
        if (maxMs <= 0) return null
        val id = AutomationService.nextNotificationId()
        val answer = CompletableDeferred<String?>()
        open[id] = answer
        try {
            notifications.notify(id, notification(id, question, text, buttons, maxMs))
            return withTimeoutOrNull(maxMs) { answer.await() }
        } finally {
            open.remove(id)
            notifications.cancel(id)
        }
    }

    /** Handles a tap on a button. Returns whether the script was still waiting for it. */
    fun answer(intent: Intent): Boolean {
        val id = intent.getIntExtra(EXTRA_ID, -1)
        val answer = open[id]
        // Left over from before Android stopped Automaton
        if (answer == null) notifications.cancel(id)
        else answer.complete(intent.getStringExtra(EXTRA_ANSWER))
        return answer != null
    }

    private fun canShowNotification() = notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE

    private fun notification(id: Int, question: String, text: String, buttons: List<String>, maxMs: Long) =
        Notification.Builder(context, CHANNEL_ID)
            .setContentTitle(question)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.brand_green))
            .setDeleteIntent(answerIntent(id, 0, null))
            // In case Android stops Automaton before the script ends
            .setTimeoutAfter(maxMs)
            .apply {
                buttons.forEachIndexed { index, label ->
                    val action = Notification.Action.Builder(null, label, answerIntent(id, index + 1, label))
                    // Otherwise anyone holding the locked phone could answer. Android 10 and 11 can't ask for this.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) action.setAuthenticationRequired(true)
                    addAction(action.build())
                }
            }
            .build()

    /** Extras don't tell pending intents apart, so each [slot] of a notification has its own request code. */
    private fun answerIntent(id: Int, slot: Int, answer: String?): PendingIntent = PendingIntent.getForegroundService(
        context, id * (MAX_BUTTONS + 1) + slot,
        Intent(context, AutomationService::class.java)
            .setAction(AutomationService.ACTION_ANSWER)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_ANSWER, answer),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        const val CHANNEL_ID = "questions"
        const val EXTRA_ANSWER = "answer"
        private const val EXTRA_ID = "question_id"
    }
}
