package com.suvam.scancraft.core.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.suvam.scancraft.core.cv.ExifHelper
import com.suvam.scancraft.data.local.db.ImageQualityPreset
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

enum class PdfPageSize(val label: String, val widthPt: Float, val heightPt: Float) {
    A4("A4", 595f, 842f),
    A3("A3", 842f, 1191f),
    LETTER("Letter", 612f, 792f),
    FIT_IMAGE("Fit to image", 0f, 0f)
}

enum class PdfOrientation(val label: String) {
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape"),
    AUTO("Auto")
}

data class PdfExportOptions(
    val fileName: String = "ScanCraft_Document",
    val pageSize: PdfPageSize = PdfPageSize.A4,
    val orientation: PdfOrientation = PdfOrientation.PORTRAIT,
    val marginPt: Float = 18f,
    val quality: ImageQualityPreset = ImageQualityPreset.STANDARD,
    val password: String? = null
)

data class WatermarkConfig(
    val text: String = "CONFIDENTIAL",
    val imageFile: File? = null,
    val fontSize: Float = 42f,
    val opacity: Float = 0.28f,
    val rotationDegrees: Float = 35f,
    val colorHex: Int = Color.GRAY,
    val tiled: Boolean = false,
    val pageIndices: Set<Int>? = null // null = all pages
)

data class PageReorderSpec(
    val originalIndex: Int,
    val extraRotationDegrees: Int = 0
)

object PdfEngine {

