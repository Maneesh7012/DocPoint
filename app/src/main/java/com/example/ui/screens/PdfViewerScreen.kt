package com.example.ui.screens

import android.graphics.Bitmap
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DocumentEntity
import com.example.data.local.PdfAnnotationEntity
import com.example.data.model.PdfAnnotationStroke
import com.example.data.repository.DocumentRepository
import com.example.domain.FileUtils
import com.example.domain.PdfDocumentInfo
import com.example.domain.PdfEngine
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale

private enum class AnnotationTool(val label: String) {
    NONE("Read"),
    HIGHLIGHT("Highlight"),
    UNDERLINE("Underline"),
    FREEHAND("Draw"),
    NOTE("Note"),
    SIGNATURE("Signature")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    document: DocumentEntity,
    pdfEngine: PdfEngine,
    documentRepository: DocumentRepository,
    onBack: () -> Unit,
    onExportAsImages: (Long) -> Unit,
    onOpenExtractedText: (String) -> Unit,
    onOpenPdfTool: (String, Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val file = remember(document.filePath) { File(document.filePath) }
    val json = remember { Json { ignoreUnknownKeys = true } }

    var pageCount by remember { mutableIntStateOf(document.pageCount.coerceAtLeast(1)) }
    var nightMode by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var activeTool by remember { mutableStateOf(AnnotationTool.NONE) }
    var overflowOpen by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var docInfo by remember { mutableStateOf<PdfDocumentInfo?>(null) }
    var showNoteDialogForPage by remember { mutableStateOf<Int?>(null) }
    var showSignaturePickerForPage by remember { mutableStateOf<Int?>(null) }
    var isSpeaking by remember { mutableStateOf(false) }

    val bookmarks by documentRepository.observeBookmarks(document.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val annotations by documentRepository.observeAnnotations(document.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val savedSignatures by documentRepository.observeSignatures()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val listState = rememberLazyListState()
    val currentPageIndex = listState.firstVisibleItemIndex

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

    LaunchedEffect(file) {
        pageCount = pdfEngine.getPageCount(file).coerceAtLeast(1)
    }

    val isCurrentBookmarked = bookmarks.any { it.pageIndex == currentPageIndex }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = document.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                actions = {
                    IconButton(onClick = { showSearchBar = !showSearchBar }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search in document")
                    }
                    Box {
                        IconButton(onClick = { overflowOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More PDF actions")
                        }
                        DropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }) {
                            DropdownMenuItem(text = { Text("Share") }, onClick = {
                                overflowOpen = false
                                FileUtils.shareFile(context, file, "application/pdf")
                            })
                            DropdownMenuItem(text = { Text("Print") }, onClick = {
                                overflowOpen = false
                                FileUtils.printPdfFile(context, file, document.name)
                            })
                            DropdownMenuItem(text = { Text("Export as images") }, onClick = {
                                overflowOpen = false
                                onExportAsImages(document.id)
                            })
                            DropdownMenuItem(text = { Text("Extract text") }, onClick = {
                                overflowOpen = false
                                scope.launch {
                                    val txt = pdfEngine.extractText(file).getOrDefault("No selectable text found.")
                                    onOpenExtractedText(txt)
                                }
                            })
                            DropdownMenuItem(text = { Text("Protect") }, onClick = {
                                overflowOpen = false
                                onOpenPdfTool("protect", document.id)
                            })
                            DropdownMenuItem(text = { Text("Compress") }, onClick = {
                                overflowOpen = false
                                onOpenPdfTool("compress", document.id)
                            })
                            DropdownMenuItem(text = { Text("Rotate pages") }, onClick = {
                                overflowOpen = false
                                onOpenPdfTool("rotate", document.id)
                            })
                            DropdownMenuItem(text = { Text("Delete pages") }, onClick = {
                                overflowOpen = false
                                onOpenPdfTool("reorder", document.id)
                            })
                            DropdownMenuItem(text = { Text("Document info") }, onClick = {
                                overflowOpen = false
                                scope.launch {
                                    docInfo = pdfEngine.getInfo(file).getOrNull()
                                    showInfoDialog = true
                                }
                            })
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 4.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (activeTool != AnnotationTool.NONE) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                AnnotationTool.HIGHLIGHT to Icons.Rounded.Highlight,
                                AnnotationTool.UNDERLINE to Icons.Rounded.FormatUnderlined,
                                AnnotationTool.FREEHAND to Icons.Rounded.Draw,
                                AnnotationTool.NOTE to Icons.Rounded.NoteAdd,
                                AnnotationTool.SIGNATURE to Icons.Rounded.BorderColor
                            ).forEach { (tool, icon) ->
                                Surface(
                                    onClick = {
                                        if (tool == AnnotationTool.NOTE) {
                                            showNoteDialogForPage = currentPageIndex
                                        } else if (tool == AnnotationTool.SIGNATURE) {
                                            showSignaturePickerForPage = currentPageIndex
                                        } else {
                                            activeTool = if (activeTool == tool) AnnotationTool.NONE else tool
                                        }
                                    },
                                    color = if (activeTool == tool) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    shape = CircleShape
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(icon, contentDescription = tool.label, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(tool.label, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { showJumpDialog = true },
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "Page ${currentPageIndex + 1} / $pageCount",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }

                        Row {
                            IconButton(onClick = { nightMode = !nightMode }) {
                                Icon(
                                    imageVector = Icons.Rounded.DarkMode,
                                    contentDescription = "Toggle night mode",
                                    tint = if (nightMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(onClick = {
                                if (isSpeaking) {
                                    tts.stop()
                                    isSpeaking = false
                                } else {
                                    scope.launch {
                                        val txt = pdfEngine.extractText(file).getOrDefault(document.ocrText)
                                        if (txt.isNotBlank()) {
                                            tts.speak(txt.take(3500), TextToSpeech.QUEUE_FLUSH, null, "pdf_tts")
                                            isSpeaking = true
                                        }
                                    }
                                }
                            }) {
                                Icon(
                                    imageVector = Icons.Rounded.VolumeUp,
                                    contentDescription = "Read aloud",
                                    tint = if (isSpeaking) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    documentRepository.toggleBookmark(document.id, currentPageIndex, isCurrentBookmarked)
                                }
                            }) {
                                Icon(
                                    imageVector = if (isCurrentBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = "Bookmark page",
                                    tint = if (isCurrentBookmarked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(onClick = {
                                activeTool = if (activeTool == AnnotationTool.NONE) AnnotationTool.HIGHLIGHT else AnnotationTool.NONE
                            }) {
                                Icon(
                                    imageVector = Icons.Rounded.Draw,
                                    contentDescription = "Annotate",
                                    tint = if (activeTool != AnnotationTool.NONE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(if (nightMode) Color(0xFF101218) else MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (showSearchBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            placeholder = { Text("Find text in document…") },
                            singleLine = true,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    val txt = pdfEngine.extractText(file).getOrDefault(document.ocrText)
                                    val idx = txt.indexOf(searchText, ignoreCase = true)
                                    if (idx >= 0 && txt.isNotEmpty()) {
                                        val approxPage = ((idx.toFloat() / txt.length) * pageCount).toInt()
                                            .coerceIn(0, pageCount - 1)
                                        listState.animateScrollToItem(approxPage)
                                    }
                                }
                            },
                            shape = CircleShape
                        ) { Text("Find") }
                        IconButton(onClick = { showSearchBar = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close search")
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(activeTool) {
                            if (activeTool == AnnotationTool.NONE) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    zoomScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                    panOffset = if (zoomScale > 1.05f) panOffset + pan else Offset.Zero
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (zoomScale > 1.1f) {
                                        zoomScale = 1f
                                        panOffset = Offset.Zero
                                    } else {
                                        zoomScale = 2.2f
                                    }
                                }
                            )
                        }
                ) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = zoomScale,
                                scaleY = zoomScale,
                                translationX = panOffset.x,
                                translationY = panOffset.y
                            )
                    ) {
                        items(pageCount) { pageIdx ->
                            PdfPageItem(
                                file = file,
                                pageIndex = pageIdx,
                                nightMode = nightMode,
                                pdfEngine = pdfEngine,
                                activeTool = activeTool,
                                savedAnnotations = annotations.filter { it.pageIndex == pageIdx },
                                onSaveStroke = { stroke ->
                                    scope.launch {
                                        documentRepository.addAnnotation(
                                            PdfAnnotationEntity(
                                                documentId = document.id,
                                                pageIndex = pageIdx,
                                                kind = stroke.kind,
                                                payloadJson = json.encodeToString(stroke)
                                            )
                                        )
                                    }
                                }
                            )
                        }
                    }

                    // Fast scroller indicator for large PDFs
                    if (pageCount > 4) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(100),
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 6.dp)
                                .clickable { showJumpDialog = true }
                        ) {
                            Text(
                                text = "${currentPageIndex + 1}/$pageCount",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showJumpDialog) {
        var pageInput by remember { mutableStateOf("${currentPageIndex + 1}") }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Jump to page (1–$pageCount)") },
            text = {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { pageInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Page number") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = (pageInput.toIntOrNull() ?: 1).coerceIn(1, pageCount) - 1
                    scope.launch { listState.scrollToItem(target) }
                    showJumpDialog = false
                }) { Text("Go") }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showInfoDialog && docInfo != null) {
        val info = docInfo!!
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Document Info") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Name: ${document.name}")
                    Text("Pages: ${info.pageCount}")
                    Text("Size: ${FileUtils.formatFileSize(info.fileSizeBytes)}")
                    Text("PDF Version: ${info.pdfVersion}")
                    Text("Encrypted: ${if (info.isEncrypted) "Yes" else "No"}")
                    if (info.title.isNotBlank()) Text("Title: ${info.title}")
                    if (info.author.isNotBlank()) Text("Author: ${info.author}")
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("Close") }
            }
        )
    }

    showNoteDialogForPage?.let { pageIdx ->
        var noteText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNoteDialogForPage = null },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Add note on Page ${pageIdx + 1}") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note text") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            documentRepository.addAnnotation(
                                PdfAnnotationEntity(
                                    documentId = document.id,
                                    pageIndex = pageIdx,
                                    kind = "NOTE",
                                    payloadJson = "{}",
                                    noteText = noteText
                                )
                            )
                        }
                        showNoteDialogForPage = null
                    },
                    enabled = noteText.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialogForPage = null }) { Text("Cancel") }
            }
        )
    }

