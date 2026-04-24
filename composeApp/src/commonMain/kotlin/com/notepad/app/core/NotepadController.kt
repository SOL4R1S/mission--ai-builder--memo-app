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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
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
    val matchCount: Int = 0,
    val currentMatchIndex: Int = -1,
)

data class ExternalChangeNotice(
    val path: String,
    val lastModifiedAtMillis: Long,
)

data class AppState(
    val language: AppLanguage = AppLanguage.EN,
    val document: DocumentState = DocumentState(),
    val preview: MarkdownDocument = MarkdownDocument.Empty,
    val viewMode: ViewMode = ViewMode.EditorOnly,
    val softWrap: Boolean = true,
    val showStartupDialog: Boolean = true,
    val skipStartupDialog: Boolean = false,
    val recentFiles: List<RecentFileEntry> = emptyList(),
    val status: EditorStatus = EditorStatus(),
    val findReplace: FindReplaceState = FindReplaceState(),
    val externalChange: ExternalChangeNotice? = null,
    val windowPlacement: WindowPlacementPreference = WindowPlacementPreference(),
)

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

    var editorValue by mutableStateOf(TextFieldValue(""))
        private set

    private val _state = MutableStateFlow(
        AppState(
            language = initialSettings.language,
            document = DocumentState(
                mode = initialSettings.editorMode,
                displayName = initialSettings.editorMode.defaultFileName(),
            ),
            viewMode = initialSettings.editorMode.coerceViewMode(initialSettings.viewMode),
            softWrap = initialSettings.softWrap,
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
        replaceEditorText("", clearHistory = true)
        _state.value = _state.value.copy(
            document = DocumentState(
                mode = mode,
                displayName = mode.defaultFileName(),
            ),
            preview = MarkdownDocument.Empty,
            viewMode = mode.defaultViewMode,
            status = EditorStatus(),
            findReplace = _state.value.findReplace.copy(currentMatchIndex = -1, matchCount = 0),
            externalChange = null,
            showStartupDialog = false,
        )
        persistSettings()
        refreshDerivedState()
    }

    suspend fun openDocument(path: String) {
        val openedDocument = withContext(ioDispatcher) {
            fileGateway.open(path)
        }
        val mode = EditorMode.fromPath(openedDocument.path)
        replaceEditorText(openedDocument.content, clearHistory = true)
        _state.value = _state.value.copy(
            document = DocumentState(
                mode = mode,
                path = openedDocument.path,
                displayName = displayNameForPath(openedDocument.path),
                savedText = openedDocument.content,
                isDirty = false,
                lastKnownDiskModifiedAtMillis = openedDocument.lastModifiedAtMillis,
            ),
            viewMode = mode.defaultViewMode,
            recentFiles = updateRecentFiles(openedDocument.path),
            externalChange = null,
            showStartupDialog = false,
        )
        persistSettings()
        refreshDerivedState()
    }

    suspend fun reloadFromDisk() {
        val path = state.value.document.path ?: return
        openDocument(path)
    }

    fun dismissExternalChange() {
        val notice = state.value.externalChange ?: return
        _state.value = _state.value.copy(
            externalChange = null,
            document = _state.value.document.copy(lastKnownDiskModifiedAtMillis = notice.lastModifiedAtMillis),
        )
    }

    suspend fun save(): Boolean {
        val path = state.value.document.path ?: return false
        saveToPath(path)
        return true
    }

    suspend fun saveAs(path: String) {
        saveToPath(path)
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

    fun undo() {
        val previous = undoHistory.removeLastOrNull() ?: return
        pushHistory(redoHistory, snapshotEditorValue(editorValue))
        editorValue = previous
        refreshDerivedState()
    }

    fun redo() {
        val next = redoHistory.removeLastOrNull() ?: return
        pushHistory(undoHistory, snapshotEditorValue(editorValue))
        editorValue = next
        refreshDerivedState()
    }

    fun findNext() {
        val matches = currentMatches()
        if (matches.isEmpty()) {
            return
        }
        val currentSelection = editorValue.selection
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
        val currentSelection = editorValue.selection
        val previousIndex = matches.indexOfLast { it.end < currentSelection.start }.let { index ->
            if (index == -1) matches.lastIndex else index
        }
        selectMatch(matches, previousIndex)
    }

    fun replaceCurrentMatch() {
        val selection = editorValue.selection
        if (selection.collapsed) {
            findNext()
            return
        }
        val replacement = state.value.findReplace.replacement
        replaceSelectionWith(replacement)
        refreshDerivedState()
    }

    fun replaceAllMatches() {
        val query = state.value.findReplace.query
        if (query.isBlank()) {
            return
        }
        val replacement = state.value.findReplace.replacement
        val updatedText = currentText().replace(query, replacement, ignoreCase = true)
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
        val selection = editorValue.selection
        val start = selection.min
        val end = selection.max
        val updatedText = buildString(currentText().length - (end - start) + text.length) {
            append(currentText(), 0, start)
            append(text)
            append(currentText(), end, currentText().length)
        }
        updateEditorValue(
            newValue = TextFieldValue(
                text = updatedText,
                selection = TextRange(start + text.length),
            ),
            recordHistory = updatedText != currentText(),
        )
        refreshDerivedState()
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
                                openDocument(path)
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
        )
        persistSettings()
        refreshDerivedState()
    }

    private fun updateRecentFiles(path: String): List<RecentFileEntry> {
        val updated = buildList {
            add(RecentFileEntry(path))
            addAll(state.value.recentFiles.filterNot { it.path == path })
        }.take(MAX_RECENT_FILES)
        return updated
    }

    private fun persistSettings() {
        val snapshot = _state.value
        val settings = AppSettings(
            language = snapshot.language,
            editorMode = snapshot.document.mode,
            viewMode = snapshot.viewMode,
            softWrap = snapshot.softWrap,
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

    private fun refreshDerivedState() {
        val text = currentText()
        val selection = editorValue.selection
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
                matchCount = matches.size,
                currentMatchIndex = currentMatchIndex,
            ),
        )
    }

    private fun currentMatches(text: String = currentText()): List<TextRange> {
        return queryMatches(text, state.value.findReplace.query)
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
        if (newValue == previousValue) {
            return
        }
        if (recordHistory) {
            pushHistory(undoHistory, snapshotEditorValue(previousValue))
        }
        if (clearRedo) {
            redoHistory.clear()
        }
        editorValue = newValue
    }

    private fun snapshotEditorValue(value: TextFieldValue): TextFieldValue {
        return value.copy(composition = null)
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

    private fun TextRange.coerceIn(min: Int, max: Int): TextRange {
        return TextRange(start.coerceIn(min, max), end.coerceIn(min, max))
    }
}
