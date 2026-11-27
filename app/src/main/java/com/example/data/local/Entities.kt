package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recent_documents")
data class RecentDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val originalUriString: String?,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false,
    val isEncrypted: Boolean = false,
    val hasAutosaveDraft: Boolean = false,
    val autosavePath: String? = null
)

@Entity(tableName = "saved_signatures")
data class SavedSignatureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val pngFilePath: String,
    val widthPx: Int,
    val heightPx: Int,
    val createdAt: Long = System.currentTimeMillis()
)
