package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.RecentDocumentDao
import com.example.data.local.RecentDocumentEntity
import com.example.data.local.SavedSignatureDao
import com.example.data.local.SavedSignatureEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class PdfRepository(
    private val context: Context,
    private val recentDocumentDao: RecentDocumentDao,
    private val savedSignatureDao: SavedSignatureDao
) {
    val recentDocuments: Flow<List<RecentDocumentEntity>> = recentDocumentDao.observeAllRecent()
    val savedSignatures: Flow<List<SavedSignatureEntity>> = savedSignatureDao.observeAllSignatures()

    val workspaceDir: File
        get() = File(context.filesDir, "workspace_pdfs").apply { if (!exists()) mkdirs() }

    val signaturesDir: File
        get() = File(context.filesDir, "signatures").apply { if (!exists()) mkdirs() }

    val autosaveDir: File
        get() = File(context.filesDir, "autosaves").apply { if (!exists()) mkdirs() }

    val historyDir: File
        get() = File(context.cacheDir, "undo_history").apply { if (!exists()) mkdirs() }

    val exportsDir: File
        get() = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }

    suspend fun importUriToWorkspace(uri: Uri): File = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        val displayName = resolveDisplayName(uri)
        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val uniqueFile = File(workspaceDir, "${System.currentTimeMillis()}_$safeName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(uniqueFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Unable to read selected PDF from storage.")
        uniqueFile
    }

    fun resolveDisplayName(uri: Uri): String {
        var name = "Document.pdf"
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    }
                }
            }
        }
        return if (name.endsWith(".pdf", ignoreCase = true)) name else "$name.pdf"
    }

    suspend fun recordRecentDocument(
        displayName: String,
        originalUriString: String?,
        localFilePath: String,
        pageCount: Int,
        isEncrypted: Boolean = false
    ): RecentDocumentEntity = withContext(Dispatchers.IO) {
        val file = File(localFilePath)
        val existing = originalUriString?.let { recentDocumentDao.findByOriginalUri(it) }
            ?: recentDocumentDao.findByLocalPath(localFilePath)
        val entity = if (existing != null) {
            existing.copy(
                displayName = displayName,
                localFilePath = localFilePath,
                fileSizeBytes = file.length(),
                pageCount = pageCount,
                lastOpenedAt = System.currentTimeMillis(),
                isEncrypted = isEncrypted
            )
        } else {
            RecentDocumentEntity(
                displayName = displayName,
                originalUriString = originalUriString,
                localFilePath = localFilePath,
                fileSizeBytes = file.length(),
                pageCount = pageCount,
                lastOpenedAt = System.currentTimeMillis(),
                isEncrypted = isEncrypted
            )
        }
        val id = recentDocumentDao.upsert(entity)
        entity.copy(id = if (entity.id == 0L) id else entity.id)
    }

    suspend fun saveAutosaveDraft(docId: Long, workingFile: File): String = withContext(Dispatchers.IO) {
        val draftFile = File(autosaveDir, "draft_${docId}.pdf")
        workingFile.copyTo(draftFile, overwrite = true)
        recentDocumentDao.updateAutosave(docId, true, draftFile.absolutePath, System.currentTimeMillis())
        draftFile.absolutePath
    }

    suspend fun clearAutosaveDraft(docId: Long) = withContext(Dispatchers.IO) {
        val draftFile = File(autosaveDir, "draft_${docId}.pdf")
        if (draftFile.exists()) draftFile.delete()
        recentDocumentDao.updateAutosave(docId, false, null, System.currentTimeMillis())
    }

    suspend fun writeFileToUri(sourceFile: File, targetUri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(targetUri, "wt")?.use { output ->
            sourceFile.inputStream().use { input ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Cannot write to target location. Choose Save As instead.")
    }

    suspend fun togglePinned(id: Long, pinned: Boolean) = recentDocumentDao.setPinned(id, pinned)

    suspend fun removeRecent(id: Long) = recentDocumentDao.deleteById(id)

    suspend fun saveSignature(name: String, pngFile: File, widthPx: Int, heightPx: Int): Long {
        return savedSignatureDao.insert(
            SavedSignatureEntity(
                name = name,
                pngFilePath = pngFile.absolutePath,
                widthPx = widthPx,
                heightPx = heightPx
            )
        )
    }

    suspend fun deleteSignature(entity: SavedSignatureEntity) = withContext(Dispatchers.IO) {
        File(entity.pngFilePath).delete()
        savedSignatureDao.deleteById(entity.id)
    }

    suspend fun listWorkspacePdfFiles(): List<File> = withContext(Dispatchers.IO) {
        workspaceDir.listFiles { f -> f.isFile && f.extension.equals("pdf", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    suspend fun clearTemporaryCache(): Long = withContext(Dispatchers.IO) {
        var cleared = 0L
        listOf(historyDir, exportsDir).forEach { dir ->
            dir.listFiles()?.forEach { f ->
                cleared += f.length()
                f.deleteRecursively()
            }
        }
        cleared
    }
}
