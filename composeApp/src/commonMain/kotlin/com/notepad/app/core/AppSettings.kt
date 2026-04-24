package com.notepad.app.core

data class WindowPlacementPreference(
    val widthDp: Int = 1280,
    val heightDp: Int = 860,
    val xDp: Int? = null,
    val yDp: Int? = null,
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.EN,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val editorMode: EditorMode = EditorMode.MARKDOWN,
    val viewMode: ViewMode = ViewMode.EditorOnly,
    val softWrap: Boolean = true,
    val fontSizeSp: Int = 14,
    val tabSize: Int = 4,
    val skipStartupDialog: Boolean = false,
    val recentFiles: List<String> = emptyList(),
    val explorerRootPath: String? = null,
    val windowPlacement: WindowPlacementPreference = WindowPlacementPreference(),
)

interface SettingsStore {
    fun load(): AppSettings
    fun save(settings: AppSettings)
}
