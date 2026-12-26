package com.fossnotes.core.sync

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import java.io.OutputStream

data class SafFileEntry(
    val documentId: String,
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val lastModifiedMs: Long,
    val sizeBytes: Long,
)

/**
 * Zero-dependency Android Storage Access Framework (SAF) tree helper.
 * Supports listing files, reading bytes, and overwriting existing files in place ("wt")
 * without creating duplicate "(1)" copies.
 */
object SafTreeHelper {

    fun listFiles(resolver: ContentResolver, treeUri: Uri): List<SafFileEntry> {
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return emptyList()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val result = ArrayList<SafFileEntry>()
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            while (cursor.moveToNext()) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                if (docId.isNullOrBlank() || name.isNullOrBlank()) continue
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                result.add(SafFileEntry(docId, docUri, name, mime, mod, size))
            }
        }
        return result
    }

    /**
     * Overwrites [fileName] in place inside [treeUri] if it already exists, or creates a new document.
     */
    fun writeOrOverwriteFile(
        resolver: ContentResolver,
        treeUri: Uri,
        fileName: String,
        mimeType: String,
        writer: (OutputStream) -> Unit,
    ): Uri {
        val existing = listFiles(resolver, treeUri).firstOrNull { it.name == fileName }
        val targetUri = if (existing != null) {
            existing.uri
        } else {
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            DocumentsContract.createDocument(resolver, parentDocUri, mimeType, fileName)
                ?: throw IllegalStateException("Could not create $fileName in selected folder")
        }
        val os = resolver.openOutputStream(targetUri, "wt")
            ?: resolver.openOutputStream(targetUri, "w")
            ?: throw IllegalStateException("Unable to open output stream for $fileName")
        os.use { writer(it) }
        return targetUri
    }

    fun readFileBytes(
        resolver: ContentResolver,
        docUri: Uri,
        maxBytes: Long = 120L * 1024L * 1024L,
    ): ByteArray? = resolver.openInputStream(docUri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16_384)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) throw IllegalArgumentException("File exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB)")
            out.write(buf, 0, n)
        }
        out.toByteArray()
    }

    fun resolveTreeLabel(resolver: ContentResolver, treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        val docUri = if (docId.isNotBlank()) {
            runCatching { DocumentsContract.buildDocumentUriUsingTree(treeUri, docId) }.getOrNull()
        } else null
        if (docUri != null) {
            runCatching {
                resolver.query(docUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val name = c.getString(0)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return docId.substringAfter(':').ifBlank { treeUri.lastPathSegment ?: "Selected Folder" }
    }
}
