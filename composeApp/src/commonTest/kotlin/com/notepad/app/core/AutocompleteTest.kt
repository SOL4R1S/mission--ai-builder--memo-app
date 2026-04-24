package com.notepad.app.core

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AutocompleteTest {
    @Test
    fun markdownAutocompleteExpandsSymbolDrivenSuggestions() {
        val result = autocompleteSuggestions(
            language = SyntaxLanguage.MARKDOWN,
            text = "*",
            cursor = 1,
        )

        val labels = assertNotNull(result).suggestions.map { it.label }
        assertTrue("**bold**" in labels)
        assertTrue("*italic*" in labels)
        assertTrue("* item" in labels)
    }

    @Test
    fun markdownAutocompleteSupportsChecklistsAndCodeBlocks() {
        val checklistResult = autocompleteSuggestions(
            language = SyntaxLanguage.MARKDOWN,
            text = "[",
            cursor = 1,
        )
        val checklistLabels = assertNotNull(checklistResult).suggestions.map { it.label }
        assertTrue("[ ] task" in checklistLabels)
        assertTrue("[x] done" in checklistLabels)

        val codeBlockResult = autocompleteSuggestions(
            language = SyntaxLanguage.MARKDOWN,
            text = "```",
            cursor = 3,
        )
        val codeBlockLabels = assertNotNull(codeBlockResult).suggestions.map { it.label }
        assertTrue("```" in codeBlockLabels)

        val quoteResult = autocompleteSuggestions(
            language = SyntaxLanguage.MARKDOWN,
            text = ">",
            cursor = 1,
        )
        val quoteLabels = assertNotNull(quoteResult).suggestions.map { it.label }
        assertTrue("> quote" in quoteLabels)
    }

    @Test
    fun htmlAutocompleteSupportsAngleBracketAndAttributePrefixes() {
        val tagResult = autocompleteSuggestions(
            language = SyntaxLanguage.HTML,
            text = "<di",
            cursor = 3,
        )
        val tagLabels = assertNotNull(tagResult).suggestions.map { it.label }
        assertTrue("<div>" in tagLabels)

        val attributeResult = autocompleteSuggestions(
            language = SyntaxLanguage.HTML,
            text = "cla",
            cursor = 3,
        )
        val attributeLabels = assertNotNull(attributeResult).suggestions.map { it.label }
        assertTrue("class=\"\"" in attributeLabels)

        val manualAttributeResult = autocompleteSuggestions(
            language = SyntaxLanguage.HTML,
            text = "<div ",
            cursor = 5,
            manualTrigger = true,
        )
        val manualAttributeLabels = assertNotNull(manualAttributeResult).suggestions.map { it.label }
        assertTrue("class=\"\"" in manualAttributeLabels)
    }

    @Test
    fun applyAutocompleteSuggestionPlacesCaretInsideMarkdownSnippet() {
        val value = TextFieldValue(text = "*", selection = TextRange(1))
        val result = assertNotNull(
            autocompleteSuggestions(
                language = SyntaxLanguage.MARKDOWN,
                text = value.text,
                cursor = value.selection.end,
            )
        )
        val suggestion = result.suggestions.first { it.label == "*italic*" }

        val updated = applyAutocompleteSuggestion(value, result.range, suggestion)

        assertEquals("**", updated.text)
        assertEquals(TextRange(1), updated.selection)
    }

    @Test
    fun applyAutocompleteSuggestionPlacesCaretInsideHtmlTagBody() {
        val value = TextFieldValue(text = "<di", selection = TextRange(3))
        val result = assertNotNull(
            autocompleteSuggestions(
                language = SyntaxLanguage.HTML,
                text = value.text,
                cursor = value.selection.end,
            )
        )
        val suggestion = result.suggestions.first { it.label == "<div>" }

        val updated = applyAutocompleteSuggestion(value, result.range, suggestion)

        assertEquals("<div></div>", updated.text)
        assertEquals(TextRange(5), updated.selection)
    }
}
