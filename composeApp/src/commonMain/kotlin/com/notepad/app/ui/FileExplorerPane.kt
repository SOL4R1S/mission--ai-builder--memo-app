package com.notepad.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
expect fun FileExplorerPane(
    activeDocumentName: String,
    activePath: String?,
    onOpenPath: (String) -> Unit,
    modifier: Modifier = Modifier,
)
