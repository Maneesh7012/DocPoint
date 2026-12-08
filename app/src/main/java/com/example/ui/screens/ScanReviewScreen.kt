package com.example.ui.screens

import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.data.datastore.UserSettings
import com.example.domain.ExportEngine
import com.example.domain.ExportFormat
import com.example.domain.FileUtils
import com.example.domain.MlKitOcrService
import com.example.domain.OcrLanguage
import com.example.domain.PageSizeOption
import com.example.domain.ScanFilter
import com.example.domain.ScanSessionManager
import com.example.domain.ScannedPageItem
import com.example.ui.components.ExportBottomSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class ReviewPanel {
    NONE, CROP, FILTER, REORDER
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ScanReviewScreen(
    pages: List<ScannedPageItem>,
    settings: UserSettings,
    sessionManager: ScanSessionManager,
    exportEngine: ExportEngine,
    ocrService: MlKitOcrService,
    onBack: () -> Unit,
    onAddPage: () -> Unit,
    onExportComplete: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) })
    var activePanel by remember { mutableStateOf(ReviewPanel.NONE) }
    var showExportSheet by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    LaunchedEffect(pages.size) {
        if (pages.isEmpty()) {
            onBack()
        }
    }

    val currentPage = pages.getOrNull(pagerState.currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0)))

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
                        text = if (pages.isNotEmpty()) "Page ${pagerState.currentPage + 1} / ${pages.size}" else "Review",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    Button(
                        onClick = { showExportSheet = true },
                        enabled = pages.isNotEmpty(),
                        shape = CircleShape,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("review_save_button")
                    ) {
                        Text("Save")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    if (currentPage != null && activePanel == ReviewPanel.FILTER) {
                        FilterStrip(
                            page = currentPage,
                            onSelectFilter = { filter ->
                                scope.launch(Dispatchers.IO) {
                                    sessionManager.updatePage(currentPage.id, filter = filter)
                                }
                            }
                        )
                    } else if (currentPage != null && activePanel == ReviewPanel.REORDER) {
                        ReorderBar(
                            currentIndex = pagerState.currentPage,
                            total = pages.size,
                            onMoveLeft = {
                                val idx = pagerState.currentPage
                                if (idx > 0) {
                                    sessionManager.movePage(idx, idx - 1)
                                    scope.launch { pagerState.scrollToPage(idx - 1) }
                                }
                            },
                            onMoveRight = {
                                val idx = pagerState.currentPage
                                if (idx < pages.lastIndex) {
                                    sessionManager.movePage(idx, idx + 1)
                                    scope.launch { pagerState.scrollToPage(idx + 1) }
                                }
                            }
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReviewToolButton(
                            label = "Crop",
                            icon = Icons.Rounded.Crop,
                            selected = activePanel == ReviewPanel.CROP,
                            onClick = {
                                activePanel = if (activePanel == ReviewPanel.CROP) ReviewPanel.NONE else ReviewPanel.CROP
                            }
                        )
                        ReviewToolButton(
                            label = "Rotate",
                            icon = Icons.Rounded.RotateRight,
                            selected = false,
                            onClick = {
                                currentPage?.let { page ->
                                    scope.launch(Dispatchers.IO) {
                                        sessionManager.updatePage(
                                            page.id,
                                            rotationDegrees = (page.rotationDegrees + 90) % 360
                                        )
                                    }
                                }
                            }
                        )
                        ReviewToolButton(
                            label = "Filter",
                            icon = Icons.Rounded.FilterBAndW,
                            selected = activePanel == ReviewPanel.FILTER,
                            onClick = {
                                activePanel = if (activePanel == ReviewPanel.FILTER) ReviewPanel.NONE else ReviewPanel.FILTER
                            }
                        )
                        ReviewToolButton(
                            label = "Reorder",
                            icon = Icons.Rounded.SwapHoriz,
                            selected = activePanel == ReviewPanel.REORDER,
                            onClick = {
                                activePanel = if (activePanel == ReviewPanel.REORDER) ReviewPanel.NONE else ReviewPanel.REORDER
                            }
                        )
                        ReviewToolButton(
                            label = "Delete",
                            icon = Icons.Rounded.Delete,
                            selected = false,
                            onClick = {
                                currentPage?.let { sessionManager.removePage(it.id) }
                            }
                        )
                        ReviewToolButton(
                            label = "Add",
                            icon = Icons.Rounded.AddAPhoto,
                            selected = false,
                            onClick = onAddPage
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        ) {
            if (activePanel == ReviewPanel.CROP && currentPage != null) {
                InteractiveCropOverlay(
                    page = currentPage,
                    onApplyCrop = { newCorners ->
                        scope.launch(Dispatchers.IO) {
                            sessionManager.updatePage(currentPage.id, cropCorners = newCorners)
                        }
                        activePanel = ReviewPanel.NONE
                    }
                )
            } else if (pages.isNotEmpty()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { index ->
                    val page = pages[index]
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = rememberAsyncImagePainter(File(page.processedPath)),
                            contentDescription = "Scanned page ${index + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp))
                        )
                    }
                }
            }
        }
    }

    if (showExportSheet) {
        val defaultFmt = runCatching { ExportFormat.valueOf(settings.defaultScanFormat) }
            .getOrDefault(ExportFormat.PDF)
        val defaultPageSz = runCatching { PageSizeOption.valueOf(settings.defaultPageSize) }
            .getOrDefault(PageSizeOption.A4)

        ExportBottomSheet(
            suggestedName = exportEngine.suggestedFileName("Scan"),
            defaultFormat = defaultFmt,
            defaultQuality = settings.defaultQuality,
            defaultPageSize = defaultPageSz,
            hasOcrText = true,
            isExporting = isExporting,
            onDismiss = { showExportSheet = false },
            onExport = { fileName, format, quality, pageSize, targetKb, shareAfter ->
                isExporting = true
                scope.launch {
                    val bitmaps = withContext(Dispatchers.IO) { sessionManager.loadProcessedBitmaps() }
                    val ocrText = buildString {
                        bitmaps.forEachIndexed { idx, bmp ->
                            val text = runCatching { ocrService.recognize(bmp, OcrLanguage.AUTO).fullText }.getOrDefault("")
                            if (text.isNotBlank()) {
                                if (idx > 0) append("\n\n")
                                append(text)
                            }
                        }
                    }
                    val res = exportEngine.exportPages(
                        fileName = fileName,
                        pages = bitmaps,
                        format = format,
                        quality = quality,
                        pageSizeOption = pageSize,
                        targetSizeKb = targetKb,
                        ocrText = ocrText
                    )
                    isExporting = false
                    res.onSuccess { exported ->
                        showExportSheet = false
                        sessionManager.clearSession()
                        if (shareAfter) {
                            FileUtils.shareFile(context, exported.internalFile, format.mimeType)
                        }
                        onExportComplete(exported.documentId)
                    }
                }
            }
        )
    }
}

