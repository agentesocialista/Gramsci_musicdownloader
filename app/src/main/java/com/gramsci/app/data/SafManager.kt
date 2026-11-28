package com.gramsci.app.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

class SafManager(private val context: Context) {
    private val resolver: ContentResolver = context.contentResolver

    fun parse(uriString: String): Uri? =
        try {
            if (uriString.isBlank()) null else Uri.parse(uriString)
        } catch (_: Exception) {
            null
        }

    fun persist(uri: Uri): Boolean {
        val flags = IntentFlags.readWrite
        resolver.takePersistableUriPermission(uri, flags)
        return isUsable(uri)
    }

    /** Document URI offered to the system picker: Music/Gramsci-Downloads on primary storage. */
    fun suggestedFolderUri(): Uri = DocumentsContract.buildDocumentUri(
        "com.android.externalstorage.documents",
        "primary:Music/Gramsci-Downloads",
    )

    fun displayName(uriString: String): String =
        Uri.parse(uriString).lastPathSegment?.substringAfterLast(':')?.ifBlank { null } ?: "Cartella"

    fun isUsable(uri: Uri): Boolean = try {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            uri,
            DocumentsContract.getTreeDocumentId(uri),
        )
        resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
            ?.use { true } ?: false
    } catch (_: Exception) {
        false
    }

    fun copyIntoFolder(tree: Uri, source: File, displayName: String): Uri? {
        val mime = when {
            displayName.endsWith(".m4a", true) -> "audio/mp4"
            displayName.endsWith(".mp3", true) -> "audio/mpeg"
            displayName.endsWith(".opus", true) -> "audio/ogg"
            displayName.endsWith(".jpg", true) -> "image/jpeg"
            displayName.endsWith(".json", true) -> "application/json"
            else -> "audio/*"
        }
        return copyIntoFolder(tree, source, displayName, mime)
    }

    fun copyIntoFolder(tree: Uri, source: File, displayName: String, mime: String): Uri? {
        // createDocument expects a document URI as parent, not a tree URI.
        val parent = DocumentsContract.buildDocumentUriUsingTree(
            tree,
            DocumentsContract.getTreeDocumentId(tree),
        )
        val target = findDocument(tree, displayName)
            ?: DocumentsContract.createDocument(resolver, parent, mime, displayName)
            ?: return null

        return try {
            resolver.openOutputStream(target, "wt")?.use { output ->
                source.inputStream().use { input -> input.copyTo(output) }
            } ?: return null
            target
        } catch (_: Exception) {
            null
        }
    }

    fun listDocuments(tree: Uri): List<String> {
        val children = childUri(tree)
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val names = mutableListOf<String>()
        resolver.query(children, projection, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                names += if (index >= 0) cursor.getString(index) ?: "" else ""
            }
        }
        return names
    }

    fun documentUri(tree: Uri, displayName: String): Uri? = findDocument(tree, displayName)

    fun readBytes(tree: Uri, displayName: String): ByteArray? = try {
        val uri = findDocument(tree, displayName) ?: return null
        resolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (_: Exception) {
        null
    }

    /** Copies a document from the SAF folder into an app-private temporary file. */
    fun readIntoFile(tree: Uri, displayName: String, target: File): Boolean {
        return try {
            val uri = findDocument(tree, displayName) ?: return false
            resolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            } ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Replaces an existing document in the SAF folder with the given local file. */
    fun replaceFrom(tree: Uri, displayName: String, source: File): Boolean {
        return try {
            val uri = findDocument(tree, displayName) ?: return false
            resolver.openOutputStream(uri, "wt")?.use { output ->
                source.inputStream().use { it.copyTo(output) }
            } ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun writeText(tree: Uri, displayName: String, text: String): Uri? {
        val parent = DocumentsContract.buildDocumentUriUsingTree(
            tree,
            DocumentsContract.getTreeDocumentId(tree),
        )
        val target = findDocument(tree, displayName)
            ?: DocumentsContract.createDocument(resolver, parent, "application/json", displayName)
            ?: return null
        return try {
            resolver.openOutputStream(target, "wt")?.use {
                it.write(text.toByteArray(Charsets.UTF_8))
            } ?: return null
            target
        } catch (_: Exception) {
            null
        }
    }

    /** Best-effort filesystem path, used to ask MediaScanner to refresh a file. */
    fun filePath(tree: Uri, displayName: String): String? = try {
        val parts = DocumentsContract.getTreeDocumentId(tree).split(":", limit = 2)
        if (parts.size != 2 || parts[0] != "primary") null
        else File(android.os.Environment.getExternalStorageDirectory(), parts[1]).resolve(displayName).absolutePath
    } catch (_: Exception) {
        null
    }

    private fun childUri(tree: Uri): Uri = DocumentsContract.buildChildDocumentsUriUsingTree(
        tree,
        DocumentsContract.getTreeDocumentId(tree),
    )

    private fun findDocument(tree: Uri, displayName: String): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            tree,
            DocumentsContract.getTreeDocumentId(tree),
        )
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        )
        resolver.query(children, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(1)
                if (name == displayName) {
                    return DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0))
                }
            }
        }
        return null
    }

    private object IntentFlags {
        const val readWrite =
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
