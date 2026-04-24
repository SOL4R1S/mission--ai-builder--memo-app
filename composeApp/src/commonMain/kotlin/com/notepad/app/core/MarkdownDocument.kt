package com.notepad.app.core

data class MarkdownDocument(
    val html: String = "",
) {
    val isEmpty: Boolean
        get() = html.isBlank()

    companion object {
        val Empty = MarkdownDocument()
    }
}

interface MarkdownService {
    suspend fun render(markdown: String): MarkdownDocument
}
