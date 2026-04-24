package com.notepad.app.core

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

data class AutocompleteSuggestion(
    val label: String,
    val insertText: String,
    val detail: String,
    val caretOffset: Int = insertText.length,
    val matchTerms: List<String> = listOf(label),
)

data class AutocompleteResult(
    val range: TextRange,
    val suggestions: List<AutocompleteSuggestion>,
)

fun autocompleteSuggestions(
    language: SyntaxLanguage,
    text: String,
    cursor: Int,
    manualTrigger: Boolean = false,
): AutocompleteResult? {
    if (cursor !in 0..text.length) {
        return null
    }

    val range = autocompleteTokenRange(text, cursor) ?: TextRange(cursor, cursor)
    val prefix = text.substring(range.min, cursor.coerceIn(range.min, range.max))
    if (!manualTrigger && prefix.isBlank()) {
        return null
    }

    val suggestions = suggestionsFor(
        language = language,
        text = text,
        cursor = cursor,
    )
        .filter { suggestion ->
            manualTrigger || suggestion.matchesPrefix(prefix)
        }
        .filterNot { suggestion ->
            !manualTrigger &&
                suggestion.label.equals(prefix, ignoreCase = true) &&
                suggestion.insertText.equals(prefix, ignoreCase = true)
        }
        .take(MAX_AUTOCOMPLETE_RESULTS)

    return suggestions.takeIf { it.isNotEmpty() }?.let {
        AutocompleteResult(range = range, suggestions = it)
    }
}

fun applyAutocompleteSuggestion(
    value: TextFieldValue,
    range: TextRange,
    suggestion: AutocompleteSuggestion,
): TextFieldValue {
    val normalizedRange = range.normalized().coerceInText(value.text.length)
    val updatedText = buildString(
        value.text.length - (normalizedRange.end - normalizedRange.start) + suggestion.insertText.length
    ) {
        append(value.text, 0, normalizedRange.start)
        append(suggestion.insertText)
        append(value.text, normalizedRange.end, value.text.length)
    }
    val caret = (normalizedRange.start + suggestion.caretOffset).coerceIn(0, updatedText.length)
    return TextFieldValue(
        text = updatedText,
        selection = TextRange(caret),
    )
}

private fun autocompleteTokenRange(
    text: String,
    cursor: Int,
): TextRange? {
    var start = cursor
    while (start > 0 && text[start - 1].isAutocompleteTokenChar()) {
        start--
    }
    var end = cursor
    while (end < text.length && text[end].isAutocompleteTokenChar()) {
        end++
    }
    return if (start == cursor && end == cursor) {
        null
    } else {
        TextRange(start, end)
    }
}

private fun Char.isAutocompleteTokenChar(): Boolean {
    return isLetterOrDigit() ||
        this == '_' ||
        this == '-' ||
        this == '$' ||
        this == '#' ||
        this == '[' ||
        this == '*' ||
        this == '~' ||
        this == '`' ||
        this == '!' ||
        this == '<' ||
        this == '>' ||
        this == '/' ||
        this == '.'
}

private fun suggestionsFor(
    language: SyntaxLanguage,
    text: String,
    cursor: Int,
): List<AutocompleteSuggestion> {
    return when (language) {
        SyntaxLanguage.HTML -> htmlSuggestionsForContext(text = text, cursor = cursor)
        SyntaxLanguage.CSS -> CssSuggestions
        SyntaxLanguage.JAVASCRIPT -> JavaScriptSuggestions
        SyntaxLanguage.JSON -> JsonSuggestions
        SyntaxLanguage.KOTLIN -> KotlinSuggestions
        SyntaxLanguage.MARKDOWN -> MarkdownSuggestions
        SyntaxLanguage.PLAIN_TEXT -> PlainTextSuggestions
    }
}

private val HtmlDocumentSuggestions = listOf(
    htmlDocumentSuggestion(),
)

private val HtmlTagSuggestions = listOf(
    htmlTagSuggestion("div"),
    htmlTagSuggestion("span"),
    htmlTagSuggestion("p"),
    htmlTagSuggestion("a", attributes = " href=\"\""),
    htmlVoidTagSuggestion("img", attributes = " src=\"\" alt=\"\""),
    htmlTagSuggestion("html"),
    htmlTagSuggestion("head"),
    htmlTagSuggestion("body"),
    htmlTagSuggestion("script"),
    htmlTagSuggestion("style"),
    htmlTagSuggestion("section"),
    htmlTagSuggestion("article"),
    htmlTagSuggestion("header"),
    htmlTagSuggestion("footer"),
    htmlTagSuggestion("main"),
    htmlTagSuggestion("button"),
    htmlTagSuggestion("form"),
    htmlTagSuggestion("ul"),
    htmlTagSuggestion("li"),
)

