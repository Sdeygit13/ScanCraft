package com.suvam.scancraft.ui.screens.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.suvam.scancraft.core.cv.ExifHelper
import com.suvam.scancraft.core.ocr.OfflineOcrEngine
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun OcrScreen(
    pageId: String?,
    onBack: () -> Unit,
    viewModel: ToolsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var extractedText by remember { mutableStateOf("") }
    var isWorking by remember { mutableStateOf(false) }

    fun runOcrOnFile(file: File) {
        isWorking = true
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = ExifHelper.decodeOrientedBitmap(file, 1800)
                    val out = OfflineOcrEngine.recognizeText(bmp)
                    bmp.recycle()
                    out.getOrThrow()
                }
            }
            isWorking = false
            res.onSuccess { extractedText = it.ifBlank { "No text detected on this image." } }
                .onFailure { Toast.makeText(context, it.message ?: "OCR failed", Toast.LENGTH_LONG).show() }
        }
    }

    LaunchedEffect(pageId) {
        if (!pageId.isNullOrBlank()) {
            val page = viewModel.repository.getPage(pageId) ?: return@LaunchedEffect
            runOcrOnFile(File(page.renderedPath))
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val tmp = withContext(Dispatchers.IO) {
                val f = viewModel.repository.fileManager.newTempFile("jpg")
                viewModel.repository.fileManager.copyUriToFile(uri, f)
                f
            }
            runOcrOnFile(tmp)
        }
    }

    Scaffold(topBar = { ScanCraftTopBar("Offline OCR", onBack) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (pageId.isNullOrBlank()) {
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Pick Image for OCR") }
            }
            if (isWorking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                SelectionContainer {
                    Text(
                        extractedText.ifBlank { "Extracted text will appear here (100% offline ML Kit OCR)." },
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            if (extractedText.isNotBlank()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("ScanCraft OCR", extractedText))
                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Copy") }
                    Button(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, extractedText)
                            }
                            context.startActivity(Intent.createChooser(send, "Share extracted text"))
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Share") }
                }
            }
        }
    }
}
