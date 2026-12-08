package com.example

import com.example.data.model.ExamPresetSeed
import com.example.data.model.ImageSpec
import com.example.domain.ExamResizerEngine
import com.example.ui.screens.parsePageSelection
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExampleUnitTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `cm to pixels at 300 dpi matches passport and exam specs`() {
        assertEquals(413, ExamResizerEngine.cmToPxAt300Dpi(3.5f))
        assertEquals(531, ExamResizerEngine.cmToPxAt300Dpi(4.5f))
        assertEquals(709, ExamResizerEngine.cmToPxAt300Dpi(6.0f))
    }

    @Test
    fun `resolvePixelSize falls back to 300 dpi cm conversion when px is zero`() {
        val spec = ImageSpec(widthPx = 0, heightPx = 0, minKb = 20, maxKb = 50, widthCm = 3.5f, heightCm = 4.5f)
        val (w, h) = ExamResizerEngine.resolvePixelSize(spec)
        assertEquals(413, w)
        assertEquals(531, h)
    }

    @Test
    fun `parsePageSelection handles ranges, singles, and bounds`() {
        assertEquals(listOf(0, 1, 2, 4), parsePageSelection("1-3, 5", totalPages = 8, all = false))
        assertEquals(listOf(0, 1, 2, 3), parsePageSelection("anything", totalPages = 4, all = true))
    }

    @Test
    fun `exam_presets json parses all 9 presets cleanly`() {
        val candidates = listOf(
            File("src/main/assets/exam_presets.json"),
            File("app/src/main/assets/exam_presets.json")
        )
        val file = candidates.first { it.exists() }
        val presets = json.decodeFromString<List<ExamPresetSeed>>(file.readText())
        assertEquals(9, presets.size)
        val ids = presets.map { it.examId }.toSet()
        assertTrue(
            ids.containsAll(
                listOf("kerala_psc", "ssc", "upsc", "ibps_sbi", "rrb", "tnpsc", "uppsc", "mpsc", "bpsc")
            )
        )
    }
}
