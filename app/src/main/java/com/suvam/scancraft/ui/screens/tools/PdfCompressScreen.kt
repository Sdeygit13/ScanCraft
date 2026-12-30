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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.suvam.scancraft.core.pdf.PdfEngine
import com.suvam.scancraft.data.local.db.ImageQualityPreset
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun PdfCompressScreen(
    onBack: () -> Unit,
    viewModel: ToolsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsState()

    var sourceFile by remember { mutableStateOf<File?>(null) }
    var preset by remember { mutableStateOf(ImageQualityPreset.STANDARD) }
    var isWorking by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var resultFile by remember { mutableStateOf<File?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            sourceFile = withContext(Dispatchers.IO) {
                val tmp = viewModel.repository.fileManager.newTempFile("pdf")
                viewModel.repository.fileManager.copyUriToFile(uri, tmp)
                tmp
            }
            resultFile = null
        }
    }

    Scaffold(topBar = { ScanCraftTopBar("PDF Compression", onBack) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Offline compression re-encodes pages as JPEG images to reduce size (lossy compression).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = { picker.launch(arrayOf("application/pdf")) }, modifier = Modifier.fillMaxWidth()) {
                Text(sourceFile?.let { "Selected: ${it.length() / 1024} KB" } ?: "Select PDF File")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ImageQualityPreset.entries.forEach { p ->
                    FilterChip(selected = preset == p, onClick = { preset = p }, label = { Text(p.label.substringBefore(" ")) })
                }
            }
            if (isWorking) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            resultFile?.let { file ->
                Text("Compressed size: ${file.length() / 1024} KB", style = MaterialTheme.typography.titleMedium)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    OutlinedButton(onClick = { viewModel.repository.fileManager.openFile(file, "application/pdf") }) { Text("Open") }
                    OutlinedButton(onClick = {
                        viewModel.repository.fileManager.saveDocumentToUserDestination(file, file.name, "application/pdf", settings.outputFolderUri)
                            .onSuccess { Toast.makeText(context, "Saved!", Toast.LENGTH_SHORT).show() }
                    }) { Text("Save") }
                    Button(onClick = { viewModel.repository.fileManager.shareFile(file, "application/pdf") }) { Text("Share") }
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                enabled = sourceFile != null && !isWorking,
                onClick = {
                    val src = sourceFile ?: return@Button
                    isWorking = true
                    progress = 0f
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                val out = viewModel.repository.fileManager.newExportFile("ScanCraft_Compressed", "pdf")
                                PdfEngine.compressPdf(context, src, out, preset) { progress = it }
                            }
                        }
                        isWorking = false
                        res.onSuccess { resultFile = it }
                            .onFailure { Toast.makeText(context, it.message ?: "Compression failed", Toast.LENGTH_LONG).show() }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Compress PDF") }
        }
    }
}
