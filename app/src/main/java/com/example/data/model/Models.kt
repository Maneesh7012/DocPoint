package com.example.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class DocumentType {
    PDF, IMAGE, TEXT, DOCX
}

@Serializable
data class ImageSpec(
    val widthPx: Int,
    val heightPx: Int,
    val minKb: Int,
    val maxKb: Int,
    val widthCm: Float? = null,
    val heightCm: Float? = null
)

@Serializable
data class ExamPresetSeed(
    val examId: String,
    val name: String,
    val shortCode: String,
    val photo: ImageSpec? = null,
    val signature: ImageSpec? = null,
    val combined: ImageSpec? = null,
    val rules: List<String> = emptyList(),
    val needsTextStrip: Boolean = false,
    val supportsTripleSignature: Boolean = false,
    val liveCaptureNote: String? = null,
    val lastUpdated: String = "2026-12"
)

@Serializable
data class PdfAnnotationStroke(
    val points: List<Pair<Float, Float>>,
    val colorArgb: Long,
    val strokeWidth: Float,
    val kind: String // "HIGHLIGHT", "UNDERLINE", "FREEHAND", "NOTE", "SIGNATURE"
)
