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
import androidx.compose.runtime.snapshotFlow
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
import com.notepad.app.core.isSupportedEditorPath
import com.notepad.app.core.localizedDisplayName
import com.notepad.app.ui.NotepadApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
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

    DisposableEffect(windowState) {
        onDispose {
            controller.updateWindowPlacement(windowPlacementFrom(windowState))
        }
    }

    LaunchedEffect(windowState) {
        snapshotFlow { windowPlacementFrom(windowState) }
            .distinctUntilChanged()
            .debounce(250)
            .collect(controller::updateWindowPlacement)
    }

    fun currentStrings(): AppStrings = AppStrings.of(controller.state.value.language)

    fun openPath(path: String) {
        val activeStrings = currentStrings()
        if (!isSupportedEditorPath(path)) {
            dialogs.showUnsupportedFileType(
                parent = windowRef,
                strings = activeStrings,
            )
            return
        }

        scope.launch {
            runCatching { controller.openDocument(path) }
                .onFailure {
                    dialogs.showError(
                        parent = windowRef,
                        strings = activeStrings,
                        message = it.message ?: activeStrings[StringKey.ErrorOpenFailed],
                    )
                }
        }
    }

    suspend fun saveCurrentDocumentWithPrompt(): Boolean {
        val currentDocument = controller.state.value.document
        val activeStrings = currentStrings()
        val chosenPath = dialogs.showSaveDialog(
            parent = windowRef,
            suggestedName = currentDocument.localizedDisplayName(activeStrings),
            currentPath = currentDocument.path,
            editorMode = currentDocument.mode,
            strings = activeStrings,
        ) ?: return false
        return runCatching {
            controller.saveAs(chosenPath)
        }.onFailure { error ->
            dialogs.showError(
                parent = windowRef,
                strings = activeStrings,
                message = error.message ?: activeStrings[StringKey.ErrorSaveFailed],
            )
        }.isSuccess
    }

    fun saveWithDialog(): kotlinx.coroutines.Job = scope.launch {
        saveCurrentDocumentWithPrompt()
    }

    fun openWithDialog() {
        scope.launch {
            val activeStrings = currentStrings()
            val selectedPath = dialogs.showOpenDialog(
                parent = windowRef,
                strings = activeStrings,
            )
            selectedPath?.let(::openPath)
        }
    }

    suspend fun saveCurrentDocument(): Boolean {
        val activeStrings = currentStrings()
        return if (!controller.canSave()) {
            saveCurrentDocumentWithPrompt()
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
    }

    suspend fun ensureTabCanClose(tabId: Long): Boolean {
        val previousActiveTabId = controller.state.value.activeTabId
        controller.selectTab(tabId)
        val currentDocument = controller.state.value.document
        val activeStrings = currentStrings()
        if (!currentDocument.isDirty) {
            return true
        }

        val result = when (
            dialogs.confirmSaveBeforeClosing(
                parent = windowRef,
                documentName = currentDocument.localizedDisplayName(activeStrings),
                strings = activeStrings,
            )
        ) {
            SavePromptDecision.Save -> saveCurrentDocument()
            SavePromptDecision.Discard -> true
            SavePromptDecision.Cancel -> false
        }
        if (!result && previousActiveTabId != tabId && controller.state.value.tabs.any { it.id == previousActiveTabId }) {
            controller.selectTab(previousActiveTabId)
        }
        return result
    }

    fun requestCloseTab(tabId: Long) {
        scope.launch {
            val previousActiveTabId = controller.state.value.activeTabId
            if (!ensureTabCanClose(tabId)) {
                return@launch
            }
            controller.closeTab(tabId)
            if (previousActiveTabId != tabId && controller.state.value.tabs.any { it.id == previousActiveTabId }) {
                controller.selectTab(previousActiveTabId)
            }
        }
    }

    fun requestExit() {
        scope.launch {
            val originalActiveTabId = controller.state.value.activeTabId
            val tabIds = controller.state.value.tabs.map { it.id }
            for (tabId in tabIds) {
                if (controller.state.value.tabs.none { it.id == tabId }) {
                    continue
                }
                if (!ensureTabCanClose(tabId)) {
                    if (controller.state.value.tabs.any { it.id == originalActiveTabId }) {
                        controller.selectTab(originalActiveTabId)
                    }
                    return@launch
                }
            }
            if (controller.state.value.tabs.any { it.id == originalActiveTabId }) {
                controller.selectTab(originalActiveTabId)
            }
            applicationScope.exitApplication()
        }
    }

    Window(
        onCloseRequest = ::requestExit,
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
            onNew = controller::showStartupDialog,
            onOpen = ::openWithDialog,
            onSave = {
                scope.launch {
                    saveCurrentDocument()
                }
            },
            onSaveAs = { saveWithDialog() },
            onClose = { requestCloseTab(controller.state.value.activeTabId) },
            onQuit = ::requestExit,
            onAbout = { dialogs.showAbout(windowRef, currentStrings()) },
            onOpenRecent = ::openPath,
        )

        NotepadApp(
            controller = controller,
            onStartupOpenFile = ::openWithDialog,
            onNewFile = controller::showStartupDialog,
            onOpenFile = ::openWithDialog,
            onSaveFile = {
                scope.launch {
                    saveCurrentDocument()
                }
            },
            onOpenPath = ::openPath,
            onRequestCloseTab = ::requestCloseTab,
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
    val modalBlocked = state.showStartupDialog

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
            Item(strings[StringKey.ActionNew], onClick = onNew, shortcut = appShortcut(Key.N), enabled = !modalBlocked)
            Item(strings[StringKey.ActionOpen], onClick = onOpen, shortcut = appShortcut(Key.O), enabled = !modalBlocked)
            Item(strings[StringKey.ActionSave], onClick = onSave, shortcut = appShortcut(Key.S), enabled = !modalBlocked)
            Item(
                strings[StringKey.ActionSaveAs],
                onClick = onSaveAs,
                shortcut = appShortcut(Key.S, shift = true),
                enabled = !modalBlocked,
            )
            Separator()
            Menu(strings[StringKey.MenuRecentFiles]) {
                if (state.recentFiles.isEmpty()) {
                    Item(strings[StringKey.RecentFilesEmpty], onClick = {}, enabled = false)
                } else {
                    state.recentFiles.forEach { recentFile ->
                        Item(
                            recentFile.displayName,
                            onClick = { onOpenRecent(recentFile.path) },
                            enabled = !modalBlocked,
                        )
                    }
                }
            }
            Separator()
            Item(strings[StringKey.ActionClose], onClick = onClose, shortcut = appShortcut(Key.W), enabled = !modalBlocked)
            Item(strings[StringKey.ActionQuit], onClick = onQuit, shortcut = appShortcut(Key.Q), enabled = !modalBlocked)
        }

        Menu(strings[StringKey.MenuEdit]) {
            Item(strings[StringKey.ActionUndo], onClick = controller::undo, shortcut = appShortcut(Key.Z), enabled = !modalBlocked)
            Item(
                strings[StringKey.ActionRedo],
                onClick = controller::redo,
                shortcut = appShortcut(Key.Z, shift = true),
                enabled = !modalBlocked,
            )
            Separator()
            Item(strings[StringKey.ActionCut], onClick = ::cutSelection, shortcut = appShortcut(Key.X), enabled = !modalBlocked)
            Item(strings[StringKey.ActionCopy], onClick = ::copySelection, shortcut = appShortcut(Key.C), enabled = !modalBlocked)
            Item(strings[StringKey.ActionPaste], onClick = ::pasteSelection, shortcut = appShortcut(Key.V), enabled = !modalBlocked)
            Item(strings[StringKey.ActionSelectAll], onClick = controller::selectAll, shortcut = appShortcut(Key.A), enabled = !modalBlocked)
            Separator()
            Item(strings[StringKey.ActionFind], onClick = controller::showFindReplace, shortcut = appShortcut(Key.F), enabled = !modalBlocked)
            Item(strings[StringKey.ActionReplace], onClick = controller::showFindReplace, enabled = !modalBlocked)
        }

        Menu(strings[StringKey.MenuView]) {
            checkedItem(
                label = strings[StringKey.ViewEditorOnly],
                checked = state.viewMode == ViewMode.EditorOnly,
                enabled = !modalBlocked,
                onClick = { controller.setViewMode(ViewMode.EditorOnly) },
            )
            checkedItem(
                label = strings[StringKey.ViewSplitView],
                checked = state.viewMode == ViewMode.Split,
                enabled = previewEnabled && !modalBlocked,
                onClick = { controller.setViewMode(ViewMode.Split) },
            )
            checkedItem(
                label = strings[StringKey.ViewPreviewOnly],
                checked = state.viewMode == ViewMode.PreviewOnly,
                enabled = previewEnabled && !modalBlocked,
                onClick = { controller.setViewMode(ViewMode.PreviewOnly) },
            )
            Separator()
            Item(
                strings[StringKey.ViewTogglePreview],
                onClick = controller::togglePreview,
                enabled = previewEnabled && !modalBlocked,
            )
            Item(
                text = if (state.softWrap) strings[StringKey.ViewTurnSoftWrapOff] else strings[StringKey.ViewTurnSoftWrapOn],
                onClick = controller::toggleSoftWrap,
                enabled = !modalBlocked,
            )
        }

        Menu(strings[StringKey.MenuLanguage]) {
            checkedItem(
                label = strings[StringKey.LanguageEnglish],
                checked = state.language == AppLanguage.EN,
                enabled = !modalBlocked,
                onClick = { controller.setLanguage(AppLanguage.EN) },
            )
            checkedItem(
                label = strings[StringKey.LanguageKorean],
                checked = state.language == AppLanguage.KO,
                enabled = !modalBlocked,
                onClick = { controller.setLanguage(AppLanguage.KO) },
            )
        }

        Menu(strings[StringKey.MenuHelp]) {
            Item(strings[StringKey.ActionAbout], onClick = onAbout, enabled = !modalBlocked)
        }
    }
}

@Composable
private fun rememberDesktopWindowState(preference: WindowPlacementPreference) = rememberWindowState(
    width = preference.widthDp.coerceIn(720, 4096).dp,
    height = preference.heightDp.coerceIn(520, 3072).dp,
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
        widthDp = windowState.size.width.value.toInt().coerceIn(720, 4096),
        heightDp = windowState.size.height.value.toInt().coerceIn(520, 3072),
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
