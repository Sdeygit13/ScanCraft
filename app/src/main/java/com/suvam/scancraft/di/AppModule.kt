package com.suvam.scancraft.di

import android.content.Context
import androidx.room.Room
import com.suvam.scancraft.data.local.db.AnnotationDao
import com.suvam.scancraft.data.local.db.ContainerDao
import com.suvam.scancraft.data.local.db.ExportedDocumentDao
import com.suvam.scancraft.data.local.db.FolderDao
import com.suvam.scancraft.data.local.db.PageDao
import com.suvam.scancraft.data.local.db.ScanCraftDatabase
import com.suvam.scancraft.data.local.db.SignatureDao
import com.suvam.scancraft.data.local.db.WatermarkDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ScanCraftDatabase =
        Room.databaseBuilder(context, ScanCraftDatabase::class.java, "scancraft.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides fun provideFolderDao(db: ScanCraftDatabase): FolderDao = db.folderDao()
    @Provides fun provideContainerDao(db: ScanCraftDatabase): ContainerDao = db.containerDao()
    @Provides fun providePageDao(db: ScanCraftDatabase): PageDao = db.pageDao()
    @Provides fun provideAnnotationDao(db: ScanCraftDatabase): AnnotationDao = db.annotationDao()
    @Provides fun provideWatermarkDao(db: ScanCraftDatabase): WatermarkDao = db.watermarkDao()
    @Provides fun provideSignatureDao(db: ScanCraftDatabase): SignatureDao = db.signatureDao()
    @Provides fun provideExportedDocumentDao(db: ScanCraftDatabase): ExportedDocumentDao = db.exportedDocumentDao()
}
