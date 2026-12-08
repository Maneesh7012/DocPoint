package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.speech.tts.TextToSpeech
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
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.data.repository.DocumentRepository
import com.example.domain.ExportEngine
import com.example.domain.ExportFormat
import com.example.domain.FileUtils
import com.example.domain.ImageProcessor
import com.example.domain.OcrLanguage
import com.example.domain.OcrService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageToTextScreen(
    initialDocumentId: Long?,
    initialImagePath: String?,
    prefilledText: String?,
    defaultLanguageName: String,
    ocrService: OcrService,
    documentRepository: DocumentRepository,
    exportEngine: ExportEngine,
    onBack: () -> Unit,
    onOpenLiveScanner: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var language by remember {
        mutableStateOf(
            runCatching { OcrLanguage.valueOf(defaultLanguageName) }.getOrDefault(OcrLanguage.AUTO)
        )
    }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var textValue by remember { mutableStateOf(TextFieldValue(prefilledText.orEmpty())) }
    var csvTable by remember { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale.getDefault()
            }
        }
        instance
    }

    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    fun runOcr(bmp: Bitmap) {
        sourceBitmap = bmp
        scope.launch {
            isProcessing = true
            statusMessage = null
            val res = runCatching { ocrService.recognize(bmp, language) }.getOrNull()
            isProcessing = false
            if (res != null) {
                textValue = TextFieldValue(res.fullText)
                csvTable = res.csvTable
                if (initialDocumentId != null && res.fullText.isNotBlank()) {
                    documentRepository.updateOcrText(initialDocumentId, res.fullText)
                }
            } else {
                statusMessage = "Could not extract text from image."
            }
        }
    }

    LaunchedEffect(initialImagePath) {
        if (!initialImagePath.isNullOrBlank()) {
            val bmp = withContext(Dispatchers.IO) {
                FileUtils.decodeSampledBitmapFromFile(File(initialImagePath), 1800)
            }
            if (bmp != null) runOcr(bmp)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                ImageProcessor.decodeWithExifOrientation(
                    inputStreamProvider = { context.contentResolver.openInputStream(uri) },
                    maxDimension = 2000
                )
            }
            if (bmp != null) runOcr(bmp)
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
                title = { Text("Image to Text (OCR)") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenLiveScanner,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Live Camera")
                }
                Button(
                    onClick = {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Gallery")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OcrLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = language == lang,
                        onClick = {
                            language = lang
                            sourceBitmap?.let(::runOcr)
                        },
                        label = { Text(lang.displayName.substringBefore(" ")) }
                    )
                }
            }

            if (isProcessing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            OutlinedTextField(
                value = textValue,
                onValueChange = { textValue = it },
                label = { Text("Recognized text (editable)") },
                minLines = 8,
                maxLines = 16,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ocr_result_textfield")
            )

            // Toolbar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                IconButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("DocPoint OCR", textValue.text))
                    statusMessage = "Copied to clipboard"
                }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy text")
                }
                IconButton(onClick = {
                    textValue = textValue.copy(selection = TextRange(0, textValue.text.length))
                }) {
                    Icon(Icons.Rounded.SelectAll, contentDescription = "Select all")
                }
                IconButton(onClick = {
                    if (textValue.text.isNotBlank()) {
                        tts.speak(textValue.text.take(3500), TextToSpeech.QUEUE_FLUSH, null, "ocr_tts")
                    }
                }) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Read aloud")
                }
                IconButton(onClick = {
                    val f = File(context.cacheDir, "ocr_share_${System.currentTimeMillis()}.txt")
                    f.writeText(textValue.text)
                    FileUtils.shareFile(context, f, "text/plain")
                }) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share text")
                }
            }

            statusMessage?.let { msg ->
                Text(msg, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val bmp = sourceBitmap ?: Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
                            exportEngine.exportPages(
                                fileName = exportEngine.suggestedFileName("OCR"),
                                pages = listOf(bmp),
                                format = ExportFormat.TXT,
                                ocrText = textValue.text
                            ).onSuccess {
                                statusMessage = "Saved TXT to Documents/DocPoint"
                            }
                        }
                    },
                    enabled = textValue.text.isNotBlank(),
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("TXT")
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val bmp = sourceBitmap ?: Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
                            exportEngine.exportPages(
                                fileName = exportEngine.suggestedFileName("OCR"),
                                pages = listOf(bmp),
                                format = ExportFormat.DOCX,
                                ocrText = textValue.text
                            ).onSuccess {
                                statusMessage = "Saved DOCX to Documents/DocPoint"
                            }
                        }
                    },
                    enabled = textValue.text.isNotBlank(),
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("DOCX")
                }

                Button(
                    onClick = {
                        scope.launch {
                            val bmp = sourceBitmap ?: Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
                            exportEngine.exportPages(
                                fileName = exportEngine.suggestedFileName("OCR_PDF"),
                                pages = listOf(bmp),
                                format = ExportFormat.PDF,
                                ocrText = textValue.text
                            ).onSuccess {
                                statusMessage = "Saved searchable PDF entry"
                            }
                        }
                    },
                    enabled = textValue.text.isNotBlank(),
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
            }

            if (csvTable != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Table detected (Beta)", style = MaterialTheme.typography.titleSmall)
                        Button(
                            onClick = {
                                val f = File(context.cacheDir, "table_${System.currentTimeMillis()}.csv")
                                f.writeText(csvTable!!)
                                FileUtils.shareFile(context, f, "text/csv")
                            },
                            shape = CircleShape
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Export CSV")
                        }
                    }
                }
            }
        }
    }
}
