package com.notepad.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.notepad.app.core.AppStrings
import com.notepad.app.core.EditorMode
import com.notepad.app.core.MarkdownDocument
import com.notepad.app.core.StringKey
import java.awt.Desktop
import java.awt.Dimension
import java.awt.Insets
import java.net.URI
import javax.swing.BorderFactory
import javax.swing.JEditorPane
import javax.swing.JScrollPane
import javax.swing.SwingUtilities
import javax.swing.event.HyperlinkEvent

@Composable
actual fun MarkdownPreviewPane(
    preview: MarkdownDocument,
    editorMode: EditorMode,
    strings: AppStrings,
    modifier: Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val html = remember(
        preview.html,
        strings,
        colorScheme.surface,
        colorScheme.onSurface,
        colorScheme.onSurfaceVariant,
        colorScheme.surfaceVariant,
        colorScheme.outline,
        colorScheme.primary,
    ) {
        buildPreviewHtml(
            editorMode = editorMode,
            htmlBody = preview.html,
            placeholder = strings[StringKey.PreviewPlaceholder],
            background = colorScheme.surface,
            foreground = colorScheme.onSurface,
            muted = colorScheme.onSurfaceVariant,
            surfaceVariant = colorScheme.surfaceVariant,
            outline = colorScheme.outline,
            primary = colorScheme.primary,
        )
    }

    val background = remember(colorScheme.surface) { colorScheme.surface.toAwtColor() }

    SwingPanel(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.surface),
        factory = {
            createPreviewScrollPane(
                initialHtml = html,
                backgroundColor = background,
            )
        },
        update = { scrollPane ->
            updatePreviewScrollPane(
                scrollPane = scrollPane,
                html = html,
                backgroundColor = background,
            )
        },
    )
}

private fun createPreviewScrollPane(
    initialHtml: String,
    backgroundColor: java.awt.Color,
): JScrollPane {
    val editorPane = JEditorPane().apply {
        contentType = "text/html"
        isEditable = false
        isOpaque = true
        margin = Insets(20, 24, 20, 24)
        border = BorderFactory.createEmptyBorder()
        background = backgroundColor
        putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true)
        text = initialHtml
        putClientProperty(PREVIEW_HTML_KEY, initialHtml)
        addHyperlinkListener { event ->
            if (event.eventType == HyperlinkEvent.EventType.ACTIVATED) {
                openLink(event.url?.toURI() ?: return@addHyperlinkListener)
            }
        }
        preferredSize = Dimension(100, 100)
        caretPosition = 0
    }

    return JScrollPane(editorPane).apply {
        border = BorderFactory.createEmptyBorder()
        viewport.background = backgroundColor
        background = backgroundColor
        horizontalScrollBar.unitIncrement = 16
        verticalScrollBar.unitIncrement = 16
    }
}

private fun updatePreviewScrollPane(
    scrollPane: JScrollPane,
    html: String,
    backgroundColor: java.awt.Color,
) {
    val editorPane = scrollPane.viewport.view as? JEditorPane ?: return
    scrollPane.viewport.background = backgroundColor
    scrollPane.background = backgroundColor
    editorPane.background = backgroundColor

    val previousHtml = editorPane.getClientProperty(PREVIEW_HTML_KEY) as? String
    if (previousHtml == html) {
        return
    }

    val previousPosition = scrollPane.viewport.viewPosition
    editorPane.text = html
    editorPane.putClientProperty(PREVIEW_HTML_KEY, html)

    SwingUtilities.invokeLater {
        val view = scrollPane.viewport.view ?: return@invokeLater
        val maxX = (view.width - scrollPane.viewport.width).coerceAtLeast(0)
        val maxY = (view.height - scrollPane.viewport.height).coerceAtLeast(0)
        scrollPane.viewport.viewPosition = java.awt.Point(
            previousPosition.x.coerceIn(0, maxX),
            previousPosition.y.coerceIn(0, maxY),
        )
    }
}

