package com.notepad.app.desktop

import com.notepad.app.core.AppLanguage
import com.notepad.app.core.AppSettings
import com.notepad.app.core.EditorMode
import com.notepad.app.core.ThemeMode
import com.notepad.app.core.ViewMode
import com.notepad.app.core.WindowPlacementPreference
import java.util.prefs.AbstractPreferences
import java.util.prefs.BackingStoreException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PreferencesSettingsStoreTest {
    @Test
    fun loadAndSaveRoundTripIncludesLanguage() {
        val rootPreferences = InMemoryPreferences(parent = null, name = "")
        val store = PreferencesSettingsStore(rootPreferences.node("com/notepad/app/test"))
        val expected = AppSettings(
            language = AppLanguage.KO,
            themeMode = ThemeMode.DARK,
            editorMode = EditorMode.HTML,
            viewMode = ViewMode.Split,
            softWrap = false,
            fontSizeSp = 18,
            tabSize = 6,
            skipStartupDialog = true,
            recentFiles = listOf("/notes/one.md", "/notes/two.md"),
            explorerRootPath = "/notes",
            windowPlacement = WindowPlacementPreference(
                widthDp = 1440,
                heightDp = 920,
                xDp = 240,
                yDp = 120,
            ),
        )

        store.save(expected)

        assertEquals(expected, store.load())
    }

    @Test
    fun invalidStoredLanguageFallsBackToEnglish() {
        val rootPreferences = InMemoryPreferences(parent = null, name = "")
        val preferences = rootPreferences.node("com/notepad/app/test")
        preferences.put("language", "not-a-language")

        val loaded = PreferencesSettingsStore(preferences).load()

        assertEquals(AppLanguage.EN, loaded.language)
        assertEquals(ThemeMode.SYSTEM, loaded.themeMode)
        assertTrue(loaded.softWrap)
        assertEquals(ViewMode.EditorOnly, loaded.viewMode)
        assertEquals(14, loaded.fontSizeSp)
        assertEquals(4, loaded.tabSize)
    }

    @Test
    fun oversizedStoredValuesAreClamped() {
        val rootPreferences = InMemoryPreferences(parent = null, name = "")
        val preferences = rootPreferences.node("com/notepad/app/test")
        preferences.putInt("fontSize", 99)
        preferences.putInt("tabSize", 1)
        preferences.putInt("windowWidth", 99_999)
        preferences.putInt("windowHeight", 1)

        val loaded = PreferencesSettingsStore(preferences).load()

        assertEquals(24, loaded.fontSizeSp)
        assertEquals(2, loaded.tabSize)
        assertEquals(4_096, loaded.windowPlacement.widthDp)
        assertEquals(520, loaded.windowPlacement.heightDp)
    }
}

private class InMemoryPreferences(
    parent: AbstractPreferences?,
    name: String,
) : AbstractPreferences(parent, name) {
    private val values = linkedMapOf<String, String>()
    private val children = linkedMapOf<String, InMemoryPreferences>()

    override fun putSpi(key: String, value: String) {
        values[key] = value
    }

    override fun getSpi(key: String): String? = values[key]

    override fun removeSpi(key: String) {
        values.remove(key)
    }

    @Throws(BackingStoreException::class)
    override fun removeNodeSpi() {
        values.clear()
        children.clear()
    }

    @Throws(BackingStoreException::class)
    override fun keysSpi(): Array<String> = values.keys.toTypedArray()

    @Throws(BackingStoreException::class)
    override fun childrenNamesSpi(): Array<String> = children.keys.toTypedArray()

    @Throws(BackingStoreException::class)
    override fun childSpi(name: String): AbstractPreferences {
        return children.getOrPut(name) {
            InMemoryPreferences(parent = this, name = name)
        }
    }

    @Throws(BackingStoreException::class)
    override fun syncSpi() = Unit

    @Throws(BackingStoreException::class)
    override fun flushSpi() = Unit
}
