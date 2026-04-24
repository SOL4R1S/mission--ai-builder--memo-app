package com.notepad.app.core

enum class EditorMode(
    val defaultExtension: String,
    val supportsPreview: Boolean,
    val defaultViewMode: ViewMode,
) {
    MARKDOWN(
        defaultExtension = "md",
        supportsPreview = true,
        defaultViewMode = ViewMode.Split,
    ),
    TEXT(
        defaultExtension = "txt",
        supportsPreview = false,
        defaultViewMode = ViewMode.EditorOnly,
    ),
    HTML(
        defaultExtension = "html",
        supportsPreview = true,
        defaultViewMode = ViewMode.Split,
    ),
    ;

    fun defaultFileName(): String {
        return when (this) {
            MARKDOWN -> "Untitled.md"
            TEXT -> "Untitled.txt"
            HTML -> "Untitled.html"
        }
    }

    fun coerceViewMode(viewMode: ViewMode): ViewMode {
        return if (supportsPreview) viewMode else ViewMode.EditorOnly
    }

    companion object {
        fun fromPath(path: String?): EditorMode {
            val extension = path
                ?.substringAfterLast('.', "")
                ?.lowercase()
                .orEmpty()

            return when (extension) {
                "md", "markdown" -> MARKDOWN
                "html", "htm" -> HTML
                else -> TEXT
            }
        }
    }
}
