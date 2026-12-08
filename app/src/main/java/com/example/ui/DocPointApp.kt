package com.example.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.AppContainer
import com.example.data.local.DocumentEntity
import com.example.domain.ExportFormat
import com.example.domain.PageSizeOption
import com.example.domain.ScanSessionManager
import com.example.ui.components.DocPointBottomBar
import com.example.ui.components.DocumentMenuAction
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.MainTab
import com.example.ui.components.UnlockPdfDialog
import com.example.ui.navigation.DocPointRoute
import com.example.ui.screens.ExamResizerScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageToTextScreen
import com.example.ui.screens.ImageViewerScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PassportPhotoScreen
import com.example.ui.screens.PdfToolRunnerScreen
import com.example.ui.screens.PdfToImageScreen
import com.example.ui.screens.PdfViewerScreen
import com.example.ui.screens.QrScannerScreen
import com.example.ui.screens.ReceiptScannerScreen
import com.example.ui.screens.ScanReviewScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SignatureMakerScreen
import com.example.ui.screens.TextViewerScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.DocPointTheme
import com.example.ui.viewmodel.LibraryViewModel
import kotlinx.coroutines.launch

@Composable
fun DocPointApp(
    container: AppContainer,
    incomingUri: Uri?,
    onIncomingUriConsumed: () -> Unit,
    isLocked: Boolean,
    onRequestUnlockBiometric: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val libraryVm: LibraryViewModel = viewModel(
        factory = LibraryViewModel.Factory(context, container)
    )
    val settings by libraryVm.settings.collectAsStateWithLifecycle()

    val sessionManager = remember { ScanSessionManager(context.applicationContext) }
    val scanPages by sessionManager.pages.collectAsStateWithLifecycle()

    val allDocuments by libraryVm.searchedDocuments.collectAsStateWithLifecycle()
    val filteredFiles by libraryVm.filteredFiles.collectAsStateWithLifecycle()
    val folders by libraryVm.folders.collectAsStateWithLifecycle()
    val searchQuery by libraryVm.searchQuery.collectAsStateWithLifecycle()
    val activeTab by libraryVm.activeTab.collectAsStateWithLifecycle()
    val sortOption by libraryVm.sortOption.collectAsStateWithLifecycle()
    val isGridView by libraryVm.isGridView.collectAsStateWithLifecycle()
    val selectedFolderId by libraryVm.selectedFolderId.collectAsStateWithLifecycle()
    val selectedIds by libraryVm.selectedIds.collectAsStateWithLifecycle()
    val snackbarMessage by libraryVm.snackbarMessage.collectAsStateWithLifecycle()
    val lastDeleted by libraryVm.lastDeleted.collectAsStateWithLifecycle()
    val unlockPrompt by libraryVm.unlockPrompt.collectAsStateWithLifecycle()
    val unlockedCopyPrompt by libraryVm.unlockedCopyPromptDoc.collectAsStateWithLifecycle()

    var pendingViewerDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var prefilledOcrText by remember { mutableStateOf<String?>(null) }

    // Item overflow dialogs
    var renameTarget by remember { mutableStateOf<DocumentEntity?>(null) }
    var protectTarget by remember { mutableStateOf<DocumentEntity?>(null) }
    var compressTarget by remember { mutableStateOf<DocumentEntity?>(null) }
    var exportTarget by remember { mutableStateOf<DocumentEntity?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        libraryVm.consumeSnackbar()
    }

    LaunchedEffect(lastDeleted) {
        val deleted = lastDeleted ?: return@LaunchedEffect
        val res = snackbarHostState.showSnackbar(
            message = "Deleted ${deleted.name}",
            actionLabel = "Undo",
            duration = SnackbarDuration.Short
        )
        if (res == SnackbarResult.ActionPerformed) {
            libraryVm.undoDelete()
        } else {
            libraryVm.clearLastDeleted()
        }
    }

    DocPointTheme(
        themeMode = settings.themeMode,
        amoledBlack = settings.amoledBlack,
        dynamicColor = settings.dynamicColor
    ) {
        if (isLocked && settings.appLockEnabled) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.layout.Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("DocPoint is locked", style = MaterialTheme.typography.headlineMedium)
                        Button(onClick = onRequestUnlockBiometric, shape = CircleShape) {
                            Text("Unlock with biometrics / PIN")
                        }
                    }
                }
            }
            return@DocPointTheme
        }

        val navController = rememberNavController()
        val startDestination: DocPointRoute = if (settings.onboardingCompleted) DocPointRoute.Home else DocPointRoute.Onboarding
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRouteName = navBackStackEntry?.destination?.route.orEmpty()

        val currentMainTab = when {
            currentRouteName.contains("Files") -> MainTab.FILES
            currentRouteName.contains("Tools") -> MainTab.TOOLS
            currentRouteName.contains("Settings") -> MainTab.SETTINGS
            currentRouteName.contains("Home") -> MainTab.HOME
            else -> null
        }

        val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600

        fun navigateToDocument(doc: DocumentEntity) {
            libraryVm.openDocument(doc) { unlockedOrPlain ->
                pendingViewerDoc = unlockedOrPlain
                when (unlockedOrPlain.type) {
                    "PDF" -> navController.navigate(DocPointRoute.PdfViewer(unlockedOrPlain.id))
                    "IMAGE" -> navController.navigate(DocPointRoute.ImageViewer(unlockedOrPlain.id))
                    else -> navController.navigate(DocPointRoute.TextViewer(unlockedOrPlain.id))
                }
            }
        }

        fun handleMenuAction(doc: DocumentEntity, action: DocumentMenuAction) {
            when (action) {
                DocumentMenuAction.RENAME -> renameTarget = doc
                DocumentMenuAction.SHARE -> libraryVm.shareDocument(doc)
                DocumentMenuAction.EXPORT_AS -> exportTarget = doc
                DocumentMenuAction.COMPRESS -> compressTarget = doc
                DocumentMenuAction.PROTECT -> protectTarget = doc
                DocumentMenuAction.UNLOCK -> libraryVm.showUnlockDialog(doc)
                DocumentMenuAction.DELETE -> libraryVm.deleteDocumentWithUndo(doc)
            }
        }

        LaunchedEffect(incomingUri) {
            val uri = incomingUri ?: return@LaunchedEffect
            libraryVm.importUri(uri) { doc, encrypted ->
                if (!encrypted) {
                    navigateToDocument(doc)
                }
            }
            onIncomingUriConsumed()
        }

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = if (currentMainTab == null) Modifier.navigationBarsPadding() else Modifier
                )
            },
            bottomBar = {
                if (currentMainTab != null && !isWideScreen) {
                    DocPointBottomBar(
                        currentTab = currentMainTab,
                        onSelectTab = { tab ->
                            val target = when (tab) {
                                MainTab.HOME -> DocPointRoute.Home
                                MainTab.FILES -> DocPointRoute.Files
                                MainTab.TOOLS -> DocPointRoute.Tools
                                MainTab.SETTINGS -> DocPointRoute.Settings
                            }
                            navController.navigate(target) {
                                popUpTo(DocPointRoute.Home) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onScanClick = { navController.navigate(DocPointRoute.Scanner("DOCUMENT")) }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (currentMainTab != null && isWideScreen) {
                    NavigationRail(
                        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
                        header = {
                            FloatingActionButton(
                                onClick = { navController.navigate(DocPointRoute.Scanner("DOCUMENT")) },
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary,
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Icon(Icons.Rounded.DocumentScanner, contentDescription = "Scan")
                            }
                        }
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = tab == currentMainTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    val target = when (tab) {
                                        MainTab.HOME -> DocPointRoute.Home
                                        MainTab.FILES -> DocPointRoute.Files
                                        MainTab.TOOLS -> DocPointRoute.Tools
                                        MainTab.SETTINGS -> DocPointRoute.Settings
                                    }
                                    navController.navigate(target) {
                                        popUpTo(DocPointRoute.Home) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<DocPointRoute.Onboarding> {
                        OnboardingScreen(
                            onFinish = {
                                scope.launch {
                                    container.settingsDataStore.setOnboardingCompleted(true)
                                    navController.navigate(DocPointRoute.Home) {
                                        popUpTo(DocPointRoute.Onboarding) { inclusive = true }
                                    }
                                }
                            }
                        )
                    }

                    composable<DocPointRoute.Home> {
                        HomeScreen(
                            documents = allDocuments,
                            searchQuery = searchQuery,
                            hideThumbnails = settings.hideThumbnailsInRecents,
                            onSearchQueryChange = libraryVm::setSearchQuery,
                            onScanClick = { navController.navigate(DocPointRoute.Scanner("DOCUMENT")) },
                            onImageToTextClick = {
                                prefilledOcrText = null
                                navController.navigate(DocPointRoute.ImageToText())
                            },
                            onExamPhotoClick = { navController.navigate(DocPointRoute.ExamResizer()) },
                            onImportPdfUri = { uri ->
                                libraryVm.importUri(uri) { doc, encrypted ->
                                    if (!encrypted) navigateToDocument(doc)
                                }
                            },
                            onUnlockPdfClick = { navController.navigate(DocPointRoute.PdfTool("unlock")) },
                            onMergePdfClick = { navController.navigate(DocPointRoute.PdfTool("merge")) },
                            onCompressPdfClick = { navController.navigate(DocPointRoute.PdfTool("compress")) },
                            onOpenDocument = ::navigateToDocument,
                            onDocumentMenuAction = ::handleMenuAction
                        )
                    }

                    composable<DocPointRoute.Files> {
                        FilesScreen(
                            documents = filteredFiles,
                            folders = folders,
                            activeTab = activeTab,
                            sortOption = sortOption,
                            isGridView = isGridView,
                            selectedFolderId = selectedFolderId,
                            selectedIds = selectedIds,
                            hideThumbnails = settings.hideThumbnailsInRecents,
                            onSelectTab = libraryVm::setActiveTab,
                            onSelectSort = libraryVm::setSortOption,
                            onToggleGridView = libraryVm::toggleGridView,
                            onSelectFolder = libraryVm::selectFolder,
                            onCreateFolder = libraryVm::createFolder,
                            onImportFileUri = { uri ->
                                libraryVm.importUri(uri) { doc, encrypted ->
                                    if (!encrypted) navigateToDocument(doc)
                                }
                            },
                            onToggleSelection = libraryVm::toggleSelection,
                            onClearSelection = libraryVm::clearSelection,
                            onShareSelected = { libraryVm.shareSelected(allDocuments) },
                            onMergeSelected = { libraryVm.mergeSelectedDocuments(allDocuments) },
                            onDeleteSelected = libraryVm::deleteSelectedDocuments,
                            onMoveSelectedToFolder = libraryVm::moveSelectedToFolder,
                            onSwipeDelete = libraryVm::deleteDocumentWithUndo,
                            onOpenDocument = ::navigateToDocument,
                            onDocumentMenuAction = ::handleMenuAction
                        )
                    }

                    composable<DocPointRoute.Tools> {
                        ToolsScreen(
                            onOpenExamResizer = { navController.navigate(DocPointRoute.ExamResizer()) },
                            onOpenPdfToImage = { navController.navigate(DocPointRoute.PdfToImage()) },
                            onOpenImageToText = {
                                prefilledOcrText = null
                                navController.navigate(DocPointRoute.ImageToText())
                            },
                            onOpenScannerWithMode = { mode -> navController.navigate(DocPointRoute.Scanner(mode)) },
                            onOpenPdfTool = { toolId -> navController.navigate(DocPointRoute.PdfTool(toolId)) },
                            onOpenSignatureMaker = { navController.navigate(DocPointRoute.SignatureMaker) },
                            onOpenQrScanner = { navController.navigate(DocPointRoute.QrScanner) },
                            onOpenReceiptScanner = { navController.navigate(DocPointRoute.ReceiptScanner) },
                            onOpenPassportPhoto = { navController.navigate(DocPointRoute.PassportPhoto) }
                        )
                    }

                    composable<DocPointRoute.Settings> {
                        SettingsScreen(
                            settings = settings,
                            documentCount = allDocuments.size,
                            totalLibraryBytes = allDocuments.sumOf { it.sizeBytes },
                            cacheBytes = libraryVm.calculateCacheSizeBytes(),
                            onThemeModeChange = libraryVm::setThemeMode,
                            onAmoledBlackChange = libraryVm::setAmoledBlack,
                            onDynamicColorChange = libraryVm::setDynamicColor,
                            onDefaultFormatChange = libraryVm::setDefaultScanFormat,
                            onDefaultQualityChange = libraryVm::setDefaultQuality,
                            onAutoCaptureChange = libraryVm::setAutoCapture,
                            onDefaultPageSizeChange = libraryVm::setDefaultPageSize,
                            onSaveLocationChange = libraryVm::setSaveLocationLabel,
                            onOcrLanguageChange = libraryVm::setOcrLanguage,
                            onAppLockChange = libraryVm::setAppLockEnabled,
                            onHideThumbnailsChange = libraryVm::setHideThumbnailsInRecents,
                            onClearCache = libraryVm::clearCache
                        )
                    }

                    composable<DocPointRoute.Scanner> { entry ->
                        val route = entry.toRoute<DocPointRoute.Scanner>()
                        ScannerScreen(
                            initialModeName = route.mode,
                            defaultAutoCapture = settings.autoCapture,
                            sessionManager = sessionManager,
                            ocrService = container.mlKitOcrService,
                            pages = scanPages,
                            onClose = { navController.popBackStack() },
                            onOpenReview = { navController.navigate(DocPointRoute.ScanReview) },
                            onLiveOcrBlockTapped = { text ->
                                prefilledOcrText = text
                                navController.navigate(DocPointRoute.ImageToText())
                            },
                            onReceiptCaptured = {
                                navController.navigate(DocPointRoute.ReceiptScanner)
                            }
                        )
                    }

                    composable<DocPointRoute.ScanReview> {
                        ScanReviewScreen(
                            pages = scanPages,
                            settings = settings,
                            sessionManager = sessionManager,
                            exportEngine = container.exportEngine,
                            ocrService = container.mlKitOcrService,
                            onBack = { navController.popBackStack() },
                            onAddPage = { navController.popBackStack() },
                            onExportComplete = { docId ->
                                navController.navigate(DocPointRoute.Home) {
                                    popUpTo(DocPointRoute.Home) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable<DocPointRoute.PdfViewer> { entry ->
                        val route = entry.toRoute<DocPointRoute.PdfViewer>()
                        val doc = pendingViewerDoc?.takeIf { it.id == route.documentId }
                            ?: allDocuments.firstOrNull { it.id == route.documentId }
                        if (doc != null) {
                            PdfViewerScreen(
                                document = doc,
                                pdfEngine = container.pdfEngine,
                                documentRepository = container.documentRepository,
                                onBack = { navController.popBackStack() },
                                onExportAsImages = { id -> navController.navigate(DocPointRoute.PdfToImage(id)) },
                                onOpenExtractedText = { text ->
                                    prefilledOcrText = text
                                    navController.navigate(DocPointRoute.ImageToText(documentId = doc.id))
                                },
                                onOpenPdfTool = { toolId, id ->
                                    navController.navigate(DocPointRoute.PdfTool(toolId, id))
                                }
                            )
                        }
                    }

                    composable<DocPointRoute.ImageViewer> { entry ->
                        val route = entry.toRoute<DocPointRoute.ImageViewer>()
                        val doc = allDocuments.firstOrNull { it.id == route.documentId }
                        if (doc != null) {
                            ImageViewerScreen(
                                document = doc,
                                onBack = { navController.popBackStack() },
                                onExtractText = { path ->
                                    prefilledOcrText = null
                                    navController.navigate(DocPointRoute.ImageToText(documentId = doc.id, imagePath = path))
                                }
                            )
                        }
                    }

                    composable<DocPointRoute.TextViewer> { entry ->
                        val route = entry.toRoute<DocPointRoute.TextViewer>()
                        val doc = allDocuments.firstOrNull { it.id == route.documentId }
                        if (doc != null) {
                            TextViewerScreen(document = doc, onBack = { navController.popBackStack() })
                        }
                    }

                    composable<DocPointRoute.ImageToText> { entry ->
                        val route = entry.toRoute<DocPointRoute.ImageToText>()
                        ImageToTextScreen(
                            initialDocumentId = route.documentId,
                            initialImagePath = route.imagePath,
                            prefilledText = prefilledOcrText,
                            defaultLanguageName = settings.ocrLanguage,
                            ocrService = container.ocrService,
                            documentRepository = container.documentRepository,
                            exportEngine = container.exportEngine,
                            onBack = { navController.popBackStack() },
                            onOpenLiveScanner = { navController.navigate(DocPointRoute.Scanner("IMAGE_TO_TEXT")) }
                        )
                    }

                    composable<DocPointRoute.PdfToImage> { entry ->
                        val route = entry.toRoute<DocPointRoute.PdfToImage>()
                        PdfToImageScreen(
                            initialDocumentId = route.documentId,
                            documentRepository = container.documentRepository,
                            pdfEngine = container.pdfEngine,
                            exportEngine = container.exportEngine,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<DocPointRoute.ExamResizer> { entry ->
                        val route = entry.toRoute<DocPointRoute.ExamResizer>()
                        ExamResizerScreen(
                            initialPresetId = route.presetId,
                            presetRepository = container.examPresetRepository,
                            documentRepository = container.documentRepository,
                            exportEngine = container.exportEngine,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<DocPointRoute.PdfTool> { entry ->
                        val route = entry.toRoute<DocPointRoute.PdfTool>()
                        PdfToolRunnerScreen(
                            toolId = route.toolId,
                            initialDocumentId = route.documentId,
                            documentRepository = container.documentRepository,
                            pdfEngine = container.pdfEngine,
                            exportEngine = container.exportEngine,
                            onBack = { navController.popBackStack() },
                            onOpenPdfViewer = { docId ->
                                navController.navigate(DocPointRoute.PdfViewer(docId))
                            }
                        )
                    }

                    composable<DocPointRoute.SignatureMaker> {
                        SignatureMakerScreen(
                            documentRepository = container.documentRepository,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<DocPointRoute.PassportPhoto> {
                        PassportPhotoScreen(
                            exportEngine = container.exportEngine,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<DocPointRoute.ReceiptScanner> {
                        ReceiptScannerScreen(
                            ocrService = container.mlKitOcrService,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<DocPointRoute.QrScanner> {
                        QrScannerScreen(
                            ocrService = container.mlKitOcrService,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }

        // Unlock PDF password prompt
        unlockPrompt?.let { prompt ->
            UnlockPdfDialog(
                fileName = prompt.document.name,
                isError = prompt.isError,
                errorMessage = prompt.errorMessage,
                isProcessing = prompt.isProcessing,
                onUnlock = { password ->
                    libraryVm.submitUnlockPassword(password) { unlockedDoc ->
                        pendingViewerDoc = unlockedDoc
                        navController.navigate(DocPointRoute.PdfViewer(unlockedDoc.id))
                    }
                },
                onDismiss = libraryVm::dismissUnlockDialog
            )
        }

        // Prompt after successful PDF unlock: "Save an unprotected copy?"
        unlockedCopyPrompt?.let { (origDoc, _) ->
            AlertDialog(
                onDismissRequest = libraryVm::dismissUnlockedCopyPrompt,
                shape = RoundedCornerShape(28.dp),
                title = { Text("Save an unprotected copy?") },
                text = { Text("${origDoc.name} was unlocked successfully. Would you like to keep a password-free copy in your library?") },
                confirmButton = {
                    Button(onClick = libraryVm::saveUnprotectedCopy) { Text("Save Copy") }
                },
                dismissButton = {
                    TextButton(onClick = libraryVm::dismissUnlockedCopyPrompt) { Text("No thanks") }
                }
            )
        }

        renameTarget?.let { doc ->
            var nameInput by remember(doc.id) { mutableStateOf(doc.name) }
            AlertDialog(
                onDismissRequest = { renameTarget = null },
                shape = RoundedCornerShape(28.dp),
                title = { Text("Rename file") },
                text = {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        singleLine = true
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        libraryVm.renameDocument(doc, nameInput)
                        renameTarget = null
                    }) { Text("Rename") }
                },
                dismissButton = {
                    TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
                }
            )
        }

        protectTarget?.let { doc ->
            var pwd by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { protectTarget = null },
                shape = RoundedCornerShape(28.dp),
                title = { Text("Protect ${doc.name}") },
                text = {
                    OutlinedTextField(
                        value = pwd,
                        onValueChange = { pwd = it },
                        label = { Text("New password") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            libraryVm.protectDocument(doc, pwd)
                            protectTarget = null
                        },
                        enabled = pwd.isNotBlank()
                    ) { Text("Protect") }
                },
                dismissButton = {
                    TextButton(onClick = { protectTarget = null }) { Text("Cancel") }
                }
            )
        }

        compressTarget?.let { doc ->
            var targetKb by remember { mutableStateOf("350") }
            AlertDialog(
                onDismissRequest = { compressTarget = null },
                shape = RoundedCornerShape(28.dp),
                title = { Text("Compress ${doc.name}") },
                text = {
                    OutlinedTextField(
                        value = targetKb,
                        onValueChange = { targetKb = it.filter(Char::isDigit) },
                        label = { Text("Target size (KB)") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        libraryVm.compressDocument(doc, targetKb.toIntOrNull() ?: 350)
                        compressTarget = null
                    }) { Text("Compress") }
                },
                dismissButton = {
                    TextButton(onClick = { compressTarget = null }) { Text("Cancel") }
                }
            )
        }

        exportTarget?.let { doc ->
            ExportBottomSheet(
                suggestedName = doc.name.substringBeforeLast('.'),
                defaultFormat = ExportFormat.PDF,
                defaultQuality = settings.defaultQuality,
                defaultPageSize = PageSizeOption.A4,
                hasOcrText = doc.ocrText.isNotBlank(),
                isExporting = false,
                onDismiss = { exportTarget = null },
                onExport = { fileName, fmt, q, pageSize, targetKb, shareAfter ->
                    libraryVm.exportExistingDocument(doc, fileName, fmt, q, pageSize, targetKb, shareAfter)
                    exportTarget = null
                }
            )
        }
    }
}
