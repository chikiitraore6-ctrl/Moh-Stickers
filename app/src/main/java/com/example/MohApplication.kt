package com.example

import android.app.Application
import com.example.data.local.db.MohStickerDatabase
import com.example.data.local.repository.StickerRepository
import com.example.data.local.storage.LocalFileStorage
import com.example.engine.AudioRecorderManager
import com.example.engine.MohBatchEngine
import com.example.engine.MohPackMerger
import com.example.engine.MohPackRepair
import com.example.engine.MohQualityEngine
import com.example.engine.MohSmartConverter
import com.example.engine.PackZipManager
import com.example.engine.VideoHighlightDetector

class AppContainer(application: Application) {
    val database = MohStickerDatabase.getInstance(application)
    val fileStorage = LocalFileStorage(application)
    val qualityEngine = MohQualityEngine()
    val repository = StickerRepository(
        packDao = database.packDao(),
        stickerDao = database.stickerDao(),
        historyDao = database.historyDao(),
        draftDao = database.draftDao(),
        fileStorage = fileStorage,
        qualityEngine = qualityEngine
    )
    val smartConverter = MohSmartConverter(application, fileStorage, qualityEngine)
    val videoHighlightDetector = VideoHighlightDetector(application, qualityEngine)
    val audioRecorderManager = AudioRecorderManager(application)
    val packRepair = MohPackRepair(
        packDao = database.packDao(),
        stickerDao = database.stickerDao(),
        fileStorage = fileStorage,
        qualityEngine = qualityEngine,
        repository = repository
    )
    val packMerger = MohPackMerger(repository)
    val batchEngine = MohBatchEngine(application, fileStorage, qualityEngine, repository)
    val zipManager = PackZipManager(application, fileStorage, repository, smartConverter)
}

class MohApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
