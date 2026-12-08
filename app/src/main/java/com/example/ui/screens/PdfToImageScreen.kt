package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.local.DocumentEntity
import com.example.data.repository.DocumentRepository
import com.example.domain.ExportEngine
import com.example.domain.ExportFormat
import com.example.domain.FileUtils
import com.example.domain.PdfEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToImageScreen(
    initialDocumentId: Long?,
    documentRepository: DocumentRepository,
    pdfEngine: PdfEngine,
    exportEngine: ExportEngine,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFile by remember { mutableStateOf<File?>(null) }
    var selectedName by remember { mutableStateOf("No PDF selected") }
    var totalPages by remember { mutableIntStateOf(0) }
    var pageRangeMode by remember { mutableStateOf("ALL") } // ALL, RANGE
    var rangeText by remember { mutableStateOf("1-3") }
    var format by remember { mutableStateOf(ExportFormat.JPG) }
    var dpi by remember { mutableIntStateOf(150) }
    var quality by remember { mutableFloatStateOf(88f) }

    var runningJob by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var exportedFiles by remember { mutableStateOf<List<File>>(emptyList()) }

    LaunchedEffect(initialDocumentId) {
        if (initialDocumentId != null) {
            val doc = documentRepository.getDocumentById(initialDocumentId)
            if (doc != null) {
                val f = File(doc.filePath)
                if (f.exists()) {
                    selectedFile = f
                    selectedName = doc.name
                    totalPages = pdfEngine.getPageCount(f)
                }
            }
        }
    }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val name = FileUtils.queryDisplayName(context, uri)
            val tmp = File(context.cacheDir, "p2i_src_${System.currentTimeMillis()}.pdf")
            if (FileUtils.copyUriToFile(context, uri, tmp)) {
                selectedFile = tmp
                selectedName = name
                totalPages = pdfEngine.getPageCount(tmp)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("PDF to Image") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(selectedName, style = MaterialTheme.typography.titleMedium)
                    if (totalPages > 0) {
                        Text("$totalPages pages", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(
                        onClick = { pickerLauncher.launch(arrayOf("application/pdf")) },
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Choose PDF")
                    }
                }
            }

            Text("Pages", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = pageRangeMode == "ALL",
                    onClick = { pageRangeMode = "ALL" },
                    label = { Text("All pages") }
                )
                FilterChip(
                    selected = pageRangeMode == "RANGE",
                    onClick = { pageRangeMode = "RANGE" },
                    label = { Text("Range / Pick") }
                )
            }
            if (pageRangeMode == "RANGE") {
                OutlinedTextField(
                    value = rangeText,
                    onValueChange = { rangeText = it },
                    label = { Text("e.g. 1-3, 5") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text("Format", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ExportFormat.JPG, ExportFormat.PNG, ExportFormat.WEBP).forEach { fmt ->
                    FilterChip(
                        selected = format == fmt,
                        onClick = { format = fmt },
                        label = { Text(fmt.label) }
                    )
                }
            }

            Text("Resolution (DPI)", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(72, 150, 300).forEach { d ->
                    FilterChip(
                        selected = dpi == d,
                        onClick = { dpi = d },
                        label = { Text("$d DPI") }
                    )
                }
            }

            if (format != ExportFormat.PNG) {
                Text("Quality (${quality.roundToInt()}%)", style = MaterialTheme.typography.titleSmall)
                Slider(value = quality, onValueChange = { quality = it }, valueRange = 40f..100f)
            }

            if (runningJob != null) {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Converting pages… ${(progress * 100).roundToInt()}%")
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        TextButton(onClick = {
                            runningJob?.cancel()
                            runningJob = null
                            statusText = "Cancelled."
                        }) { Text("Cancel") }
                    }
                }
            }

            statusText?.let { msg ->
                Text(msg, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodyMedium)
            }

            Button(
                onClick = {
                    val file = selectedFile ?: return@Button
                    runningJob = scope.launch {
                        try {
                            exportedFiles = emptyList()
                            statusText = null
                            val indices = parsePageSelection(rangeText, totalPages, pageRangeMode == "ALL")
                            val widthPx = (dpi * 8.27f).roundToInt().coerceIn(480, 2600)
                            val outList = mutableListOf<File>()
                            val base = selectedName.removeSuffix(".pdf")
                            indices.forEachIndexed { pos, pageIdx ->
                                val bmp = pdfEngine.renderPage(file, pageIdx, targetWidthPx = widthPx)
                                if (bmp != null) {
                                    val exported = exportEngine.exportPages(
                                        fileName = "${base}_p${pageIdx + 1}",
                                        pages = listOf(bmp),
                                        format = format,
                                        quality = quality.roundToInt(),
                                        mediaRelativeSubdir = "DocPoint"
                                    ).getOrNull()
                                    if (exported != null) {
                                        outList.add(exported.internalFile)
                                    }
                                    bmp.recycle()
                                }
                                progress = (pos + 1).toFloat() / indices.size.coerceAtLeast(1)
                            }
                            exportedFiles = outList
                            statusText = "Saved ${outList.size} images to Pictures/DocPoint"
                        } catch (_: CancellationException) {
                            statusText = "Conversion cancelled."
                        } finally {
                            runningJob = null
                        }
                    }
                },
                enabled = selectedFile != null && runningJob == null,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Convert to ${format.label}")
            }

            if (exportedFiles.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        FileUtils.shareMultipleFiles(context, exportedFiles.map { it to format.mimeType })
                    },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Share ${exportedFiles.size} exported images")
                }
            }
        }
    }
}

fun parsePageSelection(input: String, totalPages: Int, all: Boolean): List<Int> {
    if (totalPages <= 0) return emptyList()
    if (all) return (0 until totalPages).toList()
    val result = linkedSetOf<Int>()
    input.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
        if ("-" in part) {
            val bounds = part.split("-").mapNotNull { it.trim().toIntOrNull() }
            if (bounds.size == 2) {
                val start = bounds[0].coerceIn(1, totalPages)
                val end = bounds[1].coerceIn(start, totalPages)
                for (p in start..end) result.add(p - 1)
            }
        } else {
            part.toIntOrNull()?.let { p ->
                if (p in 1..totalPages) result.add(p - 1)
            }
        }
    }
    return result.toList().ifEmpty { (0 until totalPages).toList() }
}
