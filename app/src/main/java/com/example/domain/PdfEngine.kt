package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

data class PdfDocumentInfo(
    val pageCount: Int,
    val isEncrypted: Boolean,
    val title: String,
    val author: String,
    val creator: String,
    val fileSizeBytes: Long,
    val pdfVersion: Float
)

sealed class PdfUnlockResult {
    data class Success(val unlockedTempFile: File) : PdfUnlockResult()
    data object WrongPassword : PdfUnlockResult()
    data class Error(val message: String) : PdfUnlockResult()
}

enum class PageSizeOption(val displayName: String, val rect: PDRectangle?) {
    A4("A4", PDRectangle.A4),
    LETTER("Letter", PDRectangle.LETTER),
    ORIGINAL("Original", null)
}

class PdfEngine(private val context: Context) {

    @Volatile
    private var initialized = false

    private val pageBitmapCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private fun ensureInit() {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }

    suspend fun isPasswordProtected(file: File): Boolean = withContext(Dispatchers.IO) {
        ensureInit()
        try {
            PDDocument.load(file).use { doc ->
                doc.isEncrypted
            }
        } catch (_: InvalidPasswordException) {
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun unlockPdf(file: File, password: String, outputFile: File): PdfUnlockResult =
        withContext(Dispatchers.IO) {
            ensureInit()
            try {
                PDDocument.load(file, password).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(outputFile)
                }
                PdfUnlockResult.Success(outputFile)
            } catch (_: InvalidPasswordException) {
                PdfUnlockResult.WrongPassword
            } catch (oom: OutOfMemoryError) {
                PdfUnlockResult.Error("File is too large to process in memory.")
            } catch (e: Exception) {
                PdfUnlockResult.Error(e.localizedMessage ?: "Failed to open PDF file.")
            }
        }

    suspend fun protectPdf(inputFile: File, password: String, outputFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit()
                PDDocument.load(inputFile).use { doc ->
                    val ap = AccessPermission()
                    val policy = StandardProtectionPolicy(password, password, ap).apply {
                        encryptionKeyLength = 128
                    }
                    doc.protect(policy)
                    doc.save(outputFile)
                }
                outputFile
            }
        }

