package com.notepad.app.core

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

private val HtmlTokenRegex = Regex("""<[^>]+>""")
private val HtmlClosingTagRegex = Regex("""^</\s*[A-Za-z][A-Za-z0-9:-]*""")
private val HtmlVoidElements = setOf(
    "area",
    "base",
    "br",
    "col",
    "embed",
    "hr",
    "img",
    "input",
    "link",
    "meta",
    "param",
    "source",
    "track",
    "wbr",
)

enum class HtmlEditCommand {
    InsertLineBreak,
    Indent,
    Unindent,
}

fun applyHtmlEditCommand(
    value: TextFieldValue,
    command: HtmlEditCommand,
    tabSize: Int = 4,
): TextFieldValue? {
    if (value.composition != null) {
        return null
    }

    val indentUnit = " ".repeat(tabSize.coerceIn(2, 8))

    return when (command) {
        HtmlEditCommand.InsertLineBreak -> insertHtmlLineBreak(value, indentUnit)
        HtmlEditCommand.Indent -> indentHtmlSelection(value, indentUnit)
        HtmlEditCommand.Unindent -> unindentHtmlSelection(value, indentUnit)
    }
}

private fun insertHtmlLineBreak(
    value: TextFieldValue,
    indentUnit: String,
): TextFieldValue {
    val selectionStart = value.selection.min
    val selectionEnd = value.selection.max
    val textWithoutSelection = buildString(value.text.length - (selectionEnd - selectionStart)) {
        append(value.text, 0, selectionStart)
        append(value.text, selectionEnd, value.text.length)
    }

    val beforeCaret = textWithoutSelection.substring(0, selectionStart)
    val afterCaret = textWithoutSelection.substring(selectionStart)
    val currentLinePrefix = beforeCaret.substring(beforeCaret.lastIndexOf('\n') + 1)
    val currentLineSuffix = afterCaret.substringBefore('\n', afterCaret)
    val nestingDepth = htmlNestingDepth(beforeCaret)
    val closesImmediately = startsWithClosingTag(currentLineSuffix.trimStart())
    val splitInlineClosingTag = currentLinePrefix.trim().isNotEmpty() && closesImmediately

    val insertion = if (splitInlineClosingTag) {
        val currentIndent = indentForDepth(nestingDepth, indentUnit)
        val closingIndent = indentForDepth((nestingDepth - 1).coerceAtLeast(0), indentUnit)
        "\n$currentIndent\n$closingIndent"
    } else {
        "\n${indentForDepth(nestingDepth, indentUnit)}"
    }

    return replaceSelection(
        value = value,
        replacement = insertion,
        cursorOffset = 1 + indentForDepth(nestingDepth, indentUnit).length,
    )
}

private fun indentHtmlSelection(
    value: TextFieldValue,
    indentUnit: String,
): TextFieldValue {
    return if (value.selection.collapsed) {
        replaceSelection(
            value = value,
            replacement = indentUnit,
            cursorOffset = indentUnit.length,
        )
    } else {
        transformSelectedLines(value, shift = false, indentUnit = indentUnit)
    }
}

private fun unindentHtmlSelection(
    value: TextFieldValue,
    indentUnit: String,
): TextFieldValue {
    return transformSelectedLines(value, shift = true, indentUnit = indentUnit)
}

private fun transformSelectedLines(
    value: TextFieldValue,
    shift: Boolean,
    indentUnit: String,
): TextFieldValue {
    val text = value.text
    val lineStarts = logicalLineStartOffsets(text)
    if (lineStarts.isEmpty()) {
        return value
    }

    val selectionStart = value.selection.min
    val selectionEnd = value.selection.max
    val lastRelevantOffset = when {
        selectionStart == selectionEnd -> selectionEnd
        selectionEnd > selectionStart && text.getOrNull(selectionEnd - 1) == '\n' -> selectionEnd - 1
        else -> selectionEnd
    }.coerceAtLeast(selectionStart)

    val firstLineIndex = lineIndexForOffset(lineStarts, selectionStart)
    val lastLineIndex = lineIndexForOffset(lineStarts, lastRelevantOffset)

    var updatedText = text
    var updatedStart = selectionStart
    var updatedEnd = selectionEnd
    var cumulativeDelta = 0

    for (lineIndex in firstLineIndex..lastLineIndex) {
        val lineStart = lineStarts[lineIndex] + cumulativeDelta
        val lineEnd = (lineStarts.getOrNull(lineIndex + 1) ?: text.length) + cumulativeDelta
        val lineText = updatedText.substring(lineStart, lineEnd)
        val edit = if (shift) {
            unindentLineEdit(lineText, indentUnit)
        } else {
            LinePrefixEdit(
                removedPrefixLength = 0,
                insertedPrefix = indentUnit,
            )
        }
        if (edit.removedPrefixLength == 0 && edit.insertedPrefix.isEmpty()) {
            continue
        }

        updatedText = updatedText.replaceRange(
            startIndex = lineStart,
            endIndex = lineStart + edit.removedPrefixLength,
            replacement = edit.insertedPrefix,
        )
        updatedStart = transformOffsetThroughPrefixEdit(
            offset = updatedStart,
            editStart = lineStart,
            removedLength = edit.removedPrefixLength,
            insertedLength = edit.insertedPrefix.length,
        )
        updatedEnd = transformOffsetThroughPrefixEdit(
            offset = updatedEnd,
            editStart = lineStart,
            removedLength = edit.removedPrefixLength,
            insertedLength = edit.insertedPrefix.length,
        )
        cumulativeDelta += edit.insertedPrefix.length - edit.removedPrefixLength
    }

    val updatedSelection = if (value.selection.collapsed) {
        TextRange(updatedEnd)
    } else {
        TextRange(updatedStart, updatedEnd)
    }
    return TextFieldValue(
        text = updatedText,
        selection = updatedSelection,
    )
}

