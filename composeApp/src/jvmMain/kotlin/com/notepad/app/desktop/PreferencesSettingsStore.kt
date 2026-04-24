package com.notepad.app.desktop

import com.notepad.app.core.AppLanguage
import com.notepad.app.core.AppSettings
import com.notepad.app.core.EditorMode
import com.notepad.app.core.SettingsStore
import com.notepad.app.core.ViewMode
import com.notepad.app.core.WindowPlacementPreference
import java.util.prefs.Preferences

class PreferencesSettingsStore(
    private val preferences: Preferences = Preferences.userRoot().node("com/notepad/app"),
) : SettingsStore {
    override fun load(): AppSettings {
        val language = AppLanguage.fromCode(preferences.get(KEY_LANGUAGE, AppLanguage.EN.code))
        val editorMode = preferences.get(KEY_EDITOR_MODE, EditorMode.MARKDOWN.name)
            .let { runCatching { EditorMode.valueOf(it) }.getOrDefault(EditorMode.MARKDOWN) }
        val viewMode = preferences.get(KEY_VIEW_MODE, ViewMode.EditorOnly.name)
            .let { runCatching { ViewMode.valueOf(it) }.getOrDefault(ViewMode.EditorOnly) }
        val softWrap = preferences.getBoolean(KEY_SOFT_WRAP, true)
        val skipStartupDialog = preferences.getBoolean(KEY_SKIP_STARTUP_DIALOG, false)
        val recentFiles = preferences.get(KEY_RECENT_FILES, "")
            .split(RECENT_SEPARATOR)
            .filter { it.isNotBlank() }
        val width = preferences.getInt(KEY_WINDOW_WIDTH, 1280)
        val height = preferences.getInt(KEY_WINDOW_HEIGHT, 860)
        val x = preferences.getInt(KEY_WINDOW_X, Int.MIN_VALUE).takeUnless { it == Int.MIN_VALUE }
        val y = preferences.getInt(KEY_WINDOW_Y, Int.MIN_VALUE).takeUnless { it == Int.MIN_VALUE }
        return AppSettings(
            language = language,
            editorMode = editorMode,
            viewMode = viewMode,
            softWrap = softWrap,
            skipStartupDialog = skipStartupDialog,
            recentFiles = recentFiles,
            windowPlacement = WindowPlacementPreference(
                widthDp = width,
                heightDp = height,
                xDp = x,
                yDp = y,
            ),
        )
    }

    override fun save(settings: AppSettings) {
        preferences.put(KEY_LANGUAGE, settings.language.code)
        preferences.put(KEY_EDITOR_MODE, settings.editorMode.name)
        preferences.put(KEY_VIEW_MODE, settings.viewMode.name)
        preferences.putBoolean(KEY_SOFT_WRAP, settings.softWrap)
        preferences.putBoolean(KEY_SKIP_STARTUP_DIALOG, settings.skipStartupDialog)
        preferences.put(KEY_RECENT_FILES, settings.recentFiles.joinToString(RECENT_SEPARATOR))
        preferences.putInt(KEY_WINDOW_WIDTH, settings.windowPlacement.widthDp)
        preferences.putInt(KEY_WINDOW_HEIGHT, settings.windowPlacement.heightDp)
        saveOptionalInt(KEY_WINDOW_X, settings.windowPlacement.xDp)
        saveOptionalInt(KEY_WINDOW_Y, settings.windowPlacement.yDp)
        preferences.flush()
    }

    private fun saveOptionalInt(key: String, value: Int?) {
        if (value == null) {
            preferences.remove(key)
        } else {
            preferences.putInt(key, value)
        }
    }

    private companion object {
        const val KEY_LANGUAGE = "language"
        const val KEY_EDITOR_MODE = "editorMode"
        const val KEY_VIEW_MODE = "viewMode"
        const val KEY_SOFT_WRAP = "softWrap"
        const val KEY_SKIP_STARTUP_DIALOG = "skipStartupDialog"
        const val KEY_RECENT_FILES = "recentFiles"
        const val KEY_WINDOW_WIDTH = "windowWidth"
        const val KEY_WINDOW_HEIGHT = "windowHeight"
        const val KEY_WINDOW_X = "windowX"
        const val KEY_WINDOW_Y = "windowY"

        const val RECENT_SEPARATOR = "\u001F"
    }
}
