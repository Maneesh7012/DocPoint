package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview as CameraXPreview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.rememberAsyncImagePainter
import com.example.domain.ImageProcessor
import com.example.domain.MlKitOcrService
import com.example.domain.OcrBlock
import com.example.domain.OcrLanguage
import com.example.domain.ScanSessionManager
import com.example.domain.ScannedPageItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs

enum class ScannerMode(val label: String) {
    DOCUMENT("Document"),
    ID_CARD("ID Card"),
    BOOK("Book"),
    RECEIPT("Receipt"),
    IMAGE_TO_TEXT("Image to Text")
}

@Composable
fun ScannerScreen(
    initialModeName: String,
    defaultAutoCapture: Boolean,
    sessionManager: ScanSessionManager,
    ocrService: MlKitOcrService,
    pages: List<ScannedPageItem>,
    onClose: () -> Unit,
    onOpenReview: () -> Unit,
    onLiveOcrBlockTapped: (String) -> Unit,
    onReceiptCaptured: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var selectedMode by remember {
        mutableStateOf(
            ScannerMode.entries.firstOrNull { it.name == initialModeName } ?: ScannerMode.DOCUMENT
        )
    }
    var flashOn by remember { mutableStateOf(false) }
    var autoCapture by remember { mutableStateOf(defaultAutoCapture) }
    var isCapturing by remember { mutableStateOf(false) }
    var idFrontBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var detectedQuad by remember {
        mutableStateOf(
            listOf(
                PointF(0.10f, 0.14f),
                PointF(0.90f, 0.14f),
                PointF(0.90f, 0.86f),
                PointF(0.10f, 0.86f)
            )
        )
    }
    var liveOcrBlocks by remember { mutableStateOf<List<OcrBlock>>(emptyList()) }
    var liveFrameSize by remember { mutableStateOf(1080 to 1920) }
    var steadyFrameCount by remember { mutableStateOf(0) }
    var lastAutoCaptureMs by remember { mutableLongStateOf(0L) }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    LaunchedEffect(flashOn, boundCamera) {
        boundCamera?.cameraControl?.enableTorch(flashOn)
    }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                ImageProcessor.decodeWithExifOrientation(
                    inputStreamProvider = { context.contentResolver.openInputStream(uri) },
                    maxDimension = 2000
                )
            } ?: return@launch

            when (selectedMode) {
                ScannerMode.ID_CARD -> {
                    if (idFrontBitmap == null) {
                        idFrontBitmap = bmp
                    } else {
                        val combined = withContext(Dispatchers.IO) {
                            ImageProcessor.composeIdCardOnA4(idFrontBitmap!!, bmp)
                        }
                        idFrontBitmap = null
                        withContext(Dispatchers.IO) { sessionManager.addPrecomposedPage(combined) }
                        onOpenReview()
                    }
                }
                ScannerMode.RECEIPT -> onReceiptCaptured(bmp)
                ScannerMode.IMAGE_TO_TEXT -> {
                    val res = runCatching { ocrService.recognize(bmp, OcrLanguage.AUTO) }.getOrNull()
                    if (res != null && res.fullText.isNotBlank()) {
                        onLiveOcrBlockTapped(res.fullText)
                    } else {
                        withContext(Dispatchers.IO) { sessionManager.addCapturedBitmap(bmp) }
                        onOpenReview()
                    }
                }
                else -> {
                    withContext(Dispatchers.IO) { sessionManager.addCapturedBitmap(bmp) }
                    onOpenReview()
                }
            }
        }
    }

    fun triggerCapture() {
        if (isCapturing) return
        isCapturing = true
        imageCapture.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    scope.launch {
                        val bmp = withContext(Dispatchers.IO) {
                            imageProxyToBitmap(image)
                        }
                        image.close()
                        if (bmp != null) {
                            when (selectedMode) {
                                ScannerMode.ID_CARD -> {
                                    if (idFrontBitmap == null) {
                                        idFrontBitmap = bmp
                                    } else {
                                        val combined = withContext(Dispatchers.IO) {
                                            ImageProcessor.composeIdCardOnA4(idFrontBitmap!!, bmp)
                                        }
                                        idFrontBitmap = null
                                        withContext(Dispatchers.IO) { sessionManager.addPrecomposedPage(combined) }
                                        onOpenReview()
                                    }
                                }
                                ScannerMode.RECEIPT -> onReceiptCaptured(bmp)
                                ScannerMode.IMAGE_TO_TEXT -> {
                                    val ocr = runCatching { ocrService.recognize(bmp, OcrLanguage.AUTO) }.getOrNull()
                                    onLiveOcrBlockTapped(ocr?.fullText.orEmpty())
                                }
                                else -> {
                                    withContext(Dispatchers.IO) { sessionManager.addCapturedBitmap(bmp) }
                                }
                            }
                        }
                        isCapturing = false
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    isCapturing = false
                }
            }
        )
    }

    val shutterScale by animateFloatAsState(
        targetValue = if (isCapturing) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.5f),
        label = "shutterPulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (hasCameraPermission && cameraError == null) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        runCatching {
                            val provider = providerFuture.get()
                            val preview = CameraXPreview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                            var lastAnalyze = 0L
                            analysis.setAnalyzer(analysisExecutor) { proxy ->
                                val now = System.currentTimeMillis()
                                if (now - lastAnalyze < 350L) {
                                    proxy.close()
                                    return@setAnalyzer
                                }
                                lastAnalyze = now
                                val bmp = imageProxyToSmallBitmap(proxy)
                                proxy.close()
                                if (bmp != null) {
                                    if (selectedMode == ScannerMode.IMAGE_TO_TEXT) {
                                        scope.launch {
                                            val res = runCatching { ocrService.recognize(bmp, OcrLanguage.AUTO) }.getOrNull()
                                            liveFrameSize = bmp.width to bmp.height
                                            liveOcrBlocks = res?.blocks.orEmpty()
                                        }
                                    } else {
                                        val nextQuad = ImageProcessor.detectDocumentQuad(bmp)
                                        val delta = nextQuad.zip(detectedQuad).sumOf { (a, b) ->
                                            abs(a.x - b.x).toDouble() + abs(a.y - b.y).toDouble()
                                        }
                                        detectedQuad = nextQuad
                                        if (autoCapture && delta < 0.08) {
                                            steadyFrameCount += 1
                                            if (steadyFrameCount >= 4 && now - lastAutoCaptureMs > 3000L) {
                                                steadyFrameCount = 0
                                                lastAutoCaptureMs = now
                                                scope.launch(Dispatchers.Main) { triggerCapture() }
                                            }
                                        } else {
                                            steadyFrameCount = 0
                                        }
                                    }
                                }
                            }
                            provider.unbindAll()
                            boundCamera = provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageCapture,
                                analysis
                            )
                        }.onFailure {
                            cameraError = it.localizedMessage ?: "Camera unavailable"
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            // Animated edge-detection polygon overlay
            if (selectedMode != ScannerMode.IMAGE_TO_TEXT) {
                val tlX by animateFloatAsState(detectedQuad[0].x, spring(), label = "tlX")
                val tlY by animateFloatAsState(detectedQuad[0].y, spring(), label = "tlY")
                val trX by animateFloatAsState(detectedQuad[1].x, spring(), label = "trX")
                val trY by animateFloatAsState(detectedQuad[1].y, spring(), label = "trY")
                val brX by animateFloatAsState(detectedQuad[2].x, spring(), label = "brX")
                val brY by animateFloatAsState(detectedQuad[2].y, spring(), label = "brY")
                val blX by animateFloatAsState(detectedQuad[3].x, spring(), label = "blX")
                val blY by animateFloatAsState(detectedQuad[3].y, spring(), label = "blY")

                val overlayColor = MaterialTheme.colorScheme.secondary
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val path = Path().apply {
                        moveTo(tlX * size.width, tlY * size.height)
                        lineTo(trX * size.width, trY * size.height)
                        lineTo(brX * size.width, brY * size.height)
                        lineTo(blX * size.width, blY * size.height)
                        close()
                    }
                    drawPath(path, color = overlayColor.copy(alpha = 0.12f))
                    drawPath(
                        path = path,
                        color = overlayColor,
                        style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    listOf(
                        Offset(tlX * size.width, tlY * size.height),
                        Offset(trX * size.width, trY * size.height),
                        Offset(brX * size.width, brY * size.height),
                        Offset(blX * size.width, blY * size.height)
                    ).forEach { corner ->
                        drawCircle(color = Color.White, radius = 12f, center = corner)
                        drawCircle(color = overlayColor, radius = 8f, center = corner)
                    }
                }
            } else {
                // Live OCR text block chips overlaid on camera preview
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    liveOcrBlocks.take(4).forEach { block ->
                        Surface(
                            onClick = { onLiveOcrBlockTapped(block.text) },
                            color = Color.Black.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
                        ) {
                            Text(
                                text = block.text,
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // Permission denied or headless fallback
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = cameraError ?: "Camera permission lets you scan documents live",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "You can still import photos directly from your gallery below.",
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                if (!hasCameraPermission) {
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        shape = CircleShape
                    ) { Text("Grant camera access") }
                }
            }
        }

        // Top controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("scanner_close_button")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close scanner", tint = Color.White)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = { autoCapture = !autoCapture },
                    color = if (autoCapture) MaterialTheme.colorScheme.secondary else Color.Black.copy(alpha = 0.55f),
                    shape = CircleShape
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (autoCapture) "Auto ON" else "Auto OFF",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                IconButton(
                    onClick = { flashOn = !flashOn },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = if (flashOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        contentDescription = "Toggle flash",
                        tint = Color.White
                    )
                }
            }
        }

        if (selectedMode == ScannerMode.ID_CARD) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 64.dp)
            ) {
                Text(
                    text = if (idFrontBitmap == null) "Step 1/2: Capture ID Front" else "Step 2/2: Capture ID Back",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }

        // Bottom mode switcher + shutter bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.65f))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScannerMode.entries.forEach { mode ->
                    val selected = mode == selectedMode
                    Surface(
                        onClick = { selectedMode = mode },
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.14f),
                        shape = CircleShape
                    ) {
                        Text(
                            text = mode.label,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .testTag("scanner_gallery_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = "Import from gallery",
                        tint = Color.White
                    )
                }

                // Shutter button
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .scale(shutterScale)
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(enabled = hasCameraPermission) { triggerCapture() }
                        .testTag("scanner_shutter_button")
                ) {}

                // Last scan thumbnail with page-count badge
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .clickable(enabled = pages.isNotEmpty()) { onOpenReview() }
                        .testTag("scanner_review_badge"),
                    contentAlignment = Alignment.Center
                ) {
                    if (pages.isNotEmpty()) {
                        Image(
                            painter = rememberAsyncImagePainter(File(pages.last().processedPath)),
                            contentDescription = "Review ${pages.size} scanned pages",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.secondary,
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                        ) {
                            Text(
                                text = "${pages.size}",
                                color = MaterialTheme.colorScheme.onSecondary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "0",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

private fun imageProxyToBitmap(proxy: ImageProxy): Bitmap? {
    val buffer = proxy.planes[0].buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val rot = proxy.imageInfo.rotationDegrees.toFloat()
    return ImageProcessor.rotateBitmap(raw, rot)
}

private fun imageProxyToSmallBitmap(proxy: ImageProxy): Bitmap? {
    if (proxy.format != ImageFormat.YUV_420_888 || proxy.planes.size < 3) return null
    val yBuffer = proxy.planes[0].buffer
    val uBuffer = proxy.planes[1].buffer
    val vBuffer = proxy.planes[2].buffer
    val ySize = yBuffer.remaining()
    val uSize = uBuffer.remaining()
    val vSize = vBuffer.remaining()
    val nv21 = ByteArray(ySize + uSize + vSize)
    yBuffer.get(nv21, 0, ySize)
    vBuffer.get(nv21, ySize, vSize)
    uBuffer.get(nv21, ySize + vSize, uSize)
    val yuvImage = YuvImage(nv21, ImageFormat.NV21, proxy.width, proxy.height, null)
    val out = ByteArrayOutputStream()
    yuvImage.compressToJpeg(Rect(0, 0, proxy.width, proxy.height), 55, out)
    val jpegBytes = out.toByteArray()
    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
    val bmp = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, opts) ?: return null
    return ImageProcessor.rotateBitmap(bmp, proxy.imageInfo.rotationDegrees.toFloat())
}