private fun replaceSelection(
    value: TextFieldValue,
    replacement: String,
    cursorOffset: Int = replacement.length,
): TextFieldValue {
    val selectionStart = value.selection.min
    val selectionEnd = value.selection.max
    val updatedText = buildString(value.text.length - (selectionEnd - selectionStart) + replacement.length) {
        append(value.text, 0, selectionStart)
        append(replacement)
        append(value.text, selectionEnd, value.text.length)
    }
    return TextFieldValue(
        text = updatedText,
        selection = TextRange(selectionStart + cursorOffset),
    )
}

private fun indentForDepth(
    depth: Int,
    indentUnit: String,
): String = indentUnit.repeat(depth.coerceAtLeast(0))

private fun htmlNestingDepth(text: String): Int {
    var depth = 0
    HtmlTokenRegex.findAll(text).forEach { match ->
        when (classifyHtmlToken(match.value)) {
            HtmlTokenType.Opening -> depth += 1
            HtmlTokenType.Closing -> depth = (depth - 1).coerceAtLeast(0)
            HtmlTokenType.Ignore -> Unit
        }
    }
    return depth
}

private fun classifyHtmlToken(token: String): HtmlTokenType {
    val trimmed = token.trim()
    if (!trimmed.startsWith("<")) {
        return HtmlTokenType.Ignore
    }
    if (trimmed.startsWith("<!--") || trimmed.startsWith("<!") || trimmed.startsWith("<?")) {
        return HtmlTokenType.Ignore
    }
    if (trimmed.startsWith("</")) {
        return HtmlTokenType.Closing
    }

    val tagName = trimmed
        .removePrefix("<")
        .trimStart()
        .takeWhile { it.isLetterOrDigit() || it == ':' || it == '-' }
        .lowercase()
    if (tagName.isBlank()) {
        return HtmlTokenType.Ignore
    }
    if (trimmed.endsWith("/>") || tagName in HtmlVoidElements) {
        return HtmlTokenType.Ignore
    }
    return HtmlTokenType.Opening
}

private fun startsWithClosingTag(text: String): Boolean {
    return HtmlClosingTagRegex.find(text)?.range?.first == 0
}

private fun lineIndexForOffset(
    lineStarts: List<Int>,
    offset: Int,
): Int {
    val clampedOffset = offset.coerceAtLeast(0)
    var result = 0
    for (index in lineStarts.indices) {
        if (lineStarts[index] > clampedOffset) {
            break
        }
        result = index
    }
    return result
}

private fun unindentLineEdit(
    lineText: String,
    indentUnit: String,
): LinePrefixEdit {
    return when {
        lineText.startsWith("\t") -> LinePrefixEdit(removedPrefixLength = 1, insertedPrefix = "")
        lineText.startsWith(indentUnit) -> LinePrefixEdit(
            removedPrefixLength = indentUnit.length,
            insertedPrefix = "",
        )

        else -> {
            val leadingSpaces = lineText.takeWhile { it == ' ' }.length
            LinePrefixEdit(
                removedPrefixLength = leadingSpaces.coerceAtMost(indentUnit.length),
                insertedPrefix = "",
            )
        }
    }
}

private fun transformOffsetThroughPrefixEdit(
    offset: Int,
    editStart: Int,
    removedLength: Int,
    insertedLength: Int,
): Int {
    val editEnd = editStart + removedLength
    return when {
        offset < editStart -> offset
        offset <= editEnd -> editStart + insertedLength
        else -> offset + insertedLength - removedLength
    }
}

private data class LinePrefixEdit(
    val removedPrefixLength: Int,
    val insertedPrefix: String,
)

private enum class HtmlTokenType {
    Opening,
    Closing,
    Ignore,
}
