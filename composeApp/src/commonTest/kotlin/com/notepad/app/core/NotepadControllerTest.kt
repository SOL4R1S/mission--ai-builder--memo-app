package com.notepad.app.core

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class NotepadControllerTest {
    @Test
    fun startsWithBlankUntitledDocument() = runTest {
        val harness = createHarness(this)
        val controller = harness.controller
        try {
            advanceUntilIdle()

            assertEquals("", controller.currentText())
            assertEquals(EditorMode.MARKDOWN.defaultFileName(), controller.state.value.document.displayName)
            assertEquals(EditorMode.MARKDOWN, controller.state.value.document.mode)
            assertFalse(controller.state.value.document.isDirty)
            assertTrue(controller.state.value.showStartupDialog)
            assertEquals(ViewMode.EditorOnly, controller.state.value.viewMode)
            assertEquals(1, controller.state.value.status.line)
            assertEquals(1, controller.state.value.status.column)
        } finally {
            harness.close()
            advanceUntilIdle()
        }
    }

    @Test
    fun dirtyTrackingFollowsEditingAndSaving() = runTest {
        val gateway = FakeDocumentFileGateway()
        val harness = createHarness(this, gateway = gateway)
        val controller = harness.controller
        try {
            controller.replaceSelectionWith("hello")
            assertTrue(controller.state.value.document.isDirty)

            controller.saveAs("/tmp/hello.md")
            advanceUntilIdle()
            assertFalse(controller.state.value.document.isDirty)
            assertEquals("hello", gateway.files["/tmp/hello.md"])

            controller.replaceSelectionWith("\nworld")
            assertTrue(controller.state.value.document.isDirty)
        } finally {
            harness.close()
            advanceUntilIdle()
        }
    }

    @Test
    fun viewModesSwitchAndTogglePreview() = runTest {
        val harness = createHarness(this)
        val controller = harness.controller
        try {
            controller.newDocument(EditorMode.MARKDOWN)
            controller.setViewMode(ViewMode.Split)
            assertEquals(ViewMode.Split, controller.state.value.viewMode)

            controller.setViewMode(ViewMode.PreviewOnly)
            assertEquals(ViewMode.PreviewOnly, controller.state.value.viewMode)

            controller.togglePreview()
            assertEquals(ViewMode.EditorOnly, controller.state.value.viewMode)

            controller.togglePreview()
            assertEquals(ViewMode.Split, controller.state.value.viewMode)
        } finally {
            harness.close()
            advanceUntilIdle()
        }
    }

    @Test
    fun creatingTextDocumentDisablesPreviewAndHidesStartupDialog() = runTest {
        val harness = createHarness(this)
        val controller = harness.controller
        try {
            controller.newDocument(EditorMode.TEXT)

            assertEquals(EditorMode.TEXT, controller.state.value.document.mode)
            assertEquals(EditorMode.TEXT.defaultFileName(), controller.state.value.document.displayName)
            assertFalse(controller.state.value.showStartupDialog)
            assertEquals(ViewMode.EditorOnly, controller.state.value.viewMode)

            controller.setViewMode(ViewMode.Split)
            assertEquals(ViewMode.EditorOnly, controller.state.value.viewMode)

            controller.togglePreview()
            assertEquals(ViewMode.EditorOnly, controller.state.value.viewMode)
        } finally {
            harness.close()
            advanceUntilIdle()
        }
    }

    @Test
    fun languageSelectionUpdatesStateAndPersists() = runTest {
        val settingsStore = FakeSettingsStore()
        val harness = createHarness(this, settingsStore = settingsStore)
        val controller = harness.controller
        try {
            controller.setLanguage(AppLanguage.KO)

            assertEquals(AppLanguage.KO, controller.state.value.language)
            assertEquals(AppLanguage.KO, settingsStore.load().language)
            assertEquals(
                "제목 없음.md",
                controller.state.value.document.localizedDisplayName(AppStrings.of(AppLanguage.KO)),
            )
        } finally {
            harness.close()
            advanceUntilIdle()
        }
    }

    @Test
    fun editorValueChangePreservesSelectionAndComposition() = runTest {
        val harness = createHarness(this)
        val controller = harness.controller
        try {
            val composingValue = TextFieldValue(
                text = "ㄱ",
                selection = TextRange(1),
                composition = TextRange(0, 1),
            )

            controller.onEditorValueChange(composingValue)

            assertEquals(composingValue, controller.editorValue)
            assertEquals("ㄱ", controller.currentText())
            assertEquals(TextRange(1), controller.currentSelection())
        } finally {
            harness.close()
            advanceUntilIdle()
        }
    }

    @Test
    fun saveAndOpenUseGatewayAbstractions() = runTest {
        val gateway = FakeDocumentFileGateway()
        val harness = createHarness(this, gateway = gateway)
        val controller = harness.controller
        try {
            controller.replaceSelectionWith("# note")

            controller.saveAs("/notes/current.md")
            advanceUntilIdle()

            gateway.files["/notes/other.md"] = "loaded"
            gateway.modifiedAt["/notes/other.md"] = 5_000L
            controller.openDocument("/notes/other.md")
            advanceUntilIdle()

            assertEquals("loaded", controller.currentText())
            assertEquals("/notes/other.md", controller.state.value.document.path)
            assertEquals(EditorMode.MARKDOWN, controller.state.value.document.mode)
            assertEquals("other.md", controller.state.value.document.displayName)
            assertFalse(controller.state.value.document.isDirty)
        } finally {
            harness.close()
            advanceUntilIdle()
        }
    }

    @Test
    fun openingHtmlFileSwitchesToHtmlModeAndPreviewLayout() = runTest {
        val gateway = FakeDocumentFileGateway().apply {
            files["/notes/page.html"] = "<h1>Hello</h1>"
            modifiedAt["/notes/page.html"] = 7_000L
        }
        val harness = createHarness(this, gateway = gateway)
        val controller = harness.controller
        try {
            controller.openDocument("/notes/page.html")
            advanceUntilIdle()

            assertEquals(EditorMode.HTML, controller.state.value.document.mode)
            assertEquals(ViewMode.Split, controller.state.value.viewMode)
            assertEquals("page.html", controller.state.value.document.displayName)
            assertFalse(controller.state.value.showStartupDialog)
        } finally {
            harness.close()
            advanceUntilIdle()
        }
    }

    @Test
    fun openingAnotherFileCreatesAndActivatesNewTab() = runTest {
        val gateway = FakeDocumentFileGateway().apply {
            files["/notes/one.md"] = "# one"
            files["/notes/two.json"] = """{"ok":true}"""
            modifiedAt["/notes/one.md"] = 1_000L
            modifiedAt["/notes/two.json"] = 2_000L
        }
        val harness = createHarness(this, gateway = gateway)
        val controller = harness.controller
        try {
            controller.openDocument("/notes/one.md")
            advanceUntilIdle()
            val firstTabId = controller.state.value.activeTabId

            controller.openDocument("/notes/two.json")
            advanceUntilIdle()

            assertEquals(2, controller.state.value.tabs.size)
            assertEquals("/notes/two.json", controller.state.value.document.path)
            assertEquals(SyntaxLanguage.JSON, controller.state.value.syntaxLanguage)

            controller.selectTab(firstTabId)

            assertEquals("/notes/one.md", controller.state.value.document.path)
            assertEquals(SyntaxLanguage.MARKDOWN, controller.state.value.syntaxLanguage)
        } finally {
            harness.close()
            advanceUntilIdle()
        }
    }

    @Test
    fun editorSettingsPersistAndClamp() = runTest {
        val settingsStore = FakeSettingsStore()
        val harness = createHarness(this, settingsStore = settingsStore)
        val controller = harness.controller
        try {
            controller.setFontSizeSp(22)
            controller.setTabSize(7)
            controller.setThemeMode(ThemeMode.DARK)

            assertEquals(22, controller.state.value.fontSizeSp)
            assertEquals(7, controller.state.value.tabSize)
            assertEquals(ThemeMode.DARK, controller.state.value.themeMode)
            assertEquals(22, settingsStore.load().fontSizeSp)
            assertEquals(7, settingsStore.load().tabSize)
            assertEquals(ThemeMode.DARK, settingsStore.load().themeMode)

            controller.setFontSizeSp(200)
            controller.setTabSize(1)

            assertEquals(24, controller.state.value.fontSizeSp)
            assertEquals(2, controller.state.value.tabSize)
        } finally {
            harness.close()
            advanceUntilIdle()
        }
    }

    @Test
    fun replaceAllRespectsFindOptions() = runTest {
        val harness = createHarness(this)
        val controller = harness.controller
        try {
            controller.replaceSelectionWith("Note note notebook")
            controller.updateFindQuery("note")
            controller.updateReplacementText("entry")
            controller.setFindCaseSensitive(true)
            controller.setFindWholeWord(true)

            controller.replaceAllMatches()

            assertEquals("Note entry notebook", controller.currentText())
        } finally {
            harness.close()
            advanceUntilIdle()
        }
    }

    @Test
    fun skipStartupDialogSettingControlsInitialVisibilityAndPersists() = runTest {
        val settingsStore = FakeSettingsStore(
            AppSettings(
                editorMode = EditorMode.HTML,
                viewMode = ViewMode.PreviewOnly,
                skipStartupDialog = true,
            )
        )
        val harness = createHarness(this, settingsStore = settingsStore)
        val controller = harness.controller
        try {
            assertFalse(controller.state.value.showStartupDialog)
            assertTrue(controller.state.value.skipStartupDialog)
            assertEquals(EditorMode.HTML, controller.state.value.document.mode)
            assertEquals(ViewMode.PreviewOnly, controller.state.value.viewMode)

            controller.setSkipStartupDialog(false)

            assertFalse(controller.state.value.skipStartupDialog)
            assertFalse(settingsStore.load().skipStartupDialog)
        } finally {
            harness.close()
            advanceUntilIdle()
        }
    }

    private fun createHarness(
        testScope: TestScope,
        gateway: FakeDocumentFileGateway = FakeDocumentFileGateway(),
        settingsStore: FakeSettingsStore = FakeSettingsStore(),
    ): ControllerHarness {
        val dispatcher = StandardTestDispatcher(testScope.testScheduler)
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val controller = NotepadController(
            fileGateway = gateway,
            settingsStore = settingsStore,
            markdownService = FakeMarkdownService(),
            scope = scope,
            ioDispatcher = dispatcher,
            watchExternalChanges = false,
            initialSettings = settingsStore.load(),
        )
        return ControllerHarness(controller = controller, scope = scope)
    }
}

