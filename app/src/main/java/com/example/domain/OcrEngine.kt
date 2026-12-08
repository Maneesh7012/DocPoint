package com.example.domain

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class OcrLanguage(val displayName: String) {
    AUTO("Auto (Latin + Devanagari)"),
    LATIN("English / Latin"),
    DEVANAGARI("Hindi / Devanagari")
}

data class OcrBlock(
    val text: String,
    val boundingBox: Rect?
)

data class OcrResult(
    val fullText: String,
    val blocks: List<OcrBlock>,
    val csvTable: String? = null
)

data class ReceiptExtraction(
    val merchant: String,
    val date: String,
    val totalAmount: String,
    val csvRow: String
)

/**
 * Pluggable OCR abstraction so Tesseract (e.g. Malayalam/Tamil) can be added cleanly later.
 */
interface OcrService {
    val providerName: String
    suspend fun recognize(bitmap: Bitmap, language: OcrLanguage): OcrResult
}

class MlKitOcrService : OcrService {
    override val providerName: String = "ML Kit On-Device"

    private val latinClient by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val devanagariClient by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    override suspend fun recognize(bitmap: Bitmap, language: OcrLanguage): OcrResult =
        withContext(Dispatchers.IO) {
            val image = InputImage.fromBitmap(bitmap, 0)
            val resultText = when (language) {
                OcrLanguage.LATIN -> processWithClient(latinClient, image)
                OcrLanguage.DEVANAGARI -> processWithClient(devanagariClient, image)
                OcrLanguage.AUTO -> {
                    val latin = processWithClient(latinClient, image)
                    if (latin.text.isNotBlank()) latin else processWithClient(devanagariClient, image)
                }
            }
            val blocks = resultText.textBlocks.map { block ->
                OcrBlock(text = block.text, boundingBox = block.boundingBox)
            }
            val csv = detectTableAsCsv(resultText)
            OcrResult(
                fullText = resultText.text.trim(),
                blocks = blocks,
                csvTable = csv
            )
        }

    private suspend fun processWithClient(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        image: InputImage
    ): Text = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { text -> if (cont.isActive) cont.resume(text) }
            .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
    }

    /**
     * Beta table detection: clusters ML Kit lines by vertical band and sorts left-to-right into CSV rows.
     */
    private fun detectTableAsCsv(visionText: Text): String? {
        val lines = visionText.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
        if (lines.size < 2) return null

        val sorted = lines.sortedBy { it.boundingBox!!.centerY() }
        val rows = mutableListOf<MutableList<Text.Line>>()
        val rowTolerance = 24
        for (line in sorted) {
            val cy = line.boundingBox!!.centerY()
            val matchingRow = rows.lastOrNull()?.takeIf {
                kotlin.math.abs(it.first().boundingBox!!.centerY() - cy) <= rowTolerance
            }
            if (matchingRow != null) {
                matchingRow.add(line)
            } else {
                rows.add(mutableListOf(line))
            }
        }
        val multiColumnRows = rows.count { it.size >= 2 }
        if (multiColumnRows == 0) return null

        return rows.joinToString("\n") { row ->
            row.sortedBy { it.boundingBox!!.left }.joinToString(",") { cell ->
                val escaped = cell.text.replace("\"", "\"\"")
                "\"$escaped\""
            }
        }
    }

    fun extractReceiptSummary(ocrText: String): ReceiptExtraction {
        val lines = ocrText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val merchant = lines.firstOrNull() ?: "Receipt"
        val dateRegex = Regex("""\b(\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{4}[/-]\d{1,2}[/-]\d{1,2})\b""")
        val date = dateRegex.find(ocrText)?.value ?: ""
        val totalLine = lines.lastOrNull {
            it.contains("total", ignoreCase = true) ||
                it.contains("amount", ignoreCase = true) ||
                it.contains("net", ignoreCase = true)
        }
        val moneyRegex = Regex("""(?:₹|INR|Rs\.?|\$)?\s*(\d+(?:[.,]\d{2})?)""")
        val total = totalLine?.let { moneyRegex.findAll(it).lastOrNull()?.groupValues?.getOrNull(1) }
            ?: moneyRegex.findAll(ocrText).lastOrNull()?.groupValues?.getOrNull(1)
            ?: ""

        val csv = buildString {
            appendLine("Merchant,Date,Total")
            appendLine("\"${merchant.replace("\"", "\"\"")}\",\"$date\",\"$total\"")
        }
        return ReceiptExtraction(merchant = merchant, date = date, totalAmount = total, csvRow = csv)
    }

    suspend fun scanBarcodes(bitmap: Bitmap): List<String> = withContext(Dispatchers.IO) {
        val image = InputImage.fromBitmap(bitmap, 0)
        val scanner = BarcodeScanning.getClient()
        suspendCancellableCoroutine { cont ->
            scanner.process(image)
                .addOnSuccessListener { barcodes ->
                    if (cont.isActive) {
                        cont.resume(barcodes.mapNotNull { it.rawValue })
                    }
                }
                .addOnFailureListener { e ->
                    if (cont.isActive) cont.resumeWithException(e)
                }
        }
    }
}
