package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.datastore.UserSettings
import com.example.data.local.DocumentEntity
import com.example.data.local.FolderEntity
import com.example.domain.ExportFormat
import com.example.domain.FileUtils
import com.example.domain.PageSizeOption
import com.example.domain.PdfUnlockResult
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class FilesTab(val label: String) {
    ALL("All"),
    PDFS("PDFs"),
    IMAGES("Images"),
    TEXT("Text")
}

enum class SortOption(val label: String) {
    DATE("Date"),
    NAME("Name"),
    SIZE("Size")
}

data class UnlockPromptState(
    val document: DocumentEntity,
    val isError: Boolean = false,
    val errorMessage: String? = null,
    val isProcessing: Boolean = false
)

class LibraryViewModel(
    private val appContext: Context,
    private val container: AppContainer
) : ViewModel() {

    private val repo = container.documentRepository
    private val pdfEngine = container.pdfEngine
    private val exportEngine = container.exportEngine
    val settingsDataStore = container.settingsDataStore

    val settings: StateFlow<UserSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _activeTab = MutableStateFlow(FilesTab.ALL)
    val activeTab: StateFlow<FilesTab> = _activeTab.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.DATE)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _isGridView = MutableStateFlow(true)
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    private val _selectedFolderId = MutableStateFlow<Long?>(null)
    val selectedFolderId: StateFlow<Long?> = _selectedFolderId.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _lastDeleted = MutableStateFlow<DocumentEntity?>(null)
    val lastDeleted: StateFlow<DocumentEntity?> = _lastDeleted.asStateFlow()

    private val _unlockPrompt = MutableStateFlow<UnlockPromptState?>(null)
    val unlockPrompt: StateFlow<UnlockPromptState?> = _unlockPrompt.asStateFlow()

    private val _unlockedCopyPromptDoc = MutableStateFlow<Pair<DocumentEntity, File>?>(null)
    val unlockedCopyPromptDoc: StateFlow<Pair<DocumentEntity, File>?> = _unlockedCopyPromptDoc.asStateFlow()

    val folders: StateFlow<List<FolderEntity>> = repo.observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val searchedDocuments: StateFlow<List<DocumentEntity>> = _searchQuery
        .flatMapLatest { query ->
            if (query.isBlank()) repo.observeAllDocuments()
            else repo.searchDocuments(query)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredFiles: StateFlow<List<DocumentEntity>> = combine(
        searchedDocuments,
        _activeTab,
        _sortOption,
        _selectedFolderId
    ) { docs, tab, sort, folderId ->
        val byTab = when (tab) {
            FilesTab.ALL -> docs
            FilesTab.PDFS -> docs.filter { it.type == "PDF" }
            FilesTab.IMAGES -> docs.filter { it.type == "IMAGE" }
            FilesTab.TEXT -> docs.filter { it.type == "TEXT" || it.type == "DOCX" }
        }
        val byFolder = if (folderId == null) byTab else byTab.filter { it.folderId == folderId }
        when (sort) {
            SortOption.DATE -> byFolder.sortedByDescending { it.modifiedAt }
            SortOption.NAME -> byFolder.sortedBy { it.name.lowercase() }
            SortOption.SIZE -> byFolder.sortedByDescending { it.sizeBytes }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setSearchQuery(q: String) { _searchQuery.value = q }
    fun setActiveTab(tab: FilesTab) { _activeTab.value = tab }
    fun setSortOption(sort: SortOption) { _sortOption.value = sort }
    fun toggleGridView() { _isGridView.value = !_isGridView.value }
    fun selectFolder(folderId: Long?) { _selectedFolderId.value = folderId }

    fun toggleSelection(id: Long) {
        val current = _selectedIds.value.toMutableSet()
        if (!current.add(id)) current.remove(id)
        _selectedIds.value = current
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun importUri(uri: Uri, onImported: (DocumentEntity, Boolean) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val name = FileUtils.queryDisplayName(appContext, uri)
            val mime = appContext.contentResolver.getType(uri) ?: "application/octet-stream"
            val isPdf = mime.contains("pdf", true) || name.endsWith(".pdf", true)
            val isText = mime.startsWith("text/") || name.endsWith(".txt", true)
            val ext = if (isPdf) "pdf" else if (isText) "txt" else "jpg"
            val dest = File(exportEngine.getLibraryDir(), "import_${System.currentTimeMillis()}.$ext")
            val ok = FileUtils.copyUriToFile(appContext, uri, dest)
            if (!ok) {
                _snackbarMessage.value = "Could not import file."
                return@launch
            }
            val encrypted = if (isPdf) pdfEngine.isPasswordProtected(dest) else false
            val pages = if (isPdf && !encrypted) pdfEngine.getPageCount(dest) else 1
            val thumb = when {
                isPdf && !encrypted -> pdfEngine.renderPage(dest, 0, targetWidthPx = 420)
                !isPdf && !isText -> FileUtils.decodeSampledBitmapFromFile(dest, 480)
                else -> null
            }
            val ocrText = if (isPdf && !encrypted) pdfEngine.extractText(dest).getOrDefault("") else if (isText) runCatching { dest.readText() }.getOrDefault("") else ""
            val type = when {
                isPdf -> "PDF"
                isText -> "TEXT"
                else -> "IMAGE"
            }
            val id = exportEngine.importExistingFileToLibrary(
                sourceFile = dest,
                displayName = name,
                type = type,
                mimeType = mime,
                pageCount = pages,
                ocrText = ocrText,
                thumbnailBitmap = thumb
            )
            val entity = repo.getDocumentById(id)
            if (entity != null) {
                if (encrypted) {
                    _unlockPrompt.value = UnlockPromptState(entity)
                }
                onImported(entity, encrypted)
            }
        }
    }

    fun openDocument(doc: DocumentEntity, onOpenReady: (DocumentEntity) -> Unit) {
        viewModelScope.launch {
            if (doc.type == "PDF") {
                val file = File(doc.filePath)
                if (file.exists() && pdfEngine.isPasswordProtected(file)) {
                    _unlockPrompt.value = UnlockPromptState(doc)
                    return@launch
                }
            }
            onOpenReady(doc)
        }
    }

    fun showUnlockDialog(doc: DocumentEntity) {
        _unlockPrompt.value = UnlockPromptState(doc)
    }

    fun dismissUnlockDialog() {
        _unlockPrompt.value = null
    }

    fun submitUnlockPassword(password: String, onUnlockedForViewer: (DocumentEntity) -> Unit) {
        val state = _unlockPrompt.value ?: return
        viewModelScope.launch {
            _unlockPrompt.value = state.copy(isProcessing = true, isError = false, errorMessage = null)
            val unlockedTemp = File(appContext.cacheDir, "unlocked_${state.document.id}_${System.currentTimeMillis()}.pdf")
            when (val res = pdfEngine.unlockPdf(File(state.document.filePath), password, unlockedTemp)) {
                is PdfUnlockResult.Success -> {
                    _unlockPrompt.value = null
                    _unlockedCopyPromptDoc.value = state.document to unlockedTemp
                    onUnlockedForViewer(state.document.copy(filePath = unlockedTemp.absolutePath))
                }
                is PdfUnlockResult.WrongPassword -> {
                    _unlockPrompt.value = state.copy(
                        isProcessing = false,
                        isError = true,
                        errorMessage = "Incorrect password. Please check and try again."
                    )
                }
                is PdfUnlockResult.Error -> {
                    _unlockPrompt.value = state.copy(
                        isProcessing = false,
                        isError = true,
                        errorMessage = res.message
                    )
                }
            }
        }
    }

    fun dismissUnlockedCopyPrompt() {
        _unlockedCopyPromptDoc.value = null
    }

    fun saveUnprotectedCopy() {
        val pair = _unlockedCopyPromptDoc.value ?: return
        val (origDoc, unlockedTemp) = pair
        _unlockedCopyPromptDoc.value = null
        viewModelScope.launch {
            val baseName = origDoc.name.removeSuffix(".pdf")
            val dest = File(exportEngine.getLibraryDir(), "${baseName}_unlocked_${System.currentTimeMillis()}.pdf")
            withContext(Dispatchers.IO) { unlockedTemp.copyTo(dest, overwrite = true) }
            val pages = pdfEngine.getPageCount(dest)
            val thumb = pdfEngine.renderPage(dest, 0, targetWidthPx = 420)
            exportEngine.importExistingFileToLibrary(
                sourceFile = dest,
                displayName = "${baseName}_unlocked.pdf",
                type = "PDF",
                mimeType = "application/pdf",
                pageCount = pages,
                thumbnailBitmap = thumb
            )
            _snackbarMessage.value = "Saved unprotected copy to library."
        }
    }

    fun renameDocument(doc: DocumentEntity, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            repo.renameDocument(doc.id, newName.trim())
            _snackbarMessage.value = "Renamed to ${newName.trim()}"
        }
    }

    fun deleteDocumentWithUndo(doc: DocumentEntity) {
        viewModelScope.launch {
            _lastDeleted.value = doc
            repo.deleteDocument(doc)
        }
    }

    fun undoDelete() {
        val doc = _lastDeleted.value ?: return
        _lastDeleted.value = null
        viewModelScope.launch {
            repo.insertDocument(doc.copy(id = 0L))
        }
    }

    fun clearLastDeleted() {
        _lastDeleted.value = null
    }

    fun deleteSelectedDocuments() {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repo.deleteDocuments(ids)
            _selectedIds.value = emptySet()
            _snackbarMessage.value = "Deleted ${ids.size} items"
        }
    }

    fun moveSelectedToFolder(folderId: Long?) {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repo.moveToFolder(ids, folderId)
            _selectedIds.value = emptySet()
            _snackbarMessage.value = "Moved ${ids.size} items"
        }
    }

    fun createFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.createFolder(name)
        }
    }

    fun mergeSelectedDocuments(allDocs: List<DocumentEntity>) {
        val selectedDocs = allDocs.filter { it.id in _selectedIds.value && it.type == "PDF" }
        if (selectedDocs.size < 2) {
            _snackbarMessage.value = "Select at least 2 PDFs to merge."
            return
        }
        viewModelScope.launch {
            val out = File(exportEngine.getLibraryDir(), "Merged_${System.currentTimeMillis()}.pdf")
            val result = pdfEngine.mergePdfs(selectedDocs.map { File(it.filePath) }, out)
            result.onSuccess { file ->
                val pages = pdfEngine.getPageCount(file)
                val thumb = pdfEngine.renderPage(file, 0, targetWidthPx = 420)
                exportEngine.importExistingFileToLibrary(
                    sourceFile = file,
                    displayName = "Merged_${selectedDocs.size}_PDFs.pdf",
                    type = "PDF",
                    mimeType = "application/pdf",
                    pageCount = pages,
                    thumbnailBitmap = thumb
                )
                _selectedIds.value = emptySet()
                _snackbarMessage.value = "Merged ${selectedDocs.size} PDFs."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Merge failed."
            }
        }
    }

    fun protectDocument(doc: DocumentEntity, password: String) {
        if (password.isBlank()) return
        viewModelScope.launch {
            val out = File(exportEngine.getLibraryDir(), "${doc.name.removeSuffix(".pdf")}_protected_${System.currentTimeMillis()}.pdf")
            pdfEngine.protectPdf(File(doc.filePath), password, out).onSuccess { file ->
                val pages = pdfEngine.getPageCount(file)
                exportEngine.importExistingFileToLibrary(
                    sourceFile = file,
                    displayName = "${doc.name.removeSuffix(".pdf")}_protected.pdf",
                    type = "PDF",
                    mimeType = "application/pdf",
                    pageCount = pages
                )
                _snackbarMessage.value = "Protected copy saved."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not protect PDF."
            }
        }
    }

    fun compressDocument(doc: DocumentEntity, targetKb: Int) {
        viewModelScope.launch {
            val out = File(exportEngine.getLibraryDir(), "${doc.name.removeSuffix(".pdf")}_compressed_${System.currentTimeMillis()}.pdf")
            pdfEngine.compressPdfToTargetKb(File(doc.filePath), targetKb, out).onSuccess { file ->
                val pages = pdfEngine.getPageCount(file)
                val thumb = pdfEngine.renderPage(file, 0, targetWidthPx = 420)
                exportEngine.importExistingFileToLibrary(
                    sourceFile = file,
                    displayName = "${doc.name.removeSuffix(".pdf")}_compressed.pdf",
                    type = "PDF",
                    mimeType = "application/pdf",
                    pageCount = pages,
                    thumbnailBitmap = thumb
                )
                _snackbarMessage.value = "Compressed to ${FileUtils.formatFileSize(file.length())}"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Compression failed."
            }
        }
    }

    fun exportExistingDocument(
        doc: DocumentEntity,
        fileName: String,
        format: ExportFormat,
        quality: Int,
        pageSize: PageSizeOption,
        targetKb: Int?,
        shareAfter: Boolean
    ) {
        viewModelScope.launch {
            val bitmaps: List<Bitmap> = withContext(Dispatchers.IO) {
                when (doc.type) {
                    "PDF" -> {
                        val f = File(doc.filePath)
                        val count = pdfEngine.getPageCount(f).coerceAtMost(30)
                        (0 until count).mapNotNull { pdfEngine.renderPage(f, it, 1200) }
                    }
                    "IMAGE" -> listOfNotNull(FileUtils.decodeSampledBitmapFromFile(File(doc.filePath), 2000))
                    else -> listOf(Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888))
                }
            }
            val ocr = doc.ocrText.ifBlank {
                if (doc.type == "PDF") pdfEngine.extractText(File(doc.filePath)).getOrDefault("") else ""
            }
            exportEngine.exportPages(
                fileName = fileName,
                pages = bitmaps,
                format = format,
                quality = quality,
                pageSizeOption = pageSize,
                targetSizeKb = targetKb,
                ocrText = ocr
            ).onSuccess { result ->
                _snackbarMessage.value = "Exported ${result.internalFile.name}"
                if (shareAfter) {
                    FileUtils.shareFile(appContext, result.internalFile, format.mimeType)
                }
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Export failed."
            }
        }
    }

    fun shareDocument(doc: DocumentEntity) {
        val file = File(doc.filePath)
        if (file.exists()) {
            FileUtils.shareFile(appContext, file, doc.mimeType)
        }
    }

    fun shareSelected(allDocs: List<DocumentEntity>) {
        val files = allDocs.filter { it.id in _selectedIds.value }
            .mapNotNull { doc -> File(doc.filePath).takeIf { it.exists() }?.let { it to doc.mimeType } }
        if (files.isNotEmpty()) {
            FileUtils.shareMultipleFiles(appContext, files)
        }
    }

    fun setThemeMode(mode: ThemeMode) { viewModelScope.launch { settingsDataStore.setThemeMode(mode) } }
    fun setAmoledBlack(enabled: Boolean) { viewModelScope.launch { settingsDataStore.setAmoledBlack(enabled) } }
    fun setDynamicColor(enabled: Boolean) { viewModelScope.launch { settingsDataStore.setDynamicColor(enabled) } }
    fun setDefaultScanFormat(fmt: String) { viewModelScope.launch { settingsDataStore.setDefaultScanFormat(fmt) } }
    fun setDefaultQuality(q: Int) { viewModelScope.launch { settingsDataStore.setDefaultQuality(q) } }
    fun setAutoCapture(enabled: Boolean) { viewModelScope.launch { settingsDataStore.setAutoCapture(enabled) } }
    fun setDefaultPageSize(size: String) { viewModelScope.launch { settingsDataStore.setDefaultPageSize(size) } }
    fun setSaveLocationLabel(loc: String) { viewModelScope.launch { settingsDataStore.setSaveLocationLabel(loc) } }
    fun setOcrLanguage(lang: String) { viewModelScope.launch { settingsDataStore.setOcrLanguage(lang) } }
    fun setAppLockEnabled(enabled: Boolean) { viewModelScope.launch { settingsDataStore.setAppLockEnabled(enabled) } }
    fun setHideThumbnailsInRecents(enabled: Boolean) { viewModelScope.launch { settingsDataStore.setHideThumbnailsInRecents(enabled) } }

    fun clearCache() {
        viewModelScope.launch(Dispatchers.IO) {
            pdfEngine.clearRenderCache()
            appContext.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            _snackbarMessage.value = "Cache cleared."
        }
    }

    fun calculateCacheSizeBytes(): Long {
        return appContext.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    class Factory(private val context: Context, private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(context.applicationContext, container) as T
        }
    }
}
