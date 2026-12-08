package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DocumentEntity::class,
        DocumentFtsEntity::class,
        FolderEntity::class,
        SignatureEntity::class,
        ExamPresetEntity::class,
        PdfBookmarkEntity::class,
        PdfAnnotationEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class DocPointDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun folderDao(): FolderDao
    abstract fun signatureDao(): SignatureDao
    abstract fun examPresetDao(): ExamPresetDao
    abstract fun pdfMetadataDao(): PdfMetadataDao

    companion object {
        fun build(context: Context): DocPointDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                DocPointDatabase::class.java,
                "docpoint.db"
            ).fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
