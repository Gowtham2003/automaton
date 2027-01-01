package com.gowthamg.automaton.model

/** How a tag's ID is stored, such as "04A1B2C3". */
fun tagId(bytes: ByteArray): String = bytes.joinToString("") { "%02X".format(it) }

/** Many bank cards, passports and phones make up a new ID for each tap. The standard gives those 4 bytes, starting with 08. */
fun isRandomTagId(id: String): Boolean = id.length == 8 && id.startsWith("08")
