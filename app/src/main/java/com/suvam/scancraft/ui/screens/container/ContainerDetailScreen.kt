package com.suvam.scancraft.ui.screens.container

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
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.suvam.scancraft.core.cv.ExifHelper
import com.suvam.scancraft.core.pdf.PdfEngine
import com.suvam.scancraft.data.local.db.DocumentContainerEntity
import com.suvam.scancraft.data.local.db.ScanFilter
import com.suvam.scancraft.data.local.db.ScannedPageEntity
import com.suvam.scancraft.data.local.prefs.AppSettingsState
import com.suvam.scancraft.data.local.prefs.SettingsDataStore
import com.suvam.scancraft.data.repository.DocumentRepository
import com.suvam.scancraft.ui.components.PdfExportOptionsDialog
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import com.suvam.scancraft.ui.theme.IndiaGreen
import com.suvam.scancraft.ui.theme.NavyBlue
import com.suvam.scancraft.ui.theme.Saffron
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@HiltViewModel
class ContainerDetailViewModel @Inject constructor(
    val repository: DocumentRepository,
    settingsDataStore: SettingsDataStore
) : ViewModel() {
    val settings: StateFlow<AppSettingsState> = settingsDataStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettingsState())

    fun observeContainer(id: String): Flow<DocumentContainerEntity?> = repository.observeContainer(id)
    fun observePages(id: String): Flow<List<ScannedPageEntity>> = repository.observePages(id)
}

