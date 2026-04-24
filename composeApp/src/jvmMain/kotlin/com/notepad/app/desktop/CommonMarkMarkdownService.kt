package com.notepad.app.desktop

import com.notepad.app.core.MarkdownDocument
import com.notepad.app.core.MarkdownService
import org.commonmark.Extension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer

class CommonMarkMarkdownService : MarkdownService {
    private val extensions: List<Extension> = listOf(
        TablesExtension.create(),
        TaskListItemsExtension.create(),
    )

    private val parser: Parser = Parser.builder()
        .extensions(extensions)
        .build()

    private val renderer: HtmlRenderer = HtmlRenderer.builder()
        .extensions(extensions)
        .build()

    override suspend fun render(markdown: String): MarkdownDocument {
        val normalizedMarkdown = normalizeMarkdown(markdown)
        if (normalizedMarkdown.isBlank()) {
            return MarkdownDocument.Empty
        }
        val document = parser.parse(normalizedMarkdown)
        return MarkdownDocument(html = renderer.render(document).trim())
    }

    private fun normalizeMarkdown(markdown: String): String {
        val fencePattern = Regex("""^\s*(```+|~~~+)""")
        val atxHeadingPattern = Regex("""^(\s{0,3})(#{1,6})([^#\s].*)$""")
        var insideFence = false

        return markdown.lineSequence()
            .joinToString("\n") { line ->
                when {
                    fencePattern.containsMatchIn(line) -> {
                        insideFence = !insideFence
                        line
                    }

                    insideFence -> line

                    else -> atxHeadingPattern.replace(line) { match ->
                        "${match.groupValues[1]}${match.groupValues[2]} ${match.groupValues[3]}"
                    }
                }
            }
    }
}
