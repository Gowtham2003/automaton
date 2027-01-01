package com.gowthamg.automaton.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.gowthamg.automaton.phone.appLabel

/** The app's name, or its package name if it isn't installed. */
@Composable
internal fun appName(packageName: String): String {
    val context = LocalContext.current
    return remember(packageName) { context.appLabel(packageName) ?: packageName }
}
