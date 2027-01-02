package com.gowthamg.automaton.phone

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.gowthamg.automaton.AutomationService
import com.gowthamg.automaton.R
import com.gowthamg.automaton.model.linkScheme
import com.gowthamg.automaton.script.OpenPhone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** One for all runs, each through [forRun], which take turns to open something. Main thread only. */
class AndroidOpener(private val context: Context) {

    private val openMutex = Mutex()

    /** What one run opens with. While [onlyByTap] says so, it is only offered in a notification. */
    fun forRun(onlyByTap: () -> Boolean): OpenPhone = object : OpenPhone {
        override fun openUrl(url: String, scope: CoroutineScope) = openUrl(url, scope, onlyByTap)
        override fun openApp(app: String, scope: CoroutineScope) = openApp(app, scope, onlyByTap)
    }

    /** Opens it the way a browser opens a link, so only what apps offer to websites. */
    private fun openUrl(url: String, scope: CoroutineScope, onlyByTap: () -> Boolean) {
        val scheme = linkScheme(url)
        val uri = Uri.parse(url.trim()).normalizeScheme()
        val name = if (scheme == "http" || scheme == "https") uri.host ?: url else url
        open(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE), name, scope, onlyByTap)
    }

    /** [app] is a package name, or the name shown under the app's icon. */
    private fun openApp(app: String, scope: CoroutineScope, onlyByTap: () -> Boolean) {
        val packages = context.packageManager
        val intent = packages.getLaunchIntentForPackage(app) ?: packages
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .firstOrNull { it.loadLabel(packages).toString().equals(app.trim(), ignoreCase = true) }
            ?.let { packages.getLaunchIntentForPackage(it.activityInfo.packageName) }
        requireNotNull(intent) { "There is no app called \"$app\"" }
        open(intent, intent.component?.packageName?.let { context.appLabel(it) } ?: app, scope, onlyByTap)
    }

    /**
     * Android silently ignores activities started in the background, except shortly after the user
     * did something or if they let Automaton display over other apps. [OpenActivity] tells whether it was allowed; if not, show a notification to tap.
     * Cancelling [scope] gives up on it.
     */
    private fun open(target: Intent, name: String, scope: CoroutineScope, onlyByTap: () -> Boolean) {
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        scope.launch {
            openMutex.withLock {
                if (onlyByTap()) return@withLock offerToOpen(target, name)
                val request = OpenActivity.Request(target)
                OpenActivity.request = request
                val wasAllowed = try {
                    context.startActivity(
                        Intent(context, OpenActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    )
                    withTimeoutOrNull(OPEN_WAIT_MS) { request.started.await() } != null
                } finally {
                    // If it starts later after all, it must not open the target
                    OpenActivity.request = null
                }
                if (!wasAllowed) offerToOpen(target, name)
            }
        }
    }

    private fun offerToOpen(target: Intent, name: String) {
        val id = AutomationService.nextNotificationId()
        val notification = Notification.Builder(context, AutomationService.ALERTS_CHANNEL_ID)
            .setContentTitle("Open $name")
            .setContentText("Tap to open it")
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.brand_green))
            .setContentIntent(PendingIntent.getActivity(context, id, target, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, notification)
    }

    private companion object {
        const val OPEN_WAIT_MS = 1_500L
    }
}
