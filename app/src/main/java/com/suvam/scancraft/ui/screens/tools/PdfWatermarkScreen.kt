package com.suvam.scancraft.ui.screens.tools

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.suvam.scancraft.core.pdf.WatermarkConfig
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun PdfWatermarkScreen(
    onBack: () -> Unit,
    viewModel: ToolsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsState()

    var sourceFile by remember { mutableStateOf<File?>(null) }
    var wmImageFile by remember { mutableStateOf<File?>(null) }
    var text by remember { mutableStateOf("CONFIDENTIAL") }
    var opacity by remember { mutableFloatStateOf(0.28f) }
    var rotation by remember { mutableFloatStateOf(35f) }
    var tiled by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
    var resultFile by remember { mutableStateOf<File?>(null) }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            sourceFile = withContext(Dispatchers.IO) {
                val tmp = viewModel.repository.fileManager.newTempFile("pdf")
                viewModel.repository.fileManager.copyUriToFile(uri, tmp)
                tmp
            }
        }
    }

    val imgPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            wmImageFile = withContext(Dispatchers.IO) {
                val tmp = viewModel.repository.fileManager.newTempFile("png")
                viewModel.repository.fileManager.copyUriToFile(uri, tmp)
                tmp
            }
        }
    }

    Scaffold(topBar = { ScanCraftTopBar("PDF Watermark", onBack) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { pdfPicker.launch(arrayOf("application/pdf")) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (sourceFile == null) "Select PDF File" else "PDF Loaded")
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Watermark text (optional if image chosen)") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = { imgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (wmImageFile == null) "Optional: Pick Image Watermark" else "Image Watermark Attached")
            }
            Text("Opacity: ${(opacity * 100).toInt()}%")
            Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.08f..0.85f)
            Text("Rotation: ${rotation.toInt()}°")
            Slider(value = rotation, onValueChange = { rotation = it }, valueRange = -90f..90f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = tiled, onCheckedChange = { tiled = it })
                Text("Repeat / Tiled placement")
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
            Spacer(Modifier.weight(1f))
            Button(
                enabled = sourceFile != null && (text.isNotBlank() || wmImageFile != null) && !isWorking,
                onClick = {
                    val src = sourceFile ?: return@Button
                    isWorking = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                val out = viewModel.repository.fileManager.newExportFile("ScanCraft_Watermarked", "pdf")
                                PdfEngine.applyWatermark(
                                    src, out,
                                    WatermarkConfig(
                                        text = text,
                                        imageFile = wmImageFile,
                                        opacity = opacity,
                                        rotationDegrees = rotation,
                                        tiled = tiled
                                    )
                                )
                            }
                        }
                        isWorking = false
                        res.onSuccess { resultFile = it; Toast.makeText(context, "Watermark applied!", Toast.LENGTH_SHORT).show() }
                            .onFailure { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_LONG).show() }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Apply Watermark") }
        }
    }
}
