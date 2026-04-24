# Notepad

Minimal, macOS-first Markdown notepad built with Kotlin Multiplatform and Compose Multiplatform.

The app opens directly to a blank untitled document, focuses the editor on launch, shows a synced line-number gutter from the first render, supports Markdown live preview, native-feeling file dialogs, recent files, persistent window/preferences state, and standard desktop note-taking workflows.

## Stack

- Kotlin Multiplatform `2.3.10`
- Compose Multiplatform `1.10.3`
- JDK `17+` required for development
- Desktop target: JVM/macOS for v1

## Features

- Blank untitled Markdown document on startup
- Immediate editor focus
- Monospace editor with IDE-style logical line numbers
- Live Markdown preview with 3 modes:
  - Editor Only
  - Split View
  - Preview Only
- Soft wrap toggle with persisted preference
- Status bar:
  - line and column
  - word count
  - character count
  - saved/modified indicator
- File operations:
  - New
  - Open
  - Save
  - Save As
  - Recent Files
  - Close/Quit with save confirmation
- Native AWT/macOS file dialogs
- UI language menu with persisted English and Korean localization
- Preferences persistence:
  - language
  - last window size
  - last window position
  - last view mode
  - recent files
  - soft wrap
- External file change detection via polling with reload prompt
- Find / Replace panel

## Project Structure

```text
.
├── build.gradle.kts
├── composeApp
│   ├── build.gradle.kts
│   └── src
│       ├── commonMain
│       │   └── kotlin/com/notepad/app
│       │       ├── core
│       │       │   ├── AppSettings.kt
│       │       │   ├── DocumentFileGateway.kt
│       │       │   ├── LineNumbers.kt
│       │       │   ├── Localization.kt
│       │       │   ├── MarkdownDocument.kt
│       │       │   ├── NotepadController.kt
│       │       │   └── ViewMode.kt
│       │       └── ui
│       │           ├── EditorPane.kt
│       │           ├── MarkdownPreviewPane.kt
│       │           ├── NotepadApp.kt
│       │           └── NotepadTheme.kt
│       ├── commonTest
│       │   └── kotlin/com/notepad/app/core
│       │       ├── LineNumbersTest.kt
│       │       └── NotepadControllerTest.kt
│       ├── jvmMain
│       │   └── kotlin/com/notepad/app/desktop
│       │       ├── CommonMarkMarkdownService.kt
│       │       ├── DesktopDialogs.kt
│       │       ├── JvmDocumentFileGateway.kt
│       │       ├── Main.kt
│       │       └── PreferencesSettingsStore.kt
│       └── jvmTest
│           └── kotlin/com/notepad/app/desktop
│               └── PreferencesSettingsStoreTest.kt
├── gradle
│   ├── libs.versions.toml
│   └── wrapper
├── gradle.properties
├── gradlew
├── gradlew.bat
└── settings.gradle.kts
```

## Architecture

The project uses a desktop-first KMP layout without overengineering:

- `commonMain/core`
  - document state
  - app state
  - view modes
  - settings models
  - localized string catalog and language model
  - line-number logic
  - markdown abstraction
  - controller/use-case logic
- `commonMain/ui`
  - Compose UI for editor, preview, search, and status bar
- `jvmMain/desktop`
  - entry point
  - native dialogs
  - filesystem access
  - preferences persistence
  - CommonMark-based Markdown parsing
  - packaging configuration

Localization is intentionally lightweight: `AppLanguage`, `StringKey`, and `AppStrings` live in `commonMain`, while `NotepadController` exposes the selected language as reactive state and persists it through the desktop settings store.

`NotepadController` keeps business logic and persistence coordination out of the composables. The UI mostly renders controller state and sends commands back into the controller.

## Dependency Choices

- `org.jetbrains.compose` and `org.jetbrains.kotlin.multiplatform`
  - core KMP + Compose Desktop stack
- `kotlinx-coroutines-core`
  - controller state coordination and debounced preview updates
- `kotlinx-coroutines-swing`
  - Compose Desktop main-thread integration
- `org.commonmark:commonmark`
  - stable Markdown parsing
- `org.commonmark:commonmark-ext-gfm-tables`
  - table support
- `org.commonmark:commonmark-ext-task-list-items`
  - task list / checklist parsing
- JDK built-ins only for platform integrations
  - `java.util.prefs.Preferences`
  - `java.awt.FileDialog`
  - `JOptionPane`
  - system clipboard

## Setup

1. Install JDK 17 or newer.
2. Open the project in IntelliJ IDEA, or use the Gradle wrapper directly.

## Commands

Run the app:

```bash
./gradlew :composeApp:run
```

If you prefer the explicit desktop task:

```bash
./gradlew :composeApp:jvmRun
```

Run unit tests:

```bash
./gradlew :composeApp:jvmTest
```

Create a local macOS app bundle/distributable:

```bash
./gradlew :composeApp:createDistributable
```

Create a DMG installer:

```bash
./gradlew :composeApp:packageDmg
```

Important output paths:

- App bundle/distributable:
  - `composeApp/build/compose/binaries/main/app`
- DMG:
  - `composeApp/build/compose/binaries/main/dmg/Notepad-1.0.0.dmg`

## Verified Commands

These were run successfully in this workspace:

```bash
./gradlew --no-daemon :composeApp:jvmTest
./gradlew --no-daemon :composeApp:createDistributable
./gradlew --no-daemon :composeApp:packageDmg
```

## Known Limitations

- v1 ships only a desktop JVM/macOS experience even though the module layout is future-friendly for more targets.
- The editor is built on Compose text input for IME safety, not on a full code-editor engine, so there is no syntax highlighting or minimap.
- External file change detection uses polling instead of a native filesystem watcher.
- The preview renderer is native Compose rendering over a CommonMark model; it supports common Markdown well, but raw HTML/image rendering is intentionally minimal.
- Find / Replace is lightweight and does not yet support regex or whole-word/case toggles.
- No desktop UI test is included yet; current coverage focuses on core logic and controller behavior.

## Troubleshooting

- `Could not find or load main class com.back.MainKt`
  - The project source uses `com.notepad.app.desktop.MainKt`.
  - If IntelliJ still tries to launch `com.back.MainKt`, delete the stale run configuration or re-import the Gradle project so it picks up the current Compose desktop entry point.