    suspend fun getPageCount(file: File): Int = withContext(Dispatchers.IO) {
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount
                }
            }
        }.getOrElse {
            ensureInit()
            runCatching {
                PDDocument.load(file).use { it.numberOfPages }
            }.getOrDefault(1)
        }
    }

    suspend fun renderPage(
        file: File,
        pageIndex: Int,
        targetWidthPx: Int = 1200,
        nightMode: Boolean = false
    ): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = "${file.absolutePath}_${file.lastModified()}_${pageIndex}_${targetWidthPx}_$nightMode"
        pageBitmapCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }

        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex !in 0 until renderer.pageCount) return@use null
                    renderer.openPage(pageIndex).use { page ->
                        val scale = targetWidthPx.toFloat() / page.width.coerceAtLeast(1)
                        val w = targetWidthPx.coerceAtLeast(100)
                        val h = (page.height * scale).toInt().coerceAtLeast(100)
                        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val finalBmp = if (nightMode) invertBitmap(bitmap) else bitmap
                        if (finalBmp != bitmap) bitmap.recycle()
                        pageBitmapCache.put(cacheKey, finalBmp)
                        finalBmp
                    }
                }
            }
        }.getOrNull()
    }

    fun clearRenderCache() {
        pageBitmapCache.evictAll()
    }

    private fun invertBitmap(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = 255 - (c shr 16 and 0xFF)
            val g = 255 - (c shr 8 and 0xFF)
            val b = 255 - (c and 0xFF)
            pixels[i] = Color.rgb(r, g, b)
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    suspend fun getInfo(file: File): Result<PdfDocumentInfo> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit()
            PDDocument.load(file).use { doc ->
                val info = doc.documentInformation
                PdfDocumentInfo(
                    pageCount = doc.numberOfPages,
                    isEncrypted = doc.isEncrypted,
                    title = info?.title.orEmpty(),
                    author = info?.author.orEmpty(),
                    creator = info?.creator.orEmpty(),
                    fileSizeBytes = file.length(),
                    pdfVersion = doc.version
                )
            }
        }
    }

    suspend fun extractText(file: File): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit()
            PDDocument.load(file).use { doc ->
                PDFTextStripper().getText(doc).trim()
            }
        }
    }

    suspend fun createPdfFromBitmaps(
        bitmaps: List<Bitmap>,
        outputFile: File,
        pageSizeOption: PageSizeOption = PageSizeOption.A4,
        jpegQuality: Int = 85
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit()
            PDDocument().use { doc ->
                bitmaps.forEach { bmp ->
                    val rect = pageSizeOption.rect ?: PDRectangle(bmp.width.toFloat(), bmp.height.toFloat())
                    val page = PDPage(rect)
                    doc.addPage(page)

                    val pdImage = JPEGFactory.createFromImage(doc, bmp, jpegQuality / 100f)
                    val margin = if (pageSizeOption == PageSizeOption.ORIGINAL) 0f else 24f
                    val availW = (rect.width - margin * 2).coerceAtLeast(10f)
                    val availH = (rect.height - margin * 2).coerceAtLeast(10f)
                    val scale = minOf(availW / bmp.width, availH / bmp.height)
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val x = (rect.width - drawW) / 2f
                    val y = (rect.height - drawH) / 2f

                    PDPageContentStream(doc, page).use { cs ->
                        cs.drawImage(pdImage, x, y, drawW, drawH)
                    }
                }
                doc.save(outputFile)
            }
            outputFile
        }
    }

    suspend fun mergePdfs(inputFiles: List<File>, outputFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit()
                val docsToClose = mutableListOf<PDDocument>()
                try {
                    val merged = PDDocument()
                    docsToClose.add(merged)
                    inputFiles.forEach { file ->
                        val src = PDDocument.load(file)
                        docsToClose.add(src)
                        for (i in 0 until src.numberOfPages) {
                            merged.importPage(src.getPage(i))
                        }
                    }
                    merged.save(outputFile)
                } finally {
                    docsToClose.forEach { runCatching { it.close() } }
                }
                outputFile
            }
        }

    suspend fun extractOrSplitPages(
        inputFile: File,
        zeroBasedPages: List<Int>,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit()
            PDDocument.load(inputFile).use { src ->
                PDDocument().use { dst ->
                    zeroBasedPages
                        .filter { it in 0 until src.numberOfPages }
                        .forEach { dst.importPage(src.getPage(it)) }
                    dst.save(outputFile)
                }
            }
            outputFile
        }
    }

    suspend fun rotatePages(
        inputFile: File,
        degreesDelta: Int,
        targetPages: Set<Int>?, // null = all pages
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit()
            PDDocument.load(inputFile).use { doc ->
                for (i in 0 until doc.numberOfPages) {
                    if (targetPages == null || i in targetPages) {
                        val page = doc.getPage(i)
                        page.rotation = (page.rotation + degreesDelta + 360) % 360
                    }
                }
                doc.save(outputFile)
            }
            outputFile
        }
    }

    suspend fun reorderAndDeletePages(
        inputFile: File,
        newPageOrderZeroBased: List<Int>,
        outputFile: File
    ): Result<File> = extractOrSplitPages(inputFile, newPageOrderZeroBased, outputFile)

    suspend fun compressPdfToTargetKb(
        inputFile: File,
        targetKb: Int,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit()
            val targetBytes = targetKb.toLong() * 1024L
            val pageCount = getPageCount(inputFile)
            val dpis = listOf(130, 100, 75)
            val qualities = listOf(80, 62, 45, 30)

            var bestBytes: ByteArray? = null
            outer@ for (dpi in dpis) {
                val widthPx = (dpi * 8.27f).toInt()
                val rendered = (0 until pageCount).mapNotNull { idx ->
                    renderPage(inputFile, idx, targetWidthPx = widthPx)
                }
                if (rendered.isEmpty()) break
                for (q in qualities) {
                    val baos = ByteArrayOutputStream()
                    PDDocument().use { doc ->
                        rendered.forEach { bmp ->
                            val rect = PDRectangle.A4
                            val page = PDPage(rect)
                            doc.addPage(page)
                            val img = JPEGFactory.createFromImage(doc, bmp, q / 100f)
                            PDPageContentStream(doc, page).use { cs ->
                                cs.drawImage(img, 0f, 0f, rect.width, rect.height)
                            }
                        }
                        doc.save(baos)
                    }
                    val bytes = baos.toByteArray()
                    bestBytes = bytes
                    if (bytes.size <= targetBytes) {
                        break@outer
                    }
                }
            }
            val finalBytes = bestBytes ?: inputFile.readBytes()
            outputFile.writeBytes(finalBytes)
            outputFile
        }
    }

    suspend fun addWatermark(
        inputFile: File,
        watermarkText: String,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit()
            PDDocument.load(inputFile).use { doc ->
                val font = PDType1Font.HELVETICA_BOLD
                val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.22f }
                for (i in 0 until doc.numberOfPages) {
                    val page = doc.getPage(i)
                    val box = page.mediaBox
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        cs.setGraphicsStateParameters(gs)
                        cs.setNonStrokingColor(80, 90, 120)
                        cs.beginText()
                        cs.setFont(font, 42f)
                        cs.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(35.0), box.width * 0.22f, box.height * 0.32f))
                        cs.showText(watermarkText)
                        cs.endText()
                    }
                }
                doc.save(outputFile)
            }
            outputFile
        }
    }

    suspend fun addPageNumbers(
        inputFile: File,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit()
            PDDocument.load(inputFile).use { doc ->
                val total = doc.numberOfPages
                val font = PDType1Font.HELVETICA
                for (i in 0 until total) {
                    val page = doc.getPage(i)
                    val box = page.mediaBox
                    val label = "Page ${i + 1} of $total"
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        cs.beginText()
                        cs.setFont(font, 11f)
                        cs.setNonStrokingColor(70, 75, 95)
                        cs.newLineAtOffset(box.width / 2f - 28f, 20f)
                        cs.showText(label)
                        cs.endText()
                    }
                }
                doc.save(outputFile)
            }
            outputFile
        }
    }

    suspend fun addSignatureToPage(
        inputFile: File,
        signatureBitmap: Bitmap,
        pageIndex: Int,
        normalizedX: Float,
        normalizedY: Float,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit()
            PDDocument.load(inputFile).use { doc ->
                val page = doc.getPage(pageIndex.coerceIn(0, doc.numberOfPages - 1))
                val box = page.mediaBox
                val sigImg = LosslessFactory.createFromImage(doc, signatureBitmap)
                val sigW = box.width * 0.28f
                val sigH = sigW * (signatureBitmap.height.toFloat() / signatureBitmap.width.coerceAtLeast(1))
                val drawX = (normalizedX * box.width - sigW / 2f).coerceIn(12f, box.width - sigW - 12f)
                val drawY = ((1f - normalizedY) * box.height - sigH / 2f).coerceIn(12f, box.height - sigH - 12f)
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.drawImage(sigImg, drawX, drawY, sigW, sigH)
                }
                doc.save(outputFile)
            }
            outputFile
        }
    }

    suspend fun redactArea(
        inputFile: File,
        pageIndex: Int,
        normalizedLeft: Float,
        normalizedTop: Float,
        normalizedWidth: Float,
        normalizedHeight: Float,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit()
            PDDocument.load(inputFile).use { doc ->
                val page = doc.getPage(pageIndex.coerceIn(0, doc.numberOfPages - 1))
                val box = page.mediaBox
                val x = normalizedLeft * box.width
                val w = normalizedWidth * box.width
                val h = normalizedHeight * box.height
                val y = (1f - normalizedTop - normalizedHeight) * box.height
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.setNonStrokingColor(0, 0, 0)
                    cs.addRect(x, y, w, h)
                    cs.fill()
                }
                doc.save(outputFile)
            }
            outputFile
        }
    }

    suspend fun removeMetadata(inputFile: File, outputFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit()
                PDDocument.load(inputFile).use { doc ->
                    doc.documentInformation = PDDocumentInformation()
                    doc.documentCatalog.metadata = null
                    doc.save(outputFile)
                }
                outputFile
            }
        }
}
