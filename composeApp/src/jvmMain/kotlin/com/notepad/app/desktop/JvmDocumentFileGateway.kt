package com.notepad.app.desktop

import com.notepad.app.core.DocumentFileGateway
import com.notepad.app.core.OpenedDocument
import com.notepad.app.core.SavedDocument
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.io.path.absolutePathString
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.readText

class JvmDocumentFileGateway : DocumentFileGateway {
    override suspend fun open(path: String): OpenedDocument {
        val target = Path.of(path)
        val content = target.readText(StandardCharsets.UTF_8)
        return OpenedDocument(
            path = target.absolutePathString(),
            content = content,
            lastModifiedAtMillis = lastModified(target),
        )
    }

    override suspend fun save(path: String, content: String): SavedDocument {
        val target = Path.of(path)
        target.parent?.createDirectories()
        Files.writeString(
            target,
            content,
            StandardCharsets.UTF_8,
            StandardOpenOption.CREATE,
            StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE,
        )
        return SavedDocument(
            path = target.absolutePathString(),
            lastModifiedAtMillis = lastModified(target),
        )
    }

    override suspend fun lastModified(path: String): Long? {
        val target = Path.of(path)
        return lastModified(target)
    }

    override fun exists(path: String): Boolean = Path.of(path).exists()

    private fun lastModified(target: Path): Long? {
        return runCatching { target.getLastModifiedTime().toMillis() }.getOrNull()
    }
}
