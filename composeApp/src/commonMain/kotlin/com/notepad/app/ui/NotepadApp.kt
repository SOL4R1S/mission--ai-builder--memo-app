package com.notepad.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notepad.app.core.AppLanguage
import com.notepad.app.core.AppStrings
import com.notepad.app.core.EditorMode
import com.notepad.app.core.EditorTabState
import com.notepad.app.core.ExternalChangeNotice
import com.notepad.app.core.NotepadController
import com.notepad.app.core.StringKey
import com.notepad.app.core.ThemeMode
import com.notepad.app.core.ViewMode
import com.notepad.app.core.localizedDisplayName
import kotlinx.coroutines.launch

@Composable
fun NotepadApp(
    controller: NotepadController,
    onStartupOpenFile: () -> Unit,
    onNewFile: () -> Unit,
    onOpenFile: () -> Unit,
    onSaveFile: () -> Unit,
    onOpenPath: (String) -> Unit,
    onRequestCloseTab: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsState()
    val scope = rememberCoroutineScope()
    val strings = AppStrings.of(state.language)
    val effectiveViewMode = if (state.showStartupDialog) {
        ViewMode.EditorOnly
    } else {
        state.document.mode.coerceViewMode(state.viewMode)
    }

    NotepadTheme(themeMode = state.themeMode) {
        Surface(
            modifier = modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    TabsBar(
                        tabs = state.tabs,
                        activeTabId = state.activeTabId,
                        strings = strings,
                        onSelectTab = controller::selectTab,
                        onCloseTab = onRequestCloseTab,
                    )

                    EditorToolbar(
                        strings = strings,
                        onNewFile = onNewFile,
                        onOpenFile = onOpenFile,
                        onSaveFile = onSaveFile,
                        onToggleSettings = controller::toggleSettingsPanel,
                    )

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
                        FileExplorerPane(
                            activeDocumentName = state.document.localizedDisplayName(strings),
                            activePath = state.document.path,
                            onOpenPath = onOpenPath,
                            modifier = Modifier.width(248.dp),
                        )

                        DividerColumn()

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.surface),
                        ) {
                            when (effectiveViewMode) {
                                ViewMode.EditorOnly -> {
                                    EditorPane(
                                        editorMode = state.document.mode,
                                        syntaxLanguage = state.syntaxLanguage,
                                        editorValue = controller.editorValue,
                                        onEditorValueChange = controller::onEditorValueChange,
                                        searchMatches = if (state.findReplace.isVisible) state.findReplace.matches else emptyList(),
                                        currentSearchMatchIndex = if (state.findReplace.isVisible) {
                                            state.findReplace.currentMatchIndex
                                        } else {
                                            -1
                                        },
                                        softWrap = state.softWrap,
                                        fontSizeSp = state.fontSizeSp,
                                        tabSize = state.tabSize,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }

                                ViewMode.Split -> {
                                    EditorPane(
                                        editorMode = state.document.mode,
                                        syntaxLanguage = state.syntaxLanguage,
                                        editorValue = controller.editorValue,
                                        onEditorValueChange = controller::onEditorValueChange,
                                        searchMatches = if (state.findReplace.isVisible) state.findReplace.matches else emptyList(),
                                        currentSearchMatchIndex = if (state.findReplace.isVisible) {
                                            state.findReplace.currentMatchIndex
                                        } else {
                                            -1
                                        },
                                        softWrap = state.softWrap,
                                        fontSizeSp = state.fontSizeSp,
                                        tabSize = state.tabSize,
                                        modifier = Modifier.weight(1.06f),
                                    )
                                    DividerColumn()
                                    MarkdownPreviewPane(
                                        preview = state.preview,
                                        editorMode = state.document.mode,
                                        strings = strings,
                                        modifier = Modifier.weight(0.94f),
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

                        if (state.showSettingsPanel) {
                            DividerColumn()
                            SettingsPanel(
                                language = state.language,
                                themeMode = state.themeMode,
                                fontSizeSp = state.fontSizeSp,
                                tabSize = state.tabSize,
                                strings = strings,
                                onDismiss = { controller.setSettingsPanelVisible(false) },
                                onLanguageChange = controller::setLanguage,
                                onThemeChange = controller::setThemeMode,
                                onFontSizeDelta = controller::adjustFontSize,
                                onTabSizeDelta = controller::adjustTabSize,
                                modifier = Modifier.width(248.dp),
                            )
                        }
                    }

                    StatusBar(controller = controller, strings = strings)
                }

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
                }
            }
        }
    }
}

