package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ExamPresetSeed
import com.example.domain.ExamResizerEngine
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExamResizerPresetTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun createSyntheticPortraitBitmap(w: Int = 600, h: Int = 800): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(245, 246, 250))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 60) {
            p.color = Color.rgb((40 + i * 3) % 255, (70 + i * 5) % 255, (110 + i * 7) % 255)
            c.drawCircle(
                (w * (0.2f + (i % 7) * 0.1f)),
                (h * (0.15f + (i / 7) * 0.08f)),
                28f,
                p
            )
        }
        return bmp
    }

    private fun createSyntheticSignatureBitmap(w: Int = 500, h: Int = 200): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = 6f
            style = Paint.Style.STROKE
        }
        c.drawLine(40f, 130f, 220f, 70f, p)
        c.drawLine(220f, 70f, 340f, 140f, p)
        c.drawLine(340f, 140f, 460f, 90f, p)
        return bmp
    }

    @Test
    fun `every exam preset hits exact pixel dimensions and KB range`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val raw = context.assets.open("exam_presets.json").bufferedReader().use { it.readText() }
        val presets = json.decodeFromString<List<ExamPresetSeed>>(raw)
        assertEquals(9, presets.size)

        val photoBmp = createSyntheticPortraitBitmap()
        val sigBmp = createSyntheticSignatureBitmap()
        val outDir = File(context.cacheDir, "exam_preset_test").apply { mkdirs() }

        for (preset in presets) {
            preset.photo?.let { spec ->
                val out = File(outDir, "${preset.examId}_photo.jpg")
                val res = ExamResizerEngine.processExamImage(
                    source = photoBmp,
                    spec = spec,
                    outputFile = out,
                    isSignature = false,
                    nameStripText = if (preset.needsTextStrip) "ARUN KUMAR" else null,
                    dateStripText = if (preset.needsTextStrip) "08-12-2026" else null
                )
                assertEquals("${preset.examId} photo width", spec.widthPx, res.widthPx)
                assertEquals("${preset.examId} photo height", spec.heightPx, res.heightPx)
                assertTrue(
                    "${preset.examId} photo size ${res.sizeKb} KB not in ${spec.minKb}..${spec.maxKb}",
                    res.sizeBytes in (spec.minKb * 1024L)..(spec.maxKb * 1024L)
                )
            }

            preset.signature?.let { spec ->
                val out = File(outDir, "${preset.examId}_sig.jpg")
                val res = ExamResizerEngine.processExamImage(
                    source = sigBmp,
                    spec = spec,
                    outputFile = out,
                    isSignature = true,
                    cleanSignatureInk = true,
                    tripleVerticalSignature = preset.supportsTripleSignature
                )
                assertEquals("${preset.examId} sig width", spec.widthPx, res.widthPx)
                assertEquals("${preset.examId} sig height", spec.heightPx, res.heightPx)
                assertTrue(
                    "${preset.examId} sig size ${res.sizeKb} KB not in ${spec.minKb}..${spec.maxKb}",
                    res.sizeBytes in (spec.minKb * 1024L)..(spec.maxKb * 1024L)
                )
            }

            preset.combined?.let { spec ->
                val out = File(outDir, "${preset.examId}_combined.jpg")
                val res = ExamResizerEngine.processCombinedPhotoAndSignature(
                    photo = photoBmp,
                    signature = sigBmp,
                    spec = spec,
                    outputFile = out
                )
                assertEquals("${preset.examId} combined width", spec.widthPx, res.widthPx)
                assertEquals("${preset.examId} combined height", spec.heightPx, res.heightPx)
                assertTrue(
                    "${preset.examId} combined size ${res.sizeKb} KB not in ${spec.minKb}..${spec.maxKb}",
                    res.sizeBytes in (spec.minKb * 1024L)..(spec.maxKb * 1024L)
                )
            }
        }
    }
}
