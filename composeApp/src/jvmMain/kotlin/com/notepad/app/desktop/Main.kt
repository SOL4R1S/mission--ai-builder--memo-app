package com.notepad.app.desktop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.MenuScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.notepad.app.core.AppLanguage
import com.notepad.app.core.AppStrings
import com.notepad.app.core.NotepadController
import com.notepad.app.core.StringKey
import com.notepad.app.core.ViewMode
import com.notepad.app.core.WindowPlacementPreference
import com.notepad.app.core.localizedDisplayName
import com.notepad.app.ui.NotepadApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.Frame

private val isMacOs = System.getProperty("os.name").contains("Mac", ignoreCase = true)

fun main() = application {
    val applicationScope = this
    val settingsStore = remember { PreferencesSettingsStore() }
    val initialSettings = remember { settingsStore.load() }
    val appScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    val controller = remember {
        NotepadController(
            fileGateway = JvmDocumentFileGateway(),
            settingsStore = settingsStore,
            markdownService = CommonMarkMarkdownService(),
            scope = appScope,
            ioDispatcher = Dispatchers.IO,
            initialSettings = initialSettings,
        )
    }
    val dialogs = remember { DesktopDialogs() }
    val clipboard = remember { DesktopClipboardService() }
    val windowState = rememberDesktopWindowState(initialSettings.windowPlacement)
    val scope = rememberCoroutineScope()
    val appState by controller.state.collectAsState()
    var windowRef by remember { mutableStateOf<Frame?>(null) }
    val strings = AppStrings.of(appState.language)

    DisposableEffect(Unit) {
        onDispose {
            controller.close()
            appScope.cancel()
        }
    }

    LaunchedEffect(windowState) {
        while (true) {
            delay(300)
            controller.updateWindowPlacement(windowPlacementFrom(windowState))
        }
    }

    fun currentStrings(): AppStrings = AppStrings.of(controller.state.value.language)

    fun saveWithDialog(): kotlinx.coroutines.Job = scope.launch {
        val currentDocument = controller.state.value.document
        val activeStrings = currentStrings()
        val chosenPath = dialogs.showSaveDialog(
            parent = windowRef,
            suggestedName = currentDocument.localizedDisplayName(activeStrings),
            currentPath = currentDocument.path,
            editorMode = currentDocument.mode,
            strings = activeStrings,
        ) ?: return@launch
        runCatching {
            controller.saveAs(chosenPath)
        }.onFailure { error ->
            dialogs.showError(
                parent = windowRef,
                strings = activeStrings,
                message = error.message ?: activeStrings[StringKey.ErrorSaveFailed],
            )
        }
    }

    fun openWithDialog() {
        scope.launch {
            val activeStrings = currentStrings()
            val selectedPath = dialogs.showOpenDialog(
                parent = windowRef,
                strings = activeStrings,
            )
            if (selectedPath != null) {
                runCatching { controller.openDocument(selectedPath) }
                    .onFailure {
                        dialogs.showError(
                            parent = windowRef,
                            strings = activeStrings,
                            message = it.message ?: activeStrings[StringKey.ErrorOpenFailed],
                        )
                    }
            }
        }
    }

    fun guarded(
        errorKey: StringKey = StringKey.ErrorActionFailed,
        action: suspend () -> Unit,
    ) {
        scope.launch {
            val currentDocument = controller.state.value.document
            val activeStrings = currentStrings()
            if (!currentDocument.isDirty) {
                runCatching { action() }
                    .onFailure {
                        dialogs.showError(
                            parent = windowRef,
                            strings = activeStrings,
                            message = it.message ?: activeStrings[errorKey],
                        )
                    }
                return@launch
            }
            when (
                dialogs.confirmSaveBeforeClosing(
                    parent = windowRef,
                    documentName = currentDocument.localizedDisplayName(activeStrings),
                    strings = activeStrings,
                )
            ) {
                SavePromptDecision.Save -> {
                    val saved = if (currentDocument.path == null) {
                        val chosenPath = dialogs.showSaveDialog(
                            parent = windowRef,
                            suggestedName = currentDocument.localizedDisplayName(activeStrings),
                            currentPath = null,
                            editorMode = currentDocument.mode,
                            strings = activeStrings,
                        ) ?: return@launch
                        runCatching { controller.saveAs(chosenPath) }.isSuccess
                    } else {
                        runCatching { controller.save() }.getOrElse {
                            dialogs.showError(
                                parent = windowRef,
                                strings = activeStrings,
                                message = it.message ?: activeStrings[StringKey.ErrorSaveFailed],
                            )
                            false
                        }
                    }
                    if (saved) {
                        runCatching { action() }
                            .onFailure {
                                dialogs.showError(
                                    parent = windowRef,
                                    strings = activeStrings,
                                    message = it.message ?: activeStrings[errorKey],
                                )
                            }
                    }
                }

                SavePromptDecision.Discard -> {
                    runCatching { action() }
                        .onFailure {
                            dialogs.showError(
                                parent = windowRef,
                                strings = activeStrings,
                                message = it.message ?: activeStrings[errorKey],
                            )
                        }
                }

                SavePromptDecision.Cancel -> Unit
            }
        }
    }

    Window(
        onCloseRequest = { guarded { applicationScope.exitApplication() } },
        title = windowTitle(
            documentName = if (appState.showStartupDialog) strings[StringKey.AppTitle] else appState.document.localizedDisplayName(strings),
            isDirty = appState.document.isDirty,
            strings = strings,
        ),
        state = windowState,
    ) {
        windowRef = window
        DesktopMenuBar(
            controller = controller,
            clipboard = clipboard,
            onNew = { guarded { controller.showStartupDialog() } },
            onOpen = {
                guarded(errorKey = StringKey.ErrorOpenFailed) {
                    openWithDialog()
                }
            },
            onSave = {
                if (!controller.canSave()) {
                    saveWithDialog()
                } else {
                    scope.launch {
                        val activeStrings = currentStrings()
                        runCatching { controller.save() }
                            .onFailure {
                                dialogs.showError(
                                    parent = windowRef,
                                    strings = activeStrings,
                                    message = it.message ?: activeStrings[StringKey.ErrorSaveFailed],
                                )
                            }
                    }
                }
            },
            onSaveAs = { saveWithDialog() },
            onClose = { guarded { applicationScope.exitApplication() } },
            onQuit = { guarded { applicationScope.exitApplication() } },
            onAbout = { dialogs.showAbout(windowRef, currentStrings()) },
            onOpenRecent = { path ->
                guarded(errorKey = StringKey.ErrorOpenFailed) {
                    controller.openDocument(path)
                }
            },
        )

        NotepadApp(
            controller = controller,
            onStartupOpenFile = ::openWithDialog,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FrameWindowScope.DesktopMenuBar(
    controller: NotepadController,
    clipboard: DesktopClipboardService,
    onNew: () -> Unit,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    onSaveAs: () -> Unit,
    onClose: () -> Unit,
    onQuit: () -> Unit,
    onAbout: () -> Unit,
    onOpenRecent: (String) -> Unit,
) {
    val state by controller.state.collectAsState()
    val strings = AppStrings.of(state.language)
    val previewEnabled = state.document.mode.supportsPreview

    fun copySelection() {
        controller.selectedText()?.let(clipboard::setText)
    }

    fun cutSelection() {
        controller.selectedText()?.let { selection ->
            clipboard.setText(selection)
            controller.deleteSelection()
        }
    }

    fun pasteSelection() {
        clipboard.getText()?.let(controller::replaceSelectionWith)
    }

    MenuBar {
        Menu(strings[StringKey.MenuFile]) {
            Item(strings[StringKey.ActionNew], onClick = onNew, shortcut = appShortcut(Key.N))
            Item(strings[StringKey.ActionOpen], onClick = onOpen, shortcut = appShortcut(Key.O))
            Item(strings[StringKey.ActionSave], onClick = onSave, shortcut = appShortcut(Key.S))
            Item(strings[StringKey.ActionSaveAs], onClick = onSaveAs, shortcut = appShortcut(Key.S, shift = true))
            Separator()
            Menu(strings[StringKey.MenuRecentFiles]) {
                if (state.recentFiles.isEmpty()) {
                    Item(strings[StringKey.RecentFilesEmpty], onClick = {}, enabled = false)
                } else {
                    state.recentFiles.forEach { recentFile ->
                        Item(recentFile.displayName, onClick = { onOpenRecent(recentFile.path) })
                    }
                }
            }
            Separator()
            Item(strings[StringKey.ActionClose], onClick = onClose, shortcut = appShortcut(Key.W))
            Item(strings[StringKey.ActionQuit], onClick = onQuit, shortcut = appShortcut(Key.Q))
        }

        Menu(strings[StringKey.MenuEdit]) {
            Item(strings[StringKey.ActionUndo], onClick = controller::undo, shortcut = appShortcut(Key.Z))
            Item(strings[StringKey.ActionRedo], onClick = controller::redo, shortcut = appShortcut(Key.Z, shift = true))
            Separator()
            Item(strings[StringKey.ActionCut], onClick = ::cutSelection, shortcut = appShortcut(Key.X))
            Item(strings[StringKey.ActionCopy], onClick = ::copySelection, shortcut = appShortcut(Key.C))
            Item(strings[StringKey.ActionPaste], onClick = ::pasteSelection, shortcut = appShortcut(Key.V))
            Item(strings[StringKey.ActionSelectAll], onClick = controller::selectAll, shortcut = appShortcut(Key.A))
            Separator()
            Item(strings[StringKey.ActionFind], onClick = controller::showFindReplace, shortcut = appShortcut(Key.F))
            Item(strings[StringKey.ActionReplace], onClick = controller::showFindReplace)
        }

        Menu(strings[StringKey.MenuView]) {
            checkedItem(
                label = strings[StringKey.ViewEditorOnly],
                checked = state.viewMode == ViewMode.EditorOnly,
                onClick = { controller.setViewMode(ViewMode.EditorOnly) },
            )
            checkedItem(
                label = strings[StringKey.ViewSplitView],
                checked = state.viewMode == ViewMode.Split,
                enabled = previewEnabled,
                onClick = { controller.setViewMode(ViewMode.Split) },
            )
            checkedItem(
                label = strings[StringKey.ViewPreviewOnly],
                checked = state.viewMode == ViewMode.PreviewOnly,
                enabled = previewEnabled,
                onClick = { controller.setViewMode(ViewMode.PreviewOnly) },
            )
            Separator()
            Item(
                strings[StringKey.ViewTogglePreview],
                onClick = controller::togglePreview,
                enabled = previewEnabled,
            )
            Item(
                text = if (state.softWrap) strings[StringKey.ViewTurnSoftWrapOff] else strings[StringKey.ViewTurnSoftWrapOn],
                onClick = controller::toggleSoftWrap,
            )
        }

        Menu(strings[StringKey.MenuLanguage]) {
            checkedItem(
                label = strings[StringKey.LanguageEnglish],
                checked = state.language == AppLanguage.EN,
                onClick = { controller.setLanguage(AppLanguage.EN) },
            )
            checkedItem(
                label = strings[StringKey.LanguageKorean],
                checked = state.language == AppLanguage.KO,
                onClick = { controller.setLanguage(AppLanguage.KO) },
            )
        }

        Menu(strings[StringKey.MenuHelp]) {
            Item(strings[StringKey.ActionAbout], onClick = onAbout)
        }
    }
}

@Composable
private fun rememberDesktopWindowState(preference: WindowPlacementPreference) = rememberWindowState(
    width = preference.widthDp.dp,
    height = preference.heightDp.dp,
    position = if (preference.xDp != null && preference.yDp != null) {
        WindowPosition(preference.xDp.dp, preference.yDp.dp)
    } else {
        WindowPosition.PlatformDefault
    },
)

private fun windowPlacementFrom(windowState: androidx.compose.ui.window.WindowState): WindowPlacementPreference {
    val position = windowState.position
    val x = (position as? WindowPosition.Absolute)?.x?.value?.toInt()
    val y = (position as? WindowPosition.Absolute)?.y?.value?.toInt()
    return WindowPlacementPreference(
        widthDp = windowState.size.width.value.toInt(),
        heightDp = windowState.size.height.value.toInt(),
        xDp = x,
        yDp = y,
    )
}

private fun windowTitle(
    documentName: String,
    isDirty: Boolean,
    strings: AppStrings,
): String {
    val appTitle = strings[StringKey.AppTitle]
    val baseTitle = if (documentName == appTitle) {
        appTitle
    } else {
        strings.format(
            StringKey.WindowTitle,
            documentName,
            appTitle,
        )
    }
    return if (isDirty) {
        "• $baseTitle"
    } else {
        baseTitle
    }
}

@Composable
private fun MenuScope.checkedItem(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Item(
        text = if (checked) "✓ $label" else label,
        onClick = onClick,
        enabled = enabled,
    )
}

private fun appShortcut(
    key: Key,
    shift: Boolean = false,
) = KeyShortcut(
    key = key,
    meta = isMacOs,
    ctrl = !isMacOs,
    shift = shift,
)
