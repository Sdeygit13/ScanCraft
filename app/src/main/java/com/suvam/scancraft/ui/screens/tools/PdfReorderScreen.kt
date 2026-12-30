package com.suvam.scancraft.ui.screens.tools

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.suvam.scancraft.core.pdf.PageReorderSpec
import com.suvam.scancraft.core.pdf.PdfEngine
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun PdfReorderScreen(
    onBack: () -> Unit,
    viewModel: ToolsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsState()

    var sourceFile by remember { mutableStateOf<File?>(null) }
    var specs by remember { mutableStateOf(listOf<PageReorderSpec>()) }
    var isWorking by remember { mutableStateOf(false) }
    var resultFile by remember { mutableStateOf<File?>(null) }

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
                sourceFile = file
                specs = (0 until count).map { PageReorderSpec(it, 0) }
                resultFile = null
            }.onFailure {
                Toast.makeText(context, "Could not load PDF.", Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(topBar = { ScanCraftTopBar("PDF Page Reorder", onBack) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { picker.launch(arrayOf("application/pdf")) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (sourceFile == null) "Select PDF File" else "${specs.size} page(s) loaded")
            }
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(specs) { idx, spec ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Page ${spec.originalIndex + 1} (rot ${spec.extraRotationDegrees}°)", modifier = Modifier.weight(1f))
                            IconButton(enabled = idx > 0, onClick = {
                                val m = specs.toMutableList(); val t = m[idx - 1]; m[idx - 1] = m[idx]; m[idx] = t; specs = m
                            }) { Icon(Icons.Default.ArrowUpward, "Up") }
                            IconButton(enabled = idx < specs.lastIndex, onClick = {
                                val m = specs.toMutableList(); val t = m[idx + 1]; m[idx + 1] = m[idx]; m[idx] = t; specs = m
                            }) { Icon(Icons.Default.ArrowDownward, "Down") }
                            IconButton(onClick = {
                                specs = specs.mapIndexed { i, s -> if (i == idx) s.copy(extraRotationDegrees = (s.extraRotationDegrees + 90) % 360) else s }
                            }) { Icon(Icons.Default.RotateRight, "Rotate") }
                            IconButton(enabled = specs.size > 1, onClick = {
                                specs = specs.filterIndexed { i, _ -> i != idx }
                            }) { Icon(Icons.Default.Delete, "Delete") }
                        }
                    }
                }
            }
            if (isWorking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            resultFile?.let { file ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    OutlinedButton(onClick = { viewModel.repository.fileManager.openFile(file, "application/pdf") }) { Text("Open") }
                    OutlinedButton(onClick = {
                        viewModel.repository.fileManager.saveDocumentToUserDestination(file, file.name, "application/pdf", settings.outputFolderUri)
                            .onSuccess { Toast.makeText(context, "Saved!", Toast.LENGTH_SHORT).show() }
                    }) { Text("Save") }
                    Button(onClick = { viewModel.repository.fileManager.shareFile(file, "application/pdf") }) { Text("Share") }
                }
            }
            Button(
                enabled = sourceFile != null && specs.isNotEmpty() && !isWorking,
                onClick = {
                    val src = sourceFile ?: return@Button
                    isWorking = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                val out = viewModel.repository.fileManager.newExportFile("ScanCraft_Reordered", "pdf")
                                PdfEngine.reorderAndEditPdf(src, specs, out)
                            }
                        }
                        isWorking = false
                        res.onSuccess { resultFile = it; Toast.makeText(context, "Reordered PDF ready!", Toast.LENGTH_SHORT).show() }
                            .onFailure { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_LONG).show() }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Save, null)
                Text("  Export Reordered PDF")
            }
        }
    }
}
