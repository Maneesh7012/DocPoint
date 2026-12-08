package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.domain.PageSizeOption
import com.example.domain.PdfEngine
import com.example.domain.PdfUnlockResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfEngineTest {

    @Test
    fun `create protect unlock merge split and strip metadata work reliably`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = PdfEngine(context)
        val dir = File(context.cacheDir, "pdf_test").apply { mkdirs() }

        val bmp1 = Bitmap.createBitmap(240, 320, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val bmp2 = Bitmap.createBitmap(240, 320, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.LTGRAY) }

        val pdf1 = File(dir, "doc1.pdf")
        val pdf2 = File(dir, "doc2.pdf")
        assertTrue(engine.createPdfFromBitmaps(listOf(bmp1), pdf1, PageSizeOption.A4).isSuccess)
        assertTrue(engine.createPdfFromBitmaps(listOf(bmp2), pdf2, PageSizeOption.A4).isSuccess)

        // Merge
        val merged = File(dir, "merged.pdf")
        assertTrue(engine.mergePdfs(listOf(pdf1, pdf2), merged).isSuccess)
        assertEquals(2, engine.getInfo(merged).getOrThrow().pageCount)

        // Split / extract page 2
        val extracted = File(dir, "extracted.pdf")
        assertTrue(engine.extractOrSplitPages(merged, listOf(1), extracted).isSuccess)
        assertEquals(1, engine.getInfo(extracted).getOrThrow().pageCount)

        // Watermark, page numbers, metadata strip
        val watermarked = File(dir, "watermarked.pdf")
        assertTrue(engine.addWatermark(merged, "DOCPOINT", watermarked).isSuccess)
        val numbered = File(dir, "numbered.pdf")
        assertTrue(engine.addPageNumbers(watermarked, numbered).isSuccess)
        val cleaned = File(dir, "cleaned.pdf")
        assertTrue(engine.removeMetadata(numbered, cleaned).isSuccess)
        assertTrue(cleaned.length() > 0L)

        // Protect & Unlock
        val protectedFile = File(dir, "protected.pdf")
        assertTrue(engine.protectPdf(pdf1, "secret123", protectedFile).isSuccess)
        assertTrue(engine.isPasswordProtected(protectedFile))

        val wrongUnlock = engine.unlockPdf(protectedFile, "wrongpass", File(dir, "fail.pdf"))
        assertTrue(wrongUnlock is PdfUnlockResult.WrongPassword)

        val unlockedFile = File(dir, "unlocked.pdf")
        val rightUnlock = engine.unlockPdf(protectedFile, "secret123", unlockedFile)
        assertTrue(rightUnlock is PdfUnlockResult.Success)
        assertFalse(engine.isPasswordProtected(unlockedFile))
    }
}
