package com.notepad.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.notepad.app.core.AppStrings
import com.notepad.app.core.EditorMode
import com.notepad.app.core.ExternalChangeNotice
import com.notepad.app.core.NotepadController
import com.notepad.app.core.StringKey
import com.notepad.app.core.ViewMode
import com.notepad.app.core.localizedDisplayName
import kotlinx.coroutines.launch

@Composable
fun NotepadApp(
    controller: NotepadController,
    onStartupOpenFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsState()
    val scope = rememberCoroutineScope()
    val strings = AppStrings.of(state.language)
    val effectiveViewMode = state.document.mode.coerceViewMode(state.viewMode)

    NotepadTheme {
        Surface(
            modifier = modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            if (state.showStartupDialog) {
                StartupChooserDialog(
                    strings = strings,
                    skipStartupDialog = state.skipStartupDialog,
                    onSkipStartupDialogChange = controller::setSkipStartupDialog,
                    onOpenFile = onStartupOpenFile,
                    onNewMarkdown = { controller.newDocument(EditorMode.MARKDOWN) },
                    onNewText = { controller.newDocument(EditorMode.TEXT) },
                    onNewHtml = { controller.newDocument(EditorMode.HTML) },
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (state.externalChange != null) {
                        ExternalChangeBanner(
                            notice = state.externalChange,
                            strings = strings,
                            onReload = {
                                scope.launch {
                                    controller.reloadFromDisk()
                                }
                            },
                            onDismiss = controller::dismissExternalChange,
                        )
                    }

                    if (state.findReplace.isVisible) {
                        FindReplaceBar(controller = controller, strings = strings)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface),
                    ) {
                        when (effectiveViewMode) {
                            ViewMode.EditorOnly -> {
                                EditorPane(
                                    editorMode = state.document.mode,
                                    editorValue = controller.editorValue,
                                    onEditorValueChange = controller::onEditorValueChange,
                                    softWrap = state.softWrap,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            ViewMode.Split -> {
                                EditorPane(
                                    editorMode = state.document.mode,
                                    editorValue = controller.editorValue,
                                    onEditorValueChange = controller::onEditorValueChange,
                                    softWrap = state.softWrap,
                                    modifier = Modifier.weight(1.08f),
                                )
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                )
                                MarkdownPreviewPane(
                                    preview = state.preview,
                                    editorMode = state.document.mode,
                                    strings = strings,
                                    modifier = Modifier.weight(0.92f),
                                )
                            }

                            ViewMode.PreviewOnly -> {
                                MarkdownPreviewPane(
                                    preview = state.preview,
                                    editorMode = state.document.mode,
                                    strings = strings,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }

                    StatusBar(controller = controller, strings = strings)
                }
            }
        }
    }
}

@Composable
private fun ExternalChangeBanner(
    notice: ExternalChangeNotice?,
    strings: AppStrings,
    onReload: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (notice == null) {
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = strings.format(StringKey.ExternalChangeMessage, notice.displayName()),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Button(onClick = onReload) {
            Text(strings[StringKey.ActionReload])
        }
        Button(onClick = onDismiss) {
            Text(strings[StringKey.ActionIgnore])
        }
    }
}

@Composable
private fun FindReplaceBar(
    controller: NotepadController,
    strings: AppStrings,
) {
    val state by controller.state.collectAsState()
    val findState = state.findReplace

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = findState.query,
            onValueChange = controller::updateFindQuery,
            modifier = Modifier.weight(1f),
            singleLine = true,
            label = { Text(strings[StringKey.FindLabel]) },
        )
        OutlinedTextField(
            value = findState.replacement,
            onValueChange = controller::updateReplacementText,
            modifier = Modifier.weight(1f),
            singleLine = true,
            label = { Text(strings[StringKey.ReplaceLabel]) },
        )
        Text(
            text = when {
                findState.matchCount == 0 -> strings[StringKey.FindNoMatches]
                findState.currentMatchIndex >= 0 -> strings.format(
                    StringKey.FindMatchPosition,
                    findState.currentMatchIndex + 1,
                    findState.matchCount,
                )

                else -> strings.format(StringKey.FindMatchCount, findState.matchCount)
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = controller::findPrevious) { Text(strings[StringKey.ActionPrevious]) }
        Button(onClick = controller::findNext) { Text(strings[StringKey.ActionNext]) }
        Button(onClick = controller::replaceCurrentMatch) { Text(strings[StringKey.ActionReplace]) }
        Button(onClick = controller::replaceAllMatches) { Text(strings[StringKey.ActionAll]) }
        Button(onClick = controller::hideFindReplace) { Text(strings[StringKey.ActionClose]) }
    }
}

@Composable
private fun StatusBar(
    controller: NotepadController,
    strings: AppStrings,
) {
    val state by controller.state.collectAsState()
    val status = state.status

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = if (state.document.isDirty) strings[StringKey.StatusModified] else strings[StringKey.StatusSaved],
            color = if (state.document.isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        )
        Text(
            text = state.document.localizedDisplayName(strings),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            text = strings.format(StringKey.StatusLineColumn, status.line, status.column),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            text = strings.format(StringKey.StatusWords, status.wordCount),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            text = strings.format(StringKey.StatusCharacters, status.characterCount),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            text = if (state.softWrap) strings[StringKey.StatusWrapOn] else strings[StringKey.StatusWrapOff],
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

private fun ExternalChangeNotice.displayName(): String = path
    .substringAfterLast('/')
    .substringAfterLast('\\')
