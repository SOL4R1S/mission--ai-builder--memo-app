package com.notepad.app.desktop

import com.notepad.app.core.AppStrings
import com.notepad.app.core.EditorMode
import com.notepad.app.core.StringKey
import com.notepad.app.core.isSupportedEditorPath
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import javax.swing.JOptionPane

enum class SavePromptDecision {
    Save,
    Discard,
    Cancel,
}

class DesktopDialogs {
    fun showOpenDialog(
        parent: Frame?,
        strings: AppStrings,
    ): String? {
        val dialog = FileDialog(parent, strings[StringKey.DialogOpenFile], FileDialog.LOAD).apply {
            filenameFilter = java.io.FilenameFilter { _, name ->
                isSupportedEditorPath(name)
            }
            isVisible = true
        }
        return dialog.selectedPath()
    }

    fun showSaveDialog(
        parent: Frame?,
        suggestedName: String,
        currentPath: String?,
        editorMode: EditorMode,
        strings: AppStrings,
    ): String? {
        val dialog = FileDialog(parent, strings[StringKey.DialogSaveFile], FileDialog.SAVE).apply {
            if (currentPath != null) {
                val file = File(currentPath)
                directory = file.parent
                this.file = file.name
            } else {
                this.file = suggestedName
            }
            isVisible = true
        }
        return dialog.selectedPath()?.let { path ->
            ensureExpectedExtension(path, editorMode)
        }
    }

    fun confirmSaveBeforeClosing(
        parent: Frame?,
        documentName: String,
        strings: AppStrings,
    ): SavePromptDecision {
        val options = arrayOf(
            strings[StringKey.ActionSave],
            strings[StringKey.DialogDontSave],
            strings[StringKey.DialogCancel],
        )
        val result = JOptionPane.showOptionDialog(
            parent,
            strings.format(StringKey.DialogUnsavedChangesMessage, documentName),
            strings[StringKey.DialogUnsavedChangesTitle],
            JOptionPane.DEFAULT_OPTION,
            JOptionPane.WARNING_MESSAGE,
            null,
            options,
            options.first(),
        )
        return when (result) {
            0 -> SavePromptDecision.Save
            1 -> SavePromptDecision.Discard
            else -> SavePromptDecision.Cancel
        }
    }

    fun showAbout(
        parent: Frame?,
        strings: AppStrings,
    ) {
        JOptionPane.showMessageDialog(
            parent,
            strings[StringKey.DialogAboutMessage],
            strings[StringKey.DialogAboutTitle],
            JOptionPane.INFORMATION_MESSAGE,
        )
    }

    fun showError(
        parent: Frame?,
        strings: AppStrings,
        message: String,
    ) {
        JOptionPane.showMessageDialog(
            parent,
            message,
            strings[StringKey.DialogErrorTitle],
            JOptionPane.ERROR_MESSAGE,
        )
    }

    fun showUnsupportedFileType(
        parent: Frame?,
        strings: AppStrings,
    ) {
        JOptionPane.showMessageDialog(
            parent,
            strings[StringKey.ErrorUnsupportedFileType],
            strings[StringKey.DialogErrorTitle],
            JOptionPane.WARNING_MESSAGE,
        )
    }

    private fun FileDialog.selectedPath(): String? {
        val selectedFile = file ?: return null
        val selectedDirectory = directory ?: return null
        return File(selectedDirectory, selectedFile).absolutePath
    }

    private fun ensureExpectedExtension(path: String, editorMode: EditorMode): String {
        val file = File(path)
        return if (file.name.contains('.')) {
            file.absolutePath
        } else {
            File(file.parentFile, "${file.name}.${editorMode.defaultExtension}").absolutePath
        }
    }
}

class DesktopClipboardService {
    private fun clipboard() = runCatching { Toolkit.getDefaultToolkit().systemClipboard }.getOrNull()

    fun setText(text: String) {
        clipboard()?.setContents(StringSelection(text), null)
    }

    fun getText(): String? {
        return runCatching {
            clipboard()?.getData(DataFlavor.stringFlavor) as? String
        }.getOrNull()
    }
}
