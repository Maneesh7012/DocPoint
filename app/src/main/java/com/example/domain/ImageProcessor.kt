package com.example.domain

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import androidx.exifinterface.media.ExifInterface
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class ScanFilter(val displayName: String) {
    ORIGINAL("Original"),
    AUTO_ENHANCE("Auto"),
    MAGIC_COLOR("Magic Color"),
    GRAYSCALE("Grayscale"),
    BLACK_AND_WHITE("B&W"),
    REMOVE_SHADOWS("No Shadow")
}

object ImageProcessor {

    fun decodeWithExifOrientation(inputStreamProvider: () -> InputStream?, maxDimension: Int = 2400): Bitmap? {
        val orientation = inputStreamProvider()?.use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        inputStreamProvider()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val maxSide = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxSide / sampleSize > maxDimension) {
            sampleSize *= 2
        }

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = inputStreamProvider()?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        return applyExifOrientation(decoded, orientation)
    }

    fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun rotateBitmap(bitmap: Bitmap, degrees: Float): Bitmap {
        if (degrees % 360f == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /**
     * Normalized [0f..1f] 4-point quad in TL, TR, BR, BL order using Sobel edge energy.
     */
    fun detectDocumentQuad(bitmap: Bitmap): List<PointF> {
        val targetW = 160
        val scale = targetW.toFloat() / max(1, bitmap.width)
        val targetH = max(40, (bitmap.height * scale).roundToInt())
        val small = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        val pixels = IntArray(targetW * targetH)
        small.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
        if (small != bitmap) small.recycle()

        val lum = IntArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            lum[i] = ((c shr 16 and 0xFF) * 77 + (c shr 8 and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
        }

        // Find high-gradient pixels near outer quadrants to snap corners
        var tlBest = Float.MAX_VALUE
        var trBest = Float.MAX_VALUE
        var brBest = Float.MAX_VALUE
        var blBest = Float.MAX_VALUE

        var tl = PointF(0.08f, 0.08f)
        var tr = PointF(0.92f, 0.08f)
        var br = PointF(0.92f, 0.92f)
        var bl = PointF(0.08f, 0.92f)

        val threshold = 48
        for (y in 2 until targetH - 2) {
            val ny = y.toFloat() / targetH
            for (x in 2 until targetW - 2) {
                val idx = y * targetW + x
                val gx = abs(lum[idx + 1] - lum[idx - 1])
                val gy = abs(lum[idx + targetW] - lum[idx - targetW])
                if (gx + gy > threshold) {
                    val nx = x.toFloat() / targetW
                    if (nx < 0.45f && ny < 0.45f) {
                        val d = nx * nx + ny * ny
                        if (d < tlBest) { tlBest = d; tl = PointF(nx, ny) }
                    } else if (nx > 0.55f && ny < 0.45f) {
                        val d = (1f - nx) * (1f - nx) + ny * ny
                        if (d < trBest) { trBest = d; tr = PointF(nx, ny) }
                    } else if (nx > 0.55f && ny > 0.55f) {
                        val d = (1f - nx) * (1f - nx) + (1f - ny) * (1f - ny)
                        if (d < brBest) { brBest = d; br = PointF(nx, ny) }
                    } else if (nx < 0.45f && ny > 0.55f) {
                        val d = nx * nx + (1f - ny) * (1f - ny)
                        if (d < blBest) { blBest = d; bl = PointF(nx, ny) }
                    }
                }
            }
        }
        return listOf(tl, tr, br, bl)
    }

    /**
     * Exact 4-point perspective crop using Skia Matrix.setPolyToPoly.
     * [normalizedCorners] must be in TL, TR, BR, BL order with values in 0f..1f.
     */
    fun perspectiveCrop(source: Bitmap, normalizedCorners: List<PointF>): Bitmap {
        if (normalizedCorners.size != 4) return source
        val w = source.width.toFloat()
        val h = source.height.toFloat()
        val tl = PointF(normalizedCorners[0].x * w, normalizedCorners[0].y * h)
        val tr = PointF(normalizedCorners[1].x * w, normalizedCorners[1].y * h)
        val br = PointF(normalizedCorners[2].x * w, normalizedCorners[2].y * h)
        val bl = PointF(normalizedCorners[3].x * w, normalizedCorners[3].y * h)

        val topW = hypot(tr.x - tl.x, tr.y - tl.y)
        val botW = hypot(br.x - bl.x, br.y - bl.y)
        val leftH = hypot(bl.x - tl.x, bl.y - tl.y)
        val rightH = hypot(br.x - tr.x, br.y - tr.y)

        val outW = max(64, max(topW, botW).roundToInt()).coerceAtMost(3200)
        val outH = max(64, max(leftH, rightH).roundToInt()).coerceAtMost(3200)

        val srcPoly = floatArrayOf(tl.x, tl.y, tr.x, tr.y, br.x, br.y, bl.x, bl.y)
        val dstPoly = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())

        val matrix = Matrix()
        val ok = matrix.setPolyToPoly(srcPoly, 0, dstPoly, 0, 4)
        if (!ok) return source

        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return result
    }

    fun applyFilter(source: Bitmap, filter: ScanFilter): Bitmap {
        return when (filter) {
            ScanFilter.ORIGINAL -> source
            ScanFilter.AUTO_ENHANCE -> applyColorMatrix(source, contrast = 1.22f, brightness = 12f, saturation = 1.08f)
            ScanFilter.MAGIC_COLOR -> applyColorMatrix(source, contrast = 1.42f, brightness = 18f, saturation = 1.28f)
            ScanFilter.GRAYSCALE -> applyGrayscale(source)
            ScanFilter.BLACK_AND_WHITE -> adaptiveThresholdBw(source, sensitivity = 0.14f)
            ScanFilter.REMOVE_SHADOWS -> removePaperShadows(source)
        }
    }

    fun adjustBrightnessContrast(source: Bitmap, brightness: Float, contrast: Float): Bitmap {
        return applyColorMatrix(source, contrast = contrast, brightness = brightness, saturation = 1f)
    }

    private fun applyColorMatrix(source: Bitmap, contrast: Float, brightness: Float, saturation: Float): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val satMatrix = ColorMatrix().apply { setSaturation(saturation) }
        val translate = (-.5f * contrast + .5f) * 255f + brightness
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        satMatrix.postConcat(contrastMatrix)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(satMatrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    private fun applyGrayscale(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix().apply { setSaturation(0f) }
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    /**
     * Bradley-Roth integral image adaptive thresholding for crisp B&W scans & signature ink cleanup.
     */
    fun adaptiveThresholdBw(source: Bitmap, sensitivity: Float = 0.14f): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val gray = IntArray(w * h)
        val integral = LongArray(w * h)
        for (y in 0 until h) {
            var rowSum = 0L
            for (x in 0 until w) {
                val idx = y * w + x
                val c = pixels[idx]
                val g = ((c shr 16 and 0xFF) * 77 + (c shr 8 and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
                gray[idx] = g
                rowSum += g
                integral[idx] = rowSum + if (y > 0) integral[(y - 1) * w + x] else 0L
            }
        }

        val radius = max(8, min(w, h) / 16)
        val factor = 1f - sensitivity
        val outPixels = IntArray(w * h)
        for (y in 0 until h) {
            val y1 = max(0, y - radius)
            val y2 = min(h - 1, y + radius)
            for (x in 0 until w) {
                val x1 = max(0, x - radius)
                val x2 = min(w - 1, x + radius)
                val count = (x2 - x1 + 1) * (y2 - y1 + 1)
                val sum = integral[y2 * w + x2] -
                    (if (y1 > 0) integral[(y1 - 1) * w + x2] else 0L) -
                    (if (x1 > 0) integral[y2 * w + (x1 - 1)] else 0L) +
                    (if (y1 > 0 && x1 > 0) integral[(y1 - 1) * w + (x1 - 1)] else 0L)
                val idx = y * w + x
                outPixels[idx] = if (gray[idx] * count < sum * factor) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Illumination normalization using integral-image local background estimation to strip paper shadows.
     */
    fun removePaperShadows(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val lum = IntArray(w * h)
        val integral = LongArray(w * h)
        for (y in 0 until h) {
            var rowSum = 0L
            for (x in 0 until w) {
                val idx = y * w + x
                val c = pixels[idx]
                val l = ((c shr 16 and 0xFF) * 77 + (c shr 8 and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
                lum[idx] = l
                rowSum += l
                integral[idx] = rowSum + if (y > 0) integral[(y - 1) * w + x] else 0L
            }
        }

        val radius = max(12, min(w, h) / 10)
        val outPixels = IntArray(w * h)
        for (y in 0 until h) {
            val y1 = max(0, y - radius)
            val y2 = min(h - 1, y + radius)
            for (x in 0 until w) {
                val x1 = max(0, x - radius)
                val x2 = min(w - 1, x + radius)
                val count = (x2 - x1 + 1) * (y2 - y1 + 1)
                val sum = integral[y2 * w + x2] -
                    (if (y1 > 0) integral[(y1 - 1) * w + x2] else 0L) -
                    (if (x1 > 0) integral[y2 * w + (x1 - 1)] else 0L) +
                    (if (y1 > 0 && x1 > 0) integral[(y1 - 1) * w + (x1 - 1)] else 0L)
                val localBg = max(24f, sum.toFloat() / count)
                val idx = y * w + x
                val c = pixels[idx]
                val gain = (248f / localBg).coerceIn(0.8f, 3.5f)
                val r = ((c shr 16 and 0xFF) * gain).roundToInt().coerceIn(0, 255)
                val g = ((c shr 8 and 0xFF) * gain).roundToInt().coerceIn(0, 255)
                val b = ((c and 0xFF) * gain).roundToInt().coerceIn(0, 255)
                outPixels[idx] = Color.rgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Cleans a photographed signature on white paper into crisp black or blue ink on pure #FFFFFF.
     */
    fun cleanSignatureOnWhitePaper(source: Bitmap, preserveBlueInk: Boolean = true): Bitmap {
        val w = source.width
        val h = source.height
        val bw = adaptiveThresholdBw(source, sensitivity = 0.12f)
        val bwPixels = IntArray(w * h)
        val origPixels = IntArray(w * h)
        bw.getPixels(bwPixels, 0, w, 0, 0, w, h)
        source.getPixels(origPixels, 0, w, 0, 0, w, h)
        bw.recycle()

        val outPixels = IntArray(w * h)
        for (i in outPixels.indices) {
            if (bwPixels[i] == Color.WHITE) {
                outPixels[i] = Color.WHITE
            } else {
                val c = origPixels[i]
                val r = c shr 16 and 0xFF
                val g = c shr 8 and 0xFF
                val b = c and 0xFF
                outPixels[i] = if (preserveBlueInk && b > r + 24 && b > g + 10) {
                    Color.rgb(12, 52, 165)
                } else {
                    Color.rgb(18, 20, 28)
                }
            }
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Whitens bright background areas of a portrait photo while preserving skin/foreground.
     */
    fun whitenPhotoBackground(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = c shr 16 and 0xFF
            val g = c shr 8 and 0xFF
            val b = c and 0xFF
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val sat = if (maxC == 0) 0f else (maxC - minC).toFloat() / maxC
            // Push bright neutral pixels closer to clean studio off-white
            if (minC > 165 && sat < 0.16f) {
                val blend = ((minC - 165) / 90f).coerceIn(0f, 1f)
                val nr = (r + (252 - r) * blend).roundToInt().coerceIn(0, 255)
                val ng = (g + (253 - g) * blend).roundToInt().coerceIn(0, 255)
                val nb = (b + (255 - b) * blend).roundToInt().coerceIn(0, 255)
                out[i] = Color.rgb(nr, ng, nb)
            } else {
                out[i] = c
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Places ID Card front and back cleanly onto a single A4 page (1240 x 1754 px at 150 DPI).
     */
    fun composeIdCardOnA4(front: Bitmap, back: Bitmap?): Bitmap {
        val pageW = 1240
        val pageH = 1754
        val canvasBmp = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBmp)
        canvas.drawColor(Color.WHITE)

        val cardW = 760
        val cardH = 480
        val left = (pageW - cardW) / 2
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val borderPaint = Paint().apply {
            color = Color.LTGRAY
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }

        val frontTop = 260
        val frontRect = Rect(left, frontTop, left + cardW, frontTop + cardH)
        canvas.drawBitmap(front, null, frontRect, paint)
        canvas.drawRect(frontRect, borderPaint)

        if (back != null) {
            val backTop = frontTop + cardH + 140
            val backRect = Rect(left, backTop, left + cardW, backTop + cardH)
            canvas.drawBitmap(back, null, backRect, paint)
            canvas.drawRect(backRect, borderPaint)
        }
        return canvasBmp
    }

    /**
     * Composes a 4x6 inch (1200 x 1800 px at 300 DPI) passport photo print sheet of 35x45mm tiles.
     */
    fun composePassportSheet(photo: Bitmap, cols: Int = 2, rows: Int = 4): Bitmap {
        val sheetW = 1200
        val sheetH = 1800
        val tileW = 413 // 35 mm at 300 DPI
        val tileH = 531 // 45 mm at 300 DPI
        val out = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val actualCols = cols.coerceIn(1, 2)
        val actualRows = rows.coerceIn(1, 3)
        val gap = 40
        val totalW = actualCols * tileW + (actualCols - 1) * gap
        val totalH = actualRows * tileH + (actualRows - 1) * gap
        val startX = (sheetW - totalW) / 2
        val startY = (sheetH - totalH) / 2

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val guidePaint = Paint().apply {
            color = Color.rgb(210, 214, 224)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        for (r in 0 until actualRows) {
            for (c in 0 until actualCols) {
                val x = startX + c * (tileW + gap)
                val y = startY + r * (tileH + gap)
                val rect = Rect(x, y, x + tileW, y + tileH)
                canvas.drawBitmap(photo, null, rect, paint)
                canvas.drawRect(rect, guidePaint)
            }
        }
        return out
    }

    private fun hypot(dx: Float, dy: Float): Float = sqrt(dx * dx + dy * dy)
}
