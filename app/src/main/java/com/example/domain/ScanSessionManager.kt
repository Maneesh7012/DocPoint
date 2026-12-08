package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream

data class ScannedPageItem(
    val id: Long,
    val originalPath: String,
    val processedPath: String,
    val filter: ScanFilter = ScanFilter.AUTO_ENHANCE,
    val rotationDegrees: Int = 0,
    val cropCorners: List<PointF> = listOf(
        PointF(0.05f, 0.05f),
        PointF(0.95f, 0.05f),
        PointF(0.95f, 0.95f),
        PointF(0.05f, 0.95f)
    )
)

/**
 * Holds active multi-page scan session in cache/state so Scanner -> ScanReview -> ExportSheet flows smoothly.
 */
class ScanSessionManager(private val context: Context) {
    private val _pages = MutableStateFlow<List<ScannedPageItem>>(emptyList())
    val pages: StateFlow<List<ScannedPageItem>> = _pages.asStateFlow()

    private val sessionDir: File
        get() = File(context.cacheDir, "scan_session").apply { mkdirs() }

    fun addCapturedBitmap(bitmap: Bitmap, autoDetectQuad: Boolean = true): ScannedPageItem {
        val id = System.nanoTime()
        val origFile = File(sessionDir, "orig_$id.jpg")
        FileOutputStream(origFile).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it) }

        val quad = if (autoDetectQuad) ImageProcessor.detectDocumentQuad(bitmap) else listOf(
            PointF(0.04f, 0.04f),
            PointF(0.96f, 0.04f),
            PointF(0.96f, 0.96f),
            PointF(0.04f, 0.96f)
        )
        val cropped = ImageProcessor.perspectiveCrop(bitmap, quad)
        val enhanced = ImageProcessor.applyFilter(cropped, ScanFilter.AUTO_ENHANCE)
        val procFile = File(sessionDir, "proc_$id.jpg")
        FileOutputStream(procFile).use { enhanced.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        if (cropped != bitmap) cropped.recycle()
        if (enhanced != cropped) enhanced.recycle()

        val item = ScannedPageItem(
            id = id,
            originalPath = origFile.absolutePath,
            processedPath = procFile.absolutePath,
            filter = ScanFilter.AUTO_ENHANCE,
            cropCorners = quad
        )
        _pages.value = _pages.value + item
        return item
    }

    fun addPrecomposedPage(bitmap: Bitmap, filter: ScanFilter = ScanFilter.ORIGINAL): ScannedPageItem {
        val id = System.nanoTime()
        val origFile = File(sessionDir, "orig_$id.jpg")
        val procFile = File(sessionDir, "proc_$id.jpg")
        FileOutputStream(origFile).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it) }
        FileOutputStream(procFile).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it) }
        val item = ScannedPageItem(
            id = id,
            originalPath = origFile.absolutePath,
            processedPath = procFile.absolutePath,
            filter = filter
        )
        _pages.value = _pages.value + item
        return item
    }

    fun updatePage(
        pageId: Long,
        filter: ScanFilter? = null,
        rotationDegrees: Int? = null,
        cropCorners: List<PointF>? = null
    ) {
        val list = _pages.value.toMutableList()
        val index = list.indexOfFirst { it.id == pageId }
        if (index < 0) return
        val current = list[index]
        val updated = current.copy(
            filter = filter ?: current.filter,
            rotationDegrees = rotationDegrees ?: current.rotationDegrees,
            cropCorners = cropCorners ?: current.cropCorners
        )
        val orig = FileUtils.decodeSampledBitmapFromFile(File(updated.originalPath), 2000) ?: return
        val cropped = ImageProcessor.perspectiveCrop(orig, updated.cropCorners)
        val rotated = ImageProcessor.rotateBitmap(cropped, updated.rotationDegrees.toFloat())
        val filtered = ImageProcessor.applyFilter(rotated, updated.filter)
        val newProc = File(sessionDir, "proc_${updated.id}_${System.nanoTime()}.jpg")
        FileOutputStream(newProc).use { filtered.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        if (cropped != orig) cropped.recycle()
        if (rotated != cropped) rotated.recycle()
        if (filtered != rotated) filtered.recycle()
        orig.recycle()

        list[index] = updated.copy(processedPath = newProc.absolutePath)
        _pages.value = list
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val list = _pages.value.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        _pages.value = list
    }

    fun removePage(pageId: Long) {
        _pages.value = _pages.value.filterNot { it.id == pageId }
    }

    fun clearSession() {
        _pages.value = emptyList()
        runCatching { sessionDir.deleteRecursively() }
    }

    fun loadProcessedBitmaps(): List<Bitmap> {
        return _pages.value.mapNotNull { item ->
            FileUtils.decodeSampledBitmapFromFile(File(item.processedPath), 2000)
        }
    }
}
