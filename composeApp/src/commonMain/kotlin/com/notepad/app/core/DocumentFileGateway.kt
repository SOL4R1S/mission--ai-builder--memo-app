package com.notepad.app.core

data class OpenedDocument(
    val path: String,
    val content: String,
    val lastModifiedAtMillis: Long?,
)

data class SavedDocument(
    val path: String,
    val lastModifiedAtMillis: Long?,
)

data class FileSystemEntry(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
)

interface DocumentFileGateway {
    suspend fun open(path: String): OpenedDocument
    suspend fun save(path: String, content: String): SavedDocument
    suspend fun lastModified(path: String): Long?
    suspend fun listDirectory(path: String): List<FileSystemEntry>
    fun exists(path: String): Boolean
    fun isDirectory(path: String): Boolean
    fun workingDirectory(): String
    fun parentDirectory(path: String): String?
}
