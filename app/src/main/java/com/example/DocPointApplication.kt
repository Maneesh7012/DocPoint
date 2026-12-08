package com.example

import android.app.Application
import android.content.Context
import com.example.data.datastore.SettingsDataStore
import com.example.data.local.DocPointDatabase
import com.example.data.repository.DocumentRepository
import com.example.data.repository.ExamPresetRepository
import com.example.domain.ExportEngine
import com.example.domain.MlKitOcrService
import com.example.domain.OcrService
import com.example.domain.PdfEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: DocPointDatabase = DocPointDatabase.build(appContext)
    val settingsDataStore: SettingsDataStore = SettingsDataStore(appContext)

    val documentRepository: DocumentRepository = DocumentRepository(
        documentDao = database.documentDao(),
        folderDao = database.folderDao(),
        signatureDao = database.signatureDao(),
        pdfMetadataDao = database.pdfMetadataDao()
    )

    val examPresetRepository: ExamPresetRepository = ExamPresetRepository(
        context = appContext,
        examPresetDao = database.examPresetDao()
    )

    val pdfEngine: PdfEngine = PdfEngine(appContext)
    val ocrService: OcrService = MlKitOcrService()
    val mlKitOcrService: MlKitOcrService = ocrService as MlKitOcrService
    val exportEngine: ExportEngine = ExportEngine(appContext, pdfEngine, documentRepository)
}

class DocPointApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.examPresetRepository.seedFromAssetsIfEmpty()
        }
    }
}
