package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DocumentEntity
import com.example.data.model.ImageSpec
import com.example.data.repository.DocumentRepository
import com.example.data.repository.ExamPreset
import com.example.data.repository.ExamPresetRepository
import com.example.domain.ExamAssetKind
import com.example.domain.ExamProcessedResult
import com.example.domain.ExamResizerEngine
import com.example.domain.ExportEngine
import com.example.domain.FileUtils
import com.example.domain.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class ExamStep {
    CHOOSE_EXAM, CONFIGURE_AND_PICK, ADJUST, RESULT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamResizerScreen(
    initialPresetId: String?,
    presetRepository: ExamPresetRepository,
    documentRepository: DocumentRepository,
    exportEngine: ExportEngine,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val presetEntities by presetRepository.observePresets().collectAsStateWithLifecycle(initialValue = emptyList())
    val presets = remember(presetEntities) { presetEntities.map { presetRepository.toDomain(it) } }
    val recentExamFiles by documentRepository.observeExamFiles().collectAsStateWithLifecycle(initialValue = emptyList())

    var step by remember { mutableStateOf(ExamStep.CHOOSE_EXAM) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf<ExamPreset?>(null) }
    var selectedKind by remember { mutableStateOf(ExamAssetKind.PHOTO) }
    var resizeBothQueue by remember { mutableStateOf(false) }

    var pickedPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pickedSigBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Adjust controls
    var cropZoom by remember { mutableFloatStateOf(1f) }
    var cropOffsetX by remember { mutableFloatStateOf(0f) }
    var cropOffsetY by remember { mutableFloatStateOf(0f) }
    var whitenBg by remember { mutableStateOf(false) }
    var cleanSignatureInk by remember { mutableStateOf(true) }
    var tripleSignature by remember { mutableStateOf(false) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var stripName by remember { mutableStateOf("") }
    var stripDate by remember {
        mutableStateOf(SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date()))
    }

    var processedResult by remember { mutableStateOf<ExamProcessedResult?>(null) }
    var savedStatusMessage by remember { mutableStateOf<String?>(null) }
    var showEditOrCreatePresetDialog by remember { mutableStateOf<ExamPreset?>(null) }
    var isCreatingCustom by remember { mutableStateOf(false) }

    // Camera capture temp URI
    var pendingCameraTarget by remember { mutableStateOf("MAIN") }
    var cameraTempFile by remember { mutableStateOf<File?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val f = cameraTempFile
        if (success && f != null && f.exists()) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { FileUtils.decodeSampledBitmapFromFile(f, 1800) }
                if (bmp != null) {
                    if (pendingCameraTarget == "COMBINED_SIG") {
                        pickedSigBitmap = bmp
                    } else {
                        pickedPhotoBitmap = bmp
                        if (selectedKind != ExamAssetKind.COMBINED) {
                            cropZoom = 1f; cropOffsetX = 0f; cropOffsetY = 0f
                            step = ExamStep.ADJUST
                        }
                    }
                }
            }
        }
    }

    var galleryTarget by remember { mutableStateOf("MAIN") }
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                ImageProcessor.decodeWithExifOrientation(
                    inputStreamProvider = { context.contentResolver.openInputStream(uri) },
                    maxDimension = 1800
                )
            }
            if (bmp != null) {
                if (galleryTarget == "COMBINED_SIG") {
                    pickedSigBitmap = bmp
                } else {
                    pickedPhotoBitmap = bmp
                    if (selectedKind != ExamAssetKind.COMBINED) {
                        cropZoom = 1f; cropOffsetX = 0f; cropOffsetY = 0f
                        step = ExamStep.ADJUST
                    }
                }
            }
        }
    }

    fun launchCamera(target: String) {
        pendingCameraTarget = target
        val tmp = File(context.cacheDir, "exam_cam_${System.currentTimeMillis()}.jpg")
        cameraTempFile = tmp
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tmp)
        cameraLauncher.launch(uri)
    }

    val activeSpec: ImageSpec? = when (selectedKind) {
        ExamAssetKind.PHOTO -> selectedPreset?.photoSpec ?: selectedPreset?.signatureSpec
        ExamAssetKind.SIGNATURE -> selectedPreset?.signatureSpec ?: selectedPreset?.photoSpec
        ExamAssetKind.COMBINED -> selectedPreset?.combinedSpec ?: selectedPreset?.photoSpec
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = {
                        when (step) {
                            ExamStep.CHOOSE_EXAM -> onBack()
                            ExamStep.CONFIGURE_AND_PICK -> step = ExamStep.CHOOSE_EXAM
                            ExamStep.ADJUST -> step = ExamStep.CONFIGURE_AND_PICK
                            ExamStep.RESULT -> step = ExamStep.ADJUST
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = when (step) {
                            ExamStep.CHOOSE_EXAM -> "Exam Photo & Signature"
                            ExamStep.CONFIGURE_AND_PICK -> selectedPreset?.name ?: "Select Type"
                            ExamStep.ADJUST -> "Adjust ${selectedKind.label}"
                            ExamStep.RESULT -> "Verification Result"
                        },
                        maxLines = 1
                    )
                },
                actions = {
                    if (step == ExamStep.CHOOSE_EXAM) {
                        IconButton(
                            onClick = {
                                isCreatingCustom = true
                                showEditOrCreatePresetDialog = ExamPreset(
                                    id = 0L,
                                    examId = "custom_${System.currentTimeMillis()}",
                                    name = "Custom Exam",
                                    shortCode = "CUSTOM",
                                    photoSpec = ImageSpec(200, 240, 20, 50),
                                    signatureSpec = ImageSpec(140, 60, 10, 20),
                                    combinedSpec = null,
                                    rules = listOf("Custom user specification"),
                                    needsTextStrip = false,
                                    supportsTripleSignature = false,
                                    liveCaptureNote = null,
                                    isCustom = true,
                                    lastUpdated = "2026-12"
                                )
                            },
                            modifier = Modifier.testTag("exam_create_custom_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Create custom preset")
                        }
                    } else if (step == ExamStep.CONFIGURE_AND_PICK && selectedPreset != null) {
                        IconButton(onClick = {
                            isCreatingCustom = false
                            showEditOrCreatePresetDialog = selectedPreset
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit preset")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        when (step) {
            ExamStep.CHOOSE_EXAM -> {
                val filtered = presets.filter {
                    searchQuery.isBlank() ||
                        it.name.contains(searchQuery, ignoreCase = true) ||
                        it.shortCode.contains(searchQuery, ignoreCase = true)
                }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search Kerala PSC, SSC, UPSC, IBPS, RRB…") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("exam_search_input")
                        )
                    }

                    item {
                        DisclaimerBanner(
                            text = "Exam specifications can change with each notification. Check the official notification before uploading."
                        )
                    }

                    items(filtered, key = { it.examId }) { preset ->
                        Card(
                            onClick = {
                                selectedPreset = preset
                                selectedKind = when {
                                    preset.combinedSpec != null -> ExamAssetKind.COMBINED
                                    preset.photoSpec != null -> ExamAssetKind.PHOTO
                                    else -> ExamAssetKind.SIGNATURE
                                }
                                resizeBothQueue = false
                                tripleSignature = preset.supportsTripleSignature
                                step = ExamStep.CONFIGURE_AND_PICK
                            },
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("exam_preset_${preset.examId}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = preset.shortCode.take(4),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val summary = buildString {
                                        preset.photoSpec?.let { append("Photo ${it.widthPx}×${it.heightPx}px (${it.minKb}-${it.maxKb} KB)") }
                                        preset.signatureSpec?.let {
                                            if (isNotEmpty()) append(" · ")
                                            append("Sig ${it.widthPx}×${it.heightPx}px (${it.minKb}-${it.maxKb} KB)")
                                        }
                                        preset.combinedSpec?.let {
                                            if (isNotEmpty()) append(" · ")
                                            append("Combined ${it.widthPx}×${it.heightPx}px (max ${it.maxKb} KB)")
                                        }
                                    }
                                    Text(
                                        text = summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (recentExamFiles.isNotEmpty()) {
                        item {
                            Text(
                                text = "Recent exam files",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                        items(recentExamFiles, key = { it.id }) { doc ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(doc.name, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${FileUtils.formatFileSize(doc.sizeBytes)} · ${FileUtils.formatDate(doc.modifiedAt)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = {
                                        FileUtils.shareFile(context, File(doc.filePath), doc.mimeType)
                                    }) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share exam file")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ExamStep.CONFIGURE_AND_PICK -> {
                val preset = selectedPreset ?: return@Scaffold
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DisclaimerBanner(
                        text = "Exam specifications can change with each notification. Check the official notification before uploading."
                    )

                    preset.liveCaptureNote?.let { note ->
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                                Text(
                                    text = "This portal may require a live photo taken on its own page. Use this tool only for fields that accept uploads. ($note)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    // Segmented control for Photo / Signature / Combined
                    val availableKinds = buildList {
                        if (preset.photoSpec != null) add(ExamAssetKind.PHOTO)
                        if (preset.signatureSpec != null) add(ExamAssetKind.SIGNATURE)
                        if (preset.combinedSpec != null) add(ExamAssetKind.COMBINED)
                    }
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        availableKinds.forEachIndexed { idx, kind ->
                            SegmentedButton(
                                selected = selectedKind == kind,
                                onClick = { selectedKind = kind },
                                shape = SegmentedButtonDefaults.itemShape(idx, availableKinds.size)
                            ) {
                                Text(kind.label)
                            }
                        }
                    }

                    activeSpec?.let { spec ->
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Target Specification", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Dimensions: ${spec.widthPx} × ${spec.heightPx} px", style = MaterialTheme.typography.bodyMedium)
                                if (spec.widthCm != null && spec.heightCm != null) {
                                    Text("Physical size: ${spec.widthCm} × ${spec.heightCm} cm (300 DPI)", style = MaterialTheme.typography.bodySmall)
                                }
                                Text("Allowed file size: ${spec.minKb} – ${spec.maxKb} KB (JPEG)", style = MaterialTheme.typography.bodyMedium)
                                preset.rules.forEach { rule ->
                                    Text("• $rule", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    if (preset.photoSpec != null && preset.signatureSpec != null && selectedKind != ExamAssetKind.COMBINED) {
                        OutlinedButton(
                            onClick = {
                                resizeBothQueue = true
                                selectedKind = ExamAssetKind.PHOTO
                                galleryTarget = "MAIN"
                                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Resize both photo and signature")
                        }
                    }

                    if (selectedKind == ExamAssetKind.COMBINED) {
                        Text("1. Pick Photo", style = MaterialTheme.typography.titleSmall)
                        PickSourceRow(
                            onCamera = { launchCamera("MAIN") },
                            onGallery = {
                                galleryTarget = "MAIN"
                                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        )
                        Text("2. Pick Signature (white paper auto-cleaned)", style = MaterialTheme.typography.titleSmall)
                        PickSourceRow(
                            onCamera = { launchCamera("COMBINED_SIG") },
                            onGallery = {
                                galleryTarget = "COMBINED_SIG"
                                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        )
                        Button(
                            onClick = {
                                val p = pickedPhotoBitmap
                                val s = pickedSigBitmap
                                val spec = activeSpec
                                if (p != null && s != null && spec != null) {
                                    scope.launch {
                                        val out = File(context.cacheDir, "${preset.shortCode}_Combined_${spec.widthPx}x${spec.heightPx}.jpg")
                                        processedResult = withContext(Dispatchers.IO) {
                                            ExamResizerEngine.processCombinedPhotoAndSignature(p, s, spec, out)
                                        }
                                        savedStatusMessage = null
                                        step = ExamStep.RESULT
                                    }
                                }
                            },
                            enabled = pickedPhotoBitmap != null && pickedSigBitmap != null,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Text("Generate Combined Image")
                        }
                    } else {
                        Text(
                            text = if (selectedKind == ExamAssetKind.SIGNATURE) {
                                "Pick or photograph signature on white paper"
                            } else {
                                "Pick or capture photo"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                        PickSourceRow(
                            onCamera = { launchCamera("MAIN") },
                            onGallery = {
                                galleryTarget = "MAIN"
                                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        )
                    }
                }
            }

            ExamStep.ADJUST -> {
                val bmp = pickedPhotoBitmap ?: return@Scaffold
                val spec = activeSpec ?: return@Scaffold
                val preset = selectedPreset ?: return@Scaffold
                val aspectRatio = (spec.widthPx.toFloat() / spec.heightPx.coerceAtLeast(1)).coerceIn(0.4f, 3.2f)
                val hasStrip = preset.needsTextStrip && selectedKind == ExamAssetKind.PHOTO &&
                    (stripName.isNotBlank() || stripDate.isNotBlank())
                val stripH = if (hasStrip) ExamResizerEngine.textStripHeightPx(spec.heightPx) else 0
                val photoAreaH = (spec.heightPx - stripH).coerceAtLeast(20)
                val stripFraction = stripH.toFloat() / spec.heightPx.coerceAtLeast(1)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Aspect-locked crop preview with live text strip (when enabled) and 75% face / 80% sig guide
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspectRatio)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White)
                            .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f - stripFraction)
                                .pointerInput(Unit) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        cropOffsetX = (cropOffsetX - drag.x / 600f).coerceIn(-0.45f, 0.45f)
                                        cropOffsetY = (cropOffsetY - drag.y / 600f).coerceIn(-0.45f, 0.45f)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val previewCrop = remember(bmp, photoAreaH, cropZoom, cropOffsetX, cropOffsetY, whitenBg, cleanSignatureInk, selectedKind) {
                                val cropped = cropBitmapWithZoomAndOffset(bmp, spec.widthPx, photoAreaH, cropZoom, cropOffsetX, cropOffsetY)
                                when {
                                    selectedKind == ExamAssetKind.SIGNATURE && cleanSignatureInk ->
                                        ImageProcessor.cleanSignatureOnWhitePaper(cropped)
                                    selectedKind == ExamAssetKind.PHOTO && whitenBg ->
                                        ImageProcessor.whitenPhotoBackground(cropped)
                                    else -> cropped
                                }
                            }
                            Image(
                                bitmap = previewCrop.asImageBitmap(),
                                contentDescription = "Adjust preview",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Overlay guide (75% face frame for Photo / 80% box for Signature)
                            val guideColor = MaterialTheme.colorScheme.secondary
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                if (selectedKind == ExamAssetKind.PHOTO) {
                                    val ovalW = size.width * 0.64f
                                    val ovalH = size.height * 0.72f
                                    drawOval(
                                        color = guideColor.copy(alpha = 0.7f),
                                        topLeft = Offset((size.width - ovalW) / 2f, size.height * 0.08f),
                                        size = Size(ovalW, ovalH),
                                        style = Stroke(width = 4f)
                                    )
                                } else {
                                    val boxW = size.width * 0.80f
                                    val boxH = size.height * 0.80f
                                    drawRect(
                                        color = guideColor.copy(alpha = 0.7f),
                                        topLeft = Offset((size.width - boxW) / 2f, (size.height - boxH) / 2f),
                                        size = Size(boxW, boxH),
                                        style = Stroke(width = 4f)
                                    )
                                }
                            }
                        }

                        if (hasStrip) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(stripFraction)
                                    .background(Color.White)
                                    .border(0.5.dp, Color.Black),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                if (stripName.isNotBlank()) {
                                    Text(
                                        text = stripName.trim().uppercase(),
                                        color = Color.Black,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1
                                    )
                                }
                                if (stripDate.isNotBlank()) {
                                    Text(
                                        text = stripDate.trim(),
                                        color = Color.Black,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = if (selectedKind == ExamAssetKind.PHOTO) "Drag to position face inside the 75% guide"
                        else "Drag & zoom so signature fills ~80% of the guide",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text("Zoom (${String.format(Locale.US, "%.1fx", cropZoom)})", style = MaterialTheme.typography.labelLarge)
                    Slider(value = cropZoom, onValueChange = { cropZoom = it }, valueRange = 1f..3f)

                    if (selectedKind == ExamAssetKind.SIGNATURE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Clean ink on pure white paper", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = cleanSignatureInk, onCheckedChange = { cleanSignatureInk = it })
                        }
                        if (preset.supportsTripleSignature) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Stack 3× vertically (UPSC rule)", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = tripleSignature, onCheckedChange = { tripleSignature = it })
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Whiten background", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = whitenBg, onCheckedChange = { whitenBg = it })
                        }
                        Text("Brightness", style = MaterialTheme.typography.labelMedium)
                        Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -35f..35f)
                        Text("Contrast", style = MaterialTheme.typography.labelMedium)
                        Slider(value = contrast, onValueChange = { contrast = it }, valueRange = 0.7f..1.4f)

                        if (preset.needsTextStrip) {
                            OutlinedTextField(
                                value = stripName,
                                onValueChange = { stripName = it },
                                label = { Text("Name on photo strip") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = stripDate,
                                onValueChange = { stripDate = it },
                                label = { Text("Date on photo strip (DD-MM-YYYY)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                val cropped = withContext(Dispatchers.IO) {
                                    cropBitmapWithZoomAndOffset(bmp, spec.widthPx, photoAreaH, cropZoom, cropOffsetX, cropOffsetY)
                                }
                                val outName = "${preset.shortCode}_${selectedKind.label}_${spec.widthPx}x${spec.heightPx}.jpg"
                                val outFile = File(context.cacheDir, outName)
                                processedResult = withContext(Dispatchers.IO) {
                                    ExamResizerEngine.processExamImage(
                                        source = cropped,
                                        spec = spec,
                                        outputFile = outFile,
                                        isSignature = selectedKind == ExamAssetKind.SIGNATURE,
                                        cleanSignatureInk = cleanSignatureInk,
                                        whitenPhotoBackground = whitenBg,
                                        brightness = brightness,
                                        contrast = contrast,
                                        nameStripText = if (preset.needsTextStrip) stripName else null,
                                        dateStripText = if (preset.needsTextStrip) stripDate else null,
                                        tripleVerticalSignature = tripleSignature && preset.supportsTripleSignature
                                    )
                                }
                                savedStatusMessage = null
                                step = ExamStep.RESULT
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("exam_process_button")
                    ) {
                        Text("Process & Verify Size")
                    }
                }
            }

            ExamStep.RESULT -> {
                val res = processedResult ?: return@Scaffold
                val preset = selectedPreset ?: return@Scaffold
                val previewBmp = remember(res.outputFile.absolutePath) {
                    FileUtils.decodeSampledBitmapFromFile(res.outputFile, 1000)
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (previewBmp != null) {
                        Image(
                            bitmap = previewBmp.asImageBitmap(),
                            contentDescription = "Processed exam image",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                        )
                    }

                    Text(
                        text = "${res.widthPx} × ${res.heightPx} px · ${String.format(Locale.US, "%.1f", res.sizeKb)} KB (Quality ${res.qualityUsed}%)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    res.warningMessage?.let { warn ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = warn,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    res.checks.forEach { check ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (check.passed) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (check.passed) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                                    contentDescription = null,
                                    tint = if (check.passed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                                )
                                Column {
                                    Text(check.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(check.detail, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    savedStatusMessage?.let { msg ->
                        Text(
                            text = msg,
                            color = MaterialTheme.colorScheme.secondary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { step = ExamStep.ADJUST },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) { Text("Re-adjust") }

                        Button(
                            onClick = {
                                scope.launch {
                                    val dest = File(exportEngine.getLibraryDir(), res.outputFile.name)
                                    withContext(Dispatchers.IO) { res.outputFile.copyTo(dest, overwrite = true) }
                                    val uri = withContext(Dispatchers.IO) {
                                        exportEngine.saveToMediaStore(
                                            sourceFile = dest,
                                            displayName = res.outputFile.name,
                                            mimeType = "image/jpeg",
                                            isImage = true,
                                            relativeSubdir = "DocPoint/Exam"
                                        )
                                    }
                                    exportEngine.importExistingFileToLibrary(
                                        sourceFile = dest,
                                        displayName = res.outputFile.name,
                                        type = "IMAGE",
                                        mimeType = "image/jpeg",
                                        thumbnailBitmap = previewBmp,
                                        isExamFile = true,
                                        mediaUri = uri
                                    )
                                    savedStatusMessage = "Saved to Pictures/DocPoint/Exam"
                                }
                            },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).height(50.dp).testTag("exam_save_button")
                        ) { Text("Save") }

                        OutlinedButton(
                            onClick = { FileUtils.shareFile(context, res.outputFile, "image/jpeg") },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) { Text("Share") }
                    }

                    if (resizeBothQueue && selectedKind == ExamAssetKind.PHOTO && preset.signatureSpec != null) {
                        Button(
                            onClick = {
                                resizeBothQueue = false
                                selectedKind = ExamAssetKind.SIGNATURE
                                step = ExamStep.CONFIGURE_AND_PICK
                            },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Text("Next: Resize Signature for ${preset.shortCode}")
                        }
                    }
                }
            }
        }
    }

    showEditOrCreatePresetDialog?.let { target ->
        PresetEditorDialog(
            preset = target,
            isNew = isCreatingCustom,
            onDismiss = { showEditOrCreatePresetDialog = null },
            onSave = { updated ->
                scope.launch {
                    presetRepository.saveCustomOrUpdatedPreset(updated)
                    selectedPreset = updated
                    showEditOrCreatePresetDialog = null
                }
            }
        )
    }
}

@Composable
private fun DisclaimerBanner(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(text = text, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PickSourceRow(
    onCamera: () -> Unit,
    onGallery: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = onCamera,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.weight(1f).height(58.dp)
        ) {
            Icon(Icons.Rounded.CameraAlt, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Camera")
        }
        Button(
            onClick = onGallery,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.weight(1f).height(58.dp)
        ) {
            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Gallery")
        }
    }
}

@Composable
private fun PresetEditorDialog(
    preset: ExamPreset,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ExamPreset) -> Unit
) {
    var name by remember { mutableStateOf(preset.name) }
    val pSpec = preset.photoSpec ?: ImageSpec(200, 240, 20, 50)
    var photoW by remember { mutableStateOf(pSpec.widthPx.toString()) }
    var photoH by remember { mutableStateOf(pSpec.heightPx.toString()) }
    var minKb by remember { mutableStateOf(pSpec.minKb.toString()) }
    var maxKb by remember { mutableStateOf(pSpec.maxKb.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(if (isNew) "Create Custom Preset" else "Edit ${preset.shortCode} Preset") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Exam Name") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = photoW,
                        onValueChange = { photoW = it.filter(Char::isDigit) },
                        label = { Text("Width px") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = photoH,
                        onValueChange = { photoH = it.filter(Char::isDigit) },
                        label = { Text("Height px") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minKb,
                        onValueChange = { minKb = it.filter(Char::isDigit) },
                        label = { Text("Min KB") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxKb,
                        onValueChange = { maxKb = it.filter(Char::isDigit) },
                        label = { Text("Max KB") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val updatedSpec = ImageSpec(
                    widthPx = (photoW.toIntOrNull() ?: 200).coerceIn(50, 4000),
                    heightPx = (photoH.toIntOrNull() ?: 240).coerceIn(50, 4000),
                    minKb = (minKb.toIntOrNull() ?: 10).coerceIn(1, 5000),
                    maxKb = (maxKb.toIntOrNull() ?: 50).coerceIn(5, 5000)
                )
                onSave(
                    preset.copy(
                        name = name.ifBlank { preset.name },
                        shortCode = name.take(4).uppercase().ifBlank { preset.shortCode },
                        photoSpec = updatedSpec
                    )
                )
            }) { Text("Save Preset") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun cropBitmapWithZoomAndOffset(
    src: Bitmap,
    targetW: Int,
    targetH: Int,
    zoom: Float,
    offsetX: Float,
    offsetY: Float
): Bitmap {
    val targetRatio = targetW.toFloat() / targetH.coerceAtLeast(1)
    val srcRatio = src.width.toFloat() / src.height.coerceAtLeast(1)
    val baseW: Float
    val baseH: Float
    if (srcRatio > targetRatio) {
        baseH = src.height.toFloat()
        baseW = baseH * targetRatio
    } else {
        baseW = src.width.toFloat()
        baseH = baseW / targetRatio
    }
    val cropW = (baseW / zoom).roundToInt().coerceIn(16, src.width)
    val cropH = (baseH / zoom).roundToInt().coerceIn(16, src.height)
    val centerX = src.width / 2f + offsetX * src.width
    val centerY = src.height / 2f + offsetY * src.height
    val left = (centerX - cropW / 2f).roundToInt().coerceIn(0, src.width - cropW)
    val top = (centerY - cropH / 2f).roundToInt().coerceIn(0, src.height - cropH)
    return Bitmap.createBitmap(src, left, top, cropW, cropH)
}