    showSignaturePickerForPage?.let { pageIdx ->
        AlertDialog(
            onDismissRequest = { showSignaturePickerForPage = null },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Sign Page ${pageIdx + 1}") },
            text = {
                if (savedSignatures.isEmpty()) {
                    Text("No saved signatures yet. Create one in Tools → Signature Maker.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        savedSignatures.forEach { sig ->
                            Surface(
                                onClick = {
                                    scope.launch {
                                        val sigBmp = FileUtils.decodeSampledBitmapFromFile(File(sig.path), 600)
                                        if (sigBmp != null) {
                                            val tempOut = File(context.cacheDir, "signed_${System.currentTimeMillis()}.pdf")
                                            pdfEngine.addSignatureToPage(file, sigBmp, pageIdx, 0.72f, 0.85f, tempOut)
                                                .onSuccess {
                                                    it.copyTo(file, overwrite = true)
                                                    pdfEngine.clearRenderCache()
                                                }
                                        }
                                        showSignaturePickerForPage = null
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = sig.name,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSignaturePickerForPage = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PdfPageItem(
    file: File,
    pageIndex: Int,
    nightMode: Boolean,
    pdfEngine: PdfEngine,
    activeTool: AnnotationTool,
    savedAnnotations: List<PdfAnnotationEntity>,
    onSaveStroke: (PdfAnnotationStroke) -> Unit
) {
    val json = remember { Json { ignoreUnknownKeys = true } }
    val pageBitmap by produceState<Bitmap?>(initialValue = null, file, pageIndex, nightMode) {
        value = pdfEngine.renderPage(file, pageIndex, targetWidthPx = 1100, nightMode = nightMode)
    }
    val liveStroke = remember { mutableStateListOf<Pair<Float, Float>>() }

    val decodedStrokes = remember(savedAnnotations) {
        savedAnnotations.mapNotNull { ann ->
            if (ann.kind == "NOTE") null
            else runCatching { json.decodeFromString<PdfAnnotationStroke>(ann.payloadJson) }.getOrNull()
        }
    }

    val notes = savedAnnotations.filter { it.kind == "NOTE" && it.noteText.isNotBlank() }

    Surface(
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(
                        pageBitmap?.let { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: (210f / 297f)
                    )
            ) {
                val bmp = pageBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Page ${pageIndex + 1}",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Rendering page ${pageIndex + 1}…", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (activeTool in listOf(AnnotationTool.FREEHAND, AnnotationTool.HIGHLIGHT, AnnotationTool.UNDERLINE)) {
                                Modifier.pointerInput(activeTool) {
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            liveStroke.clear()
                                            liveStroke.add((start.x / size.width) to (start.y / size.height))
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val p = change.position
                                            liveStroke.add(
                                                (p.x / size.width).coerceIn(0f, 1f) to
                                                    (p.y / size.height).coerceIn(0f, 1f)
                                            )
                                        },
                                        onDragEnd = {
                                            if (liveStroke.size >= 2) {
                                                val (colorArgb, width) = when (activeTool) {
                                                    AnnotationTool.HIGHLIGHT -> 0x66FFE066L to 28f
                                                    AnnotationTool.UNDERLINE -> 0xFF3B5BDBL to 5f
                                                    else -> 0xFFE03131L to 7f
                                                }
                                                onSaveStroke(
                                                    PdfAnnotationStroke(
                                                        points = liveStroke.toList(),
                                                        colorArgb = colorArgb,
                                                        strokeWidth = width,
                                                        kind = activeTool.name
                                                    )
                                                )
                                            }
                                            liveStroke.clear()
                                        }
                                    )
                                }
                            } else Modifier
                        )
                ) {
                    decodedStrokes.forEach { stroke ->
                        if (stroke.points.size >= 2) {
                            val path = Path().apply {
                                moveTo(stroke.points[0].first * size.width, stroke.points[0].second * size.height)
                                stroke.points.drop(1).forEach { (nx, ny) ->
                                    lineTo(nx * size.width, ny * size.height)
                                }
                            }
                            drawPath(
                                path = path,
                                color = Color(stroke.colorArgb),
                                style = Stroke(width = stroke.strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                    }
                    if (liveStroke.size >= 2) {
                        val path = Path().apply {
                            moveTo(liveStroke[0].first * size.width, liveStroke[0].second * size.height)
                            liveStroke.drop(1).forEach { (nx, ny) ->
                                lineTo(nx * size.width, ny * size.height)
                            }
                        }
                        val previewColor = when (activeTool) {
                            AnnotationTool.HIGHLIGHT -> Color(0x66FFE066)
                            AnnotationTool.UNDERLINE -> Color(0xFF3B5BDB)
                            else -> Color(0xFFE03131)
                        }
                        drawPath(
                            path = path,
                            color = previewColor,
                            style = Stroke(width = if (activeTool == AnnotationTool.HIGHLIGHT) 28f else 7f, cap = StrokeCap.Round)
                        )
                    }
                }
            }

            if (notes.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    notes.forEach { note ->
                        Text(
                            text = "Note: ${note.noteText}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }
    }
}
