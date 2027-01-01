package com.gowthamg.automaton.script

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

// Behind atm.base64 and atm.crypto: the sandbox is bare JavaScript, so scripts can't compute these themselves

/** [urlSafe] uses "-" and "_", without padding. */
internal fun base64Encode(bytes: ByteArray, urlSafe: Boolean): String =
    (if (urlSafe) Base64.getUrlEncoder().withoutPadding() else Base64.getEncoder()).encodeToString(bytes)

/** Takes both alphabets, with or without padding, also split into lines. [name] is the argument's. */
internal fun base64Bytes(data: String, name: String): ByteArray {
    val plain = data.filterNot { it.isWhitespace() }.replace('-', '+').replace('_', '/')
    return runCatching { Base64.getDecoder().decode(plain) }.getOrNull()
        ?: throw IllegalArgumentException("\"$name\" isn't valid Base64")
}

internal fun base64Decode(data: String): String = try {
    Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(base64Bytes(data, "data"))).toString()
} catch (e: CharacterCodingException) {
    throw IllegalArgumentException("\"data\" isn't UTF-8 text")
}

/** By the names scripts use: the platform's for the digest, and for the signature. MD5 never signs. */
private class Algorithm(val digest: String, val mac: String?)

private val ALGORITHMS = mapOf(
    "sha256" to Algorithm("SHA-256", "HmacSHA256"),
    "sha1" to Algorithm("SHA-1", "HmacSHA1"),
    "sha512" to Algorithm("SHA-512", "HmacSHA512"),
    // Only for older services that still ask for it
    "md5" to Algorithm("MD5", null)
)

internal fun encoded(bytes: ByteArray, encoding: String): String = when (encoding) {
    "hex" -> bytes.joinToString("") { "%02x".format(it) }
    "base64" -> base64Encode(bytes, urlSafe = false)
    "base64url" -> base64Encode(bytes, urlSafe = true)
    else -> throw IllegalArgumentException("\"encoding\" must be \"hex\", \"base64\" or \"base64url\"")
}

internal fun hashOf(text: String, algorithm: String, encoding: String): String {
    val name = requireNotNull(ALGORITHMS[algorithm]?.digest) {
        "\"algorithm\" must be \"sha256\", \"sha1\", \"sha512\" or \"md5\""
    }
    return encoded(MessageDigest.getInstance(name).digest(text.toByteArray()), encoding)
}

internal fun hmacOf(message: String, key: String, keyEncoding: String, algorithm: String, encoding: String): String {
    val name = requireNotNull(ALGORITHMS[algorithm]?.mac) { "\"algorithm\" must be \"sha256\", \"sha1\" or \"sha512\"" }
    val bytes = when (keyEncoding) {
        "text" -> key.toByteArray()
        "hex" -> hexBytes(key)
        "base64" -> base64Bytes(key, "key")
        else -> throw IllegalArgumentException("\"keyEncoding\" must be \"text\", \"hex\" or \"base64\"")
    }
    // The platform's own message doesn't say which argument is empty
    require(bytes.isNotEmpty()) { "\"key\" can't be empty" }
    val mac = Mac.getInstance(name).apply { init(SecretKeySpec(bytes, name)) }
    return encoded(mac.doFinal(message.toByteArray()), encoding)
}

private fun hexBytes(key: String): ByteArray {
    require(key.length % 2 == 0 && key.all { Character.digit(it, 16) >= 0 }) { "\"key\" isn't valid hex" }
    return ByteArray(key.length / 2) { key.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

private const val MAX_RANDOM = 1024L

private val random = SecureRandom()

internal fun randomBytes(count: Long, encoding: String): String {
    require(count in 1..MAX_RANDOM) { "\"count\" must be from 1 to $MAX_RANDOM" }
    return encoded(ByteArray(count.toInt()).also(random::nextBytes), encoding)
}
