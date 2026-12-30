package com.suvam.scancraft.data.repository

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.google.gson.Gson
import com.suvam.scancraft.core.cv.DocumentDetector
import com.suvam.scancraft.core.cv.ExifHelper
import com.suvam.scancraft.core.cv.ImageEnhancer
import com.suvam.scancraft.core.cv.QuadPoints
import com.suvam.scancraft.data.local.db.AnnotationDao
import com.suvam.scancraft.data.local.db.ContainerDao
import com.suvam.scancraft.data.local.db.ContainerWithMeta
import com.suvam.scancraft.data.local.db.DocumentContainerEntity
import com.suvam.scancraft.data.local.db.DocumentFolderEntity
import com.suvam.scancraft.data.local.db.ExportedDocumentDao
import com.suvam.scancraft.data.local.db.ExportedDocumentEntity
import com.suvam.scancraft.data.local.db.FolderDao
import com.suvam.scancraft.data.local.db.ImageQualityPreset
import com.suvam.scancraft.data.local.db.PageAnnotationEntity
import com.suvam.scancraft.data.local.db.PageDao
import com.suvam.scancraft.data.local.db.PageWatermarkEntity
import com.suvam.scancraft.data.local.db.SavedSignatureEntity
import com.suvam.scancraft.data.local.db.ScanFilter
import com.suvam.scancraft.data.local.db.ScannedPageEntity
import com.suvam.scancraft.data.local.db.SignatureDao
import com.suvam.scancraft.data.local.db.WatermarkDao
import com.suvam.scancraft.data.local.storage.AppFileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class TextAnnotationPayload(
    val text: String,
    val xNorm: Float = 0.5f,
    val yNorm: Float = 0.5f,
    val fontSizeSp: Float = 28f,
    val colorInt: Int = Color.BLACK,
    val rotationDeg: Float = 0f
)