    fun createPdfFromImages(
        imageFiles: List<File>,
        outputFile: File,
        options: PdfExportOptions,
        onProgress: (Float) -> Unit = {}
    ): File {
        require(imageFiles.isNotEmpty()) { "At least one image is required to generate a PDF." }
        outputFile.parentFile?.mkdirs()

        PDDocument().use { document ->
            imageFiles.forEachIndexed { index, file ->
                if (!file.exists()) return@forEachIndexed
                val decoded = ExifHelper.decodeOrientedBitmap(file, options.quality.maxEdgePx)
                val scaled = ExifHelper.downscaleIfNeeded(decoded, options.quality.maxEdgePx)

                val pageRect = resolvePageRect(options.pageSize, options.orientation, scaled.width, scaled.height)
                val page = PDPage(pageRect)
                document.addPage(page)

                val jpgBytes = ByteArrayOutputStream().use { bos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, options.quality.jpegQuality, bos)
                    bos.toByteArray()
                }
                val pdImage = JPEGFactory.createFromByteArray(document, jpgBytes)

                val usableW = (pageRect.width - options.marginPt * 2f).coerceAtLeast(10f)
                val usableH = (pageRect.height - options.marginPt * 2f).coerceAtLeast(10f)
                val scale = if (options.pageSize == PdfPageSize.FIT_IMAGE) {
                    1f
                } else {
                    min(usableW / scaled.width.toFloat(), usableH / scaled.height.toFloat())
                        .coerceAtMost(2.5f)
                }

                val drawW = if (options.pageSize == PdfPageSize.FIT_IMAGE) pageRect.width else scaled.width * scale
                val drawH = if (options.pageSize == PdfPageSize.FIT_IMAGE) pageRect.height else scaled.height * scale
                val x = (pageRect.width - drawW) / 2f
                val y = (pageRect.height - drawH) / 2f

                PDPageContentStream(document, page).use { cs ->
                    cs.drawImage(pdImage, x, y, drawW, drawH)
                }

                if (scaled !== decoded) scaled.recycle()
                decoded.recycle()
                onProgress((index + 1).toFloat() / imageFiles.size)
            }

            if (document.numberOfPages == 0) {
                throw IllegalStateException("No readable images were available to build the PDF.")
            }

            if (!options.password.isNullOrBlank()) {
                val ap = AccessPermission()
                val spp = StandardProtectionPolicy(options.password, options.password, ap).apply {
                    encryptionKeyLength = 128
                }
                document.protect(spp)
            }

            document.save(outputFile)
        }
        return outputFile
    }

    private fun resolvePageRect(
        size: PdfPageSize,
        orientation: PdfOrientation,
        imgW: Int,
        imgH: Int
    ): PDRectangle {
        if (size == PdfPageSize.FIT_IMAGE) {
            return PDRectangle(imgW.toFloat(), imgH.toFloat())
        }
        val baseW = min(size.widthPt, size.heightPt)
        val baseH = maxOf(size.widthPt, size.heightPt)
        val isLandscape = when (orientation) {
            PdfOrientation.LANDSCAPE -> true
            PdfOrientation.PORTRAIT -> false
            PdfOrientation.AUTO -> imgW > imgH
        }
        return if (isLandscape) PDRectangle(baseH, baseW) else PDRectangle(baseW, baseH)
    }

    fun getPdfPageCount(file: File, password: String? = null): Int {
        PDDocument.load(file, password ?: "").use { doc ->
            return doc.numberOfPages
        }
    }

    fun mergePdfs(inputFiles: List<File>, outputFile: File): File {
        require(inputFiles.size >= 2) { "Select at least two PDF files to merge." }
        outputFile.parentFile?.mkdirs()
        val merger = PDFMergerUtility()
        merger.destinationFileName = outputFile.absolutePath
        inputFiles.forEach { file ->
            if (!file.exists()) throw IllegalArgumentException("Missing PDF file: ${file.name}")
            // Verify each PDF is readable and unencrypted before merging
            PDDocument.load(file).use { doc ->
                if (doc.numberOfPages == 0) throw IllegalArgumentException("${file.name} contains no pages.")
            }
            merger.addSource(file)
        }
        merger.mergeDocuments(null)
        return outputFile
    }

    fun splitPdfByRanges(
        inputFile: File,
        pageRanges: List<List<Int>>, // 0-based page indices per output PDF
        outputDir: File,
        baseName: String
    ): List<File> {
        outputDir.mkdirs()
        val outputs = mutableListOf<File>()
        PDDocument.load(inputFile).use { sourceDoc ->
            val total = sourceDoc.numberOfPages
            pageRanges.forEachIndexed { idx, indices ->
                val valid = indices.filter { it in 0 until total }
                if (valid.isEmpty()) return@forEachIndexed
                val outFile = File(outputDir, "${baseName}_part_${idx + 1}.pdf")
                PDDocument().use { partDoc ->
                    valid.forEach { pageIdx ->
                        partDoc.importPage(sourceDoc.getPage(pageIdx))
                    }
                    partDoc.save(outFile)
                }
                outputs.add(outFile)
            }
        }
        return outputs
    }

    fun reorderAndEditPdf(
        inputFile: File,
        specs: List<PageReorderSpec>,
        outputFile: File
    ): File {
        require(specs.isNotEmpty()) { "At least one page must remain in the PDF." }
        outputFile.parentFile?.mkdirs()
        PDDocument.load(inputFile).use { src ->
            PDDocument().use { dst ->
                specs.forEach { spec ->
                    if (spec.originalIndex in 0 until src.numberOfPages) {
                        val imported = dst.importPage(src.getPage(spec.originalIndex))
                        if (spec.extraRotationDegrees != 0) {
                            imported.rotation = (imported.rotation + spec.extraRotationDegrees) % 360
                        }
                    }
                }
                dst.save(outputFile)
            }
        }
        return outputFile
    }

    fun applyWatermark(
        inputFile: File,
        outputFile: File,
        config: WatermarkConfig
    ): File {
        outputFile.parentFile?.mkdirs()
        PDDocument.load(inputFile).use { doc ->
            val wmBitmap = config.imageFile?.takeIf { it.exists() }?.let {
                BitmapFactory.decodeFile(it.absolutePath)
            }
            val pdWmImage = wmBitmap?.let { LosslessFactory.createFromImage(doc, it) }

            val targetIndices = config.pageIndices ?: (0 until doc.numberOfPages).toSet()
            for (i in 0 until doc.numberOfPages) {
                if (i !in targetIndices) continue
                val page = doc.getPage(i)
                val box = page.mediaBox
                val gs = PDExtendedGraphicsState().apply {
                    nonStrokingAlphaConstant = config.opacity.coerceIn(0.05f, 1f)
                    strokingAlphaConstant = config.opacity.coerceIn(0.05f, 1f)
                }

                PDPageContentStream(
                    doc, page,
                    PDPageContentStream.AppendMode.APPEND, true, true
                ).use { cs ->
                    cs.setGraphicsStateParameters(gs)
                    val positions = if (config.tiled) {
                        val list = mutableListOf<Pair<Float, Float>>()
                        var y = box.height * 0.15f
                        while (y < box.height) {
                            var x = box.width * 0.18f
                            while (x < box.width) {
                                list.add(x to y)
                                x += box.width * 0.38f
                            }
                            y += box.height * 0.28f
                        }
                        list
                    } else {
                        listOf((box.width / 2f) to (box.height / 2f))
                    }

                    val rad = Math.toRadians(config.rotationDegrees.toDouble())
                    if (pdWmImage != null && wmBitmap != null) {
                        val drawW = box.width * 0.32f
                        val drawH = drawW * (wmBitmap.height.toFloat() / wmBitmap.width.coerceAtLeast(1))
                        positions.forEach { (px, py) ->
                            cs.saveGraphicsState()
                            val m = Matrix.getRotateInstance(rad, px, py)
                            cs.transform(m)
                            cs.drawImage(pdWmImage, -drawW / 2f, -drawH / 2f, drawW, drawH)
                            cs.restoreGraphicsState()
                        }
                    } else if (config.text.isNotBlank()) {
                        val r = Color.red(config.colorHex)
                        val g = Color.green(config.colorHex)
                        val b = Color.blue(config.colorHex)
                        cs.setNonStrokingColor(r, g, b)
                        positions.forEach { (px, py) ->
                            cs.beginText()
                            cs.setFont(PDType1Font.HELVETICA_BOLD, config.fontSize)
                            val approxW = config.text.length * config.fontSize * 0.28f
                            val m = Matrix.getRotateInstance(rad, px - approxW, py)
                            cs.setTextMatrix(m)
                            cs.showText(config.text)
                            cs.endText()
                        }
                    }
                }
            }
            wmBitmap?.recycle()
            doc.save(outputFile)
        }
        return outputFile
    }

    /**
     * Offline PDF compression via page rasterization + controlled JPEG recompression.
     * Transparently communicates that this trades image quality for smaller file size.
     */
    fun compressPdf(
        context: Context,
        inputFile: File,
        outputFile: File,
        quality: ImageQualityPreset,
        onProgress: (Float) -> Unit = {}
    ): File {
        outputFile.parentFile?.mkdirs()
        val pfd = ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY)
        pfd.use { fd ->
            PdfRenderer(fd).use { renderer ->
                val count = renderer.pageCount
                PDDocument().use { outDoc ->
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val targetMax = if (quality.maxEdgePx == 0) 2000 else quality.maxEdgePx
                            val scale = min(2.0f, targetMax.toFloat() / maxOf(page.width, page.height).coerceAtLeast(1))
                            val bw = (page.width * scale).toInt().coerceAtLeast(200)
                            val bh = (page.height * scale).toInt().coerceAtLeast(200)
                            val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                            val jpg = ByteArrayOutputStream().use { bos ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, bos)
                                bos.toByteArray()
                            }
                            val pdPage = PDPage(PDRectangle(page.width.toFloat(), page.height.toFloat()))
                            outDoc.addPage(pdPage)
                            val pdImg = JPEGFactory.createFromByteArray(outDoc, jpg)
                            PDPageContentStream(outDoc, pdPage).use { cs ->
                                cs.drawImage(pdImg, 0f, 0f, page.width.toFloat(), page.height.toFloat())
                            }
                            bmp.recycle()
                        }
                        onProgress((i + 1).toFloat() / count.coerceAtLeast(1))
                    }
                    outDoc.save(outputFile)
                }
            }
        }
        return outputFile
    }

    /** Renders a single PDF page to a Bitmap using Android PdfRenderer for crisp offline previews. */
    fun renderPageThumbnail(file: File, pageIndex: Int, targetWidth: Int = 360): Bitmap? = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                if (pageIndex !in 0 until renderer.pageCount) return@runCatching null
                renderer.openPage(pageIndex).use { page ->
                    val h = (targetWidth * (page.height.toFloat() / page.width.coerceAtLeast(1))).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(targetWidth, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }.getOrNull()

    fun parsePageRange(input: String, maxPages: Int): List<Int> {
        val result = linkedSetOf<Int>()
        input.split(",").forEach { token ->
            val part = token.trim()
            if (part.isEmpty()) return@forEach
            if (part.contains("-")) {
                val bounds = part.split("-").mapNotNull { it.trim().toIntOrNull() }
                if (bounds.size == 2) {
                    val start = bounds[0].coerceIn(1, maxPages)
                    val end = bounds[1].coerceIn(1, maxPages)
                    val range = if (start <= end) start..end else end..start
                    range.forEach { result.add(it - 1) }
                }
            } else {
                part.toIntOrNull()?.takeIf { it in 1..maxPages }?.let { result.add(it - 1) }
            }
        }
        return result.toList()
    }
}
