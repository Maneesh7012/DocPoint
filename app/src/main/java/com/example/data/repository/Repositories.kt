package com.example.data.repository

import android.content.Context
import com.example.data.local.DocumentDao
import com.example.data.local.DocumentEntity
import com.example.data.local.ExamPresetDao
import com.example.data.local.ExamPresetEntity
import com.example.data.local.FolderDao
import com.example.data.local.FolderEntity
import com.example.data.local.PdfAnnotationEntity
import com.example.data.local.PdfBookmarkEntity
import com.example.data.local.PdfMetadataDao
import com.example.data.local.SignatureDao
import com.example.data.local.SignatureEntity
import com.example.data.model.ExamPresetSeed
import com.example.data.model.ImageSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class DocumentRepository(
    private val documentDao: DocumentDao,
    private val folderDao: FolderDao,
    private val signatureDao: SignatureDao,
    private val pdfMetadataDao: PdfMetadataDao
) {
    fun observeAllDocuments(): Flow<List<DocumentEntity>> = documentDao.observeAll()

    fun observeExamFiles(): Flow<List<DocumentEntity>> = documentDao.observeExamFiles()

    fun observeDocument(id: Long): Flow<DocumentEntity?> = documentDao.observeById(id)

    fun observeFolders(): Flow<List<FolderEntity>> = folderDao.observeAll()

    fun observeSignatures(): Flow<List<SignatureEntity>> = signatureDao.observeAll()

    fun searchDocuments(query: String): Flow<List<DocumentEntity>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return documentDao.observeAll()
        val ftsTokens = trimmed.split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString(" ") { token ->
                val clean = token.replace(Regex("[^\\p{L}\\p{N}_]"), "")
                if (clean.isNotEmpty()) "$clean*" else ""
            }.trim()
        return if (ftsTokens.isNotEmpty()) {
            documentDao.searchFts(ftsTokens)
        } else {
            documentDao.searchLike(trimmed)
        }
    }

    suspend fun getDocumentById(id: Long): DocumentEntity? = documentDao.getById(id)

    suspend fun insertDocument(document: DocumentEntity): Long = documentDao.insert(document)

    suspend fun updateDocument(document: DocumentEntity) = documentDao.update(document)

    suspend fun renameDocument(id: Long, newName: String) = documentDao.rename(id, newName)

    suspend fun updateOcrText(id: Long, text: String) = documentDao.updateOcrText(id, text)

    suspend fun deleteDocument(document: DocumentEntity) = documentDao.delete(document)

    suspend fun deleteDocuments(ids: List<Long>) = documentDao.deleteByIds(ids)

    suspend fun moveToFolder(ids: List<Long>, folderId: Long?) = documentDao.moveToFolder(ids, folderId)

    suspend fun createFolder(name: String): Long = folderDao.insert(FolderEntity(name = name.trim()))

    suspend fun deleteFolder(folder: FolderEntity) = folderDao.delete(folder)

    suspend fun saveSignature(name: String, path: String): Long =
        signatureDao.insert(SignatureEntity(name = name, path = path))

    suspend fun deleteSignature(signature: SignatureEntity) {
        runCatching { File(signature.path).delete() }
        signatureDao.delete(signature)
    }

    fun observeBookmarks(docId: Long): Flow<List<PdfBookmarkEntity>> =
        pdfMetadataDao.observeBookmarks(docId)

    suspend fun toggleBookmark(docId: Long, pageIndex: Int, existing: Boolean) {
        if (existing) {
            pdfMetadataDao.removeBookmark(docId, pageIndex)
        } else {
            pdfMetadataDao.insertBookmark(
                PdfBookmarkEntity(
                    documentId = docId,
                    pageIndex = pageIndex,
                    label = "Page ${pageIndex + 1}"
                )
            )
        }
    }

    fun observeAnnotations(docId: Long): Flow<List<PdfAnnotationEntity>> =
        pdfMetadataDao.observeAnnotations(docId)

    suspend fun addAnnotation(annotation: PdfAnnotationEntity): Long =
        pdfMetadataDao.insertAnnotation(annotation)

    suspend fun deleteAnnotation(id: Long) = pdfMetadataDao.deleteAnnotation(id)
}

