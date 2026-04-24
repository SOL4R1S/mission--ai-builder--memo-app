package com.notepad.app.desktop

import com.notepad.app.core.AppLanguage
import com.notepad.app.core.AppSettings
import com.notepad.app.core.EditorMode
import com.notepad.app.core.SettingsStore
import com.notepad.app.core.ThemeMode
import com.notepad.app.core.ViewMode
import com.notepad.app.core.WindowPlacementPreference
import java.util.prefs.Preferences

class PreferencesSettingsStore(
    private val preferences: Preferences = Preferences.userRoot().node("com/notepad/app"),
) : SettingsStore {
    override fun load(): AppSettings {
        return runCatching {
            val language = AppLanguage.fromCode(preferences.get(KEY_LANGUAGE, AppLanguage.EN.code))
            val themeMode = preferences.get(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
                .let { runCatching { ThemeMode.valueOf(it) }.getOrDefault(ThemeMode.SYSTEM) }
            val editorMode = preferences.get(KEY_EDITOR_MODE, EditorMode.MARKDOWN.name)
                .let { runCatching { EditorMode.valueOf(it) }.getOrDefault(EditorMode.MARKDOWN) }
            val viewMode = preferences.get(KEY_VIEW_MODE, ViewMode.EditorOnly.name)
                .let { runCatching { ViewMode.valueOf(it) }.getOrDefault(ViewMode.EditorOnly) }
            val softWrap = preferences.getBoolean(KEY_SOFT_WRAP, true)
            val fontSizeSp = preferences.getInt(KEY_FONT_SIZE, DEFAULT_FONT_SIZE)
                .coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)
            val tabSize = preferences.getInt(KEY_TAB_SIZE, DEFAULT_TAB_SIZE)
                .coerceIn(MIN_TAB_SIZE, MAX_TAB_SIZE)
            val skipStartupDialog = preferences.getBoolean(KEY_SKIP_STARTUP_DIALOG, false)
            val recentFiles = preferences.get(KEY_RECENT_FILES, "")
                .split(RECENT_SEPARATOR)
                .filter { it.isNotBlank() }
            val explorerRootPath = preferences.get(KEY_EXPLORER_ROOT, null)
                ?.takeIf { it.isNotBlank() }
            val width = preferences.getInt(KEY_WINDOW_WIDTH, 1280).coerceIn(MIN_WINDOW_WIDTH, MAX_WINDOW_WIDTH)
            val height = preferences.getInt(KEY_WINDOW_HEIGHT, 860).coerceIn(MIN_WINDOW_HEIGHT, MAX_WINDOW_HEIGHT)
            val x = preferences.getInt(KEY_WINDOW_X, Int.MIN_VALUE).takeUnless { it == Int.MIN_VALUE }
            val y = preferences.getInt(KEY_WINDOW_Y, Int.MIN_VALUE).takeUnless { it == Int.MIN_VALUE }
            AppSettings(
                language = language,
                themeMode = themeMode,
                editorMode = editorMode,
                viewMode = viewMode,
                softWrap = softWrap,
                fontSizeSp = fontSizeSp,
                tabSize = tabSize,
                skipStartupDialog = skipStartupDialog,
                recentFiles = recentFiles,
                explorerRootPath = explorerRootPath,
                windowPlacement = WindowPlacementPreference(
                    widthDp = width,
                    heightDp = height,
                    xDp = x,
                    yDp = y,
                ),
            )
        }.getOrDefault(AppSettings())
    }

    override fun save(settings: AppSettings) {
        runCatching {
            preferences.put(KEY_LANGUAGE, settings.language.code)
            preferences.put(KEY_THEME_MODE, settings.themeMode.name)
            preferences.put(KEY_EDITOR_MODE, settings.editorMode.name)
            preferences.put(KEY_VIEW_MODE, settings.viewMode.name)
            preferences.putBoolean(KEY_SOFT_WRAP, settings.softWrap)
            preferences.putInt(KEY_FONT_SIZE, settings.fontSizeSp.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE))
            preferences.putInt(KEY_TAB_SIZE, settings.tabSize.coerceIn(MIN_TAB_SIZE, MAX_TAB_SIZE))
            preferences.putBoolean(KEY_SKIP_STARTUP_DIALOG, settings.skipStartupDialog)
            preferences.put(KEY_RECENT_FILES, settings.recentFiles.joinToString(RECENT_SEPARATOR))
            saveOptionalString(KEY_EXPLORER_ROOT, settings.explorerRootPath)
            preferences.putInt(KEY_WINDOW_WIDTH, settings.windowPlacement.widthDp.coerceIn(MIN_WINDOW_WIDTH, MAX_WINDOW_WIDTH))
            preferences.putInt(KEY_WINDOW_HEIGHT, settings.windowPlacement.heightDp.coerceIn(MIN_WINDOW_HEIGHT, MAX_WINDOW_HEIGHT))
            saveOptionalInt(KEY_WINDOW_X, settings.windowPlacement.xDp)
            saveOptionalInt(KEY_WINDOW_Y, settings.windowPlacement.yDp)
            preferences.flush()
        }
    }

    private fun saveOptionalInt(key: String, value: Int?) {
        if (value == null) {
            preferences.remove(key)
        } else {
            preferences.putInt(key, value)
        }
    }

    private fun saveOptionalString(key: String, value: String?) {
        if (value.isNullOrBlank()) {
            preferences.remove(key)
        } else {
            preferences.put(key, value)
        }
    }

    private companion object {
        const val DEFAULT_FONT_SIZE = 14
        const val DEFAULT_TAB_SIZE = 4
        const val MIN_FONT_SIZE = 12
        const val MAX_FONT_SIZE = 24
        const val MIN_TAB_SIZE = 2
        const val MAX_TAB_SIZE = 8
        const val MIN_WINDOW_WIDTH = 720
        const val MAX_WINDOW_WIDTH = 4_096
        const val MIN_WINDOW_HEIGHT = 520
        const val MAX_WINDOW_HEIGHT = 3_072

        const val KEY_LANGUAGE = "language"
        const val KEY_THEME_MODE = "themeMode"
        const val KEY_EDITOR_MODE = "editorMode"
        const val KEY_VIEW_MODE = "viewMode"
        const val KEY_SOFT_WRAP = "softWrap"
        const val KEY_FONT_SIZE = "fontSize"
        const val KEY_TAB_SIZE = "tabSize"
        const val KEY_SKIP_STARTUP_DIALOG = "skipStartupDialog"
        const val KEY_RECENT_FILES = "recentFiles"
        const val KEY_EXPLORER_ROOT = "explorerRoot"
        const val KEY_WINDOW_WIDTH = "windowWidth"
        const val KEY_WINDOW_HEIGHT = "windowHeight"
        const val KEY_WINDOW_X = "windowX"
        const val KEY_WINDOW_Y = "windowY"

        const val RECENT_SEPARATOR = "\u001F"
    }
}
