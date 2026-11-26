package com.gowthamg.automaton

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.nfc.NfcAdapter
import android.os.Bundle

/**
 * Android opens this when a tag is tapped, and it passes the tag on to the service without showing
 * anything. Other apps can open it too, so it only runs automations for a tag the user scanned into
 * Automaton, whose ID other apps don't know. That is why there is no trigger for any tag.
 */
class NfcActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.getByteArrayExtra(NfcAdapter.EXTRA_ID)?.takeIf { it.isNotEmpty() }?.let {
            startForegroundService(AutomationService.tagIntent(this, tagId(it)))
        }
        finish()
    }

    companion object {
        /** Takes tags only while an automation can use one. */
        fun offer(context: Context, offered: Boolean) =
            context.packageManager.offerComponent(ComponentName(context, NfcActivity::class.java), offered)
    }
}

/** How a tag's ID is stored, such as "04A1B2C3". */
fun tagId(bytes: ByteArray): String = bytes.joinToString("") { "%02X".format(it) }

/** Many bank cards, passports and phones make up a new ID for each tap. The standard gives those 4 bytes, starting with 08. */
fun isRandomTagId(id: String): Boolean = id.length == 8 && id.startsWith("08")
