package com.suvam.scancraft.core.convert

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.suvam.scancraft.core.ocr.OfflineOcrEngine
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class ConversionReport(
    val outputFile: File,
    val modeLabel: String,
    val pageCount: Int,
    val notes: String
)

object DocumentConverter {

    /**
     * Converts a PDF into a genuine, editable OOXML .docx archive.
     * - Selectable PDFs: extracts text via PDFBox PDFTextStripper.
     * - Scanned/image-only PDFs: either runs bundled offline ML Kit OCR or embeds original page images,
     *   honestly reporting which mode was applied.
     */
    suspend fun pdfToDocx(
        pdfFile: File,
        outputDocx: File,
        useOcrIfEmpty: Boolean = true,
        preserveImagesOnScan: Boolean = false
    ): ConversionReport {
        require(pdfFile.exists()) { "PDF file not found." }
        outputDocx.parentFile?.mkdirs()

        val pageTexts = mutableListOf<String>()
        val pageImages = mutableListOf<ByteArray>()
        var usedOcr = false
        var embeddedImages = false

        PDDocument.load(pdfFile).use { doc ->
            val count = doc.numberOfPages
            val stripper = PDFTextStripper()
            for (i in 1..count) {
                stripper.startPage = i
                stripper.endPage = i
                val text = stripper.getText(doc).trim()
                pageTexts.add(text)
            }
        }

        val hasSelectableText = pageTexts.any { it.length >= 12 }
        if (!hasSelectableText) {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val scale = 2.0f
                            val bmp = android.graphics.Bitmap.createBitmap(
                                (page.width * scale).toInt().coerceAtLeast(200),
                                (page.height * scale).toInt().coerceAtLeast(200),
                                android.graphics.Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                            if (useOcrIfEmpty) {
                                val ocr = OfflineOcrEngine.recognizeText(bmp).getOrDefault("")
                                pageTexts[i] = ocr
                                if (ocr.isNotBlank()) usedOcr = true
                            }
                            if (preserveImagesOnScan || (!useOcrIfEmpty && !usedOcr)) {
                                val bos = ByteArrayOutputStream()
                                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, bos)
                                pageImages.add(bos.toByteArray())
                                embeddedImages = true
                            }
                            bmp.recycle()
                        }
                    }
                }
            }
        }

        writeDocxPackage(outputDocx, pageTexts, pageImages)

        val mode = when {
            hasSelectableText -> "Editable text extraction"
            usedOcr && embeddedImages -> "OCR text + preserved page images"
            usedOcr -> "Offline OCR-based conversion"
            else -> "Page-image preservation (not editable text)"
        }
        val notes = when {
            hasSelectableText -> "Paragraph text extracted locally. Complex layouts and custom fonts may need manual adjustment."
            usedOcr -> "Scanned PDF processed with bundled offline ML Kit OCR (Latin script). Proofread extracted text."
            else -> "Original page images were embedded inside the DOCX file because no selectable text was found."
        }
        return ConversionReport(outputDocx, mode, pageTexts.size.coerceAtLeast(pageImages.size), notes)
    }

    private fun writeDocxPackage(outputFile: File, pages: List<String>, images: List<ByteArray>) {
        val body = StringBuilder()
        pages.forEachIndexed { idx, text ->
            if (text.isNotBlank()) {
                text.lines().forEach { line ->
                    val safe = escapeXml(line)
                    body.append("<w:p><w:r><w:t xml:space=\"preserve\">")
                    body.append(safe)
                    body.append("</w:t></w:r></w:p>")
                }
            }
            if (idx < images.size) {
                val rId = "rIdImg${idx + 1}"
                body.append(
                    "<w:p><w:r><w:drawing>" +
                        "<wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\">" +
                        "<wp:extent cx=\"5400000\" cy=\"7200000\"/>" +
                        "<wp:docPr id=\"${idx + 1}\" name=\"Page${idx + 1}\"/>" +
                        "<a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">" +
                        "<pic:pic><pic:nvPicPr><pic:cNvPr id=\"${idx + 1}\" name=\"page${idx + 1}.jpg\"/><pic:cNvPicPr/></pic:nvPicPr>" +
                        "<pic:blipFill><a:blip r:embed=\"$rId\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>" +
                        "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"5400000\" cy=\"7200000\"/></a:xfrm>" +
                        "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr></pic:pic>" +
                        "</a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"
                )
            }
            if (idx < pages.lastIndex) {
                body.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
            }
        }

        val documentXml = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
            append("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" ")
            append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" ")
            append("xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" ")
            append("xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" ")
            append("xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">")
            append("<w:body>")
            append(body)
            append("<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/></w:sectPr>")
            append("</w:body></w:document>")
        }

        val relsXml = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
            append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
            images.indices.forEach { i ->
                append("<Relationship Id=\"rIdImg${i + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/page${i + 1}.jpg\"/>")
            }
            append("</Relationships>")
        }

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
            fun addEntry(name: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypes.toByteArray(Charsets.UTF_8))
            addEntry("_rels/.rels", rootRels.toByteArray(Charsets.UTF_8))
            addEntry("word/document.xml", documentXml.toByteArray(Charsets.UTF_8))
            addEntry("word/_rels/document.xml.rels", relsXml.toByteArray(Charsets.UTF_8))
            images.forEachIndexed { idx, bytes ->
                addEntry("word/media/page${idx + 1}.jpg", bytes)
            }
        }
    }

    /**
     * Converts a genuine .docx OOXML document to PDF offline.
     * Rejects legacy binary .doc files with a clear message.
     */
    fun docxToPdf(docxFile: File, outputPdf: File): ConversionReport {
        require(docxFile.exists()) { "Word file not found." }
        if (docxFile.extension.equals("doc", ignoreCase = true)) {
            throw UnsupportedOperationException(
                "Legacy binary .doc files are not supported offline. Save or export as .docx and try again."
            )
        }

        val paragraphs = mutableListOf<Pair<String, Boolean>>() // (text, isHeading)
        val embeddedImages = mutableListOf<ByteArray>()

        ZipFile(docxFile).use { zip ->
            val docEntry = zip.getEntry("word/document.xml")
                ?: throw IllegalArgumentException("Invalid DOCX archive: missing word/document.xml")
            val xml = zip.getInputStream(docEntry).bufferedReader().use { it.readText() }
            parseWordXml(xml, paragraphs)

            zip.entries().asSequence()
                .filter { it.name.startsWith("word/media/") && (it.name.endsWith(".jpg", true) || it.name.endsWith(".jpeg", true) || it.name.endsWith(".png", true)) }
                .sortedBy { it.name }
                .forEach { entry ->
                    zip.getInputStream(entry).use { embeddedImages.add(it.readBytes()) }
                }
        }

        outputPdf.parentFile?.mkdirs()
        var pageCount = 0
        PDDocument().use { doc ->
            var page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            pageCount++
            var cs = PDPageContentStream(doc, page)
            var y = PDRectangle.A4.height - 54f
            val margin = 48f
            val maxW = PDRectangle.A4.width - margin * 2f

            fun newPage() {
                cs.close()
                page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                pageCount++
                cs = PDPageContentStream(doc, page)
                y = PDRectangle.A4.height - 54f
            }

            paragraphs.forEach { (rawText, isHeading) ->
                val text = sanitizePdfText(rawText)
                if (text.isBlank()) {
                    y -= 10f
                    if (y < 54f) newPage()
                    return@forEach
                }
                val font = if (isHeading) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA
                val fontSize = if (isHeading) 15f else 11f
                val lineHeight = fontSize * 1.4f
                val lines = wrapText(text, font, fontSize, maxW)
                lines.forEach { line ->
                    if (y < 54f) newPage()
                    cs.beginText()
                    cs.setFont(font, fontSize)
                    cs.newLineAtOffset(margin, y)
                    cs.showText(line)
                    cs.endText()
                    y -= lineHeight
                }
                y -= if (isHeading) 6f else 3f
            }

            embeddedImages.forEach { imgBytes ->
                val bmp = BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size) ?: return@forEach
                val drawW = maxW * 0.85f
                val drawH = drawW * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1))
                if (y - drawH < 54f) newPage()
                val bos = ByteArrayOutputStream()
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, bos)
                val pdImg = JPEGFactory.createFromByteArray(doc, bos.toByteArray())
                cs.drawImage(pdImg, margin, y - drawH, drawW, drawH.coerceAtMost(PDRectangle.A4.height - 110f))
                y -= (drawH + 16f)
                bmp.recycle()
            }
            cs.close()
            doc.save(outputPdf)
        }

        return ConversionReport(
            outputFile = outputPdf,
            modeLabel = "Offline DOCX → PDF conversion",
            pageCount = pageCount,
            notes = "Preserves headings, paragraphs, basic text flow, and embedded images. Complex tables, custom fonts, and floating layouts may differ from Microsoft Word."
        )
    }

    /**
     * Converts a genuine .pptx OOXML presentation to PDF (one slide per page).
     */
    fun pptxToPdf(pptxFile: File, outputPdf: File): ConversionReport {
        require(pptxFile.exists()) { "PowerPoint file not found." }
        if (pptxFile.extension.equals("ppt", ignoreCase = true)) {
            throw UnsupportedOperationException(
                "Legacy binary .ppt files are not supported offline. Save or export as .pptx and try again."
            )
        }

        data class SlideContent(val number: Int, val texts: List<String>, val imageNames: List<String>)
        val slides = mutableListOf<SlideContent>()

        ZipFile(pptxFile).use { zip ->
            val slideEntries = zip.entries().asSequence()
                .filter { it.name.matches(Regex("ppt/slides/slide\\d+\\.xml")) }
                .sortedBy {
                    it.name.substringAfter("slide").substringBefore(".xml").toIntOrNull() ?: 0
                }
                .toList()

            if (slideEntries.isEmpty()) {
                throw IllegalArgumentException("Invalid PPTX archive: no slides found.")
            }

            slideEntries.forEachIndexed { idx, entry ->
                val xml = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                val texts = extractDrawingTexts(xml)
                val relsPath = entry.name.replace("ppt/slides/", "ppt/slides/_rels/") + ".rels"
                val relImages = mutableListOf<String>()
                zip.getEntry(relsPath)?.let { relEntry ->
                    val relXml = zip.getInputStream(relEntry).bufferedReader().use { it.readText() }
                    Regex("Target=\"\\.\\./media/([^\"]+)\"").findAll(relXml).forEach { m ->
                        relImages.add("ppt/media/${m.groupValues[1]}")
                    }
                }
                slides.add(SlideContent(idx + 1, texts, relImages))
            }

            outputPdf.parentFile?.mkdirs()
            val slideRect = PDRectangle(960f, 540f) // Standard 16:9 widescreen slide
            PDDocument().use { doc ->
                slides.forEach { slide ->
                    val page = PDPage(slideRect)
                    doc.addPage(page)
                    PDPageContentStream(doc, page).use { cs ->
                        // Crisp white slide background with subtle tricolour top rule
                        cs.setNonStrokingColor(255, 255, 255)
                        cs.addRect(0f, 0f, slideRect.width, slideRect.height)
                        cs.fill()

                        cs.setNonStrokingColor(255, 153, 51)
                        cs.addRect(0f, slideRect.height - 6f, slideRect.width * 0.5f, 6f)
                        cs.fill()
                        cs.setNonStrokingColor(19, 136, 8)
                        cs.addRect(slideRect.width * 0.5f, slideRect.height - 6f, slideRect.width * 0.5f, 6f)
                        cs.fill()

                        // Draw embedded slide images if present
                        val hasImg = slide.imageNames.isNotEmpty()
                        var y = slideRect.height - 64f
                        val textMaxW = if (hasImg) slideRect.width * 0.52f else slideRect.width - 96f

                        slide.texts.forEachIndexed { tIdx, raw ->
                            val text = sanitizePdfText(raw)
                            if (text.isBlank()) return@forEachIndexed
                            val isTitle = tIdx == 0
                            val font = if (isTitle) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA
                            val size = if (isTitle) 26f else 15f
                            cs.setNonStrokingColor(if (isTitle) 0 else 40, if (isTitle) 0 else 46, if (isTitle) 128 else 58)
                            wrapText(text, font, size, textMaxW).forEach { line ->
                                if (y < 48f) return@forEach
                                cs.beginText()
                                cs.setFont(font, size)
                                cs.newLineAtOffset(48f, y)
                                cs.showText(line)
                                cs.endText()
                                y -= size * 1.38f
                            }
                            y -= if (isTitle) 14f else 6f
                        }

                        if (hasImg) {
                            val imgEntry = zip.getEntry(slide.imageNames.first())
                            if (imgEntry != null) {
                                val bytes = zip.getInputStream(imgEntry).use { it.readBytes() }
                                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (bmp != null) {
                                    val boxW = slideRect.width * 0.36f
                                    val boxH = (boxW * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1)))
                                        .coerceAtMost(slideRect.height - 120f)
                                    val bos = ByteArrayOutputStream()
                                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, bos)
                                    val pdImg = JPEGFactory.createFromByteArray(doc, bos.toByteArray())
                                    cs.drawImage(pdImg, slideRect.width - boxW - 40f, (slideRect.height - boxH) / 2f, boxW, boxH)
                                    bmp.recycle()
                                }
                            }
                        }

                        // Slide number footer
                        cs.setNonStrokingColor(130, 138, 150)
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 10f)
                        cs.newLineAtOffset(slideRect.width - 72f, 22f)
                        cs.showText("Slide ${slide.number}")
                        cs.endText()
                    }
                }
                doc.save(outputPdf)
            }
        }

        return ConversionReport(
            outputFile = outputPdf,
            modeLabel = "Offline PPTX → PDF (1 slide per page)",
            pageCount = slides.size,
            notes = "Preserves slide order, text, titles, and primary embedded images on 16:9 pages. Animations, SmartArt, and complex vector themes are simplified."
        )
    }

    private fun parseWordXml(xml: String, out: MutableList<Pair<String, Boolean>>) {
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))
        var event = parser.eventType
        var inParagraph = false
        var inText = false
        var isHeading = false
        val current = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name
                    when {
                        name == "w:p" || name.endsWith(":p") -> {
                            inParagraph = true
                            isHeading = false
                            current.clear()
                        }
                        name == "w:pStyle" || name.endsWith(":pStyle") -> {
                            val styleVal = parser.getAttributeValue(null, "w:val") ?: ""
                            if (styleVal.contains("Heading", ignoreCase = true) || styleVal.contains("Title", ignoreCase = true)) {
                                isHeading = true
                            }
                        }
                        name == "w:t" || name.endsWith(":t") -> inText = true
                        name == "w:tab" || name.endsWith(":tab") -> if (inParagraph) current.append("  ")
                        name == "w:br" || name.endsWith(":br") -> if (inParagraph) current.append(" ")
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inText && inParagraph) current.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name
                    when {
                        name == "w:t" || name.endsWith(":t") -> inText = false
                        name == "w:p" || name.endsWith(":p") -> {
                            out.add(current.toString() to isHeading)
                            inParagraph = false
                        }
                    }
                }
            }
            event = parser.next()
        }
    }

    private fun extractDrawingTexts(xml: String): List<String> {
        val out = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))
        var event = parser.eventType
        var inP = false
        var inT = false
        val sb = StringBuilder()
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "a:p" || parser.name.endsWith(":p")) {
                        inP = true
                        sb.clear()
                    } else if (parser.name == "a:t" || parser.name.endsWith(":t")) {
                        inT = true
                    }
                }
                XmlPullParser.TEXT -> if (inP && inT) sb.append(parser.text)
                XmlPullParser.END_TAG -> {
                    if (parser.name == "a:t" || parser.name.endsWith(":t")) {
                        inT = false
                    } else if (parser.name == "a:p" || parser.name.endsWith(":p")) {
                        val line = sb.toString().trim()
                        if (line.isNotEmpty()) out.add(line)
                        inP = false
                    }
                }
            }
            event = parser.next()
        }
        return out
    }

    private fun wrapText(text: String, font: PDType1Font, size: Float, maxWidth: Float): List<String> {
        val words = text.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        val current = StringBuilder()
        words.forEach { w ->
            val candidate = if (current.isEmpty()) w else "$current $w"
            val width = runCatching { font.getStringWidth(candidate) / 1000f * size }.getOrDefault(candidate.length * size * 0.55f)
            if (width <= maxWidth) {
                current.clear()
                current.append(candidate)
            } else {
                if (current.isNotEmpty()) lines.add(current.toString())
                current.clear()
                current.append(w)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    fun sanitizePdfText(input: String): String =
        input.replace(Regex("[^\\u0020-\\u007E]"), " ")

    fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