@Singleton
class DocumentRepository @Inject constructor(
    private val folderDao: FolderDao,
    private val containerDao: ContainerDao,
    private val pageDao: PageDao,
    private val annotationDao: AnnotationDao,
    private val watermarkDao: WatermarkDao,
    private val signatureDao: SignatureDao,
    private val exportedDao: ExportedDocumentDao,
    val fileManager: AppFileManager
) {
    private val gson = Gson()

    fun observeFolders(): Flow<List<DocumentFolderEntity>> = folderDao.observeAllFolders()
    fun observeContainers(): Flow<List<ContainerWithMeta>> = containerDao.observeContainersWithMeta()
    fun observeContainer(id: String): Flow<DocumentContainerEntity?> = containerDao.observeById(id)
    fun observePages(containerId: String): Flow<List<ScannedPageEntity>> = pageDao.observePages(containerId)
    fun observePage(pageId: String): Flow<ScannedPageEntity?> = pageDao.observeById(pageId)
    fun observeAnnotations(pageId: String): Flow<List<PageAnnotationEntity>> = annotationDao.observeForPage(pageId)
    fun observeWatermarks(pageId: String): Flow<List<PageWatermarkEntity>> = watermarkDao.observeForPage(pageId)
    fun observeSignatures(): Flow<List<SavedSignatureEntity>> = signatureDao.observeAll()
    fun observeExports(): Flow<List<ExportedDocumentEntity>> = exportedDao.observeAll()

    suspend fun createFolder(name: String): DocumentFolderEntity {
        val folder = DocumentFolderEntity(id = UUID.randomUUID().toString(), name = name.trim())
        folderDao.insert(folder)
        return folder
    }

    suspend fun renameFolder(id: String, name: String) = folderDao.rename(id, name.trim())

    suspend fun deleteFolder(id: String) {
        containerDao.clearFolderReference(id)
        folderDao.deleteById(id)
    }

    suspend fun createContainer(name: String, folderId: String? = null): DocumentContainerEntity {
        val container = DocumentContainerEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Scan ${System.currentTimeMillis() % 10000}" },
            folderId = folderId
        )
        containerDao.insert(container)
        return container
    }

    suspend fun renameContainer(id: String, name: String) = containerDao.rename(id, name.trim())
    suspend fun moveContainerToFolder(id: String, folderId: String?) = containerDao.moveToFolder(id, folderId)

    suspend fun deleteContainer(id: String) = withContext(Dispatchers.IO) {
        val pages = pageDao.getPages(id)
        pages.forEach { page ->
            fileManager.deleteSafely(page.originalPath)
            fileManager.deleteSafely(page.renderedPath)
            fileManager.deleteSafely(page.thumbnailPath)
        }
        containerDao.deleteById(id)
    }

    /**
     * Adds a captured/imported image to a container non-destructively:
     * preserves original image, detects document quad, renders Magic White by default, and creates thumbnail.
     */
    suspend fun addPageFromBitmap(
        containerId: String,
        sourceBitmap: Bitmap,
        quad: QuadPoints? = null,
        filter: ScanFilter = ScanFilter.MAGIC_WHITE,
        rotationDegrees: Int = 0,
        quality: ImageQualityPreset = ImageQualityPreset.STANDARD,
        replacePageId: String? = null
    ): ScannedPageEntity = withContext(Dispatchers.IO) {
        val existing = replacePageId?.let { pageDao.getById(it) }
        val pageId = existing?.id ?: UUID.randomUUID().toString()
        val origFile = fileManager.newPageOriginalFile(pageId)
        val renderFile = fileManager.newPageRenderedFile(pageId)
        val thumbFile = fileManager.newPageThumbFile(pageId)

        // Preserve original photograph
        fileManager.saveBitmapAtomic(sourceBitmap, origFile, Bitmap.CompressFormat.JPEG, 95)

        val resolvedQuad = quad ?: DocumentDetector.detectDocument(sourceBitmap).quad
        val warped = DocumentDetector.warpPerspective(sourceBitmap, resolvedQuad)
        val rotated = ImageEnhancer.rotate(warped, rotationDegrees)
        val filtered = ImageEnhancer.applyFilter(rotated, filter)
        val sized = ExifHelper.downscaleIfNeeded(filtered, quality.maxEdgePx)

        fileManager.saveBitmapAtomic(sized, renderFile, Bitmap.CompressFormat.JPEG, quality.jpegQuality)
        val thumb = ExifHelper.downscaleIfNeeded(sized, 420)
        fileManager.saveBitmapAtomic(thumb, thumbFile, Bitmap.CompressFormat.JPEG, 80)

        if (thumb !== sized) thumb.recycle()
        if (sized !== filtered) sized.recycle()
        if (filtered !== rotated) filtered.recycle()
        if (rotated !== warped) rotated.recycle()
        warped.recycle()

        val pos = existing?.position ?: (pageDao.getMaxPosition(containerId) + 1)
        val entity = ScannedPageEntity(
            id = pageId,
            containerId = containerId,
            position = pos,
            originalPath = origFile.absolutePath,
            renderedPath = renderFile.absolutePath,
            thumbnailPath = thumbFile.absolutePath,
            cropPointsJson = gson.toJson(resolvedQuad.toNormalizedFloatArray()),
            rotationDegrees = rotationDegrees,
            filter = filter.name,
            modifiedAt = System.currentTimeMillis()
        )
        pageDao.insert(entity)
        containerDao.touch(containerId)
        entity
    }

    /** Re-renders a page non-destructively from its preserved original image. */
    suspend fun rerenderPage(
        pageId: String,
        newQuad: QuadPoints? = null,
        newFilter: ScanFilter? = null,
        newRotationDegrees: Int? = null,
        quality: ImageQualityPreset = ImageQualityPreset.STANDARD
    ): ScannedPageEntity? = withContext(Dispatchers.IO) {
        val page = pageDao.getById(pageId) ?: return@withContext null
        val origFile = File(page.originalPath)
        if (!origFile.exists()) return@withContext null

        val quad = newQuad ?: parseQuad(page.cropPointsJson)
        val filter = newFilter ?: runCatching { ScanFilter.valueOf(page.filter) }.getOrDefault(ScanFilter.MAGIC_WHITE)
        val rotation = ((newRotationDegrees ?: page.rotationDegrees) % 360 + 360) % 360

        val origBmp = ExifHelper.decodeOrientedBitmap(origFile, 0)
        val warped = DocumentDetector.warpPerspective(origBmp, quad)
        val rotated = ImageEnhancer.rotate(warped, rotation)
        val filtered = ImageEnhancer.applyFilter(rotated, filter)
        val sized = ExifHelper.downscaleIfNeeded(filtered, quality.maxEdgePx)

        val renderFile = File(page.renderedPath)
        val thumbFile = File(page.thumbnailPath)
        fileManager.saveBitmapAtomic(sized, renderFile, Bitmap.CompressFormat.JPEG, quality.jpegQuality)
        val thumb = ExifHelper.downscaleIfNeeded(sized, 420)
        fileManager.saveBitmapAtomic(thumb, thumbFile, Bitmap.CompressFormat.JPEG, 80)

        if (thumb !== sized) thumb.recycle()
        if (sized !== filtered) sized.recycle()
        if (filtered !== rotated) rotated.recycle()
        if (rotated !== warped) rotated.recycle()
        origBmp.recycle()

        val updated = page.copy(
            cropPointsJson = gson.toJson(quad.toNormalizedFloatArray()),
            filter = filter.name,
            rotationDegrees = rotation,
            modifiedAt = System.currentTimeMillis()
        )
        pageDao.update(updated)
        containerDao.touch(page.containerId)
        updated
    }

    suspend fun getPages(containerId: String): List<ScannedPageEntity> = pageDao.getPages(containerId)
    suspend fun getPage(pageId: String): ScannedPageEntity? = pageDao.getById(pageId)

    suspend fun deletePage(page: ScannedPageEntity) = withContext(Dispatchers.IO) {
        fileManager.deleteSafely(page.originalPath)
        fileManager.deleteSafely(page.renderedPath)
        fileManager.deleteSafely(page.thumbnailPath)
        pageDao.deleteById(page.id)
        containerDao.touch(page.containerId)
    }

    suspend fun duplicatePage(page: ScannedPageEntity) = withContext(Dispatchers.IO) {
        val newId = UUID.randomUUID().toString()
        val origDst = fileManager.newPageOriginalFile(newId)
        val renderDst = fileManager.newPageRenderedFile(newId)
        val thumbDst = fileManager.newPageThumbFile(newId)
        File(page.originalPath).takeIf { it.exists() }?.copyTo(origDst, overwrite = true)
        File(page.renderedPath).takeIf { it.exists() }?.copyTo(renderDst, overwrite = true)
        File(page.thumbnailPath).takeIf { it.exists() }?.copyTo(thumbDst, overwrite = true)
        val pos = pageDao.getMaxPosition(page.containerId) + 1
        pageDao.insert(
            page.copy(
                id = newId,
                position = pos,
                originalPath = origDst.absolutePath,
                renderedPath = renderDst.absolutePath,
                thumbnailPath = thumbDst.absolutePath,
                createdAt = System.currentTimeMillis(),
                modifiedAt = System.currentTimeMillis()
            )
        )
        containerDao.touch(page.containerId)
    }

    suspend fun movePageToContainer(pageId: String, targetContainerId: String) {
        val page = pageDao.getById(pageId) ?: return
        val nextPos = pageDao.getMaxPosition(targetContainerId) + 1
        pageDao.movePage(pageId, targetContainerId, nextPos)
        containerDao.touch(page.containerId)
        containerDao.touch(targetContainerId)
    }

    suspend fun reorderPages(containerId: String, orderedIds: List<String>) {
        pageDao.reorderPages(orderedIds)
        containerDao.touch(containerId)
    }

    suspend fun saveTextAnnotation(pageId: String, payload: TextAnnotationPayload) {
        annotationDao.insert(
            PageAnnotationEntity(
                id = UUID.randomUUID().toString(),
                pageId = pageId,
                type = "TEXT",
                payloadJson = gson.toJson(payload)
            )
        )
    }

    suspend fun flattenOverlayIntoRendered(pageId: String, overlayBitmap: Bitmap) = withContext(Dispatchers.IO) {
        val page = pageDao.getById(pageId) ?: return@withContext
        val renderFile = File(page.renderedPath)
        if (!renderFile.exists()) return@withContext
        val base = ExifHelper.decodeOrientedBitmap(renderFile, 0).copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(base)
        val scaled = Bitmap.createScaledBitmap(overlayBitmap, base.width, base.height, true)
        canvas.drawBitmap(scaled, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
        if (scaled !== overlayBitmap) scaled.recycle()

        fileManager.saveBitmapAtomic(base, renderFile, Bitmap.CompressFormat.JPEG, 90)
        val thumb = ExifHelper.downscaleIfNeeded(base, 420)
        fileManager.saveBitmapAtomic(thumb, File(page.thumbnailPath), Bitmap.CompressFormat.JPEG, 80)
        if (thumb !== base) thumb.recycle()
        base.recycle()
        pageDao.update(page.copy(modifiedAt = System.currentTimeMillis()))
        containerDao.touch(page.containerId)
    }

    suspend fun saveSignature(name: String, bitmap: Bitmap): SavedSignatureEntity = withContext(Dispatchers.IO) {
        val file = fileManager.newSignatureFile()
        fileManager.saveBitmapAtomic(bitmap, file, Bitmap.CompressFormat.PNG, 100)
        val entity = SavedSignatureEntity(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "Signature" },
            imagePath = file.absolutePath
        )
        signatureDao.insert(entity)
        entity
    }

    suspend fun deleteSignature(sig: SavedSignatureEntity) = withContext(Dispatchers.IO) {
        fileManager.deleteSafely(sig.imagePath)
        signatureDao.delete(sig)
    }

    suspend fun recordExport(containerId: String?, fileName: String, outputUri: String, mimeType: String, sizeBytes: Long) {
        exportedDao.insert(
            ExportedDocumentEntity(
                id = UUID.randomUUID().toString(),
                containerId = containerId,
                fileName = fileName,
                outputUri = outputUri,
                mimeType = mimeType,
                sizeBytes = sizeBytes
            )
        )
    }

    fun parseQuad(json: String): QuadPoints = runCatching {
        val arr = gson.fromJson(json, FloatArray::class.java)
        QuadPoints.fromFloatArray(arr)
    }.getOrDefault(QuadPoints.fullImage())
}