@Composable
private fun TabsBar(
    tabs: List<EditorTabState>,
    activeTabId: Long,
    strings: AppStrings,
    onSelectTab: (Long) -> Unit,
    onCloseTab: (Long) -> Unit,
) {
    val scrollState = rememberScrollState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tabs.forEach { tab ->
                val active = tab.id == activeTabId
                val label = buildString {
                    append(tab.document.localizedDisplayName(strings))
                    if (tab.document.isDirty) {
                        append(" *")
                    }
                }
                Surface(
                    modifier = Modifier.clickable { onSelectTab(tab.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    tonalElevation = if (active) 3.dp else 0.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
                            .widthIn(max = 220.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = label,
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (active) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                        Text(
                            text = "x",
                            modifier = Modifier.clickable { onCloseTab(tab.id) },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (active) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorToolbar(
    strings: AppStrings,
    onNewFile: () -> Unit,
    onOpenFile: () -> Unit,
    onSaveFile: () -> Unit,
    onToggleSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(onClick = onNewFile) {
            Text(strings[StringKey.ActionNew])
        }
        Button(onClick = onOpenFile) {
            Text(strings[StringKey.ActionOpenFile])
        }
        Button(onClick = onSaveFile) {
            Text(strings[StringKey.ActionSaveFile])
        }
        Spacer(modifier = Modifier.weight(1f))
        Button(onClick = onToggleSettings) {
            Text(strings[StringKey.ActionSettings])
        }
    }
}

@Composable
private fun SettingsPanel(
    language: AppLanguage,
    themeMode: ThemeMode,
    fontSizeSp: Int,
    tabSize: Int,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onFontSizeDelta: (Int) -> Unit,
    onTabSizeDelta: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings[StringKey.SettingsTitle],
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = strings[StringKey.ActionClose],
                modifier = Modifier.clickable(onClick = onDismiss),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.primary,
            )
        }

        SettingSection(label = strings[StringKey.SettingsLanguage]) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingChoice(
                    label = strings[StringKey.LanguageEnglish],
                    selected = language == AppLanguage.EN,
                    onClick = { onLanguageChange(AppLanguage.EN) },
                )
                SettingChoice(
                    label = strings[StringKey.LanguageKorean],
                    selected = language == AppLanguage.KO,
                    onClick = { onLanguageChange(AppLanguage.KO) },
                )
            }
        }

        SettingSection(label = strings[StringKey.SettingsTheme]) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingChoice(
                    label = strings[StringKey.ThemeSystem],
                    selected = themeMode == ThemeMode.SYSTEM,
                    onClick = { onThemeChange(ThemeMode.SYSTEM) },
                )
                SettingChoice(
                    label = strings[StringKey.ThemeLight],
                    selected = themeMode == ThemeMode.LIGHT,
                    onClick = { onThemeChange(ThemeMode.LIGHT) },
                )
                SettingChoice(
                    label = strings[StringKey.ThemeDark],
                    selected = themeMode == ThemeMode.DARK,
                    onClick = { onThemeChange(ThemeMode.DARK) },
                )
            }
        }

        SettingSection(label = strings[StringKey.SettingsFontSize]) {
            Stepper(
                value = "$fontSizeSp sp",
                onDecrease = { onFontSizeDelta(-1) },
                onIncrease = { onFontSizeDelta(1) },
            )
        }

        SettingSection(label = strings[StringKey.SettingsTabSize]) {
            Stepper(
                value = strings.format(StringKey.SettingsTabSizeValue, tabSize),
                onDecrease = { onTabSizeDelta(-1) },
                onIncrease = { onTabSizeDelta(1) },
            )
        }
    }
}

@Composable
private fun SettingSection(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        content()
    }
}

@Composable
private fun SettingChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Stepper(
    value: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(onClick = onDecrease) { Text("-") }
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Button(onClick = onIncrease) { Text("+") }
    }
}

@Composable
private fun DividerColumn() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    )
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
        SettingChoice(
            label = strings[StringKey.FindCaseSensitive],
            selected = findState.caseSensitive,
            onClick = { controller.setFindCaseSensitive(!findState.caseSensitive) },
        )
        SettingChoice(
            label = strings[StringKey.FindWholeWord],
            selected = findState.wholeWord,
            onClick = { controller.setFindWholeWord(!findState.wholeWord) },
        )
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
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = strings.format(StringKey.SettingsTabSizeValue, state.tabSize),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            text = "${state.fontSizeSp}sp",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

private fun ExternalChangeNotice.displayName(): String = path
    .substringAfterLast('/')
    .substringAfterLast('\\')
