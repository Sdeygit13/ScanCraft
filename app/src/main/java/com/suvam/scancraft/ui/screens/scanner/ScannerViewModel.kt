package com.suvam.scancraft.ui.screens.scanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvam.scancraft.core.cv.DocumentDetector
import com.suvam.scancraft.core.cv.ExifHelper
import com.suvam.scancraft.core.cv.ImageEnhancer
import com.suvam.scancraft.core.cv.QuadPoints
import com.suvam.scancraft.data.local.db.ScanFilter
import com.suvam.scancraft.data.local.prefs.SettingsDataStore
import com.suvam.scancraft.data.repository.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@HiltViewModel
class ScannerViewModel @Inject constructor(
    val repository: DocumentRepository,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    fun saveCapturedFile(
        containerId: String?,
        replacePageId: String?,
        file: File,
        filter: ScanFilter,
        quad: QuadPoints?,
        rotationDeg: Int = 0,
        onSaved: (containerId: String, pageId: String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                val quality = settingsDataStore.settings.first().imageQuality
                val targetContainerId = containerId ?: repository.createContainer(
                    name = "Scan ${java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.getDefault()).format(java.util.Date())}"
                ).id
                val bitmap = withContext(Dispatchers.IO) { ExifHelper.decodeOrientedBitmap(file, 0) }
                val page = repository.addPageFromBitmap(
                    containerId = targetContainerId,
                    sourceBitmap = bitmap,
                    quad = quad,
                    filter = filter,
                    rotationDegrees = rotationDeg,
                    quality = quality,
                    replacePageId = replacePageId
                )
                bitmap.recycle()
                file.delete()
                targetContainerId to page.id
            }.onSuccess { (cid, pid) ->
                onSaved(cid, pid)
            }.onFailure { err ->
                onError(err.message ?: "Failed to save scanned page.")
            }
        }
    }

    /** Combines front and back ID card scans vertically on one clean white A4-proportioned page. */
    fun saveIdCardPair(
        frontFile: File,
        backFile: File,
        filter: ScanFilter,
        onSaved: (containerId: String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                val quality = settingsDataStore.settings.first().imageQuality
                val container = repository.createContainer(
                    name = "ID Card ${java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.getDefault()).format(java.util.Date())}"
                )
                val combined = withContext(Dispatchers.IO) {
                    val fRaw = ExifHelper.decodeOrientedBitmap(frontFile, 1600)
                    val bRaw = ExifHelper.decodeOrientedBitmap(backFile, 1600)
                    val fQuad = DocumentDetector.detectDocument(fRaw).quad
                    val bQuad = DocumentDetector.detectDocument(bRaw).quad
                    val fCrop = ImageEnhancer.applyFilter(DocumentDetector.warpPerspective(fRaw, fQuad), filter)
                    val bCrop = ImageEnhancer.applyFilter(DocumentDetector.warpPerspective(bRaw, bQuad), filter)
                    fRaw.recycle(); bRaw.recycle()

                    val a4W = 1654
                    val a4H = 2339
                    val sheet = Bitmap.createBitmap(a4W, a4H, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(sheet)
                    canvas.drawColor(Color.WHITE)

                    val slotW = (a4W * 0.78f).toInt()
                    val slotH = (a4H * 0.34f).toInt()
                    val fScaled = fitInside(fCrop, slotW, slotH)
                    val bScaled = fitInside(bCrop, slotW, slotH)
                    fCrop.recycle(); bCrop.recycle()

                    canvas.drawBitmap(fScaled, (a4W - fScaled.width) / 2f, a4H * 0.12f, null)
                    canvas.drawBitmap(bScaled, (a4W - bScaled.width) / 2f, a4H * 0.54f, null)
                    fScaled.recycle(); bScaled.recycle()
                    sheet
                }
                repository.addPageFromBitmap(
                    containerId = container.id,
                    sourceBitmap = combined,
                    quad = QuadPoints.fullImage(),
                    filter = ScanFilter.ORIGINAL,
                    quality = quality
                )
                combined.recycle()
                frontFile.delete()
                backFile.delete()
                container.id
            }.onSuccess(onSaved)
                .onFailure { onError(it.message ?: "Could not combine ID card scans.") }
        }
    }

    private fun fitInside(src: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val scale = minOf(maxW.toFloat() / src.width, maxH.toFloat() / src.height)
        return Bitmap.createScaledBitmap(
            src,
            (src.width * scale).toInt().coerceAtLeast(1),
            (src.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }
}
