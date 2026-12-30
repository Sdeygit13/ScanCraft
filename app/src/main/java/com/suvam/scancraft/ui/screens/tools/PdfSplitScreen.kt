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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.suvam.scancraft.core.pdf.PdfEngine
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun PdfSplitScreen(
    onBack: () -> Unit,
    viewModel: ToolsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsState()

    var sourceFile by remember { mutableStateOf<File?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var mode by remember { mutableIntStateOf(0) } // 0 = custom range, 1 = extract every page
    var rangeText by remember { mutableStateOf("1-2") }
    var isWorking by remember { mutableStateOf(false) }
    var splitOutputs by remember { mutableStateOf(listOf<File>()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val tmp = viewModel.repository.fileManager.newTempFile("pdf")
                    viewModel.repository.fileManager.copyUriToFile(uri, tmp)
                    tmp to PdfEngine.getPdfPageCount(tmp)
                }
            }.onSuccess { (file, count) ->
                sourceFile = file; pageCount = count; rangeText = "1-${count.coerceAtMost(2)}"
            }.onFailure {
                Toast.makeText(context, "Could not open PDF (corrupt or encrypted).", Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(topBar = { ScanCraftTopBar("PDF Split", onBack) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { picker.launch(arrayOf("application/pdf")) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (sourceFile == null) "Select PDF File" else "PDF Selected ($pageCount pages)")
            }
            if (sourceFile != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("Custom Range") })
                    FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("Extract All Pages") })
                }
                if (mode == 0) {
                    OutlinedTextField(
                        value = rangeText,
                        onValueChange = { rangeText = it },
                        label = { Text("Pages (e.g. 1-3, 5)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            if (isWorking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (splitOutputs.isNotEmpty()) {
                Text("Created ${splitOutputs.size} PDF file(s).", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        var saved = 0
                        splitOutputs.forEach { f ->
                            if (viewModel.repository.fileManager.saveDocumentToUserDestination(f, f.name, "application/pdf", settings.outputFolderUri).isSuccess) saved++
                        }
                        Toast.makeText(context, "Saved $saved/${splitOutputs.size} files.", Toast.LENGTH_SHORT).show()
                    }) { Text("Save All") }
                    Button(onClick = { viewModel.repository.fileManager.shareMultipleFiles(splitOutputs, "application/pdf", "Share split PDFs") }) {
                        Text("Share All")
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                enabled = sourceFile != null && !isWorking,
                onClick = {
                    val src = sourceFile ?: return@Button
                    isWorking = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                val ranges = if (mode == 1) {
                                    (0 until pageCount).map { listOf(it) }
                                } else {
                                    val parsed = PdfEngine.parsePageRange(rangeText, pageCount)
                                    require(parsed.isNotEmpty()) { "Enter valid page numbers between 1 and $pageCount." }
                                    listOf(parsed)
                                }
                                val outDir = File(viewModel.repository.fileManager.exportsDir, "split_${System.currentTimeMillis() % 100000}")
                                PdfEngine.splitPdfByRanges(src, ranges, outDir, "ScanCraft_Split")
                            }
                        }
                        isWorking = false
                        res.onSuccess { splitOutputs = it }
                            .onFailure { Toast.makeText(context, it.message ?: "Split failed", Toast.LENGTH_LONG).show() }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.CallSplit, null)
                Text("  Split PDF")
            }
        }
    }
}
