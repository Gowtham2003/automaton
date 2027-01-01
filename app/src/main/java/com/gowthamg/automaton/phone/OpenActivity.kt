package com.gowthamg.automaton.phone

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import kotlinx.coroutines.CompletableDeferred

/** Shows nothing; opens the target of [request]. See [AndroidOpener.openUrl]. Main thread only. */
class OpenActivity : Activity() {

    class Request(val target: Intent) {
        val started = CompletableDeferred<Unit>()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        request?.let {
            request = null
            it.started.complete(Unit)
            try {
                startActivity(it.target)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "No app can open this", Toast.LENGTH_SHORT).show()
            } catch (_: SecurityException) {
                Toast.makeText(this, "That app doesn't allow being opened", Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }

    companion object {
        /** Kept here rather than in the intent, so that nothing else can choose the target. */
        var request: Request? = null
    }
}
