package com.example.domain

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.local.DocumentEntity
import com.example.data.repository.DocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    PDF("pdf", "application/pdf", "PDF"),
    JPG("jpg", "image/jpeg", "JPG"),
    PNG("png", "image/png", "PNG"),
    WEBP("webp", "image/webp", "WebP"),
    TXT("txt", "text/plain", "TXT (OCR)"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "DOCX")
}

data class ExportResult(
    val documentId: Long,
    val internalFile: File,
    val mediaStoreUri: Uri?
)

class ExportEngine(
    private val context: Context,
    private val pdfEngine: PdfEngine,
    private val documentRepository: DocumentRepository
) {

    fun suggestedFileName(prefix: String = "Scan"): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "${prefix}_$stamp"
    }

    fun getLibraryDir(): File {
        return File(context.filesDir, "documents").apply { mkdirs() }
    }

    fun getThumbnailsDir(): File {
        return File(context.filesDir, "thumbnails").apply { mkdirs() }
    }

    suspend fun exportPages(
        fileName: String,
        pages: List<Bitmap>,
        format: ExportFormat,
        quality: Int = 85,
        pageSizeOption: PageSizeOption = PageSizeOption.A4,
        targetSizeKb: Int? = null,
        ocrText: String = "",
        isExamFile: Boolean = false,
        mediaRelativeSubdir: String = "DocPoint"
    ): Result<ExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(pages.isNotEmpty()) { "No pages to export." }
            val cleanBase = fileName.trim().ifEmpty { suggestedFileName() }
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val timestamp = System.currentTimeMillis()
            val outFile = File(getLibraryDir(), "${cleanBase}_$timestamp.${format.extension}")

            when (format) {
                ExportFormat.PDF -> {
                    val tempFile = File(context.cacheDir, "raw_$timestamp.pdf")
                    pdfEngine.createPdfFromBitmaps(pages, tempFile, pageSizeOption, quality).getOrThrow()
                    if (targetSizeKb != null && targetSizeKb > 0) {
                        pdfEngine.compressPdfToTargetKb(tempFile, targetSizeKb, outFile).getOrThrow()
                        tempFile.delete()
                    } else {
                        tempFile.copyTo(outFile, overwrite = true)
                        tempFile.delete()
                    }
                }
                ExportFormat.JPG, ExportFormat.PNG, ExportFormat.WEBP -> {
                    val first = pages.first()
                    writeBitmapWithTargetSize(first, outFile, format, quality, targetSizeKb)
                }
                ExportFormat.TXT -> {
                    val content = ocrText.ifBlank { "No extracted text available." }
                    outFile.writeText(content)
                }
                ExportFormat.DOCX -> {
                    val content = ocrText.ifBlank { "Exported document from DocPoint ($cleanBase)" }
                    writeMinimalDocx(content, outFile)
                }
            }

            val thumbFile = saveThumbnail(pages.first(), "thumb_$timestamp.jpg")
            val mediaUri = saveToMediaStore(
                sourceFile = outFile,
                displayName = "$cleanBase.${format.extension}",
                mimeType = format.mimeType,
                isImage = format in listOf(ExportFormat.JPG, ExportFormat.PNG, ExportFormat.WEBP),
                relativeSubdir = mediaRelativeSubdir
            )

            val docEntity = DocumentEntity(
                name = "$cleanBase.${format.extension}",
                filePath = outFile.absolutePath,
                contentUri = mediaUri?.toString(),
                type = when (format) {
                    ExportFormat.PDF -> "PDF"
                    ExportFormat.JPG, ExportFormat.PNG, ExportFormat.WEBP -> "IMAGE"
                    ExportFormat.TXT -> "TEXT"
                    ExportFormat.DOCX -> "DOCX"
                },
                mimeType = format.mimeType,
                sizeBytes = outFile.length(),
                pageCount = if (format == ExportFormat.PDF) pages.size else 1,
                ocrText = ocrText,
                isExamFile = isExamFile,
                thumbnailPath = thumbFile?.absolutePath
            )
            val id = documentRepository.insertDocument(docEntity)
            ExportResult(documentId = id, internalFile = outFile, mediaStoreUri = mediaUri)
        }
    }

    suspend fun importExistingFileToLibrary(
        sourceFile: File,
        displayName: String,
        type: String,
        mimeType: String,
        pageCount: Int = 1,
        ocrText: String = "",
        thumbnailBitmap: Bitmap? = null,
        isExamFile: Boolean = false,
        mediaUri: Uri? = null
    ): Long = withContext(Dispatchers.IO) {
        val stamp = System.currentTimeMillis()
        val thumbPath = thumbnailBitmap?.let { saveThumbnail(it, "thumb_$stamp.jpg")?.absolutePath }
        documentRepository.insertDocument(
            DocumentEntity(
                name = displayName,
                filePath = sourceFile.absolutePath,
                contentUri = mediaUri?.toString(),
                type = type,
                mimeType = mimeType,
                sizeBytes = sourceFile.length(),
                pageCount = pageCount,
                ocrText = ocrText,
                isExamFile = isExamFile,
                thumbnailPath = thumbPath
            )
        )
    }

    fun saveThumbnail(bitmap: Bitmap, fileName: String): File? {
        return runCatching {
            val scale = 360f / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
            val w = (bitmap.width * scale).toInt().coerceAtLeast(48)
            val h = (bitmap.height * scale).toInt().coerceAtLeast(48)
            val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
            val out = File(getThumbnailsDir(), fileName)
            FileOutputStream(out).use { scaled.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            if (scaled != bitmap) scaled.recycle()
            out
        }.getOrNull()
    }

    private fun writeBitmapWithTargetSize(
        bitmap: Bitmap,
        outFile: File,
        format: ExportFormat,
        initialQuality: Int,
        targetSizeKb: Int?
    ) {
        val compressFormat = when (format) {
            ExportFormat.PNG -> Bitmap.CompressFormat.PNG
            ExportFormat.WEBP -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            }
            else -> Bitmap.CompressFormat.JPEG
        }
        if (targetSizeKb == null || format == ExportFormat.PNG) {
            FileOutputStream(outFile).use { bitmap.compress(compressFormat, initialQuality, it) }
            return
        }
        val maxBytes = targetSizeKb.toLong() * 1024L
        var low = 10
        var high = initialQuality.coerceIn(15, 100)
        var bestBytes: ByteArray? = null
        while (low <= high) {
            val mid = (low + high) / 2
            val baos = java.io.ByteArrayOutputStream()
            bitmap.compress(compressFormat, mid, baos)
            val data = baos.toByteArray()
            if (data.size <= maxBytes) {
                bestBytes = data
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (bestBytes == null) {
            val baos = java.io.ByteArrayOutputStream()
            bitmap.compress(compressFormat, 10, baos)
            bestBytes = baos.toByteArray()
        }
        outFile.writeBytes(bestBytes)
    }

    fun saveToMediaStore(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        isImage: Boolean,
        relativeSubdir: String = "DocPoint"
    ): Uri? {
        return runCatching {
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                if (isImage) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
            } else {
                MediaStore.Files.getContentUri("external")
            }

            val baseFolder = if (isImage) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOCUMENTS
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$baseFolder/$relativeSubdir")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
            uri
        }.getOrNull()
    }

    /**
     * Produces a valid OpenXML .docx package with paragraphs from OCR/extracted text.
     */
    fun writeMinimalDocx(text: String, outputFile: File) {
        val escapedParagraphs = text.lines().joinToString("") { line ->
            val escaped = line
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
            "<w:p><w:r><w:t xml:space=\"preserve\">$escaped</w:t></w:r></w:p>"
        }

        val contentTypes = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            </Types>
        """.trimIndent()

        val rels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
            </Relationships>
        """.trimIndent()

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>$escapedParagraphs<w:sectPr/></w:body>
            </w:document>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(outputFile)).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(contentTypes.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("_rels/.rels"))
            zip.write(rels.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(documentXml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
}
