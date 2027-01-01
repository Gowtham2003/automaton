package com.gowthamg.automaton.model

/** The first [max] characters, or one less: cutting between the two halves of an emoji would leave a broken one. */
fun String.cutTo(max: Int): String {
    if (length <= max) return this
    return take(if (this[max - 1].isHighSurrogate()) max - 1 else max)
}
