package com.notepad.app.core

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight

enum class SyntaxLanguage {
    MARKDOWN,
    HTML,
    CSS,
    JAVASCRIPT,
    JSON,
    KOTLIN,
    PLAIN_TEXT,
}

data class SyntaxHighlightPalette(
    val default: SpanStyle,
    val keyword: SpanStyle,
    val string: SpanStyle,
    val number: SpanStyle,
    val comment: SpanStyle,
    val tag: SpanStyle,
    val attribute: SpanStyle,
    val function: SpanStyle,
)

private const val MAX_HIGHLIGHT_LENGTH = 120_000

fun DocumentState.syntaxLanguage(): SyntaxLanguage = syntaxLanguageFor(path = path, mode = mode)

fun syntaxLanguageFor(
    path: String?,
    mode: EditorMode,
): SyntaxLanguage {
    val extension = path
        ?.substringAfterLast('.', "")
        ?.lowercase()
        .orEmpty()

    return when {
        mode == EditorMode.MARKDOWN -> SyntaxLanguage.MARKDOWN
        mode == EditorMode.HTML -> SyntaxLanguage.HTML
        extension == "css" -> SyntaxLanguage.CSS
        extension in setOf("js", "jsx", "mjs", "cjs") -> SyntaxLanguage.JAVASCRIPT
        extension == "json" -> SyntaxLanguage.JSON
        extension in setOf("kt", "kts") -> SyntaxLanguage.KOTLIN
        else -> SyntaxLanguage.PLAIN_TEXT
    }
}

fun isSupportedEditorPath(path: String): Boolean {
    val extension = path.substringAfterLast('.', "").lowercase()
    return extension in setOf(
        "md",
        "markdown",
        "txt",
        "html",
        "htm",
        "css",
        "js",
        "jsx",
        "json",
        "kt",
        "kts",
    )
}

fun highlightSyntax(
    text: String,
    language: SyntaxLanguage,
    palette: SyntaxHighlightPalette,
): AnnotatedString {
    if (text.isEmpty()) {
        return AnnotatedString(text)
    }

    val builder = AnnotatedString.Builder(text)
    builder.addStyle(
        style = palette.default,
        start = 0,
        end = text.length,
    )
    if (language == SyntaxLanguage.PLAIN_TEXT || text.length > MAX_HIGHLIGHT_LENGTH) {
        return builder.toAnnotatedString()
    }

    val occupied = BooleanArray(text.length)

    spansFor(text = text, language = language).forEach { span ->
        if (span.start >= span.end || span.start !in text.indices) {
            return@forEach
        }
        if ((span.start until span.end).any(occupied::get)) {
            return@forEach
        }
        builder.addStyle(
            style = palette.styleFor(span.role),
            start = span.start,
            end = span.end,
        )
        for (index in span.start until span.end) {
            occupied[index] = true
        }
    }

    return builder.toAnnotatedString()
}

private enum class SyntaxRole {
    Comment,
    String,
    Tag,
    Attribute,
    Keyword,
    Function,
    Number,
}

private data class SyntaxSpan(
    val start: Int,
    val end: Int,
    val role: SyntaxRole,
)

private fun SyntaxHighlightPalette.styleFor(role: SyntaxRole): SpanStyle {
    return when (role) {
        SyntaxRole.Comment -> comment
        SyntaxRole.String -> string
        SyntaxRole.Tag -> tag
        SyntaxRole.Attribute -> attribute
        SyntaxRole.Keyword -> keyword
        SyntaxRole.Function -> function
        SyntaxRole.Number -> number
    }
}

private fun spansFor(
    text: String,
    language: SyntaxLanguage,
): List<SyntaxSpan> {
    val spans = mutableListOf<SyntaxSpan>()
    when (language) {
        SyntaxLanguage.MARKDOWN -> {
            spans += collectMatches(text, MarkdownCodeFenceRegex, SyntaxRole.Comment)
            spans += collectMatches(text, MarkdownInlineCodeRegex, SyntaxRole.String)
            spans += collectMatches(text, MarkdownHeadingRegex, SyntaxRole.Keyword)
            spans += collectMatches(text, MarkdownLinkRegex, SyntaxRole.Function)
            spans += collectMatches(text, NumberRegex, SyntaxRole.Number)
        }

        SyntaxLanguage.HTML -> {
            spans += collectMatches(text, HtmlCommentRegex, SyntaxRole.Comment)
            spans += collectMatches(text, HtmlStringRegex, SyntaxRole.String)
            spans += collectMatches(text, HtmlTagRegex, SyntaxRole.Tag)
            spans += collectMatches(text, HtmlAttributeRegex, SyntaxRole.Attribute)
            spans += collectMatches(text, NumberRegex, SyntaxRole.Number)
        }

        SyntaxLanguage.CSS -> {
            spans += collectMatches(text, BlockCommentRegex, SyntaxRole.Comment)
            spans += collectMatches(text, CssPropertyRegex, SyntaxRole.Keyword)
            spans += collectMatches(text, StringRegex, SyntaxRole.String)
            spans += collectMatches(text, NumberRegex, SyntaxRole.Number)
        }

        SyntaxLanguage.JAVASCRIPT -> {
            spans += collectMatches(text, SlashCommentRegex, SyntaxRole.Comment)
            spans += collectMatches(text, StringRegex, SyntaxRole.String)
            spans += collectMatches(text, JavaScriptKeywordRegex, SyntaxRole.Keyword)
            spans += collectGroupMatches(text, JavaScriptFunctionRegex, groupIndex = 1, role = SyntaxRole.Function)
            spans += collectMatches(text, NumberRegex, SyntaxRole.Number)
        }

        SyntaxLanguage.JSON -> {
            spans += collectGroupMatches(text, JsonKeyRegex, groupIndex = 1, role = SyntaxRole.Attribute)
            spans += collectMatches(text, StringRegex, SyntaxRole.String)
            spans += collectMatches(text, JsonKeywordRegex, SyntaxRole.Keyword)
            spans += collectMatches(text, NumberRegex, SyntaxRole.Number)
        }

        SyntaxLanguage.KOTLIN -> {
            spans += collectMatches(text, SlashCommentRegex, SyntaxRole.Comment)
            spans += collectMatches(text, StringRegex, SyntaxRole.String)
            spans += collectMatches(text, KotlinKeywordRegex, SyntaxRole.Keyword)
            spans += collectGroupMatches(text, KotlinFunctionRegex, groupIndex = 1, role = SyntaxRole.Function)
            spans += collectMatches(text, NumberRegex, SyntaxRole.Number)
        }

        SyntaxLanguage.PLAIN_TEXT -> Unit
    }

    return spans.sortedWith(compareBy<SyntaxSpan> { precedenceOf(it.role) }.thenBy { it.start })
}

