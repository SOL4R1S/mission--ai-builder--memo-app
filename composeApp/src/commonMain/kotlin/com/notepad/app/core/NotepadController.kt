package com.notepad.app.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RecentFileEntry(
    val path: String,
    val displayName: String = displayNameForPath(path),
)

data class DocumentState(
    val mode: EditorMode = EditorMode.MARKDOWN,
    val path: String? = null,
    val displayName: String = mode.defaultFileName(),
    val savedText: String = "",
    val isDirty: Boolean = false,
    val lastKnownDiskModifiedAtMillis: Long? = null,
)

data class EditorStatus(
    val line: Int = 1,
    val column: Int = 1,
    val wordCount: Int = 0,
    val characterCount: Int = 0,
)

data class FindReplaceState(
    val isVisible: Boolean = false,
    val query: String = "",
    val replacement: String = "",
    val caseSensitive: Boolean = false,
    val wholeWord: Boolean = false,
    val matchCount: Int = 0,
    val currentMatchIndex: Int = -1,
    val matches: List<TextRange> = emptyList(),
)

data class ExternalChangeNotice(
    val path: String,
    val lastModifiedAtMillis: Long,
)

data class EditorTabState(
    val id: Long,
    val document: DocumentState,
)

data class AppState(
    val language: AppLanguage = AppLanguage.EN,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val document: DocumentState = DocumentState(),
    val preview: MarkdownDocument = MarkdownDocument.Empty,
    val viewMode: ViewMode = ViewMode.EditorOnly,
    val softWrap: Boolean = true,
    val fontSizeSp: Int = DEFAULT_FONT_SIZE,
    val tabSize: Int = DEFAULT_TAB_SIZE,
    val syntaxLanguage: SyntaxLanguage = SyntaxLanguage.MARKDOWN,
    val tabs: List<EditorTabState> = emptyList(),
    val activeTabId: Long = 0L,
    val showSettingsPanel: Boolean = false,
    val showStartupDialog: Boolean = true,
    val skipStartupDialog: Boolean = false,
    val recentFiles: List<RecentFileEntry> = emptyList(),
    val status: EditorStatus = EditorStatus(),
    val findReplace: FindReplaceState = FindReplaceState(),
    val externalChange: ExternalChangeNotice? = null,
    val windowPlacement: WindowPlacementPreference = WindowPlacementPreference(),
)

private data class TabSession(
    val id: Long,
    val document: DocumentState,
    val editorValue: TextFieldValue = TextFieldValue(""),
    val preview: MarkdownDocument = MarkdownDocument.Empty,
)

private const val DEFAULT_FONT_SIZE = 14
private const val DEFAULT_TAB_SIZE = 4
private const val MIN_FONT_SIZE = 12
private const val MAX_FONT_SIZE = 24
private const val MIN_TAB_SIZE = 2
private const val MAX_TAB_SIZE = 8

