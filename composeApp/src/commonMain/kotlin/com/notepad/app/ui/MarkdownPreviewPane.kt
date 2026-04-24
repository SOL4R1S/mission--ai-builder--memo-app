package com.notepad.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.notepad.app.core.AppStrings
import com.notepad.app.core.EditorMode
import com.notepad.app.core.MarkdownDocument

@Composable
expect fun MarkdownPreviewPane(
    preview: MarkdownDocument,
    editorMode: EditorMode,
    strings: AppStrings,
    modifier: Modifier = Modifier,
)
