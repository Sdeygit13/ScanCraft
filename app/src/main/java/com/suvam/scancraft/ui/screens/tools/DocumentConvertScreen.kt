package com.suvam.scancraft.ui.screens.tools

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.suvam.scancraft.core.convert.ConversionReport
import com.suvam.scancraft.core.convert.DocumentConverter
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun DocumentConvertScreen(
    mode: String, // PDF_TO_WORD, WORD_TO_PDF, PPT_TO_PDF
    onBack: () -> Unit,
    viewModel: ToolsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsState()

    val (title, mimeFilter, outExt, outMime) = when (mode) {
        "WORD_TO_PDF" -> Quad("Word to PDF", arrayOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/msword"), "pdf", "application/pdf")
        "PPT_TO_PDF" -> Quad("PPT to PDF", arrayOf("application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/vnd.ms-powerpoint"), "pdf", "application/pdf")
        else -> Quad("PDF to Word", arrayOf("application/pdf"), "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    }

    var inputFile by remember { mutableStateOf<File?>(null) }
    var useOcr by remember { mutableStateOf(true) }
    var preserveImages by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<ConversionReport?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            inputFile = withContext(Dispatchers.IO) {
                val ext = when (mode) {
                    "WORD_TO_PDF" -> "docx"
                    "PPT_TO_PDF" -> "pptx"
                    else -> "pdf"
                }
                val tmp = viewModel.repository.fileManager.newTempFile(ext)
                viewModel.repository.fileManager.copyUriToFile(uri, tmp)
                tmp
            }
            report = null
        }
    }

    Scaffold(topBar = { ScanCraftTopBar(title, onBack) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                when (mode) {
                    "WORD_TO_PDF" -> "Converts modern .docx files offline. Legacy binary .doc files are not supported."
                    "PPT_TO_PDF" -> "Converts .pptx presentations offline (one slide per 16:9 PDF page). Legacy .ppt files are not supported."
                    else -> "Extracts editable text from PDFs into .docx, with optional offline OCR for scanned documents."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedButton(onClick = { picker.launch(mimeFilter) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (inputFile == null) "Select Input File" else "Selected (${inputFile!!.length() / 1024} KB)")
            }

            if (mode == "PDF_TO_WORD") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = useOcr, onCheckedChange = { useOcr = it })
                    Text("Use offline OCR for scanned/image PDFs")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = preserveImages, onCheckedChange = { preserveImages = it })
                    Text("Also preserve original page images in DOCX")
                }
            }

            if (isWorking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            report?.let { rep ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Conversion Complete", style = MaterialTheme.typography.titleMedium)
                        Text("Mode: ${rep.modeLabel}", style = MaterialTheme.typography.bodyMedium)
                        Text("Pages: ${rep.pageCount}", style = MaterialTheme.typography.bodyMedium)
                        Text(rep.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            OutlinedButton(onClick = { viewModel.repository.fileManager.openFile(rep.outputFile, outMime) }) { Text("Open") }
                            OutlinedButton(onClick = {
                                viewModel.repository.fileManager.saveDocumentToUserDestination(rep.outputFile, rep.outputFile.name, outMime, settings.outputFolderUri)
                                    .onSuccess { Toast.makeText(context, "Saved!", Toast.LENGTH_SHORT).show() }
                                    .onFailure { Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_LONG).show() }
                            }) { Text("Save") }
                            Button(onClick = { viewModel.repository.fileManager.shareFile(rep.outputFile, outMime) }) { Text("Share") }
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))
            Button(
                enabled = inputFile != null && !isWorking,
                onClick = {
                    val src = inputFile ?: return@Button
                    isWorking = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                val out = viewModel.repository.fileManager.newExportFile("ScanCraft_Converted", outExt)
                                when (mode) {
                                    "WORD_TO_PDF" -> DocumentConverter.docxToPdf(src, out)
                                    "PPT_TO_PDF" -> DocumentConverter.pptxToPdf(src, out)
                                    else -> DocumentConverter.pdfToDocx(src, out, useOcr, preserveImages)
                                }
                            }
                        }
                        isWorking = false
                        res.onSuccess { report = it }
                            .onFailure { Toast.makeText(context, it.message ?: "Conversion failed", Toast.LENGTH_LONG).show() }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Convert Offline") }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
