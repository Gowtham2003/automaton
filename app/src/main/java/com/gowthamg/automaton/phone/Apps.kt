package com.gowthamg.automaton.phone

import android.content.Context
import android.content.pm.PackageManager

/** The name of an app, or null if it isn't installed or Android hides it from Automaton. */
fun Context.appLabel(packageName: String): String? = try {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
} catch (_: PackageManager.NameNotFoundException) {
    null
}
