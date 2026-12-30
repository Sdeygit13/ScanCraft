package com.suvam.scancraft.ui.screens.home

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.core.content.ContextCompat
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

@Composable
fun ImagesToPdfTab(
    defaultQuality: ImageQualityPreset,
    outputFolderUri: String?,
    fileManager: AppFileManager,
    onRecordExport: (String, String, Long) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val mediaPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, mediaPermission) == PackageManager.PERMISSION_GRANTED)
    }
    var devicePhotos by remember { mutableStateOf(listOf<Uri>()) }
    var selectedOrder by remember { mutableStateOf(listOf<Uri>()) }
    val rotations = remember { mutableStateMapOf<Uri, Int>() }
    var showExportDialog by remember { mutableStateOf(false) }
    var isGenerating by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var generatedPdf by remember { mutableStateOf<File?>(null) }

    suspend fun loadAllPhotos() {
        devicePhotos = withContext(Dispatchers.IO) {
            val list = mutableListOf<Uri>()
            val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val projection = arrayOf(MediaStore.Images.Media._ID)
            val sort = "${MediaStore.Images.Media.DATE_ADDED} DESC"
            context.contentResolver.query(collection, projection, null, null, sort)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    list.add(ContentUris.withAppendedId(collection, id))
                }
            }
            list
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) scope.launch { loadAllPhotos() }
    }

    LaunchedEffect(Unit) {
        if (hasPermission) {
            loadAllPhotos()
        } else {
            permissionLauncher.launch(mediaPermission)
        }
    }

    if (!hasPermission) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Allow Photo Access", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                "Grant local media permission so ScanCraft can display all your device photos here for instant offline PDF creation.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(18.dp))
            Button(onClick = { permissionLauncher.launch(mediaPermission) }) {
                Text("Allow All Images")
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${selectedOrder.size} selected  •  ${devicePhotos.size} photos",
                style = MaterialTheme.typography.titleMedium
            )
            Row {
                if (selectedOrder.isNotEmpty()) {
                    TextButton(onClick = { selectedOrder = emptyList() }) { Text("Clear") }
                }
                IconButton(onClick = { scope.launch { loadAllPhotos() } }) {
                    Icon(Icons.Default.Refresh, "Refresh photos")
                }
            }
        }

        if (devicePhotos.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No images found on device.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(devicePhotos, key = { it.toString() }) { uri ->
                    val orderIdx = selectedOrder.indexOf(uri)
                    val isSelected = orderIdx >= 0
                    val rot = rotations[uri] ?: 0

                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .border(
                                width = if (isSelected) 3.dp else 0.dp,
                                color = if (isSelected) IndiaGreen else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                selectedOrder = if (isSelected) selectedOrder - uri else selectedOrder + uri
                            }
                    ) {
                        AsyncImage(
                            model = uri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().rotate(rot.toFloat())
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(24.dp)
                                    .background(IndiaGreen, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "${orderIdx + 1}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            IconButton(
                                onClick = { rotations[uri] = (rot + 90) % 360 },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .size(26.dp)
                                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                            ) {
                                Icon(Icons.Default.RotateRight, "Rotate", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .border(1.5.dp, Color.White, CircleShape)
                                    .background(Color.Black.copy(alpha = 0.25f), CircleShape)
                            )
                        }
                    }
                }
            }
        }

        if (isGenerating) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
        }

        Button(
            onClick = { showExportDialog = true },
            enabled = selectedOrder.isNotEmpty() && !isGenerating,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        ) {
            Icon(Icons.Default.PictureAsPdf, null)
            Spacer(Modifier.width(8.dp))
            Text("Create PDF (${selectedOrder.size})")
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
                            val tempFiles = selectedOrder.map { uri ->
                                val tmp = fileManager.newTempFile("jpg")
                                fileManager.copyUriToFile(uri, tmp)
                                val r = rotations[uri] ?: 0
                                if (r != 0) {
                                    val bmp = ExifHelper.decodeOrientedBitmap(tmp, 0)
                                    val rotBmp = ImageEnhancer.rotate(bmp, r)
                                    fileManager.saveBitmapAtomic(rotBmp, tmp)
                                    if (rotBmp !== bmp) rotBmp.recycle()
                                    bmp.recycle()
                                }
                                tmp
                            }
                            val outFile = fileManager.newExportFile(opts.fileName, "pdf")
                            PdfEngine.createPdfFromImages(tempFiles, outFile, opts) { progress = it }
                            tempFiles.forEach { it.delete() }
                            outFile
                        }
                    }
                    isGenerating = false
                    result.onSuccess { generatedPdf = it }
                        .onFailure { Toast.makeText(context, "PDF failed: ${it.message}", Toast.LENGTH_LONG).show() }
                }
            }
        )
    }

    generatedPdf?.let { pdf ->
        AlertDialog(
            onDismissRequest = { generatedPdf = null },
            title = { Text("PDF Created") },
            text = { Text("${pdf.name} (${pdf.length() / 1024} KB)") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { fileManager.openFile(pdf, "application/pdf") }) { Text("Open") }
                    TextButton(onClick = {
                        fileManager.saveDocumentToUserDestination(pdf, pdf.name, "application/pdf", outputFolderUri)
                            .onSuccess {
                                onRecordExport(pdf.name, it.toString(), pdf.length())
                                Toast.makeText(context, "Saved!", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure { Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_LONG).show() }
                    }) { Text("Save") }
                    Button(onClick = { fileManager.shareFile(pdf, "application/pdf") }) { Text("Share") }
                }
            },
            dismissButton = { TextButton(onClick = { generatedPdf = null }) { Text("Done") } }
        )
    }
}
