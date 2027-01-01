package com.gowthamg.automaton

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.gowthamg.automaton.store.AutomationStore
import com.gowthamg.automaton.ui.routines.ShareSheet
import com.gowthamg.automaton.ui.theme.AutomatonTheme
import kotlinx.coroutines.launch

/**
 * Automaton in other apps' share menus. Any app can open this, so it never runs an automation without
 * the user choosing one, even if there is only one.
 */
class ShareActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        val title = (intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)
            ?: intent.getCharSequenceExtra(Intent.EXTRA_TITLE))?.toString().orEmpty()
        when {
            intent.action != Intent.ACTION_SEND || text.isNullOrBlank() ->
                return reject("Only text and links can be shared to Automaton")
            text.length + title.length > MAX_LENGTH -> return reject("That text is too long to share to Automaton")
        }

        enableEdgeToEdge()
        lifecycleScope.launch {
            val automations = AutomationStore(this@ShareActivity).load().filter { it.takesShares }
            setContent {
                AutomatonTheme {
                    ShareSheet(
                        text = text,
                        automations = automations,
                        onChoose = { automation ->
                            startForegroundService(
                                AutomationService.shareIntent(this@ShareActivity, automation.id, text, title)
                            )
                            finish()
                        },
                        onDismiss = ::finish
                    )
                }
            }
        }
    }

    private fun reject(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }

    companion object {
        /** Intents and scripts are passed between processes, which Android limits to about 1 MB. */
        private const val MAX_LENGTH = 100_000

        /** Shows Automaton in share menus only while an automation can use it. */
        fun offer(context: Context, offered: Boolean) =
            context.packageManager.offerComponent(ComponentName(context, ShareActivity::class.java), offered)
    }
}
