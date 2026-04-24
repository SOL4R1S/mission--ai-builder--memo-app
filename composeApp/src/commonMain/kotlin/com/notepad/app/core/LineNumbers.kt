package com.notepad.app.core

import androidx.compose.ui.text.TextRange

data class CursorLocation(
    val line: Int,
    val column: Int,
)

fun logicalLineStartOffsets(text: String): List<Int> {
    if (text.isEmpty()) {
        return listOf(0)
    }

    val starts = ArrayList<Int>()
    starts += 0
    text.forEachIndexed { index, char ->
        if (char == '\n') {
            starts += index + 1
        }
    }
    return starts
}

fun logicalLineCount(text: String): Int = logicalLineStartOffsets(text).size

fun cursorLocation(text: String, selection: TextRange): CursorLocation {
    val caret = selection.end.coerceIn(0, text.length)
    val lineStarts = logicalLineStartOffsets(text)
    var lineIndex = 0
    for (index in lineStarts.indices) {
        val nextStart = lineStarts.getOrNull(index + 1) ?: Int.MAX_VALUE
        if (caret in lineStarts[index] until nextStart) {
            lineIndex = index
            break
        }
        if (caret == text.length && index == lineStarts.lastIndex) {
            lineIndex = index
        }
    }
    val column = (caret - lineStarts[lineIndex]) + 1
    return CursorLocation(line = lineIndex + 1, column = column)
}

fun wordCount(text: String): Int = Regex("""\S+""").findAll(text).count()

fun displayNameForPath(path: String): String = path
    .substringAfterLast('/')
    .substringAfterLast('\\')
    .ifBlank { EditorMode.MARKDOWN.defaultFileName() }

fun queryMatches(
    text: String,
    query: String,
    ignoreCase: Boolean = true,
    wholeWord: Boolean = false,
): List<TextRange> {
    if (query.isBlank()) {
        return emptyList()
    }

    val matches = mutableListOf<TextRange>()
    var searchFrom = 0
    while (searchFrom <= text.length - query.length) {
        val matchIndex = text.indexOf(query, startIndex = searchFrom, ignoreCase = ignoreCase)
        if (matchIndex < 0) {
            break
        }
        val matchEnd = matchIndex + query.length
        if (!wholeWord || isWholeWordMatch(text, matchIndex, matchEnd)) {
            matches += TextRange(matchIndex, matchEnd)
        }
        searchFrom = matchEnd.coerceAtLeast(matchIndex + 1)
    }
    return matches
}

private fun isWholeWordMatch(
    text: String,
    start: Int,
    end: Int,
): Boolean {
    val previous = text.getOrNull(start - 1)
    val next = text.getOrNull(end)
    return (previous == null || !previous.isWordCharacter()) &&
        (next == null || !next.isWordCharacter())
}

private fun Char.isWordCharacter(): Boolean = isLetterOrDigit() || this == '_' || this == '-'
