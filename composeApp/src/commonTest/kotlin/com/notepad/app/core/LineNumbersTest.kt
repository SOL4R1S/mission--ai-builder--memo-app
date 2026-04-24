package com.notepad.app.core

import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals

class LineNumbersTest {
    @Test
    fun blankDocumentHasSingleLogicalLine() {
        assertEquals(listOf(0), logicalLineStartOffsets(""))
        assertEquals(1, logicalLineCount(""))
        assertEquals(CursorLocation(line = 1, column = 1), cursorLocation("", TextRange.Zero))
    }

    @Test
    fun logicalLineOffsetsFollowNewlines() {
        val text = "one\ntwo\n\nfour"
        assertEquals(listOf(0, 4, 8, 9), logicalLineStartOffsets(text))
        assertEquals(4, logicalLineCount(text))
    }

    @Test
    fun cursorLocationTracksLineAndColumn() {
        val text = "ab\ncde"
        assertEquals(CursorLocation(line = 1, column = 3), cursorLocation(text, TextRange(2)))
        assertEquals(CursorLocation(line = 2, column = 2), cursorLocation(text, TextRange(4)))
    }

    @Test
    fun queryMatchesSupportsCaseSensitivity() {
        val text = "Note note NOTE"

        assertEquals(
            listOf(TextRange(0, 4), TextRange(5, 9), TextRange(10, 14)),
            queryMatches(text, "note"),
        )
        assertEquals(
            listOf(TextRange(5, 9)),
            queryMatches(text, "note", ignoreCase = false),
        )
    }

    @Test
    fun queryMatchesSupportsWholeWord() {
        val text = "note notebook note-taking note"

        assertEquals(
            listOf(TextRange(0, 4), TextRange(5, 9), TextRange(14, 18), TextRange(26, 30)),
            queryMatches(text, "note"),
        )
        assertEquals(
            listOf(TextRange(0, 4), TextRange(26, 30)),
            queryMatches(text, "note", wholeWord = true),
        )
    }
}
