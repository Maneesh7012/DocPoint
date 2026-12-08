package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.material.icons.rounded.PhotoLibrary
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.repository.DocumentRepository
import com.example.domain.ExportEngine
import com.example.domain.ExportFormat
import com.example.domain.FileUtils
import com.example.domain.ImageProcessor
import com.example.domain.PageSizeOption
import com.example.domain.PdfEngine
import com.example.domain.PdfUnlockResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToolRunnerScreen(
    toolId: String,
    initialDocumentId: Long?,
    documentRepository: DocumentRepository,
    pdfEngine: PdfEngine,
    exportEngine: ExportEngine,
    onBack: () -> Unit,
    onOpenPdfViewer: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFiles by remember { mutableStateOf<List<Pair<String, File>>>(emptyList()) }
    var pickedImages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var paramText by remember { mutableStateOf("") }
    var targetKbText by remember { mutableStateOf("350") }
    var rotateDegrees by remember { mutableIntStateOf(90) }
    var targetImageFormat by remember { mutableStateOf(ExportFormat.JPG) }
    var isRunning by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var outputFile by remember { mutableStateOf<File?>(null) }
    var outputDocId by remember { mutableStateOf<Long?>(null) }
    var outputMime by remember { mutableStateOf("application/pdf") }

    val toolTitle = when (toolId) {
        "image_to_pdf" -> "Image to PDF"
        "convert_image" -> "Convert Image Format"
        "merge" -> "Merge PDFs"
        "split" -> "Split PDF"
        "compress" -> "Compress PDF"
        "rotate" -> "Rotate Pages"
        "reorder" -> "Reorder / Delete Pages"
        "extract" -> "Extract Pages"
        "protect" -> "Protect PDF"
        "unlock" -> "Unlock PDF"
        "watermark" -> "Watermark PDF"
        "page_numbers" -> "Add Page Numbers"
        "sign" -> "Sign PDF"
        "redact" -> "Redact Region"
        "remove_metadata" -> "Remove Metadata"
        else -> "Document Tool"
    }

    LaunchedEffect(initialDocumentId) {
        if (initialDocumentId != null) {
            val doc = documentRepository.getDocumentById(initialDocumentId)
            if (doc != null) {
                val f = File(doc.filePath)
                if (f.exists()) selectedFiles = listOf(doc.name to f)
            }
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = uris.mapNotNull { uri ->
                val name = FileUtils.queryDisplayName(context, uri)
                val tmp = File(context.cacheDir, "tool_${System.nanoTime()}.pdf")
                if (FileUtils.copyUriToFile(context, uri, tmp)) name to tmp else null
            }
            selectedFiles = if (toolId == "merge") selectedFiles + loaded else loaded.take(1)
        }
    }

    val multiImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val bmps = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    ImageProcessor.decodeWithExifOrientation(
                        inputStreamProvider = { context.contentResolver.openInputStream(uri) },
                        maxDimension = 2000
                    )
                }
            }
            pickedImages = bmps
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
                title = { Text(toolTitle) }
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
            if (toolId in listOf("image_to_pdf", "convert_image")) {
                Button(
                    onClick = {
                        multiImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Pick Images (${pickedImages.size} selected)")
                }

                if (toolId == "convert_image") {
                    Text("Target format", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ExportFormat.JPG, ExportFormat.PNG, ExportFormat.WEBP).forEach { fmt ->
                            FilterChip(
                                selected = targetImageFormat == fmt,
                                onClick = { targetImageFormat = fmt },
                                label = { Text(fmt.label) }
                            )
                        }
                    }
                }
            } else {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedFiles.isEmpty()) {
                            Text("No PDF selected", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            selectedFiles.forEach { (name, f) ->
                                Text("• $name (${FileUtils.formatFileSize(f.length())})", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        OutlinedButton(
                            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                            shape = CircleShape
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (toolId == "merge") "Add PDFs" else "Pick PDF")
                        }
                    }
                }
            }

            when (toolId) {
                "protect", "unlock" -> {
                    if (toolId == "unlock") {
                        Text(
                            text = "Enter the password for this file to unlock it. DocPoint can only unlock files you have the password for.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = paramText,
                        onValueChange = { paramText = it },
                        label = { Text("Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                "watermark" -> {
                    OutlinedTextField(
                        value = paramText,
                        onValueChange = { paramText = it },
                        label = { Text("Watermark text (e.g. CONFIDENTIAL)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                "split", "extract", "reorder" -> {
                    OutlinedTextField(
                        value = paramText,
                        onValueChange = { paramText = it },
                        label = { Text(if (toolId == "reorder") "Page order (e.g. 2, 1, 3)" else "Page range (e.g. 1-3, 5)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                "compress" -> {
                    OutlinedTextField(
                        value = targetKbText,
                        onValueChange = { targetKbText = it.filter(Char::isDigit) },
                        label = { Text("Target size (KB)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                "rotate" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(90, 180, 270).forEach { deg ->
                            FilterChip(
                                selected = rotateDegrees == deg,
                                onClick = { rotateDegrees = deg },
                                label = { Text("$deg°") }
                            )
                        }
                    }
                }
                "redact" -> {
                    Text(
                        text = "Applies a black redaction bar across the middle band of Page 1 (or customize coordinates: left,top,width,height in 0..1).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = paramText,
                        onValueChange = { paramText = it },
                        label = { Text("Optional rect: 0.1,0.4,0.8,0.12") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (isRunning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            resultMessage?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
            }

            Button(
                onClick = {
                    scope.launch {
                        isRunning = true
                        resultMessage = null
                        val stamp = System.currentTimeMillis()
                        if (toolId == "image_to_pdf" && pickedImages.isNotEmpty()) {
                            exportEngine.exportPages(
                                fileName = exportEngine.suggestedFileName("ImagesToPDF"),
                                pages = pickedImages,
                                format = ExportFormat.PDF,
                                pageSizeOption = PageSizeOption.A4
                            ).onSuccess { res ->
                                outputFile = res.internalFile
                                outputDocId = res.documentId
                                outputMime = "application/pdf"
                                resultMessage = "Created PDF (${FileUtils.formatFileSize(res.internalFile.length())})"
                            }.onFailure { resultMessage = it.localizedMessage }
                        } else if (toolId == "convert_image" && pickedImages.isNotEmpty()) {
                            exportEngine.exportPages(
                                fileName = exportEngine.suggestedFileName("Converted"),
                                pages = listOf(pickedImages.first()),
                                format = targetImageFormat
                            ).onSuccess { res ->
                                outputFile = res.internalFile
                                outputDocId = res.documentId
                                outputMime = targetImageFormat.mimeType
                                resultMessage = "Saved ${res.internalFile.name}"
                            }.onFailure { resultMessage = it.localizedMessage }
                        } else if (selectedFiles.isNotEmpty()) {
                            val firstFile = selectedFiles.first().second
                            val baseName = selectedFiles.first().first.removeSuffix(".pdf")
                            val dest = File(exportEngine.getLibraryDir(), "${baseName}_${toolId}_$stamp.pdf")
                            val total = pdfEngine.getPageCount(firstFile)
                            val opResult: Result<File> = when (toolId) {
                                "merge" -> pdfEngine.mergePdfs(selectedFiles.map { it.second }, dest)
                                "split", "extract" -> {
                                    val pages = parsePageSelection(paramText, total, false)
                                    pdfEngine.extractOrSplitPages(firstFile, pages, dest)
                                }
                                "reorder" -> {
                                    val order = parsePageSelection(paramText, total, false)
                                    pdfEngine.reorderAndDeletePages(firstFile, order, dest)
                                }
                                "compress" -> pdfEngine.compressPdfToTargetKb(firstFile, targetKbText.toIntOrNull() ?: 350, dest)
                                "rotate" -> pdfEngine.rotatePages(firstFile, rotateDegrees, null, dest)
                                "protect" -> pdfEngine.protectPdf(firstFile, paramText.ifBlank { "1234" }, dest)
                                "unlock" -> when (val u = pdfEngine.unlockPdf(firstFile, paramText, dest)) {
                                    is PdfUnlockResult.Success -> Result.success(u.unlockedTempFile)
                                    is PdfUnlockResult.WrongPassword -> Result.failure(IllegalArgumentException("Incorrect password."))
                                    is PdfUnlockResult.Error -> Result.failure(IllegalStateException(u.message))
                                }
                                "watermark" -> pdfEngine.addWatermark(firstFile, paramText.ifBlank { "DOCPOINT" }, dest)
                                "page_numbers" -> pdfEngine.addPageNumbers(firstFile, dest)
                                "redact" -> {
                                    val parts = paramText.split(",").mapNotNull { it.trim().toFloatOrNull() }
                                    val l = parts.getOrNull(0) ?: 0.1f
                                    val t = parts.getOrNull(1) ?: 0.42f
                                    val w = parts.getOrNull(2) ?: 0.8f
                                    val h = parts.getOrNull(3) ?: 0.12f
                                    pdfEngine.redactArea(firstFile, 0, l, t, w, h, dest)
                                }
                                "remove_metadata" -> pdfEngine.removeMetadata(firstFile, dest)
                                else -> Result.failure(IllegalStateException("Pick a tool action from the PDF viewer."))
                            }
                            opResult.onSuccess { file ->
                                val newPages = pdfEngine.getPageCount(file)
                                val thumb = pdfEngine.renderPage(file, 0, 400)
                                val docId = exportEngine.importExistingFileToLibrary(
                                    sourceFile = file,
                                    displayName = "${baseName}_$toolId.pdf",
                                    type = "PDF",
                                    mimeType = "application/pdf",
                                    pageCount = newPages,
                                    thumbnailBitmap = thumb
                                )
                                outputFile = file
                                outputDocId = docId
                                outputMime = "application/pdf"
                                resultMessage = "Success · ${FileUtils.formatFileSize(file.length())}"
                            }.onFailure {
                                resultMessage = it.localizedMessage ?: "Operation failed."
                            }
                        }
                        isRunning = false
                    }
                },
                enabled = !isRunning && (pickedImages.isNotEmpty() || selectedFiles.isNotEmpty()),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Run $toolTitle")
            }

            if (outputFile != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (outputMime == "application/pdf" && outputDocId != null) {
                        Button(
                            onClick = { onOpenPdfViewer(outputDocId!!) },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) { Text("Open PDF") }
                    }
                    OutlinedButton(
                        onClick = { FileUtils.shareFile(context, outputFile!!, outputMime) },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }
        }
    }
}
