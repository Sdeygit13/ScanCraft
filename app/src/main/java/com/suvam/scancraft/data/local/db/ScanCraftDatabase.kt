package com.suvam.scancraft.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        DocumentFolderEntity::class,
        DocumentContainerEntity::class,
        ScannedPageEntity::class,
        PageAnnotationEntity::class,
        PageWatermarkEntity::class,
        SavedSignatureEntity::class,
        ExportedDocumentEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class ScanCraftDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun containerDao(): ContainerDao
    abstract fun pageDao(): PageDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun watermarkDao(): WatermarkDao
    abstract fun signatureDao(): SignatureDao
    abstract fun exportedDocumentDao(): ExportedDocumentDao
}