data class ExamPreset(
    val id: Long,
    val examId: String,
    val name: String,
    val shortCode: String,
    val photoSpec: ImageSpec?,
    val signatureSpec: ImageSpec?,
    val combinedSpec: ImageSpec?,
    val rules: List<String>,
    val needsTextStrip: Boolean,
    val supportsTripleSignature: Boolean,
    val liveCaptureNote: String?,
    val isCustom: Boolean,
    val lastUpdated: String
)

class ExamPresetRepository(
    private val context: Context,
    private val examPresetDao: ExamPresetDao
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observePresets(): Flow<List<ExamPresetEntity>> = examPresetDao.observeAll()

    suspend fun seedFromAssetsIfEmpty() = withContext(Dispatchers.IO) {
        if (examPresetDao.count() > 0) return@withContext
        val raw = context.assets.open("exam_presets.json").bufferedReader().use { it.readText() }
        val seeds = json.decodeFromString<List<ExamPresetSeed>>(raw)
        val entities = seeds.map { seed ->
            ExamPresetEntity(
                examId = seed.examId,
                name = seed.name,
                shortCode = seed.shortCode,
                photoSpecJson = seed.photo?.let { json.encodeToString(it) },
                signatureSpecJson = seed.signature?.let { json.encodeToString(it) },
                combinedSpecJson = seed.combined?.let { json.encodeToString(it) },
                rulesJson = json.encodeToString(seed.rules),
                needsTextStrip = seed.needsTextStrip,
                supportsTripleSignature = seed.supportsTripleSignature,
                liveCaptureNote = seed.liveCaptureNote,
                isCustom = false,
                lastUpdated = seed.lastUpdated
            )
        }
        examPresetDao.insertAll(entities)
    }

    fun toDomain(entity: ExamPresetEntity): ExamPreset = ExamPreset(
        id = entity.id,
        examId = entity.examId,
        name = entity.name,
        shortCode = entity.shortCode,
        photoSpec = entity.photoSpecJson?.let { runCatching { json.decodeFromString<ImageSpec>(it) }.getOrNull() },
        signatureSpec = entity.signatureSpecJson?.let { runCatching { json.decodeFromString<ImageSpec>(it) }.getOrNull() },
        combinedSpec = entity.combinedSpecJson?.let { runCatching { json.decodeFromString<ImageSpec>(it) }.getOrNull() },
        rules = runCatching { json.decodeFromString<List<String>>(entity.rulesJson) }.getOrDefault(emptyList()),
        needsTextStrip = entity.needsTextStrip,
        supportsTripleSignature = entity.supportsTripleSignature,
        liveCaptureNote = entity.liveCaptureNote,
        isCustom = entity.isCustom,
        lastUpdated = entity.lastUpdated
    )

    suspend fun saveCustomOrUpdatedPreset(preset: ExamPreset) {
        val entity = ExamPresetEntity(
            id = preset.id,
            examId = preset.examId,
            name = preset.name,
            shortCode = preset.shortCode,
            photoSpecJson = preset.photoSpec?.let { json.encodeToString(it) },
            signatureSpecJson = preset.signatureSpec?.let { json.encodeToString(it) },
            combinedSpecJson = preset.combinedSpec?.let { json.encodeToString(it) },
            rulesJson = json.encodeToString(preset.rules),
            needsTextStrip = preset.needsTextStrip,
            supportsTripleSignature = preset.supportsTripleSignature,
            liveCaptureNote = preset.liveCaptureNote,
            isCustom = preset.isCustom,
            lastUpdated = preset.lastUpdated
        )
        if (preset.id == 0L) {
            examPresetDao.insert(entity)
        } else {
            examPresetDao.update(entity)
        }
    }

    suspend fun deleteCustomPreset(entity: ExamPresetEntity) {
        if (entity.isCustom) {
            examPresetDao.delete(entity)
        }
    }
}
