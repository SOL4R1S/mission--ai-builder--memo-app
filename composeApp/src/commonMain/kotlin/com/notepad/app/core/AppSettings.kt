package com.notepad.app.core

data class WindowPlacementPreference(
    val widthDp: Int = 1280,
    val heightDp: Int = 860,
    val xDp: Int? = null,
    val yDp: Int? = null,
)

data class AppSettings(
    val language: AppLanguage = AppLanguage.EN,
    val editorMode: EditorMode = EditorMode.MARKDOWN,
    val viewMode: ViewMode = ViewMode.EditorOnly,
    val softWrap: Boolean = true,
    val skipStartupDialog: Boolean = false,
    val recentFiles: List<String> = emptyList(),
    val windowPlacement: WindowPlacementPreference = WindowPlacementPreference(),
)

interface SettingsStore {
    fun load(): AppSettings
    fun save(settings: AppSettings)
}
