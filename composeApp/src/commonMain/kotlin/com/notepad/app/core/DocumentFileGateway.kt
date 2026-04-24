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

interface DocumentFileGateway {
    suspend fun open(path: String): OpenedDocument
    suspend fun save(path: String, content: String): SavedDocument
    suspend fun lastModified(path: String): Long?
    fun exists(path: String): Boolean
}