private val HtmlClosingTagSuggestions = listOf(
    htmlClosingTagSuggestion("div"),
    htmlClosingTagSuggestion("span"),
    htmlClosingTagSuggestion("p"),
    htmlClosingTagSuggestion("body"),
    htmlClosingTagSuggestion("script"),
    htmlClosingTagSuggestion("style"),
)

private val HtmlAttributeSuggestions = listOf(
    htmlAttributeSuggestion("class"),
    htmlAttributeSuggestion("id"),
    htmlAttributeSuggestion("href"),
    htmlAttributeSuggestion("src"),
    htmlAttributeSuggestion("alt"),
    htmlAttributeSuggestion("title"),
    htmlAttributeSuggestion("type"),
)

private val HtmlSuggestions =
    HtmlDocumentSuggestions +
        HtmlTagSuggestions +
        HtmlClosingTagSuggestions +
        HtmlAttributeSuggestions

private val CssSuggestions = listOf(
    AutocompleteSuggestion("display", "display", "CSS property"),
    AutocompleteSuggestion("position", "position", "CSS property"),
    AutocompleteSuggestion("color", "color", "CSS property"),
    AutocompleteSuggestion("background", "background", "CSS property"),
    AutocompleteSuggestion("margin", "margin", "CSS property"),
    AutocompleteSuggestion("padding", "padding", "CSS property"),
    AutocompleteSuggestion("font-size", "font-size", "CSS property"),
    AutocompleteSuggestion("align-items", "align-items", "CSS property"),
)

private val JavaScriptSuggestions = listOf(
    AutocompleteSuggestion("const", "const", "keyword"),
    AutocompleteSuggestion("let", "let", "keyword"),
    AutocompleteSuggestion("function", "function", "keyword"),
    AutocompleteSuggestion("return", "return", "keyword"),
    AutocompleteSuggestion("if", "if", "keyword"),
    AutocompleteSuggestion("else", "else", "keyword"),
    AutocompleteSuggestion("async", "async", "keyword"),
    AutocompleteSuggestion("await", "await", "keyword"),
)

private val JsonSuggestions = listOf(
    AutocompleteSuggestion("true", "true", "literal"),
    AutocompleteSuggestion("false", "false", "literal"),
    AutocompleteSuggestion("null", "null", "literal"),
)

private val KotlinSuggestions = listOf(
    AutocompleteSuggestion("fun", "fun", "keyword"),
    AutocompleteSuggestion("val", "val", "keyword"),
    AutocompleteSuggestion("var", "var", "keyword"),
    AutocompleteSuggestion("class", "class", "keyword"),
    AutocompleteSuggestion("object", "object", "keyword"),
    AutocompleteSuggestion("when", "when", "keyword"),
    AutocompleteSuggestion("data", "data", "keyword"),
    AutocompleteSuggestion("suspend", "suspend", "keyword"),
)

private val MarkdownSuggestions = listOf(
    markdownHeadingSuggestion(1),
    markdownHeadingSuggestion(2),
    markdownHeadingSuggestion(3),
    markdownHeadingSuggestion(4),
    markdownWrappedSuggestion("**bold**", "****", "Bold", caretOffset = 2, matchTerms = listOf("**", "bold")),
    markdownWrappedSuggestion("*italic*", "**", "Italic", caretOffset = 1, matchTerms = listOf("*", "italic")),
    markdownWrappedSuggestion("~~strikethrough~~", "~~~~", "Strikethrough", caretOffset = 2, matchTerms = listOf("~~", "strike")),
    markdownListSuggestion("- item", "- ", "Bullet list", matchTerms = listOf("-", "bullet", "list")),
    markdownListSuggestion("* item", "* ", "Bullet list", matchTerms = listOf("*", "bullet", "list")),
    markdownListSuggestion("1. item", "1. ", "Numbered list", matchTerms = listOf("1", "1.", "ordered", "list")),
    markdownListSuggestion("[ ] task", "- [ ] ", "Task list", matchTerms = listOf("[", "[ ]", "task", "todo")),
    markdownListSuggestion("[x] done", "- [x] ", "Completed task", matchTerms = listOf("[", "[x]", "done", "task")),
    markdownWrappedSuggestion("`code`", "``", "Inline code", caretOffset = 1, matchTerms = listOf("`", "code")),
    AutocompleteSuggestion(
        label = "```",
        insertText = "```\n\n```",
        detail = "Code block",
        caretOffset = 4,
        matchTerms = listOf("```", "code", "fence"),
    ),
    AutocompleteSuggestion(
        label = "[text](url)",
        insertText = "[]()",
        detail = "Markdown link",
        caretOffset = 1,
        matchTerms = listOf("[", "link"),
    ),
    AutocompleteSuggestion(
        label = "![alt](url)",
        insertText = "![]()",
        detail = "Markdown image",
        caretOffset = 2,
        matchTerms = listOf("!", "![", "image"),
    ),
    markdownListSuggestion("> quote", "> ", "Blockquote", matchTerms = listOf(">", "quote")),
)

