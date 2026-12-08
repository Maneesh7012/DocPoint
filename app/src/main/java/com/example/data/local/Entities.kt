package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.PrimaryKey

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val filePath: String,
    val contentUri: String? = null,
    val type: String, // PDF, IMAGE, TEXT, DOCX
    val mimeType: String,
    val sizeBytes: Long,
    val pageCount: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis(),
    val folderId: Long? = null,
    val ocrText: String = "",
    val tags: String = "",
    val isFavorite: Boolean = false,
    val isExamFile: Boolean = false,
    val thumbnailPath: String? = null
)

@Fts4(contentEntity = DocumentEntity::class)
@Entity(tableName = "documents_fts")
data class DocumentFtsEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val rowId: Int,
    val name: String,
    val ocrText: String
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "signatures")
data class SignatureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val path: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "exam_presets")
data class ExamPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val examId: String,
    val name: String,
    val shortCode: String,
    val photoSpecJson: String? = null,
    val signatureSpecJson: String? = null,
    val combinedSpecJson: String? = null,
    val rulesJson: String = "[]",
    val needsTextStrip: Boolean = false,
    val supportsTripleSignature: Boolean = false,
    val liveCaptureNote: String? = null,
    val isCustom: Boolean = false,
    val lastUpdated: String = "2026-12"
)

@Entity(tableName = "pdf_bookmarks")
data class PdfBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val pageIndex: Int,
    val label: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pdf_annotations")
data class PdfAnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val pageIndex: Int,
    val kind: String, // HIGHLIGHT, UNDERLINE, FREEHAND, NOTE, SIGNATURE
    val payloadJson: String,
    val noteText: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
