package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.repository.DocumentRepository
import com.example.domain.ExportEngine
import com.example.domain.ExportFormat
import com.example.domain.FileUtils
import com.example.domain.ImageProcessor
import com.example.domain.MlKitOcrService
import com.example.domain.OcrLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignatureMakerScreen(
    documentRepository: DocumentRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedSignatures by documentRepository.observeSignatures().collectAsStateWithLifecycle(initialValue = emptyList())

    var sigName by remember { mutableStateOf("My Signature") }
    var inkColor by remember { mutableStateOf(Color(0xFF12141C)) }
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    val activeStroke = remember { mutableStateListOf<Pair<Float, Float>>() }
    var status by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                ImageProcessor.decodeWithExifOrientation(
                    inputStreamProvider = { context.contentResolver.openInputStream(uri) },
                    maxDimension = 1200
                )?.let { ImageProcessor.cleanSignatureOnWhitePaper(it) }
            } ?: return@launch
            val dir = File(context.filesDir, "signatures").apply { mkdirs() }
            val out = File(dir, "sig_${System.currentTimeMillis()}.png")
            withContext(Dispatchers.IO) {
                FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            documentRepository.saveSignature(sigName.ifBlank { "Scanned Signature" }, out.absolutePath)
            status = "Saved scanned signature to library."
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
                title = { Text("Signature Maker") }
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
            OutlinedTextField(
                value = sigName,
                onValueChange = { sigName = it },
                label = { Text("Signature label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = inkColor == Color(0xFF12141C),
                    onClick = { inkColor = Color(0xFF12141C) },
                    label = { Text("Black Ink") }
                )
                FilterChip(
                    selected = inkColor == Color(0xFF0C34A5),
                    onClick = { inkColor = Color(0xFF0C34A5) },
                    label = { Text("Blue Ink") }
                )
                OutlinedButton(onClick = {
                    strokes.clear()
                    activeStroke.clear()
                }, shape = CircleShape) {
                    Text("Clear")
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { p ->
                                activeStroke.clear()
                                activeStroke.add((p.x / size.width) to (p.y / size.height))
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val p = change.position
                                activeStroke.add((p.x / size.width).coerceIn(0f, 1f) to (p.y / size.height).coerceIn(0f, 1f))
                            },
                            onDragEnd = {
                                if (activeStroke.size >= 2) strokes.add(activeStroke.toList())
                                activeStroke.clear()
                            }
                        )
                    }
            ) {
                (strokes + listOf(activeStroke.toList())).forEach { stroke ->
                    if (stroke.size >= 2) {
                        val path = Path().apply {
                            moveTo(stroke[0].first * size.width, stroke[0].second * size.height)
                            stroke.drop(1).forEach { (nx, ny) -> lineTo(nx * size.width, ny * size.height) }
                        }
                        drawPath(path, inkColor, style = Stroke(width = 8f, cap = StrokeCap.Round))
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("From Paper")
                }
                Button(
                    onClick = {
                        scope.launch {
                            val bmp = Bitmap.createBitmap(900, 360, Bitmap.Config.ARGB_8888)
                            val c = AndroidCanvas(bmp)
                            val p = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                                color = inkColor.toArgb()
                                strokeWidth = 10f
                                style = AndroidPaint.Style.STROKE
                                strokeCap = AndroidPaint.Cap.ROUND
                            }
                            strokes.forEach { stroke ->
                                for (i in 0 until stroke.size - 1) {
                                    c.drawLine(
                                        stroke[i].first * 900f,
                                        stroke[i].second * 360f,
                                        stroke[i + 1].first * 900f,
                                        stroke[i + 1].second * 360f,
                                        p
                                    )
                                }
                            }
                            val dir = File(context.filesDir, "signatures").apply { mkdirs() }
                            val out = File(dir, "sig_${System.currentTimeMillis()}.png")
                            withContext(Dispatchers.IO) {
                                FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                            }
                            documentRepository.saveSignature(sigName.ifBlank { "My Signature" }, out.absolutePath)
                            strokes.clear()
                            status = "Saved signature to library."
                        }
                    },
                    enabled = strokes.isNotEmpty(),
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Save Drawn")
                }
            }

            status?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }

            if (savedSignatures.isNotEmpty()) {
                Text("Saved Signatures", style = MaterialTheme.typography.titleMedium)
                savedSignatures.forEach { sig ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(sig.name, style = MaterialTheme.typography.bodyLarge)
                            IconButton(onClick = { scope.launch { documentRepository.deleteSignature(sig) } }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete signature")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PassportPhotoScreen(
    exportEngine: ExportEngine,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sheetBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var copies by remember { mutableStateOf(8) }
    var status by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val photo = withContext(Dispatchers.IO) {
                ImageProcessor.decodeWithExifOrientation(
                    inputStreamProvider = { context.contentResolver.openInputStream(uri) },
                    maxDimension = 1400
                )?.let { ImageProcessor.whitenPhotoBackground(it) }
            } ?: return@launch
            val (cols, rows) = if (copies <= 4) 2 to 2 else 2 to 3
            sheetBitmap = withContext(Dispatchers.IO) {
                ImageProcessor.composePassportSheet(photo, cols = cols, rows = rows)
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
                title = { Text("Passport Photo Maker (35×45 mm)") }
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = copies == 4, onClick = { copies = 4 }, label = { Text("4 Photos (2×2)") })
                FilterChip(selected = copies == 6, onClick = { copies = 6 }, label = { Text("6 Photos (2×3)") })
            }
            Button(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Select Portrait Photo")
            }
            sheetBitmap?.let { sheet ->
                Image(
                    bitmap = sheet.asImageBitmap(),
                    contentDescription = "Passport print sheet",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(18.dp))
                )
                Button(
                    onClick = {
                        scope.launch {
                            exportEngine.exportPages(
                                fileName = exportEngine.suggestedFileName("PassportSheet"),
                                pages = listOf(sheet),
                                format = ExportFormat.JPG,
                                quality = 95
                            ).onSuccess {
                                status = "Saved 4×6 print sheet to Pictures/DocPoint"
                            }
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Print Sheet") }
            }
            status?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptScannerScreen(
    ocrService: MlKitOcrService,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var merchant by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                ImageProcessor.decodeWithExifOrientation(
                    inputStreamProvider = { context.contentResolver.openInputStream(uri) },
                    maxDimension = 1800
                )
            } ?: return@launch
            val ocr = runCatching { ocrService.recognize(bmp, OcrLanguage.AUTO) }.getOrNull() ?: return@launch
            val parsed = ocrService.extractReceiptSummary(ocr.fullText)
            merchant = parsed.merchant
            date = parsed.date
            total = parsed.totalAmount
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
                title = { Text("Receipt Scanner") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Select Receipt Photo")
            }
            OutlinedTextField(value = merchant, onValueChange = { merchant = it }, label = { Text("Merchant") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = total, onValueChange = { total = it }, label = { Text("Total Amount") }, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    val csv = "Merchant,Date,Total\n\"${merchant.replace("\"", "\"\"")}\",\"$date\",\"$total\"\n"
                    val out = File(context.cacheDir, "receipt_${System.currentTimeMillis()}.csv")
                    out.writeText(csv)
                    FileUtils.shareFile(context, out, "text/csv")
                },
                enabled = merchant.isNotBlank() || total.isNotBlank(),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Export CSV")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrScannerScreen(
    ocrService: MlKitOcrService,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var results by remember { mutableStateOf<List<String>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                ImageProcessor.decodeWithExifOrientation(
                    inputStreamProvider = { context.contentResolver.openInputStream(uri) },
                    maxDimension = 1600
                )
            } ?: return@launch
            results = runCatching { ocrService.scanBarcodes(bmp) }.getOrDefault(emptyList())
            if (results.isEmpty()) status = "No QR or barcode found in image."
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
                title = { Text("QR & Barcode Scanner") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Scan QR / Barcode from Image")
            }
            status?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            results.forEach { raw ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(raw, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        IconButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("QR Value", raw))
                            status = "Copied to clipboard"
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy code")
                        }
                    }
                }
            }
        }
    }
}