private val PlainTextSuggestions = emptyList<AutocompleteSuggestion>()

private const val MAX_AUTOCOMPLETE_RESULTS = 12

private fun AutocompleteSuggestion.matchesPrefix(prefix: String): Boolean {
    return matchTerms.any { term -> term.startsWith(prefix, ignoreCase = true) }
}

private fun htmlSuggestionsForContext(
    text: String,
    cursor: Int,
): List<AutocompleteSuggestion> {
    val beforeCursor = text.take(cursor)
    val lastTagStart = beforeCursor.lastIndexOf('<')
    val lastTagEnd = beforeCursor.lastIndexOf('>')
    if (lastTagStart <= lastTagEnd) {
        return HtmlSuggestions
    }

    val fragment = beforeCursor.substring(lastTagStart)
    return when {
        fragment.startsWith("</") -> HtmlClosingTagSuggestions + HtmlTagSuggestions + HtmlAttributeSuggestions
        fragment.startsWith("<!") -> HtmlDocumentSuggestions + HtmlTagSuggestions
        fragment.contains(' ') -> HtmlAttributeSuggestions + HtmlTagSuggestions + HtmlClosingTagSuggestions
        else -> HtmlTagSuggestions + HtmlClosingTagSuggestions + HtmlDocumentSuggestions + HtmlAttributeSuggestions
    }
}

private fun TextRange.coerceInText(textLength: Int): TextRange {
    if (textLength == 0) {
        return TextRange.Zero
    }
    val normalized = normalized()
    return TextRange(
        start = normalized.start.coerceIn(0, textLength),
        end = normalized.end.coerceIn(0, textLength),
    )
}

private fun TextRange.normalized(): TextRange = TextRange(min, max)

private fun markdownHeadingSuggestion(level: Int): AutocompleteSuggestion {
    val marker = "#".repeat(level)
    return AutocompleteSuggestion(
        label = marker,
        insertText = "$marker ",
        detail = "Heading $level",
        matchTerms = listOf(marker, "h$level", "heading$level"),
    )
}

private fun markdownWrappedSuggestion(
    label: String,
    insertText: String,
    detail: String,
    caretOffset: Int,
    matchTerms: List<String>,
): AutocompleteSuggestion {
    return AutocompleteSuggestion(
        label = label,
        insertText = insertText,
        detail = detail,
        caretOffset = caretOffset,
        matchTerms = listOf(label) + matchTerms,
    )
}

private fun markdownListSuggestion(
    label: String,
    insertText: String,
    detail: String,
    matchTerms: List<String>,
): AutocompleteSuggestion {
    return AutocompleteSuggestion(
        label = label,
        insertText = insertText,
        detail = detail,
        matchTerms = listOf(label) + matchTerms,
    )
}

private fun htmlDocumentSuggestion(): AutocompleteSuggestion {
    val insertText = """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="UTF-8">
            <title></title>
        </head>
        <body>
            
        </body>
        </html>
    """.trimIndent()
    val caretOffset = insertText.indexOf("<title>") + "<title>".length
    return AutocompleteSuggestion(
        label = "<!DOCTYPE html>",
        insertText = insertText,
        detail = "HTML document",
        caretOffset = caretOffset,
        matchTerms = listOf("<!", "<!doctype", "doctype", "html"),
    )
}

private fun htmlTagSuggestion(
    tag: String,
    attributes: String = "",
): AutocompleteSuggestion {
    val openingTag = "<$tag$attributes>"
    return AutocompleteSuggestion(
        label = openingTag,
        insertText = "$openingTag</$tag>",
        detail = "HTML tag",
        caretOffset = openingTag.length,
        matchTerms = listOf(openingTag, "<$tag", tag),
    )
}

private fun htmlVoidTagSuggestion(
    tag: String,
    attributes: String = "",
): AutocompleteSuggestion {
    val insertText = "<$tag$attributes>"
    val quoteIndex = insertText.indexOf('"')
    return AutocompleteSuggestion(
        label = insertText,
        insertText = insertText,
        detail = "HTML tag",
        caretOffset = if (quoteIndex >= 0) quoteIndex + 1 else insertText.length,
        matchTerms = listOf(insertText, "<$tag", tag),
    )
}

private fun htmlClosingTagSuggestion(tag: String): AutocompleteSuggestion {
    val insertText = "</$tag>"
    return AutocompleteSuggestion(
        label = insertText,
        insertText = insertText,
        detail = "Closing tag",
        matchTerms = listOf(insertText, "</$tag", "/$tag"),
    )
}

private fun htmlAttributeSuggestion(name: String): AutocompleteSuggestion {
    val insertText = "$name=\"\""
    return AutocompleteSuggestion(
        label = insertText,
        insertText = insertText,
        detail = "HTML attribute",
        caretOffset = name.length + 2,
        matchTerms = listOf(insertText, name),
    )
}
