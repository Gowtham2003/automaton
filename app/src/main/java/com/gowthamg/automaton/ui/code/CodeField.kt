package com.gowthamg.automaton.ui.code

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest

internal enum class CodeKind { COMMENT, STRING, KEYWORD }

internal class CodePart(val range: IntRange, val kind: CodeKind)

/**
 * One group for each [CodeKind], in the same order. Comments and strings come first, so that nothing inside them
 * counts. The possessive quantifiers keep long strings from using up the stack.
 */
private val CODE_PARTS = Regex(
    """(//[^\n]*+|/\*(?:[^*]|\*(?!/))*+(?:\*/)?)""" +
        """|('(?:[^'\\\n]|\\[\s\S])*+'?|"(?:[^"\\\n]|\\[\s\S])*+"?|`(?:[^`\\]|\\[\s\S])*+`?)""" +
        """|(?<![\w$.])((?:async|await|break|case|catch|class|const|continue|default|delete|do|else|false|finally|for|""" +
        """function|if|in|instanceof|let|new|null|of|return|switch|this|throw|true|try|typeof|undefined|var|while)(?![\w$]))"""
)

/** Good enough for colours: it doesn't know regular expressions or code inside template strings. */
internal fun codeParts(code: String): List<CodePart> = CODE_PARTS.findAll(code).map { match ->
    CodePart(match.range, CodeKind.entries.first { match.groups[it.ordinal + 1] != null })
}.toList()

/** JavaScript with its strings, comments and keywords told apart. */
@Composable
internal fun highlighted(code: String): AnnotatedString {
    val styles = codeStyles()
    return remember(code, styles) { highlighted(code, styles) }
}

private fun highlighted(code: String, styles: Map<CodeKind, SpanStyle>) = buildAnnotatedString {
    append(code)
    codeParts(code).forEach { addStyle(styles.getValue(it.kind), it.range.first, it.range.last + 1) }
}

@Composable
private fun codeStyles(): Map<CodeKind, SpanStyle> {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val string = MaterialTheme.colorScheme.primary
    return remember(quiet, string) {
        mapOf(
            CodeKind.COMMENT to SpanStyle(color = quiet),
            CodeKind.STRING to SpanStyle(color = string),
            CodeKind.KEYWORD to SpanStyle(fontWeight = FontWeight.Bold)
        )
    }
}

/**
 * Edits a script, or an action's code. Long lines wrap, so the numbers show where each one starts.
 * Screen readers call it [label]. Inside a card it needs another [background] to stand out.
 */
@Composable
internal fun CodeField(
    code: String,
    onCodeChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Script",
    background: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    minHeight: Dp = 240.dp
) {
    val style = MaterialTheme.typography.bodyMedium.copy(
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurface
    )
    val styles = codeStyles()
    val highlighting = remember(styles) {
        VisualTransformation { TransformedText(highlighted(it.text, styles), OffsetMapping.Identity) }
    }
    val numberColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    val digits = (code.count { it == '\n' } + 1).toString().length.coerceAtLeast(2)
    val numbersWidth = with(LocalDensity.current) {
        remember(measurer, style, digits, this) { measurer.measure("0".repeat(digits), style).size.width.toDp() }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var field by remember { mutableStateOf(TextFieldValue(code)) }
    // Another example can replace the code
    if (field.text != code) field = TextFieldValue(code)
    var isFocused by remember { mutableStateOf(false) }
    val intoView = remember { BringIntoViewRequester() }
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current

    // A text field only does this inside itself, and this one is as tall as its text
    LaunchedEffect(density) {
        var lastKeyboard = 0
        snapshotFlow { Triple(field.selection.end, layout, keyboard.getBottom(density)) }
            .collectLatest { (cursor, shown, keyboardHeight) ->
                val isClosing = keyboardHeight < lastKeyboard
                lastKeyboard = keyboardHeight
                if (!isFocused || isClosing || shown == null || cursor > shown.layoutInput.text.length) return@collectLatest
                intoView.bringIntoView(shown.getCursorRect(cursor).inflate(with(density) { 16.dp.toPx() }))
            }
    }

    // Code reads from left to right in every language
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BasicTextField(
            value = field,
            onValueChange = {
                val isChanged = it.text != field.text
                field = it
                if (isChanged) onCodeChange(it.text)
            },
            textStyle = style,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            visualTransformation = highlighting,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false),
            onTextLayout = { layout = it },
            modifier = modifier
                .onFocusChanged { isFocused = it.isFocused }
                .fillMaxWidth()
                .background(background, RoundedCornerShape(20.dp))
                .heightIn(min = minHeight)
                .padding(start = 12.dp + numbersWidth + 12.dp, end = 12.dp, top = 16.dp, bottom = 16.dp)
                .bringIntoViewRequester(intoView)
                .semantics { contentDescription = label }
                .drawBehind {
                    val shown = layout ?: return@drawBehind
                    var start = 0
                    shown.layoutInput.text.text.lineSequence().forEachIndexed { i, line ->
                        val number = measurer.measure((i + 1).toString(), style)
                        val top = shown.getLineTop(shown.getLineForOffset(start))
                        drawText(number, numberColor, Offset(-12.dp.toPx() - number.size.width, top))
                        start += line.length + 1
                    }
                }
        )
    }
}
