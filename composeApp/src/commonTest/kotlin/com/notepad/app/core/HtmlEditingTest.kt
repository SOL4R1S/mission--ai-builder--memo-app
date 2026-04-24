package com.notepad.app.core

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HtmlEditingTest {
    @Test
    fun enterBetweenInlineOpeningAndClosingTagsCreatesIndentedBlock() {
        val original = textFieldValueWithCursor(
            """
            <div>
                <span>|</span>
            </div>
            """.trimIndent()
        )

        val updated = applyHtmlEditCommand(
            value = original,
            command = HtmlEditCommand.InsertLineBreak,
        )

        assertTextWithCursor(
            expected = """
            <div>
                <span>
                    |
                </span>
            </div>
            """.trimIndent(),
            actual = updated,
        )
    }

    @Test
    fun tabInsertsIndentAtCaret() {
        val original = textFieldValueWithCursor(
            """
            <div>
            |
            </div>
            """.trimIndent()
        )

        val updated = applyHtmlEditCommand(
            value = original,
            command = HtmlEditCommand.Indent,
        )

        assertTextWithCursor(
            expected = """
            <div>
                |
            </div>
            """.trimIndent(),
            actual = updated,
        )
    }

    @Test
    fun shiftTabRemovesIndentFromCurrentLine() {
        val original = textFieldValueWithCursor(
            """
            <div>
                |
            </div>
            """.trimIndent()
        )

        val updated = applyHtmlEditCommand(
            value = original,
            command = HtmlEditCommand.Unindent,
        )

        assertTextWithCursor(
            expected = """
            <div>
            |
            </div>
            """.trimIndent(),
            actual = updated,
        )
    }

    @Test
    fun htmlCommandsDoNotRunDuringImeComposition() {
        val composing = TextFieldValue(
            text = "<div>",
            selection = TextRange(5),
            composition = TextRange(0, 5),
        )

        val updated = applyHtmlEditCommand(
            value = composing,
            command = HtmlEditCommand.InsertLineBreak,
        )

        assertNull(updated)
    }

    @Test
    fun customTabSizeChangesInsertedIndentation() {
        val original = textFieldValueWithCursor(
            """
            <div>
            |
            </div>
            """.trimIndent()
        )

        val updated = applyHtmlEditCommand(
            value = original,
            command = HtmlEditCommand.Indent,
            tabSize = 2,
        )

        assertTextWithCursor(
            expected = """
            <div>
              |
            </div>
            """.trimIndent(),
            actual = updated,
        )
    }
}

private fun textFieldValueWithCursor(markedText: String): TextFieldValue {
    val cursor = markedText.indexOf('|')
    require(cursor >= 0) { "Expected a | cursor marker." }
    val text = markedText.removeRange(cursor, cursor + 1)
    return TextFieldValue(
        text = text,
        selection = TextRange(cursor),
    )
}

private fun assertTextWithCursor(
    expected: String,
    actual: TextFieldValue?,
) {
    requireNotNull(actual)
    val actualWithCursor = buildString(actual.text.length + 1) {
        append(actual.text, 0, actual.selection.end)
        append('|')
        append(actual.text, actual.selection.end, actual.text.length)
    }
    assertEquals(expected, actualWithCursor)
}
