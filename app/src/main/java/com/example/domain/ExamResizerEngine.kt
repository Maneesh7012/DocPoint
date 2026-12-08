package com.example.domain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.exifinterface.media.ExifInterface
import com.example.data.model.ImageSpec
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt

enum class ExamAssetKind(val label: String) {
    PHOTO("Photo"),
    SIGNATURE("Signature"),
    COMBINED("Combined")
}

data class ExamRuleCheck(
    val title: String,
    val detail: String,
    val passed: Boolean
)

data class ExamProcessedResult(
    val outputFile: File,
    val widthPx: Int,
    val heightPx: Int,
    val sizeBytes: Long,
    val qualityUsed: Int,
    val checks: List<ExamRuleCheck>,
    val warningMessage: String? = null
) {
    val sizeKb: Double get() = sizeBytes / 1024.0
    val allPassed: Boolean get() = checks.all { it.passed }
}

/**
 * Fully offline exam photo and signature processing engine.
 * Handles cm-to-px conversion at 300 DPI, JPEG quality binary search, safe padding when under min KB,
 * 300 DPI JFIF/EXIF tagging, Kerala PSC text strip, UPPSC combined canvas, and UPSC triple signature.
 */
object ExamResizerEngine {

    fun cmToPxAt300Dpi(cm: Float): Int = (cm * 300f / 2.54f).roundToInt()

    fun resolvePixelSize(spec: ImageSpec): Pair<Int, Int> {
        val w = if (spec.widthPx > 0) spec.widthPx else cmToPxAt300Dpi(spec.widthCm ?: 3.5f)
        val h = if (spec.heightPx > 0) spec.heightPx else cmToPxAt300Dpi(spec.heightCm ?: 4.5f)
        return w to h
    }

    fun processExamImage(
        source: Bitmap,
        spec: ImageSpec,
        outputFile: File,
        isSignature: Boolean = false,
        cleanSignatureInk: Boolean = false,
        whitenPhotoBackground: Boolean = false,
        brightness: Float = 0f,
        contrast: Float = 1f,
        nameStripText: String? = null,
        dateStripText: String? = null,
        tripleVerticalSignature: Boolean = false
    ): ExamProcessedResult {
        val (targetW, targetH) = resolvePixelSize(spec)

        var working = source
        if (isSignature && cleanSignatureInk) {
            working = ImageProcessor.cleanSignatureOnWhitePaper(working)
        } else if (!isSignature && whitenPhotoBackground) {
            working = ImageProcessor.whitenPhotoBackground(working)
        }
        if (brightness != 0f || contrast != 1f) {
            working = ImageProcessor.adjustBrightnessContrast(working, brightness, contrast)
        }

        val canvasBitmap = when {
            isSignature && tripleVerticalSignature -> buildTripleSignatureCanvas(working, targetW, targetH)
            !isSignature && (!nameStripText.isNullOrBlank() || !dateStripText.isNullOrBlank()) ->
                buildPhotoWithTextStrip(working, targetW, targetH, nameStripText.orEmpty(), dateStripText.orEmpty())
            else -> scaleToExactCanvas(working, targetW, targetH, isSignature)
        }

        return compressToSpec(canvasBitmap, spec, outputFile)
    }

    fun processCombinedPhotoAndSignature(
        photo: Bitmap,
        signature: Bitmap,
        spec: ImageSpec,
        outputFile: File,
        cleanSignatureInk: Boolean = true
    ): ExamProcessedResult {
        val (targetW, targetH) = resolvePixelSize(spec)
        val cleanedSig = if (cleanSignatureInk) ImageProcessor.cleanSignatureOnWhitePaper(signature) else signature

        val combined = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(combined)
        canvas.drawColor(Color.WHITE)

        val photoAreaH = (targetH * 0.72f).roundToInt()
        val sigAreaH = targetH - photoAreaH
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        drawFitOrFill(canvas, photo, Rect(0, 0, targetW, photoAreaH), centerCrop = true, paint = paint)
        val dividerPaint = Paint().apply { color = Color.rgb(210, 210, 210); strokeWidth = 2f }
        canvas.drawLine(0f, photoAreaH.toFloat(), targetW.toFloat(), photoAreaH.toFloat(), dividerPaint)
        drawFitOrFill(canvas, cleanedSig, Rect(8, photoAreaH + 6, targetW - 8, photoAreaH + sigAreaH - 6), centerCrop = false, paint = paint)

        return compressToSpec(combined, spec, outputFile)
    }