private fun precedenceOf(role: SyntaxRole): Int {
    return when (role) {
        SyntaxRole.Comment -> 0
        SyntaxRole.String -> 1
        SyntaxRole.Tag -> 2
        SyntaxRole.Attribute -> 3
        SyntaxRole.Keyword -> 4
        SyntaxRole.Function -> 5
        SyntaxRole.Number -> 6
    }
}

private fun collectMatches(
    text: String,
    regex: Regex,
    role: SyntaxRole,
): List<SyntaxSpan> {
    return regex.findAll(text)
        .map { SyntaxSpan(start = it.range.first, end = it.range.last + 1, role = role) }
        .toList()
}

private fun collectGroupMatches(
    text: String,
    regex: Regex,
    groupIndex: Int,
    role: SyntaxRole,
): List<SyntaxSpan> {
    return regex.findAll(text)
        .mapNotNull { match ->
            val group = match.groups[groupIndex] ?: return@mapNotNull null
            SyntaxSpan(start = group.range.first, end = group.range.last + 1, role = role)
        }
        .toList()
}

private val MarkdownCodeFenceRegex = Regex("(?s)```.*?```")
private val MarkdownInlineCodeRegex = Regex("`[^`\\n]+`")
private val MarkdownHeadingRegex = Regex("(?m)^#{1,6}\\s.*$")
private val MarkdownLinkRegex = Regex("\\[[^\\]]+\\]\\([^\\)]+\\)")
private val HtmlCommentRegex = Regex("(?s)<!--.*?-->")
private val HtmlStringRegex = Regex("\"(?:\\\\.|[^\"])*\"|'(?:\\\\.|[^'])*'")
private val HtmlTagRegex = Regex("</?[A-Za-z][A-Za-z0-9:-]*")
private val HtmlAttributeRegex = Regex("\\b[A-Za-z_:][-A-Za-z0-9_:.]*(?=\\s*=)")
private val BlockCommentRegex = Regex("(?s)/\\*.*?\\*/")
private val SlashCommentRegex = Regex("(?m)//.*$|(?s)/\\*.*?\\*/")
private val StringRegex = Regex("\"(?:\\\\.|[^\"])*\"|'(?:\\\\.|[^'])*'")
private val NumberRegex = Regex("\\b\\d+(?:\\.\\d+)?\\b")
private val CssPropertyRegex = Regex("(?m)(?<=\\{|;|^)\\s*([A-Za-z-]+)(?=\\s*:)")
private val JavaScriptFunctionRegex = Regex("\\b([A-Za-z_$][\\w$]*)(?=\\s*\\()")
private val KotlinFunctionRegex = Regex("\\bfun\\s+([A-Za-z_][A-Za-z0-9_]*)")
private val JsonKeyRegex = Regex("(?m)(\"(?:\\\\.|[^\"])*\")\\s*:")
private val JavaScriptKeywordRegex = keywordRegex(
    "async", "await", "break", "case", "catch", "class", "const", "continue", "default", "delete",
    "else", "export", "extends", "false", "finally", "for", "function", "if", "import", "in",
    "let", "new", "null", "of", "return", "super", "switch", "this", "throw", "true", "try",
    "typeof", "var", "void", "while", "yield",
)
private val KotlinKeywordRegex = keywordRegex(
    "as", "break", "class", "continue", "data", "do", "else", "false", "for", "fun", "if", "in",
    "interface", "is", "null", "object", "package", "private", "protected", "public", "return",
    "sealed", "super", "this", "true", "try", "typealias", "val", "var", "when", "while",
)
private val JsonKeywordRegex = keywordRegex("true", "false", "null")

private fun keywordRegex(vararg words: String): Regex {
    return Regex("\\b(?:${words.joinToString("|")})\\b")
}

fun defaultSyntaxHighlightPalette(
    default: SpanStyle,
    accentColor: androidx.compose.ui.graphics.Color,
    stringColor: androidx.compose.ui.graphics.Color,
    numberColor: androidx.compose.ui.graphics.Color,
    commentColor: androidx.compose.ui.graphics.Color,
    tagColor: androidx.compose.ui.graphics.Color,
    attributeColor: androidx.compose.ui.graphics.Color,
): SyntaxHighlightPalette {
    return SyntaxHighlightPalette(
        default = default,
        keyword = SpanStyle(color = accentColor, fontWeight = FontWeight.SemiBold),
        string = SpanStyle(color = stringColor),
        number = SpanStyle(color = numberColor),
        comment = SpanStyle(color = commentColor),
        tag = SpanStyle(color = tagColor, fontWeight = FontWeight.Medium),
        attribute = SpanStyle(color = attributeColor),
        function = SpanStyle(color = accentColor, fontWeight = FontWeight.Medium),
    )
}