private class ControllerHarness(
    val controller: NotepadController,
    private val scope: CoroutineScope,
) {
    fun close() {
        controller.close()
        scope.cancel()
    }
}

private class FakeMarkdownService : MarkdownService {
    override suspend fun render(markdown: String): MarkdownDocument {
        return if (markdown.isBlank()) {
            MarkdownDocument.Empty
        } else {
            MarkdownDocument(html = "<p>$markdown</p>")
        }
    }
}

private class FakeSettingsStore(
    private var settings: AppSettings = AppSettings(),
) : SettingsStore {
    override fun load(): AppSettings = settings

    override fun save(settings: AppSettings) {
        this.settings = settings
    }
}

private class FakeDocumentFileGateway : DocumentFileGateway {
    val files = linkedMapOf<String, String>()
    val modifiedAt = linkedMapOf<String, Long>()

    override suspend fun open(path: String): OpenedDocument {
        return OpenedDocument(
            path = path,
            content = files[path] ?: error("Missing fake file: $path"),
            lastModifiedAtMillis = modifiedAt[path],
        )
    }

    override suspend fun save(path: String, content: String): SavedDocument {
        files[path] = content
        val timestamp = (modifiedAt[path] ?: 0L) + 1L
        modifiedAt[path] = timestamp
        return SavedDocument(path = path, lastModifiedAtMillis = timestamp)
    }

    override suspend fun lastModified(path: String): Long? = modifiedAt[path]

    override suspend fun listDirectory(path: String): List<FileSystemEntry> = emptyList()

    override fun exists(path: String): Boolean = files.containsKey(path)

    override fun isDirectory(path: String): Boolean = false

    override fun workingDirectory(): String = "/notes"

    override fun parentDirectory(path: String): String? = path.substringBeforeLast('/', "")
        .ifBlank { null }
}