@Composable
private fun ReviewToolButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun FilterStrip(
    page: ScannedPageItem,
    onSelectFilter: (ScanFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScanFilter.entries.forEach { filter ->
            val selected = page.filter == filter
            Surface(
                onClick = { onSelectFilter(filter) },
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(16.dp),
                border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
            ) {
                Text(
                    text = filter.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun ReorderBar(
    currentIndex: Int,
    total: Int,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onMoveLeft, enabled = currentIndex > 0) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Move page left")
        }
        Text(
            text = "Move Page ${currentIndex + 1} of $total",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        IconButton(onClick = onMoveRight, enabled = currentIndex < total - 1) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Move page right")
        }
    }
}

@Composable
private fun InteractiveCropOverlay(
    page: ScannedPageItem,
    onApplyCrop: (List<PointF>) -> Unit
) {
    var corners by remember(page.id) { mutableStateOf(page.cropCorners) }
    var activeHandleIndex by remember { mutableIntStateOf(-1) }
    val origBitmap = remember(page.originalPath) {
        FileUtils.decodeSampledBitmapFromFile(File(page.originalPath), 1200)
    }

    Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()

            if (origBitmap != null) {
                Image(
                    bitmap = origBitmap.asImageBitmap(),
                    contentDescription = "Original page for cropping",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
            }

            val accent = MaterialTheme.colorScheme.secondary
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(w, h) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val nx = start.x / w
                                val ny = start.y / h
                                activeHandleIndex = corners.indices.minByOrNull { idx ->
                                    hypot(corners[idx].x - nx, corners[idx].y - ny)
                                } ?: -1
                            },
                            onDragEnd = { activeHandleIndex = -1 },
                            onDragCancel = { activeHandleIndex = -1 },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val idx = activeHandleIndex
                                if (idx in corners.indices) {
                                    val updated = corners.toMutableList()
                                    val cur = updated[idx]
                                    updated[idx] = PointF(
                                        (cur.x + dragAmount.x / w).coerceIn(0.02f, 0.98f),
                                        (cur.y + dragAmount.y / h).coerceIn(0.02f, 0.98f)
                                    )
                                    corners = updated
                                }
                            }
                        )
                    }
            ) {
                val pts = corners.map { Offset(it.x * size.width, it.y * size.height) }
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    lineTo(pts[1].x, pts[1].y)
                    lineTo(pts[2].x, pts[2].y)
                    lineTo(pts[3].x, pts[3].y)
                    close()
                }
                drawPath(path, accent.copy(alpha = 0.16f))
                drawPath(path, accent, style = Stroke(width = 5f))
                pts.forEachIndexed { idx, pt ->
                    drawCircle(Color.White, radius = if (idx == activeHandleIndex) 24f else 18f, center = pt)
                    drawCircle(accent, radius = if (idx == activeHandleIndex) 16f else 12f, center = pt)
                }

                // Magnifier loupe while dragging a corner handle
                if (activeHandleIndex in corners.indices && origBitmap != null) {
                    val corner = corners[activeHandleIndex]
                    val srcX = (corner.x * origBitmap.width).roundToInt()
                    val srcY = (corner.y * origBitmap.height).roundToInt()
                    val sampleR = (origBitmap.width * 0.09f).roundToInt().coerceAtLeast(24)
                    val sx = (srcX - sampleR).coerceIn(0, origBitmap.width - 1)
                    val sy = (srcY - sampleR).coerceIn(0, origBitmap.height - 1)
                    val sw = (sampleR * 2).coerceAtMost(origBitmap.width - sx)
                    val sh = (sampleR * 2).coerceAtMost(origBitmap.height - sy)
                    val loupeSize = 180
                    drawImage(
                        image = origBitmap.asImageBitmap(),
                        srcOffset = IntOffset(sx, sy),
                        srcSize = IntSize(sw, sh),
                        dstOffset = IntOffset(24, 24),
                        dstSize = IntSize(loupeSize, loupeSize)
                    )
                    drawRect(
                        color = accent,
                        topLeft = Offset(24f, 24f),
                        size = androidx.compose.ui.geometry.Size(loupeSize.toFloat(), loupeSize.toFloat()),
                        style = Stroke(width = 5f)
                    )
                    drawCircle(
                        color = accent,
                        radius = 8f,
                        center = Offset(24f + loupeSize / 2f, 24f + loupeSize / 2f)
                    )
                }
            }
        }

        Button(
            onClick = { onApplyCrop(corners) },
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Apply Crop")
        }
    }
}
