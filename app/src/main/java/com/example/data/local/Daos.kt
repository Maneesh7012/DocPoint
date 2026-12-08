package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY modifiedAt DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isExamFile = 1 ORDER BY modifiedAt DESC LIMIT 20")
    fun observeExamFiles(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun getById(id: Long): DocumentEntity?

    @Query("SELECT * FROM documents WHERE id = :id")
    fun observeById(id: Long): Flow<DocumentEntity?>

    @Query(
        """
        SELECT documents.* FROM documents
        JOIN documents_fts ON documents.id = documents_fts.rowid
        WHERE documents_fts MATCH :ftsQuery
        ORDER BY documents.modifiedAt DESC
        """
    )
    fun searchFts(ftsQuery: String): Flow<List<DocumentEntity>>

    @Query(
        """
        SELECT * FROM documents
        WHERE name LIKE '%' || :query || '%' OR ocrText LIKE '%' || :query || '%'
        ORDER BY modifiedAt DESC
        """
    )
    fun searchLike(query: String): Flow<List<DocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(doc: DocumentEntity): Long

    @Update
    suspend fun update(doc: DocumentEntity)

    @Delete
    suspend fun delete(doc: DocumentEntity)

    @Query("DELETE FROM documents WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE documents SET folderId = :folderId, modifiedAt = :now WHERE id IN (:ids)")
    suspend fun moveToFolder(ids: List<Long>, folderId: Long?, now: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET name = :newName, modifiedAt = :now WHERE id = :id")
    suspend fun rename(id: Long, newName: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET ocrText = :ocrText, modifiedAt = :now WHERE id = :id")
    suspend fun updateOcrText(id: Long, ocrText: String, now: Long = System.currentTimeMillis())
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name ASC")
    fun observeAll(): Flow<List<FolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: FolderEntity): Long

    @Delete
    suspend fun delete(folder: FolderEntity)
}

@Dao
interface SignatureDao {
    @Query("SELECT * FROM signatures ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SignatureEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(signature: SignatureEntity): Long

    @Delete
    suspend fun delete(signature: SignatureEntity)
}

@Dao
interface ExamPresetDao {
    @Query("SELECT * FROM exam_presets ORDER BY isCustom ASC, id ASC")
    fun observeAll(): Flow<List<ExamPresetEntity>>

    @Query("SELECT * FROM exam_presets WHERE examId = :examId LIMIT 1")
    suspend fun getByExamId(examId: String): ExamPresetEntity?

    @Query("SELECT COUNT(*) FROM exam_presets")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(presets: List<ExamPresetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(preset: ExamPresetEntity): Long

    @Update
    suspend fun update(preset: ExamPresetEntity)

    @Delete
    suspend fun delete(preset: ExamPresetEntity)
}

@Dao
interface PdfMetadataDao {
    @Query("SELECT * FROM pdf_bookmarks WHERE documentId = :docId ORDER BY pageIndex ASC")
    fun observeBookmarks(docId: Long): Flow<List<PdfBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: PdfBookmarkEntity): Long

    @Query("DELETE FROM pdf_bookmarks WHERE documentId = :docId AND pageIndex = :pageIndex")
    suspend fun removeBookmark(docId: Long, pageIndex: Int)

    @Query("SELECT * FROM pdf_annotations WHERE documentId = :docId ORDER BY createdAt ASC")
    fun observeAnnotations(docId: Long): Flow<List<PdfAnnotationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnnotation(annotation: PdfAnnotationEntity): Long

    @Query("DELETE FROM pdf_annotations WHERE id = :id")
    suspend fun deleteAnnotation(id: Long)
}
