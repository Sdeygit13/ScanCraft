package com.suvam.scancraft.ui.screens.home

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.suvam.scancraft.core.cv.ExifHelper
import com.suvam.scancraft.core.cv.ImageEnhancer
import com.suvam.scancraft.core.pdf.PdfEngine
import com.suvam.scancraft.data.local.db.ImageQualityPreset
import com.suvam.scancraft.data.local.storage.AppFileManager
import com.suvam.scancraft.ui.components.PdfExportOptionsDialog
import com.suvam.scancraft.ui.theme.IndiaGreen
import com.suvam.scancraft.ui.theme.Saffron
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class SelectedImageItem(
    val uri: Uri,
    val rotationDeg: Int = 0
)

@Composable
fun ImagesToPdfTab(
    defaultQuality: ImageQualityPreset,
    outputFolderUri: String?,
    fileManager: AppFileManager,
    onRecordExport: (String, String, Long) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedImages by remember { mutableStateOf(listOf<SelectedImageItem>()) }
    var showExportDialog by remember { mutableStateOf(false) }
    var isGenerating by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var generatedPdf by remember { mutableStateOf<File?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 100)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val existing = selectedImages.map { it.uri }.toSet()
            val added = uris.filter { it !in existing }.map { SelectedImageItem(it) }
            selectedImages = selectedImages + added
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${selectedImages.size} image${if (selectedImages.size == 1) "" else "s"} selected",
                style = MaterialTheme.typography.titleMedium
            )
            OutlinedButton(
                onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            ) {
                Icon(Icons.Default.AddPhotoAlternate, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Select Images")
            }
        }

        Spacer(Modifier.height(12.dp))

        if (selectedImages.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.AddPhotoAlternate,
                        null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Select photos to combine into a PDF", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Uses Android Photo Picker — no cloud upload required.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(selectedImages, key = { _, item -> item.uri.toString() }) { index, item ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(0.78f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(2.dp, IndiaGreen, RoundedCornerShape(10.dp))
                    ) {
                        AsyncImage(
                            model = item.uri,
                            contentDescription = "Image ${index + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().rotate(item.rotationDeg.toFloat())
                        )
                        // Order badge
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .size(24.dp)
                                .background(IndiaGreen, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${index + 1}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        // Remove button
                        IconButton(
                            onClick = { selectedImages = selectedImages.filterNot { it.uri == item.uri } },
                            modifier = Modifier.align(Alignment.TopEnd).size(28.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        ) {
                            Icon(Icons.Default.Close, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                        // Rotate & Reorder bar
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.55f)),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        val m = selectedImages.toMutableList()
                                        val tmp = m[index - 1]
                                        m[index - 1] = m[index]
                                        m[index] = tmp
                                        selectedImages = m
                                    }
                                },
                                modifier = Modifier.size(28.dp)
                            ) { Icon(Icons.Default.ArrowBack, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
                            IconButton(
                                onClick = {
                                    selectedImages = selectedImages.mapIndexed { idx, it ->
                                        if (idx == index) it.copy(rotationDeg = (it.rotationDeg + 90) % 360) else it
                                    }
                                },
                                modifier = Modifier.size(28.dp)
                            ) { Icon(Icons.Default.RotateRight, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
                            IconButton(
                                onClick = {
                                    if (index < selectedImages.lastIndex) {
                                        val m = selectedImages.toMutableList()
                                        val tmp = m[index + 1]
                                        m[index + 1] = m[index]
                                        m[index] = tmp
                                        selectedImages = m
                                    }
                                },
                                modifier = Modifier.size(28.dp)
                            ) { Icon(Icons.Default.ArrowForward, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
                        }
                    }
                }
            }
        }

        if (isGenerating) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
        }

        Button(
            onClick = { showExportDialog = true },
            enabled = selectedImages.isNotEmpty() && !isGenerating,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.PictureAsPdf, null)
            Spacer(Modifier.width(8.dp))
            Text("Generate PDF")
        }
    }

    if (showExportDialog) {
        PdfExportOptionsDialog(
            defaultFileName = "ScanCraft_Images",
            defaultQuality = defaultQuality,
            onDismiss = { showExportDialog = false },
            onConfirm = { opts ->
                showExportDialog = false
                isGenerating = true
                progress = 0f
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val tempFiles = selectedImages.map { item ->
                                val tmp = fileManager.newTempFile("jpg")
                                fileManager.copyUriToFile(item.uri, tmp)
                                if (item.rotationDeg != 0) {
                                    val bmp = ExifHelper.decodeOrientedBitmap(tmp, 0)
                                    val rot = ImageEnhancer.rotate(bmp, item.rotationDeg)
                                    fileManager.saveBitmapAtomic(rot, tmp)
                                    if (rot !== bmp) rot.recycle()
                                    bmp.recycle()
                                }
                                tmp
                            }
                            val outFile = fileManager.newExportFile(opts.fileName, "pdf")
                            PdfEngine.createPdfFromImages(tempFiles, outFile, opts) { p -> progress = p }
                            tempFiles.forEach { it.delete() }
                            outFile
                        }
                    }
                    isGenerating = false
                    result.onSuccess { pdf ->
                        generatedPdf = pdf
                    }.onFailure { err ->
                        Toast.makeText(context, "PDF failed: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    generatedPdf?.let { pdf ->
        AlertDialog(
            onDismissRequest = { generatedPdf = null },
            title = { Text("PDF Created") },
            text = { Text("${pdf.name} (${pdf.length() / 1024} KB) is ready offline.") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { fileManager.openFile(pdf, "application/pdf") }) { Text("Open") }
                    TextButton(onClick = {
                        val res = fileManager.saveDocumentToUserDestination(pdf, pdf.name, "application/pdf", outputFolderUri)
                        res.onSuccess {
                            onRecordExport(pdf.name, it.toString(), pdf.length())
                            Toast.makeText(context, "Saved to destination folder", Toast.LENGTH_SHORT).show()
                        }.onFailure { e ->
                            Toast.makeText(context, e.message ?: "Save failed", Toast.LENGTH_LONG).show()
                        }
                    }) { Text("Save") }
                    Button(onClick = { fileManager.shareFile(pdf, "application/pdf") }) { Text("Share") }
                }
            },
            dismissButton = { TextButton(onClick = { generatedPdf = null }) { Text("Done") } }
        )
    }
}