@OptIn(FlowPreview::class)
class NotepadController(
    private val fileGateway: DocumentFileGateway,
    private val settingsStore: SettingsStore,
    private val markdownService: MarkdownService,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val watchExternalChanges: Boolean = true,
    initialSettings: AppSettings = settingsStore.load(),
) {
    companion object {
        private const val MAX_RECENT_FILES = 10
        private const val MAX_HISTORY_ENTRIES = 250
        private const val PREVIEW_DEBOUNCE_MS = 200L
        private const val DISK_POLL_MS = 2_000L
    }

    private val normalizedFontSize = initialSettings.fontSizeSp.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)
    private val normalizedTabSize = initialSettings.tabSize.coerceIn(MIN_TAB_SIZE, MAX_TAB_SIZE)
    private val initialDocument = blankDocument(initialSettings.editorMode)
    private val initialTabId = 1L

    var editorValue by mutableStateOf(TextFieldValue(""))
        private set

    private val tabSessions = mutableListOf(
        TabSession(
            id = initialTabId,
            document = initialDocument,
            editorValue = TextFieldValue(""),
            preview = MarkdownDocument.Empty,
        )
    )
    private var nextTabId = initialTabId + 1

    private val _state = MutableStateFlow(
        AppState(
            language = initialSettings.language,
            themeMode = initialSettings.themeMode,
            document = initialDocument,
            viewMode = initialSettings.editorMode.coerceViewMode(initialSettings.viewMode),
            softWrap = initialSettings.softWrap,
            fontSizeSp = normalizedFontSize,
            tabSize = normalizedTabSize,
            syntaxLanguage = initialDocument.syntaxLanguage(),
            tabs = listOf(EditorTabState(initialTabId, initialDocument)),
            activeTabId = initialTabId,
            showStartupDialog = !initialSettings.skipStartupDialog,
            skipStartupDialog = initialSettings.skipStartupDialog,
            recentFiles = initialSettings.recentFiles.map(::RecentFileEntry),
            windowPlacement = initialSettings.windowPlacement,
        )
    )
    val state: StateFlow<AppState> = _state.asStateFlow()

    private var diskWatcherJob: Job? = null
    private val observerJobs = mutableListOf<Job>()
    private val undoHistory = ArrayDeque<TextFieldValue>()
    private val redoHistory = ArrayDeque<TextFieldValue>()
    private var cachedFindText: String? = null
    private var cachedFindQuery: String = ""
    private var cachedFindCaseSensitive: Boolean = false
    private var cachedFindWholeWord: Boolean = false
    private var cachedFindMatches: List<TextRange> = emptyList()

    init {
        observeEditor()
        observePreview()
        if (watchExternalChanges) {
            observeDiskWatcher()
        }
    }

    fun currentText(): String = editorValue.text

    fun currentSelection(): TextRange = editorValue.selection

    fun canSave(): Boolean = state.value.document.path != null

    fun currentLanguage(): AppLanguage = state.value.language

    fun currentEditorMode(): EditorMode = state.value.document.mode

    fun canUndo(): Boolean = undoHistory.isNotEmpty()

    fun canRedo(): Boolean = redoHistory.isNotEmpty()

    fun hasTab(tabId: Long): Boolean = tabSessions.any { it.id == tabId }

    fun onEditorValueChange(newValue: TextFieldValue) {
        updateEditorValue(
            newValue = newValue,
            recordHistory = newValue.text != editorValue.text,
            clearRedo = newValue.text != editorValue.text,
        )
    }

    fun showStartupDialog() {
        _state.value = _state.value.copy(showStartupDialog = true)
    }

    fun dismissStartupDialog() {
        if (!state.value.showStartupDialog) {
            return
        }
        _state.value = _state.value.copy(showStartupDialog = false)
    }

    fun setSkipStartupDialog(skip: Boolean) {
        if (skip == state.value.skipStartupDialog) {
            return
        }
        _state.value = _state.value.copy(skipStartupDialog = skip)
        persistSettings()
    }

    fun newDocument(mode: EditorMode = EditorMode.MARKDOWN) {
        val reuseActive = shouldReuseActiveTab()
        if (!reuseActive) {
            storeActiveTabSession()
        }
        val session = TabSession(
            id = if (reuseActive) state.value.activeTabId else nextTabId++,
            document = blankDocument(mode),
            editorValue = TextFieldValue(""),
            preview = MarkdownDocument.Empty,
        )
        loadTabSession(
            session = session,
            viewMode = mode.defaultViewMode,
            showStartupDialog = false,
            clearHistory = true,
        )
        persistSettings()
    }

    suspend fun openDocument(path: String) {
        val openedDocument = withContext(ioDispatcher) {
            fileGateway.open(path)
        }
        val existingTab = tabSessions.firstOrNull { it.document.path == openedDocument.path }
        if (existingTab != null) {
            selectTab(existingTab.id)
            _state.value = _state.value.copy(recentFiles = updateRecentFiles(openedDocument.path))
            persistSettings()
            return
        }

        val reuseActive = shouldReuseActiveTab()
        if (!reuseActive) {
            storeActiveTabSession()
        }
        val session = sessionForOpenedDocument(
            openedDocument = openedDocument,
            tabId = if (reuseActive) state.value.activeTabId else nextTabId++,
        )
        loadTabSession(
            session = session,
            viewMode = session.document.mode.defaultViewMode,
            recentFiles = updateRecentFiles(openedDocument.path),
            showStartupDialog = false,
            clearHistory = true,
        )
        persistSettings()
    }

    suspend fun reloadFromDisk() {
        val path = state.value.document.path ?: return
        val openedDocument = withContext(ioDispatcher) {
            fileGateway.open(path)
        }
        val session = sessionForOpenedDocument(
            openedDocument = openedDocument,
            tabId = state.value.activeTabId,
        )
        loadTabSession(
            session = session,
            viewMode = session.document.mode.coerceViewMode(state.value.viewMode),
            showStartupDialog = false,
            clearHistory = true,
        )
        persistSettings()
    }

    fun dismissExternalChange() {
        val notice = state.value.externalChange ?: return
        _state.value = _state.value.copy(
            externalChange = null,
            document = _state.value.document.copy(lastKnownDiskModifiedAtMillis = notice.lastModifiedAtMillis),
        )
        syncActiveTabState()
    }

    suspend fun save(): Boolean {
        val path = state.value.document.path ?: return false
        saveToPath(path)
        return true
    }

    suspend fun saveAs(path: String) {
        saveToPath(path)
    }

    fun selectTab(tabId: Long) {
        if (tabId == state.value.activeTabId) {
            return
        }
        storeActiveTabSession()
        val session = tabSessions.firstOrNull { it.id == tabId } ?: return
        loadExistingSession(session, clearHistory = true)
        persistSettings()
    }

    fun activateTab(tabId: Long) {
        selectTab(tabId)
    }

    fun closeTab(tabId: Long) {
        val index = tabSessions.indexOfFirst { it.id == tabId }
        if (index == -1) {
            return
        }

        val activeId = state.value.activeTabId
        if (tabId == activeId) {
            storeActiveTabSession()
        }

        tabSessions.removeAt(index)
        if (tabSessions.isEmpty()) {
            val replacement = TabSession(
                id = nextTabId++,
                document = blankDocument(state.value.document.mode),
                editorValue = TextFieldValue(""),
                preview = MarkdownDocument.Empty,
            )
            loadTabSession(
                session = replacement,
                viewMode = replacement.document.mode.defaultViewMode,
                showStartupDialog = true,
                clearHistory = true,
            )
            persistSettings()
            return
        }

        if (tabId == activeId) {
            val nextSession = tabSessions.getOrNull(index.coerceAtMost(tabSessions.lastIndex))
                ?: tabSessions.last()
            loadExistingSession(nextSession, clearHistory = true)
        } else {
            _state.value = _state.value.copy(tabs = buildTabStates())
        }
        persistSettings()
    }

    fun closeCurrentTab() {
        closeTab(state.value.activeTabId)
    }

    fun setViewMode(viewMode: ViewMode) {
        val coercedViewMode = currentEditorMode().coerceViewMode(viewMode)
        _state.value = _state.value.copy(viewMode = coercedViewMode)
        persistSettings()
    }

    fun togglePreview() {
        if (!currentEditorMode().supportsPreview) {
            setViewMode(ViewMode.EditorOnly)
            return
        }
        setViewMode(
            when (state.value.viewMode) {
                ViewMode.EditorOnly -> ViewMode.Split
                ViewMode.Split -> ViewMode.EditorOnly
                ViewMode.PreviewOnly -> ViewMode.EditorOnly
            }
        )
    }

    fun setSoftWrap(enabled: Boolean) {
        _state.value = _state.value.copy(softWrap = enabled)
        persistSettings()
    }

    fun toggleSoftWrap() {
        setSoftWrap(!state.value.softWrap)
    }

    fun setLanguage(language: AppLanguage) {
        if (language == state.value.language) {
            return
        }
        _state.value = _state.value.copy(language = language)
        persistSettings()
    }

    fun setThemeMode(themeMode: ThemeMode) {
        if (themeMode == state.value.themeMode) {
            return
        }
        _state.value = _state.value.copy(themeMode = themeMode)
        persistSettings()
    }

    fun setFontSizeSp(fontSizeSp: Int) {
        val normalized = fontSizeSp.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)
        if (normalized == state.value.fontSizeSp) {
            return
        }
        _state.value = _state.value.copy(fontSizeSp = normalized)
        persistSettings()
    }

    fun adjustFontSize(delta: Int) {
        setFontSizeSp(state.value.fontSizeSp + delta)
    }

    fun setTabSize(tabSize: Int) {
        val normalized = tabSize.coerceIn(MIN_TAB_SIZE, MAX_TAB_SIZE)
        if (normalized == state.value.tabSize) {
            return
        }
        _state.value = _state.value.copy(tabSize = normalized)
        persistSettings()
    }

    fun adjustTabSize(delta: Int) {
        setTabSize(state.value.tabSize + delta)
    }

    fun showSettings() {
        setSettingsPanelVisible(true)
    }

    fun hideSettings() {
        setSettingsPanelVisible(false)
    }

    fun toggleSettingsPanel() {
        _state.value = _state.value.copy(showSettingsPanel = !_state.value.showSettingsPanel)
    }

    fun setSettingsPanelVisible(visible: Boolean) {
        if (visible == state.value.showSettingsPanel) {
            return
        }
        _state.value = _state.value.copy(showSettingsPanel = visible)
    }

    fun updateWindowPlacement(windowPlacement: WindowPlacementPreference) {
        if (windowPlacement == state.value.windowPlacement) {
            return
        }
        _state.value = _state.value.copy(windowPlacement = windowPlacement)
        persistSettings()
    }

    fun showFindReplace() {
        _state.value = _state.value.copy(
            findReplace = _state.value.findReplace.copy(isVisible = true)
        )
        refreshDerivedState()
    }

    fun hideFindReplace() {
        _state.value = _state.value.copy(
            findReplace = _state.value.findReplace.copy(isVisible = false)
        )
    }

    fun updateFindQuery(query: String) {
        _state.value = _state.value.copy(
            findReplace = _state.value.findReplace.copy(query = query)
        )
        refreshDerivedState()
    }

    fun updateReplacementText(replacement: String) {
        _state.value = _state.value.copy(
            findReplace = _state.value.findReplace.copy(replacement = replacement)
        )
    }

    fun setFindCaseSensitive(enabled: Boolean) {
        if (enabled == state.value.findReplace.caseSensitive) {
            return
        }
        _state.value = _state.value.copy(
            findReplace = _state.value.findReplace.copy(caseSensitive = enabled)
        )
        refreshDerivedState()
    }

    fun setFindWholeWord(enabled: Boolean) {
        if (enabled == state.value.findReplace.wholeWord) {
            return
        }
        _state.value = _state.value.copy(
            findReplace = _state.value.findReplace.copy(wholeWord = enabled)
        )
        refreshDerivedState()
    }

    fun undo() {
        val previous = undoHistory.removeLastOrNull() ?: return
        pushHistory(redoHistory, snapshotEditorValue(editorValue))
        editorValue = sanitizeTextFieldValue(previous)
        refreshDerivedState()
    }

    fun redo() {
        val next = redoHistory.removeLastOrNull() ?: return
        pushHistory(undoHistory, snapshotEditorValue(editorValue))
        editorValue = sanitizeTextFieldValue(next)
        refreshDerivedState()
    }

    fun findNext() {
        val matches = currentMatches()
        if (matches.isEmpty()) {
            return
        }
        val currentSelection = editorValue.selection.normalized()
        val nextIndex = matches.indexOfFirst { it.start > currentSelection.end }.let { index ->
            if (index == -1) 0 else index
        }
        selectMatch(matches, nextIndex)
    }

    fun findPrevious() {
        val matches = currentMatches()
        if (matches.isEmpty()) {
            return
        }
        val currentSelection = editorValue.selection.normalized()
        val previousIndex = matches.indexOfLast { it.end < currentSelection.start }.let { index ->
            if (index == -1) matches.lastIndex else index
        }
        selectMatch(matches, previousIndex)
    }

    fun replaceCurrentMatch() {
        val matches = currentMatches()
        if (matches.isEmpty()) {
            return
        }

        val selection = editorValue.selection.normalized()
        val currentIndex = matches.indexOfFirst { it == selection }
        if (currentIndex == -1) {
            findNext()
            return
        }

        val replacement = state.value.findReplace.replacement
        replaceRange(matches[currentIndex], replacement)
        val updatedMatches = currentMatches()
        if (updatedMatches.isEmpty()) {
            refreshDerivedState()
            return
        }
        selectMatch(updatedMatches, currentIndex.coerceAtMost(updatedMatches.lastIndex))
    }

    fun replaceAllMatches() {
        val matches = currentMatches()
        if (matches.isEmpty()) {
            return
        }
        val replacement = state.value.findReplace.replacement
        var updatedText = currentText()
        matches.asReversed().forEach { match ->
            updatedText = buildString(updatedText.length - (match.end - match.start) + replacement.length) {
                append(updatedText, 0, match.start)
                append(replacement)
                append(updatedText, match.end, updatedText.length)
            }
        }
        replaceEditorText(
            text = updatedText,
            selection = TextRange(updatedText.length),
            recordHistory = updatedText != currentText(),
        )
        refreshDerivedState()
    }

    fun selectAll() {
        updateEditorValue(
            newValue = editorValue.copy(selection = TextRange(0, currentText().length)),
            recordHistory = false,
            clearRedo = false,
        )
    }

    fun selectedText(): String? {
        val selection = editorValue.selection
        if (selection.collapsed) {
            return null
        }
        return currentText().substring(selection.min, selection.max)
    }

    fun replaceSelectionWith(text: String) {
        replaceRange(editorValue.selection, text)
    }

    fun deleteSelection() {
        if (editorValue.selection.collapsed) {
            return
        }
        replaceSelectionWith("")
    }

    fun clearDocument() {
        replaceEditorText("", recordHistory = true)
    }

    fun close() {
        diskWatcherJob?.cancel()
        observerJobs.forEach(Job::cancel)
        observerJobs.clear()
    }

    private fun observeEditor() {
        observerJobs += scope.launch {
            snapshotFlow { editorSnapshot() }
                .collect {
                    refreshDerivedState()
                }
        }
    }

    private fun observePreview() {
        observerJobs += scope.launch {
            snapshotFlow { currentText() to state.value.document.mode }
                .debounce(PREVIEW_DEBOUNCE_MS)
                .distinctUntilChanged()
                .collectLatest { (text, mode) ->
                    val rendered = when (mode) {
                        EditorMode.MARKDOWN -> withContext(ioDispatcher) {
                            markdownService.render(text)
                        }

                        EditorMode.TEXT -> MarkdownDocument.Empty
                        EditorMode.HTML -> if (text.isBlank()) {
                            MarkdownDocument.Empty
                        } else {
                            MarkdownDocument(html = text)
                        }
                    }
                    _state.value = _state.value.copy(preview = rendered)
                    syncActiveTabState()
                }
        }
    }

    private fun observeDiskWatcher() {
        observerJobs += scope.launch {
            state.map { it.document.path to it.document.lastKnownDiskModifiedAtMillis }
                .distinctUntilChanged()
                .collectLatest { (path, lastKnownTimestamp) ->
                    diskWatcherJob?.cancel()
                    if (path == null || lastKnownTimestamp == null) {
                        return@collectLatest
                    }
                    diskWatcherJob = launch {
                        while (true) {
                            delay(DISK_POLL_MS)
                            val onDisk = withContext(ioDispatcher) { fileGateway.lastModified(path) } ?: continue
                            val currentState = state.value
                            val knownTimestamp = currentState.document.lastKnownDiskModifiedAtMillis ?: continue
                            if (onDisk == knownTimestamp) {
                                continue
                            }
                            if (currentState.document.isDirty) {
                                _state.value = currentState.copy(
                                    externalChange = ExternalChangeNotice(path = path, lastModifiedAtMillis = onDisk)
                                )
                            } else {
                                reloadFromDisk()
                            }
                            break
                        }
                    }
                }
        }
    }

    private suspend fun saveToPath(path: String) {
        val text = currentText()
        val savedDocument = withContext(ioDispatcher) {
            fileGateway.save(path, text)
        }
        val mode = EditorMode.fromPath(savedDocument.path)
        _state.value = _state.value.copy(
            document = state.value.document.copy(
                mode = mode,
                path = savedDocument.path,
                displayName = displayNameForPath(savedDocument.path),
                savedText = text,
                isDirty = false,
                lastKnownDiskModifiedAtMillis = savedDocument.lastModifiedAtMillis,
            ),
            viewMode = mode.coerceViewMode(state.value.viewMode),
            recentFiles = updateRecentFiles(savedDocument.path),
            externalChange = null,
            showStartupDialog = false,
            syntaxLanguage = syntaxLanguageFor(savedDocument.path, mode),
        )
        persistSettings()
        refreshDerivedState()
    }

    private fun blankDocument(mode: EditorMode): DocumentState {
        return DocumentState(
            mode = mode,
            displayName = mode.defaultFileName(),
        )
    }

    private fun shouldReuseActiveTab(): Boolean {
        val currentDocument = state.value.document
        return currentDocument.path == null &&
            !currentDocument.isDirty &&
            currentText().isBlank()
    }

    private fun sessionForOpenedDocument(
        openedDocument: OpenedDocument,
        tabId: Long,
    ): TabSession {
        val mode = EditorMode.fromPath(openedDocument.path)
        return TabSession(
            id = tabId,
            document = DocumentState(
                mode = mode,
                path = openedDocument.path,
                displayName = displayNameForPath(openedDocument.path),
                savedText = openedDocument.content,
                isDirty = false,
                lastKnownDiskModifiedAtMillis = openedDocument.lastModifiedAtMillis,
            ),
            editorValue = TextFieldValue(openedDocument.content),
            preview = if (mode == EditorMode.HTML && openedDocument.content.isNotBlank()) {
                MarkdownDocument(html = openedDocument.content)
            } else {
                MarkdownDocument.Empty
            },
        )
    }

    private fun loadExistingSession(
        session: TabSession,
        clearHistory: Boolean,
    ) {
        editorValue = sanitizeTextFieldValue(session.editorValue)
        if (clearHistory) {
            undoHistory.clear()
            redoHistory.clear()
        }
        _state.value = _state.value.copy(
            document = session.document,
            preview = session.preview,
            viewMode = session.document.mode.coerceViewMode(state.value.viewMode),
            activeTabId = session.id,
            tabs = buildTabStates(),
            showStartupDialog = false,
            externalChange = null,
            syntaxLanguage = session.document.syntaxLanguage(),
        )
        refreshDerivedState()
    }

    private fun loadTabSession(
        session: TabSession,
        viewMode: ViewMode,
        recentFiles: List<RecentFileEntry> = state.value.recentFiles,
        showStartupDialog: Boolean,
        clearHistory: Boolean,
    ) {
        upsertTabSession(session)
        editorValue = sanitizeTextFieldValue(session.editorValue)
        if (clearHistory) {
            undoHistory.clear()
            redoHistory.clear()
        }
        _state.value = _state.value.copy(
            document = session.document,
            preview = session.preview,
            viewMode = session.document.mode.coerceViewMode(viewMode),
            recentFiles = recentFiles,
            activeTabId = session.id,
            tabs = buildTabStates(),
            showStartupDialog = showStartupDialog,
            externalChange = null,
            syntaxLanguage = session.document.syntaxLanguage(),
        )
        refreshDerivedState()
    }

    private fun upsertTabSession(session: TabSession) {
        val existingIndex = tabSessions.indexOfFirst { it.id == session.id }
        if (existingIndex >= 0) {
            tabSessions[existingIndex] = session
        } else {
            tabSessions += session
        }
    }

    private fun buildTabStates(): List<EditorTabState> {
        return tabSessions.map { session ->
            EditorTabState(
                id = session.id,
                document = session.document,
            )
        }
    }

    private fun storeActiveTabSession() {
        val activeIndex = tabSessions.indexOfFirst { it.id == state.value.activeTabId }
        if (activeIndex == -1) {
            return
        }
        tabSessions[activeIndex] = tabSessions[activeIndex].copy(
            document = state.value.document,
            editorValue = editorValue,
            preview = state.value.preview,
        )
    }

    private fun syncActiveTabState() {
        storeActiveTabSession()
        _state.value = _state.value.copy(
            tabs = buildTabStates(),
            syntaxLanguage = _state.value.document.syntaxLanguage(),
        )
    }

    private fun updateRecentFiles(path: String): List<RecentFileEntry> {
        return buildList {
            add(RecentFileEntry(path))
            addAll(state.value.recentFiles.filterNot { it.path == path })
        }.take(MAX_RECENT_FILES)
    }

    private fun persistSettings() {
        val snapshot = _state.value
        val settings = AppSettings(
            language = snapshot.language,
            themeMode = snapshot.themeMode,
            editorMode = snapshot.document.mode,
            viewMode = snapshot.viewMode,
            softWrap = snapshot.softWrap,
            fontSizeSp = snapshot.fontSizeSp,
            tabSize = snapshot.tabSize,
            skipStartupDialog = snapshot.skipStartupDialog,
            recentFiles = snapshot.recentFiles.map { it.path },
            windowPlacement = snapshot.windowPlacement,
        )
        settingsStore.save(settings)
    }

    private fun replaceEditorText(
        text: String,
        selection: TextRange = TextRange(0),
        recordHistory: Boolean = false,
        clearHistory: Boolean = false,
    ) {
        updateEditorValue(
            newValue = TextFieldValue(
                text = text,
                selection = selection.coerceIn(0, text.length),
            ),
            recordHistory = recordHistory,
        )
        if (clearHistory) {
            undoHistory.clear()
            redoHistory.clear()
        }
    }

    private fun replaceRange(
        range: TextRange,
        text: String,
    ) {
        val normalized = range.normalized()
        val start = normalized.min
        val end = normalized.max
        val currentText = currentText()
        val updatedText = buildString(currentText.length - (end - start) + text.length) {
            append(currentText, 0, start)
            append(text)
            append(currentText, end, currentText.length)
        }
        updateEditorValue(
            newValue = TextFieldValue(
                text = updatedText,
                selection = TextRange(start + text.length),
            ),
            recordHistory = updatedText != currentText,
        )
        refreshDerivedState()
    }

    private fun refreshDerivedState() {
        val text = currentText()
        val selection = editorValue.selection.normalized()
        val location = cursorLocation(text, selection)
        val matches = currentMatches(text)
        val currentMatchIndex = matches.indexOfFirst { match ->
            match.start == selection.start && match.end == selection.end
        }
        _state.value = _state.value.copy(
            document = _state.value.document.copy(
                isDirty = text != _state.value.document.savedText,
            ),
            status = EditorStatus(
                line = location.line,
                column = location.column,
                wordCount = wordCount(text),
                characterCount = text.length,
            ),
            findReplace = _state.value.findReplace.copy(
                matches = matches,
                matchCount = matches.size,
                currentMatchIndex = currentMatchIndex,
            ),
            syntaxLanguage = _state.value.document.syntaxLanguage(),
        )
        syncActiveTabState()
    }

    private fun currentMatches(text: String = currentText()): List<TextRange> {
        val findState = state.value.findReplace
        if (
            cachedFindText === text &&
            cachedFindQuery == findState.query &&
            cachedFindCaseSensitive == findState.caseSensitive &&
            cachedFindWholeWord == findState.wholeWord
        ) {
            return cachedFindMatches
        }

        val matches = queryMatches(
            text = text,
            query = findState.query,
            ignoreCase = !findState.caseSensitive,
            wholeWord = findState.wholeWord,
        )
        cachedFindText = text
        cachedFindQuery = findState.query
        cachedFindCaseSensitive = findState.caseSensitive
        cachedFindWholeWord = findState.wholeWord
        cachedFindMatches = matches
        return matches
    }

    private fun selectMatch(matches: List<TextRange>, index: Int) {
        val match = matches.getOrNull(index) ?: return
        updateEditorValue(
            newValue = editorValue.copy(selection = match),
            recordHistory = false,
            clearRedo = false,
        )
        refreshDerivedState()
    }

    private fun updateEditorValue(
        newValue: TextFieldValue,
        recordHistory: Boolean,
        clearRedo: Boolean = recordHistory,
    ) {
        val previousValue = editorValue
        val sanitizedValue = sanitizeTextFieldValue(newValue)
        if (sanitizedValue == previousValue) {
            return
        }
        if (recordHistory) {
            pushHistory(undoHistory, snapshotEditorValue(previousValue))
        }
        if (clearRedo) {
            redoHistory.clear()
        }
        editorValue = sanitizedValue
    }

    private fun snapshotEditorValue(value: TextFieldValue): TextFieldValue {
        return value.copy(composition = null)
    }

    private fun sanitizeTextFieldValue(value: TextFieldValue): TextFieldValue {
        val maxOffset = value.text.length
        val selection = if (maxOffset == 0) {
            TextRange.Zero
        } else {
            value.selection.coerceIn(0, maxOffset)
        }
        val composition = if (maxOffset == 0) {
            null
        } else {
            value.composition?.coerceIn(0, maxOffset)
        }
        return if (selection == value.selection && composition == value.composition) {
            value
        } else {
            value.copy(
                selection = selection,
                composition = composition,
            )
        }
    }

    private fun pushHistory(
        history: ArrayDeque<TextFieldValue>,
        value: TextFieldValue,
    ) {
        if (history.lastOrNull() == value) {
            return
        }
        if (history.size >= MAX_HISTORY_ENTRIES) {
            history.removeFirst()
        }
        history.addLast(value)
    }

    private fun editorSnapshot(): Pair<String, TextRange> = currentText() to editorValue.selection

    private fun TextRange.normalized(): TextRange = TextRange(min, max)

    private fun TextRange.coerceIn(min: Int, max: Int): TextRange {
        return TextRange(start.coerceIn(min, max), end.coerceIn(min, max))
    }
}