@Composable
fun ContainerDetailScreen(
    containerId: String,
    onBack: () -> Unit,
    onAddFromCamera: () -> Unit,
    onOpenPage: (String) -> Unit,
    onRecropPage: (String) -> Unit,
    onRetakePage: (String) -> Unit,
    onOpenOcr: (String) -> Unit,
    viewModel: ContainerDetailViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val container by viewModel.observeContainer(containerId).collectAsState(initial = null)
    val pages by viewModel.observePages(containerId).collectAsState(initial = emptyList())
    val settings by viewModel.settings.collectAsState()

    var showExportDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var exportedFile by remember { mutableStateOf<File?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                withContext(Dispatchers.IO) {
                    uris.forEach { uri ->
                        val tmp = viewModel.repository.fileManager.newTempFile("jpg")
                        runCatching {
                            viewModel.repository.fileManager.copyUriToFile(uri, tmp)
                            val bmp = ExifHelper.decodeOrientedBitmap(tmp, 0)
                            viewModel.repository.addPageFromBitmap(
                                containerId = containerId,
                                sourceBitmap = bmp,
                                filter = ScanFilter.MAGIC_COLOR,
                                quality = settings.imageQuality
                            )
                            bmp.recycle()
                            tmp.delete()
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            ScanCraftTopBar(
                title = container?.name ?: "Document",
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Icon(Icons.Default.AddPhotoAlternate, "Add from gallery") }
                    IconButton(
                        enabled = pages.isNotEmpty(),
                        onClick = { showExportDialog = true }
                    ) { Icon(Icons.Default.PictureAsPdf, "Export PDF", tint = Saffron) }
                    IconButton(
                        enabled = pages.isNotEmpty(),
                        onClick = {
                            val files = pages.map { File(it.renderedPath) }.filter { it.exists() }
                            viewModel.repository.fileManager.shareMultipleFiles(files, "image/jpeg", "Share images")
                        }
                    ) { Icon(Icons.Default.Share, "Share images") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddFromCamera,
                containerColor = Saffron
            ) {
                Icon(Icons.Default.AddAPhoto, "Add page from camera")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (isExporting) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
            if (pages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No pages yet. Tap the camera button to add a page.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(pages, key = { _, p -> p.id }) { index, page ->
                        var menuOpen by remember { mutableStateOf(false) }
                        Box(
                            modifier = Modifier
                                .aspectRatio(0.74f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable { onOpenPage(page.id) }
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(File(page.thumbnailPath)).memoryCacheKey("${page.id}_${page.modifiedAt}_thumb").diskCacheKey("${page.id}_${page.modifiedAt}_thumb").crossfade(false).build(),
                                contentDescription = "Page ${index + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                                    .size(26.dp)
                                    .background(NavyBlue, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${index + 1}", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                            }
                            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier.size(32.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape)
                                ) { Icon(Icons.Default.MoreVert, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(text = { Text("Crop") }, leadingIcon = { Icon(Icons.Default.Crop, null) }, onClick = { menuOpen = false; onRecropPage(page.id) })
                                    DropdownMenuItem(text = { Text("Rotate 90°") }, leadingIcon = { Icon(Icons.Default.RotateRight, null) }, onClick = {
                                        menuOpen = false
                                        scope.launch { viewModel.repository.rerenderPage(page.id, newRotationDegrees = (page.rotationDegrees + 90) % 360, quality = settings.imageQuality) }
                                    })
                                    DropdownMenuItem(text = { Text("Retake") }, leadingIcon = { Icon(Icons.Default.AddAPhoto, null) }, onClick = { menuOpen = false; onRetakePage(page.id) })
                                    DropdownMenuItem(text = { Text("Extract Text (OCR)") }, leadingIcon = { Icon(Icons.Default.TextSnippet, null) }, onClick = { menuOpen = false; onOpenOcr(page.id) })
                                    DropdownMenuItem(text = { Text("Duplicate") }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) }, onClick = {
                                        menuOpen = false
                                        scope.launch { viewModel.repository.duplicatePage(page) }
                                    })
                                    DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Default.Delete, null) }, onClick = {
                                        menuOpen = false
                                        scope.launch { viewModel.repository.deletePage(page) }
                                    })
                                }
                            }
                            // Reorder controls
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                IconButton(
                                    enabled = index > 0,
                                    onClick = {
                                        val ids = pages.map { it.id }.toMutableList()
                                        val tmp = ids[index - 1]
                                        ids[index - 1] = ids[index]
                                        ids[index] = tmp
                                        scope.launch { viewModel.repository.reorderPages(containerId, ids) }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) { Icon(Icons.Default.ArrowBack, null, tint = if (index > 0) Color.White else Color.Gray, modifier = Modifier.size(16.dp)) }
                                Text(
                                    page.filter.replace("_", " "),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                IconButton(
                                    enabled = index < pages.lastIndex,
                                    onClick = {
                                        val ids = pages.map { it.id }.toMutableList()
                                        val tmp = ids[index + 1]
                                        ids[index + 1] = ids[index]
                                        ids[index] = tmp
                                        scope.launch { viewModel.repository.reorderPages(containerId, ids) }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) { Icon(Icons.Default.ArrowForward, null, tint = if (index < pages.lastIndex) Color.White else Color.Gray, modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExportDialog) {
        PdfExportOptionsDialog(
            defaultFileName = container?.name ?: "ScanCraft_Doc",
            defaultQuality = settings.imageQuality,
            includeA3 = false,
            onDismiss = { showExportDialog = false },
            onConfirm = { opts ->
                showExportDialog = false
                isExporting = true
                progress = 0f
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val outFile = viewModel.repository.fileManager.newExportFile(opts.fileName, "pdf")
                            PdfEngine.createPdfFromImages(
                                imageFiles = pages.map { File(it.renderedPath) },
                                outputFile = outFile,
                                options = opts,
                                onProgress = { p -> progress = p }
                            )
                        }
                    }
                    isExporting = false
                    result.onSuccess { pdf -> exportedFile = pdf }
                        .onFailure { err -> Toast.makeText(context, "Export failed: ${err.message}", Toast.LENGTH_LONG).show() }
                }
            }
        )
    }

    exportedFile?.let { pdf ->
        AlertDialog(
            onDismissRequest = { exportedFile = null },
            title = { Text("Export Successful") },
            text = { Text("${pdf.name} (${pdf.length() / 1024} KB)") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { viewModel.repository.fileManager.openFile(pdf, "application/pdf") }) { Text("Open") }
                    TextButton(onClick = {
                        viewModel.repository.fileManager.saveDocumentToUserDestination(pdf, pdf.name, "application/pdf", settings.outputFolderUri)
                            .onSuccess { Toast.makeText(context, "Saved!", Toast.LENGTH_SHORT).show() }
                            .onFailure { Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_LONG).show() }
                    }) { Text("Save") }
                    Button(onClick = { viewModel.repository.fileManager.shareFile(pdf, "application/pdf") }) { Text("Share") }
                }
            },
            dismissButton = { TextButton(onClick = { exportedFile = null }) { Text("Done") } }
        )
    }
}
