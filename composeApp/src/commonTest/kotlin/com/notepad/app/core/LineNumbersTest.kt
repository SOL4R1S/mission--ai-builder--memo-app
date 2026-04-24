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
}
