package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface DocPointRoute {
    @Serializable
    data object Onboarding : DocPointRoute

    @Serializable
    data object Home : DocPointRoute

    @Serializable
    data object Files : DocPointRoute

    @Serializable
    data object Tools : DocPointRoute

    @Serializable
    data object Settings : DocPointRoute

    @Serializable
    data class Scanner(val mode: String = "DOCUMENT") : DocPointRoute

    @Serializable
    data object ScanReview : DocPointRoute

    @Serializable
    data class PdfViewer(val documentId: Long) : DocPointRoute

    @Serializable
    data class ImageViewer(val documentId: Long) : DocPointRoute

    @Serializable
    data class TextViewer(val documentId: Long) : DocPointRoute

    @Serializable
    data class ImageToText(val documentId: Long? = null, val imagePath: String? = null) : DocPointRoute

    @Serializable
    data class PdfToImage(val documentId: Long? = null) : DocPointRoute

    @Serializable
    data class ExamResizer(val presetId: String? = null) : DocPointRoute

    @Serializable
    data class PdfTool(val toolId: String, val documentId: Long? = null) : DocPointRoute

    @Serializable
    data object SignatureMaker : DocPointRoute

    @Serializable
    data object QrScanner : DocPointRoute

    @Serializable
    data object ReceiptScanner : DocPointRoute

    @Serializable
    data object PassportPhoto : DocPointRoute
}
