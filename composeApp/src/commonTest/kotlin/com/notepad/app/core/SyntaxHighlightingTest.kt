package com.notepad.app.core

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SyntaxHighlightingTest {
    private val palette = defaultSyntaxHighlightPalette(
        default = SpanStyle(color = Color.Black),
        accentColor = Color(0xFF3366CC),
        stringColor = Color(0xFF2E7D32),
        numberColor = Color(0xFFAD1457),
        commentColor = Color(0xFF757575),
        tagColor = Color(0xFF6A1B9A),
        attributeColor = Color(0xFF00838F),
    )

    @Test
    fun fileExtensionsMapToSupportedSyntaxModes() {
        assertEquals(SyntaxLanguage.MARKDOWN, syntaxLanguageFor("/notes/today.md", EditorMode.MARKDOWN))
        assertEquals(SyntaxLanguage.HTML, syntaxLanguageFor("/notes/page.html", EditorMode.HTML))
        assertEquals(SyntaxLanguage.JSON, syntaxLanguageFor("/notes/data.json", EditorMode.TEXT))
        assertEquals(SyntaxLanguage.KOTLIN, syntaxLanguageFor("/notes/Main.kt", EditorMode.TEXT))
        assertEquals(SyntaxLanguage.PLAIN_TEXT, syntaxLanguageFor("/notes/readme.txt", EditorMode.TEXT))
        assertTrue(isSupportedEditorPath("/notes/file.css"))
        assertTrue(isSupportedEditorPath("/notes/file.js"))
    }

    @Test
    fun jsonHighlightingAddsTokenStyles() {
        val highlighted = highlightSyntax(
            text = """{"name":"note","ok":true,"count":3}""",
            language = SyntaxLanguage.JSON,
            palette = palette,
        )

        assertEquals("""{"name":"note","ok":true,"count":3}""", highlighted.text)
        assertTrue(highlighted.spanStyles.size > 1)
    }

    @Test
    fun largeTextFallsBackToDefaultStyleOnly() {
        val highlighted = highlightSyntax(
            text = "x".repeat(120_001),
            language = SyntaxLanguage.KOTLIN,
            palette = palette,
        )

        assertEquals(1, highlighted.spanStyles.size)
    }
}