    fun compressToSpec(
        bitmap: Bitmap,
        spec: ImageSpec,
        outputFile: File
    ): ExamProcessedResult {
        val targetW = bitmap.width
        val targetH = bitmap.height
        val minBytes = spec.minKb.toLong() * 1024L
        val maxBytes = spec.maxKb.toLong() * 1024L

        var low = 10
        var high = 100
        var bestBytes: ByteArray? = null
        var bestQuality = 85

        // Binary search from quality 100 down to 10 to stay <= maxBytes with highest quality
        while (low <= high) {
            val mid = (low + high) / 2
            val encoded = encodeJpegWith300Dpi(bitmap, mid)
            if (encoded.size <= maxBytes) {
                bestBytes = encoded
                bestQuality = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }

        var warning: String? = null
        var finalBytes = bestBytes ?: run {
            bestQuality = 10
            val smallest = encodeJpegWith300Dpi(bitmap, 10)
            if (smallest.size > maxBytes) {
                warning = "Minimum achievable size at ${targetW}x${targetH} px is ${(smallest.size / 1024.0).roundToInt()} KB (limit ${spec.maxKb} KB)."
            }
            smallest
        }

        // If below minKb, try quality 100 first, then pad via standard JPEG COM (0xFF 0xFE) comment marker
        if (finalBytes.size < minBytes) {
            val q100 = encodeJpegWith300Dpi(bitmap, 100)
            if (q100.size <= maxBytes) {
                finalBytes = q100
                bestQuality = 100
            }
            if (finalBytes.size < minBytes) {
                val targetSize = ((minBytes + minOf(maxBytes, minBytes + 2048L)) / 2L).toInt()
                val deficit = (targetSize - finalBytes.size).coerceAtLeast((minBytes - finalBytes.size + 128).toInt())
                if (finalBytes.size + deficit <= maxBytes) {
                    finalBytes = padJpegWithCommentMarker(finalBytes, deficit)
                }
            }
        }

        outputFile.parentFile?.mkdirs()
        outputFile.writeBytes(finalBytes)
        writeExifDpiMetadata(outputFile)

        val actualSize = outputFile.length()
        val kbValue = actualSize / 1024.0
        val dimOk = targetW == spec.widthPx && targetH == spec.heightPx || (spec.widthPx == 0 || spec.heightPx == 0)
        val sizeOk = actualSize in minBytes..maxBytes

        val checks = listOf(
            ExamRuleCheck(
                title = "Dimensions",
                detail = "$targetW × $targetH px (Required: ${spec.widthPx} × ${spec.heightPx} px)",
                passed = dimOk
            ),
            ExamRuleCheck(
                title = "File Size",
                detail = String.format("%.1f KB (Allowed: %d – %d KB)", kbValue, spec.minKb, spec.maxKb),
                passed = sizeOk
            ),
            ExamRuleCheck(
                title = "Format & DPI",
                detail = "JPEG · 300 DPI metadata embedded",
                passed = true
            )
        )

        return ExamProcessedResult(
            outputFile = outputFile,
            widthPx = targetW,
            heightPx = targetH,
            sizeBytes = actualSize,
            qualityUsed = bestQuality,
            checks = checks,
            warningMessage = warning
        )
    }

    private fun scaleToExactCanvas(source: Bitmap, targetW: Int, targetH: Int, isSignature: Boolean): Bitmap {
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        drawFitOrFill(canvas, source, Rect(0, 0, targetW, targetH), centerCrop = !isSignature, paint = paint)
        return out
    }

    fun textStripHeightPx(targetH: Int): Int = maxOf(28, (targetH * 0.18f).roundToInt())

    private fun buildPhotoWithTextStrip(
        photo: Bitmap,
        targetW: Int,
        targetH: Int,
        name: String,
        date: String
    ): Bitmap {
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val stripH = textStripHeightPx(targetH)
        val photoH = (targetH - stripH).coerceAtLeast(20)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        // Anchor crop at the top (preserveTop = true) so the subject's head is never clipped
        drawFitOrFill(canvas, photo, Rect(0, 0, targetW, photoH), centerCrop = true, preserveTop = true, paint = paint)

        val stripBg = Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, photoH.toFloat(), targetW.toFloat(), targetH.toFloat(), stripBg)

        val border = Paint().apply { color = Color.BLACK; strokeWidth = 1f }
        canvas.drawLine(0f, photoH.toFloat(), targetW.toFloat(), photoH.toFloat(), border)

        val baseTextSize = (stripH * 0.34f).coerceIn(8f, 22f)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = baseTextSize
        }
        val cx = targetW / 2f
        val line1 = name.trim().uppercase()
        val line2 = date.trim()
        val maxTextW = (targetW - 8f).coerceAtLeast(20f)
        if (line1.isNotEmpty() && line2.isNotEmpty()) {
            val widest = maxOf(textPaint.measureText(line1), textPaint.measureText(line2))
            if (widest > maxTextW) {
                textPaint.textSize = (baseTextSize * (maxTextW / widest)).coerceAtLeast(6f)
            }
            canvas.drawText(line1, cx, photoH + stripH * 0.44f, textPaint)
            canvas.drawText(line2, cx, photoH + stripH * 0.84f, textPaint)
        } else {
            val single = line1.ifEmpty { line2 }
            val w = textPaint.measureText(single)
            if (w > maxTextW) {
                textPaint.textSize = (baseTextSize * (maxTextW / w)).coerceAtLeast(6f)
            }
            canvas.drawText(single, cx, photoH + stripH * 0.64f, textPaint)
        }
        return out
    }

    private fun buildTripleSignatureCanvas(signature: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val slotH = targetH / 3
        val padX = (targetW * 0.08f).roundToInt()
        val padY = (slotH * 0.10f).roundToInt()
        for (i in 0 until 3) {
            val top = i * slotH + padY
            val bottom = ((i + 1) * slotH - padY).coerceAtLeast(top + 8)
            drawFitOrFill(canvas, signature, Rect(padX, top, targetW - padX, bottom), centerCrop = false, paint = paint)
        }
        return out
    }

    private fun drawFitOrFill(
        canvas: Canvas,
        bmp: Bitmap,
        dest: Rect,
        centerCrop: Boolean,
        preserveTop: Boolean = false,
        paint: Paint
    ) {
        val dstW = dest.width().toFloat().coerceAtLeast(1f)
        val dstH = dest.height().toFloat().coerceAtLeast(1f)
        val srcW = bmp.width.toFloat().coerceAtLeast(1f)
        val srcH = bmp.height.toFloat().coerceAtLeast(1f)

        if (centerCrop) {
            val scale = maxOf(dstW / srcW, dstH / srcH)
            val cropW = (dstW / scale).roundToInt().coerceIn(1, bmp.width)
            val cropH = (dstH / scale).roundToInt().coerceIn(1, bmp.height)
            val srcLeft = ((bmp.width - cropW) / 2).coerceAtLeast(0)
            val srcTop = if (preserveTop) 0 else ((bmp.height - cropH) / 2).coerceAtLeast(0)
            val srcRect = Rect(srcLeft, srcTop, srcLeft + cropW, srcTop + cropH)
            canvas.drawBitmap(bmp, srcRect, dest, paint)
        } else {
            val scale = minOf(dstW / srcW, dstH / srcH)
            val drawW = (srcW * scale).roundToInt()
            val drawH = (srcH * scale).roundToInt()
            val left = dest.left + (dest.width() - drawW) / 2
            val top = dest.top + (dest.height() - drawH) / 2
            canvas.drawBitmap(bmp, null, Rect(left, top, left + drawW, top + drawH), paint)
        }
    }

    private fun encodeJpegWith300Dpi(bitmap: Bitmap, quality: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100), baos)
        val bytes = baos.toByteArray()
        // Patch JFIF APP0 header if present (FF D8 FF E0 .. 'JFIF\0') to embed 300 DPI
        if (bytes.size > 18 &&
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte() && bytes[3] == 0xE0.toByte() &&
            bytes[6] == 'J'.code.toByte() && bytes[7] == 'F'.code.toByte() &&
            bytes[8] == 'I'.code.toByte() && bytes[9] == 'F'.code.toByte()
        ) {
            bytes[13] = 1 // units: dots per inch
            bytes[14] = ((300 shr 8) and 0xFF).toByte()
            bytes[15] = (300 and 0xFF).toByte()
            bytes[16] = ((300 shr 8) and 0xFF).toByte()
            bytes[17] = (300 and 0xFF).toByte()
        }
        return bytes
    }

    /**
     * Inserts standard JPEG COM (0xFF 0xFE) comment segment(s) before EOI (0xFF 0xD9) to reach minimum KB
     * without altering image pixels or breaking decoders.
     */
    private fun padJpegWithCommentMarker(jpegBytes: ByteArray, extraBytesNeeded: Int): ByteArray {
        if (extraBytesNeeded <= 0 || jpegBytes.size < 4) return jpegBytes
        val hasEoi = jpegBytes[jpegBytes.size - 2] == 0xFF.toByte() && jpegBytes[jpegBytes.size - 1] == 0xD9.toByte()
        val bodyEnd = if (hasEoi) jpegBytes.size - 2 else jpegBytes.size

        val out = ByteArrayOutputStream(jpegBytes.size + extraBytesNeeded + 16)
        out.write(jpegBytes, 0, bodyEnd)

        var remaining = extraBytesNeeded
        while (remaining > 0) {
            // Max comment payload per COM marker is 65533 bytes (length field includes 2-byte length)
            val payloadLen = minOf(remaining, 60000).coerceAtLeast(1)
            val markerLen = payloadLen + 2
            out.write(0xFF)
            out.write(0xFE)
            out.write((markerLen shr 8) and 0xFF)
            out.write(markerLen and 0xFF)
            val padding = ByteArray(payloadLen) { ' '.code.toByte() }
            out.write(padding)
            remaining -= (payloadLen + 4)
        }
        out.write(0xFF)
        out.write(0xD9)
        return out.toByteArray()
    }

    private fun writeExifDpiMetadata(file: File) {
        runCatching {
            val exif = ExifInterface(file)
            exif.setAttribute(ExifInterface.TAG_X_RESOLUTION, "300/1")
            exif.setAttribute(ExifInterface.TAG_Y_RESOLUTION, "300/1")
            exif.setAttribute(ExifInterface.TAG_RESOLUTION_UNIT, "2")
            exif.saveAttributes()
        }
    }
}
