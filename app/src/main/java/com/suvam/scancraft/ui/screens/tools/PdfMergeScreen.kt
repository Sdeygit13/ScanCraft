package com.suvam.scancraft.ui.screens.tools

import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.suvam.scancraft.core.pdf.PdfEngine
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class MergeItem(val name: String, val tempFile: File, val pageCount: Int)

@Composable
fun PdfMergeScreen(
    onBack: () -> Unit,
    viewModel: ToolsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsState()
    var items by remember { mutableStateOf(listOf<MergeItem>()) }
    var outputName by remember { mutableStateOf("ScanCraft_Merged") }
    var isWorking by remember { mutableStateOf(false) }
    var resultFile by remember { mutableStateOf<File?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            isWorking = true
            val added = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching {
                        val tmp = viewModel.repository.fileManager.newTempFile("pdf")
                        viewModel.repository.fileManager.copyUriToFile(uri, tmp)
                        val count = PdfEngine.getPdfPageCount(tmp)
                        val name = uri.lastPathSegment?.substringAfterLast("/") ?: "document.pdf"
                        MergeItem(name, tmp, count)
                    }.getOrNull()
                }
            }
            if (added.size < uris.size) {
                Toast.makeText(context, "Some PDFs could not be read (corrupt or password-protected).", Toast.LENGTH_LONG).show()
            }
            items = items + added
            isWorking = false
        }
    }

    Scaffold(topBar = { ScanCraftTopBar("PDF Merge", onBack) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            OutlinedButton(
                onClick = { picker.launch(arrayOf("application/pdf")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, null)
                Text("  Add PDF Files")
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = outputName,
                onValueChange = { outputName = it },
                label = { Text("Output filename") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(items, key = { _, item -> item.tempFile.absolutePath }) { idx, item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, maxLines = 1, style = MaterialTheme.typography.titleMedium)
                                Text("${item.pageCount} page(s)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(enabled = idx > 0, onClick = {
                                val m = items.toMutableList(); val t = m[idx - 1]; m[idx - 1] = m[idx]; m[idx] = t; items = m
                            }) { Icon(Icons.Default.ArrowUpward, "Move up") }
                            IconButton(enabled = idx < items.lastIndex, onClick = {
                                val m = items.toMutableList(); val t = m[idx + 1]; m[idx + 1] = m[idx]; m[idx] = t; items = m
                            }) { Icon(Icons.Default.ArrowDownward, "Move down") }
                            IconButton(onClick = {
                                item.tempFile.delete()
                                items = items.filterNot { it.tempFile == item.tempFile }
                            }) { Icon(Icons.Default.Delete, "Remove") }
                        }
                    }
                }
            }
            if (isWorking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            resultFile?.let { file ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    OutlinedButton(onClick = { viewModel.repository.fileManager.openFile(file, "application/pdf") }) { Text("Open") }
                    OutlinedButton(onClick = {
                        viewModel.repository.fileManager.saveDocumentToUserDestination(file, file.name, "application/pdf", settings.outputFolderUri)
                            .onSuccess { Toast.makeText(context, "Saved!", Toast.LENGTH_SHORT).show() }
                            .onFailure { Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_LONG).show() }
                    }) { Text("Save") }
                    Button(onClick = { viewModel.repository.fileManager.shareFile(file, "application/pdf") }) { Text("Share") }
                }
                Spacer(Modifier.height(8.dp))
            }
            Button(
                enabled = items.size >= 2 && !isWorking,
                onClick = {
                    isWorking = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                val out = viewModel.repository.fileManager.newExportFile(outputName, "pdf")
                                PdfEngine.mergePdfs(items.map { it.tempFile }, out)
                            }
                        }
                        isWorking = false
                        res.onSuccess {
                            resultFile = it
                            Toast.makeText(context, "Merged ${items.size} PDFs!", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(context, it.message ?: "Merge failed", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.MergeType, null)
                Text("  Merge PDFs (${items.size})")
            }
        }
    }
}
