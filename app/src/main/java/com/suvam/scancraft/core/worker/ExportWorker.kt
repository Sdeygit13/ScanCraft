package com.suvam.scancraft.core.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.suvam.scancraft.core.pdf.PdfEngine
import com.suvam.scancraft.core.pdf.PdfExportOptions
import com.suvam.scancraft.core.pdf.PdfOrientation
import com.suvam.scancraft.core.pdf.PdfPageSize
import com.suvam.scancraft.data.local.db.ImageQualityPreset
import java.io.File

class ExportWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val paths = inputData.getStringArray(KEY_IMAGE_PATHS) ?: return Result.failure()
        val outputPath = inputData.getString(KEY_OUTPUT_PATH) ?: return Result.failure()
        val pageSize = inputData.getString(KEY_PAGE_SIZE)
            ?.let { runCatching { PdfPageSize.valueOf(it) }.getOrNull() } ?: PdfPageSize.A4
        val orientation = inputData.getString(KEY_ORIENTATION)
            ?.let { runCatching { PdfOrientation.valueOf(it) }.getOrNull() } ?: PdfOrientation.PORTRAIT
        val quality = inputData.getString(KEY_QUALITY)
            ?.let { runCatching { ImageQualityPreset.valueOf(it) }.getOrNull() } ?: ImageQualityPreset.STANDARD
        val marginPt = inputData.getFloat(KEY_MARGIN_PT, 18f)
        val password = inputData.getString(KEY_PASSWORD)

        return runCatching {
            val files = paths.map { File(it) }
            val out = PdfEngine.createPdfFromImages(
                imageFiles = files,
                outputFile = File(outputPath),
                options = PdfExportOptions(
                    fileName = File(outputPath).nameWithoutExtension,
                    pageSize = pageSize,
                    orientation = orientation,
                    marginPt = marginPt,
                    quality = quality,
                    password = password
                )
            )
            Result.success(workDataOf(KEY_OUTPUT_PATH to out.absolutePath))
        }.getOrElse {
            Result.failure(workDataOf(KEY_ERROR to (it.message ?: "PDF export failed")))
        }
    }

    companion object {
        const val KEY_IMAGE_PATHS = "image_paths"
        const val KEY_OUTPUT_PATH = "output_path"
        const val KEY_PAGE_SIZE = "page_size"
        const val KEY_ORIENTATION = "orientation"
        const val KEY_QUALITY = "quality"
        const val KEY_MARGIN_PT = "margin_pt"
        const val KEY_PASSWORD = "password"
        const val KEY_ERROR = "error"
    }
}
