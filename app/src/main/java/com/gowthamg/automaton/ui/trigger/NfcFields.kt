package com.gowthamg.automaton.ui.trigger

import android.content.Intent
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.isRandomTagId
import com.gowthamg.automaton.model.tagId
import com.gowthamg.automaton.ui.common.SecondaryText

/** [showProblem] once the user tried to save without a tag. */
@Composable
internal fun NfcFields(trigger: Trigger.Nfc, showProblem: Boolean, onChange: (Trigger.Nfc) -> Unit) {
    val context = LocalContext.current
    val adapter = remember { NfcAdapter.getDefaultAdapter(context) }
    if (adapter == null) {
        SecondaryText("This phone doesn't have NFC, so choose another trigger.")
        return
    }
    var isOn by remember { mutableStateOf(adapter.isEnabled) }
    // It may have been turned on in Settings
    LifecycleResumeEffect(adapter) {
        isOn = adapter.isEnabled
        onPauseOrDispose {}
    }
    var isScanning by remember { mutableStateOf(false) }
    var hasContent by remember { mutableStateOf(false) }

    if (!isOn) {
        SecondaryText("NFC is turned off.")
        OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }) { Text("Turn on NFC") }
    } else {
        OutlinedButton(onClick = { isScanning = true }) {
            Text(if (trigger.tagId.isEmpty()) "Scan a tag" else "Scan another tag")
        }
    }
    if (trigger.tagId.isEmpty()) {
        if (showProblem) {
            Text(
                "Scan a tag first",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
        SecondaryText("Use an NFC sticker, or a card you carry, such as one for travel or the office.")
    } else {
        OutlinedTextField(
            value = trigger.name,
            onValueChange = { onChange(trigger.copy(name = it)) },
            label = { Text("Tag name") },
            placeholder = { Text("Desk") },
            supportingText = { Text("Scanned: ${trigger.tagId}") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        SecondaryText(
            if (hasContent) "Something is already saved on this tag, such as a link, so a tap may open another app instead of Automaton."
            else "Tap it with the phone unlocked. Android doesn't read tags while the phone is locked."
        )
    }

    if (isScanning) {
        ScanDialog(
            adapter = adapter,
            onScanned = { id, content ->
                isScanning = false
                hasContent = content
                onChange(trigger.copy(tagId = id))
            },
            onDismiss = { isScanning = false }
        )
    }
}

/** While this is open, Android hands every tag to it instead of to other apps. */
@Composable
private fun ScanDialog(adapter: NfcAdapter, onScanned: (id: String, hasContent: Boolean) -> Unit, onDismiss: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val currentOnScanned by rememberUpdatedState(onScanned)
    var isRandom by remember { mutableStateOf(false) }

    DisposableEffect(adapter) {
        // Not called on the main thread
        val onTag = NfcAdapter.ReaderCallback { tag ->
            val id = tagId(tag.id)
            val hasContent = tag.hasContent()
            val random = isRandomTagId(id)
            // Otherwise Android would open it again as soon as the dialog closes
            if (!random) adapter.ignore(tag, TAG_GONE_MS, null, null)
            activity.runOnUiThread { if (random) isRandom = true else currentOnScanned(id, hasContent) }
        }
        val kinds = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V
        adapter.enableReaderMode(activity, onTag, kinds, Bundle.EMPTY)
        onDispose { adapter.disableReaderMode(activity) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Scan a tag") },
        text = {
            Text(
                if (isRandom) "That one can't be used: it gives a different number each time, as many bank cards and phones do. Try another."
                else "Hold the tag against the back of your phone."
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun Tag.hasContent(): Boolean =
    Ndef.get(this)?.cachedNdefMessage?.records.orEmpty().any { it.tnf != NdefRecord.TNF_EMPTY }

/** How long a tag has to be out of reach before Android reads it again. */
private const val TAG_GONE_MS = 1_000
