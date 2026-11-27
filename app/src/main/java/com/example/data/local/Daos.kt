package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RecentDocumentDao {
    @Query("SELECT * FROM recent_documents ORDER BY isPinned DESC, lastOpenedAt DESC")
    fun observeAllRecent(): Flow<List<RecentDocumentEntity>>

    @Query("SELECT * FROM recent_documents WHERE localFilePath = :path LIMIT 1")
    suspend fun findByLocalPath(path: String): RecentDocumentEntity?

    @Query("SELECT * FROM recent_documents WHERE originalUriString = :uri LIMIT 1")
    suspend fun findByOriginalUri(uri: String): RecentDocumentEntity?

    @Query("SELECT * FROM recent_documents WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): RecentDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(document: RecentDocumentEntity): Long

    @Update
    suspend fun update(document: RecentDocumentEntity)

    @Query("UPDATE recent_documents SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE recent_documents SET hasAutosaveDraft = :hasDraft, autosavePath = :autosavePath, lastOpenedAt = :timestamp WHERE id = :id")
    suspend fun updateAutosave(id: Long, hasDraft: Boolean, autosavePath: String?, timestamp: Long)

    @Query("DELETE FROM recent_documents WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM recent_documents")
    suspend fun clearAll()
}

@Dao
interface SavedSignatureDao {
    @Query("SELECT * FROM saved_signatures ORDER BY createdAt DESC")
    fun observeAllSignatures(): Flow<List<SavedSignatureEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(signature: SavedSignatureEntity): Long

    @Query("DELETE FROM saved_signatures WHERE id = :id")
    suspend fun deleteById(id: Long)
}
