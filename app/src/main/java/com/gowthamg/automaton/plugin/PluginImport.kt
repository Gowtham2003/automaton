package com.gowthamg.automaton.plugin

import android.content.Context
import android.net.Uri
import com.gowthamg.automaton.model.Permissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Reads a package from outside the app and keeps a copy while the user decides whether to install
 * it, so that the page survives the app being restarted. Throws [InvalidPackageException].
 */
object PluginImport {
    private const val TIMEOUT_MS = 15_000

    suspend fun fromFile(context: Context, uri: Uri, linker: Linker) = withContext(Dispatchers.IO) {
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("the file is not available")
            input.use { keep(context, it, linker) }
        } catch (e: IOException) {
            throw InvalidPackageException("The file couldn't be read: ${e.message}")
        } catch (e: SecurityException) {
            throw InvalidPackageException("The file couldn't be read: ${e.message}")
        }
    }

    /** What the user typed or pasted, with https:// if it has no scheme. */
    internal fun fullLink(typed: String): String =
        typed.trim().let { if ("://" in it) it else "https://$it" }

    suspend fun fromLink(context: Context, typed: String, linker: Linker) = withContext(Dispatchers.IO) {
        val address = fullLink(typed)
        if (!address.startsWith("https://", ignoreCase = true)) {
            throw InvalidPackageException("The link must start with https://")
        }
        if (Permissions.hostOf(address) == null) throw InvalidPackageException("That isn't a valid link.")
        try {
            // Follows redirects, but never from https to http
            val connection = URL(address).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                val status = connection.responseCode
                if (status != HttpURLConnection.HTTP_OK) {
                    throw InvalidPackageException("The link didn't lead to a file: the server answered $status")
                }
                connection.inputStream.use { keep(context, it, linker) }
            } finally {
                connection.disconnect()
            }
        } catch (e: IOException) {
            throw InvalidPackageException("The file couldn't be downloaded. Check the link and your internet connection.")
        }
    }

    /** The package last read, or null if its copy is gone. */
    suspend fun pending(context: Context, linker: Linker): AutomatonPackage? = withContext(Dispatchers.IO) {
        try {
            file(context).inputStream().use { AutomatonPackage.read(it) }.linked(linker)
        } catch (_: IOException) {
            null
        } catch (_: InvalidPackageException) {
            null
        }
    }

    private suspend fun keep(context: Context, input: InputStream, linker: Linker) {
        val bytes = AutomatonPackage.readLimited(input)
        AutomatonPackage.read(bytes.inputStream()).linked(linker)  // throws if it can't be installed
        file(context).writeBytes(bytes)
    }

    private fun file(context: Context) = File(context.cacheDir, "import.automaton")
}
