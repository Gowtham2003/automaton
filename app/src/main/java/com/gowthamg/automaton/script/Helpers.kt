package com.gowthamg.automaton.script

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.util.Base64

// What scripts compute with, and can't do themselves: the sandbox is bare JavaScript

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