private fun buildPreviewHtml(
    editorMode: EditorMode,
    htmlBody: String,
    placeholder: String,
    background: Color,
    foreground: Color,
    muted: Color,
    surfaceVariant: Color,
    outline: Color,
    primary: Color,
): String {
    if (editorMode == EditorMode.HTML) {
        if (htmlBody.isBlank()) {
            return buildWrappedHtml(
                content = "<p class=\"placeholder\">${escapeHtml(placeholder)}</p>",
                background = background,
                foreground = foreground,
                muted = muted,
                surfaceVariant = surfaceVariant,
                outline = outline,
                primary = primary,
            )
        }
        if (looksLikeFullHtmlDocument(htmlBody)) {
            return htmlBody
        }
        return buildWrappedHtml(
            content = htmlBody,
            background = background,
            foreground = foreground,
            muted = muted,
            surfaceVariant = surfaceVariant,
            outline = outline,
            primary = primary,
        )
    }

    val content = htmlBody.ifBlank {
        "<p class=\"placeholder\">${escapeHtml(placeholder)}</p>"
    }
    return buildWrappedHtml(
        content = content,
        background = background,
        foreground = foreground,
        muted = muted,
        surfaceVariant = surfaceVariant,
        outline = outline,
        primary = primary,
    )
}

private fun buildWrappedHtml(
    content: String,
    background: Color,
    foreground: Color,
    muted: Color,
    surfaceVariant: Color,
    outline: Color,
    primary: Color,
): String {
    return """
        <html>
          <head>
            <meta charset="utf-8" />
            <style>
              body {
                margin: 0;
                padding: 0;
                background: ${background.toCssColor()};
                color: ${foreground.toCssColor()};
                font-family: -apple-system, BlinkMacSystemFont, "SF Pro Text", "Helvetica Neue", sans-serif;
                line-height: 1.65;
                font-size: 15px;
              }
              p, ul, ol, pre, blockquote, table {
                margin: 0 0 16px 0;
              }
              h1, h2, h3, h4, h5, h6 {
                color: ${foreground.toCssColor()};
                margin: 0 0 12px 0;
                line-height: 1.25;
                font-weight: 700;
              }
              h1 { font-size: 28px; }
              h2 { font-size: 24px; }
              h3 { font-size: 20px; }
              h4 { font-size: 18px; }
              h5 { font-size: 16px; }
              h6 { font-size: 15px; color: ${muted.toCssColor()}; }
              a {
                color: ${primary.toCssColor()};
                text-decoration: none;
              }
              strong {
                font-weight: 700;
              }
              em {
                font-style: italic;
              }
              code {
                font-family: "SFMono-Regular", Menlo, Monaco, Consolas, monospace;
                background: ${surfaceVariant.toCssColor()};
                padding: 2px 5px;
                border-radius: 4px;
              }
              pre {
                background: ${surfaceVariant.toCssColor()};
                border: 1px solid ${outline.toCssColor()};
                padding: 14px;
              }
              pre code {
                background: transparent;
                padding: 0;
                border-radius: 0;
              }
              blockquote {
                border-left: 4px solid ${primary.toCssColor()};
                padding: 4px 0 4px 14px;
                color: ${muted.toCssColor()};
              }
              hr {
                border: none;
                border-top: 1px solid ${outline.toCssColor()};
                margin: 20px 0;
              }
              ul, ol {
                padding-left: 24px;
              }
              li {
                margin: 4px 0;
              }
              table {
                border-collapse: collapse;
                width: 100%;
              }
              th, td {
                border: 1px solid ${outline.toCssColor()};
                padding: 8px 10px;
                text-align: left;
              }
              th {
                background: ${surfaceVariant.toCssColor()};
              }
              .placeholder {
                color: ${muted.toCssColor()};
              }
            </style>
          </head>
          <body>$content</body>
        </html>
    """.trimIndent()
}

private fun looksLikeFullHtmlDocument(html: String): Boolean {
    val normalized = html.trimStart().lowercase()
    return normalized.startsWith("<!doctype html") || normalized.startsWith("<html")
}

private fun Color.toCssColor(): String {
    val argb = toArgb()
    val rgb = argb and 0x00FFFFFF
    return "#${rgb.toString(16).padStart(6, '0')}"
}

private fun escapeHtml(value: String): String {
    return buildString(value.length) {
        value.forEach { char ->
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(char)
            }
        }
    }
}

private fun openLink(uri: URI) {
    if (!Desktop.isDesktopSupported()) {
        return
    }
    val desktop = Desktop.getDesktop()
    if (!desktop.isSupported(Desktop.Action.BROWSE)) {
        return
    }
    runCatching {
        desktop.browse(uri)
    }
}

private fun Color.toAwtColor(): java.awt.Color = java.awt.Color(toArgb(), true)

private const val PREVIEW_HTML_KEY = "notepad.preview.html"
