package com.suvam.scancraft.ui.screens.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.suvam.scancraft.core.cv.DocumentDetector
import com.suvam.scancraft.core.cv.QuadPoints
import com.suvam.scancraft.data.local.db.ScanFilter
import com.suvam.scancraft.ui.theme.IndiaGreen
import com.suvam.scancraft.ui.theme.Saffron
import java.io.File
import java.util.concurrent.Executors

@Composable
fun CameraScannerScreen(
    initialContainerId: String?,
    replacePageId: String?,
    idCardMode: Boolean,
    onBack: () -> Unit,
    onFinishToContainer: (String) -> Unit,
    onOpenCrop: ((String) -> Unit)? = null,
    viewModel: ScannerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCameraPermission = it }
    LaunchedEffect(Unit) { if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA) }

    var activeContainerId by remember { mutableStateOf(initialContainerId) }
    var capturedCount by remember { mutableIntStateOf(0) }
    var flashEnabled by remember { mutableStateOf(false) }
    var hdEnabled by remember { mutableStateOf(true) }
    var showGrid by remember { mutableStateOf(true) }
    var autoCropEnabled by remember { mutableStateOf(true) }
    var cropAfterScan by remember { mutableStateOf(true) }
    var showFilterPanel by remember { mutableStateOf(false) }
    var showSettingsPanel by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(ScanFilter.MAGIC_COLOR) }
    var currentMode by remember { mutableStateOf(if (idCardMode) "ID Card" else "Docs") }
    var isProcessing by remember { mutableStateOf(false) }

    var detectedQuad by remember { mutableStateOf<QuadPoints?>(null) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var idFrontFile by remember { mutableStateOf<File?>(null) }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { analysisExecutor.shutdown() } }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            isProcessing = true
            val temp = viewModel.repository.fileManager.newTempFile("jpg")
            runCatching { viewModel.repository.fileManager.copyUriToFile(uri, temp) }
                .onSuccess { file ->
                    if (currentMode == "ID Card") {
                        if (idFrontFile == null) {
                            idFrontFile = file; isProcessing = false
                            Toast.makeText(context, "Front captured. Now scan/pick Back side.", Toast.LENGTH_SHORT).show()
                        } else {
                            viewModel.saveIdCardPair(
                                frontFile = idFrontFile!!,
                                backFile = file,
                                filter = selectedFilter,
                                onSaved = { cid -> isProcessing = false; onFinishToContainer(cid) },
                                onError = { msg -> isProcessing = false; Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
                            )
                        }
                    } else {
                        viewModel.saveCapturedFile(
                            containerId = activeContainerId,
                            replacePageId = replacePageId,
                            file = file,
                            filter = selectedFilter,
                            quad = if (autoCropEnabled) null else QuadPoints.fullImage(),
                            onSaved = { cid, pid ->
                                activeContainerId = cid; capturedCount++; isProcessing = false
                                if (cropAfterScan && onOpenCrop != null) onOpenCrop(pid)
                                else onFinishToContainer(cid)
                            },
                            onError = { msg -> isProcessing = false; Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
                        )
                    }
                }
                .onFailure { isProcessing = false; Toast.makeText(context, "Could not import image.", Toast.LENGTH_SHORT).show() }
        }
    }

    if (!hasCameraPermission) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Camera Permission Required", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))
            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Grant Permission") }
            Spacer(Modifier.height(8.dp))
            Button(onClick = onBack) { Text("Back") }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // OKEN-style top control bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
                .padding(top = 34.dp, bottom = 6.dp, start = 4.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
            }
            IconButton(onClick = {
                flashEnabled = !flashEnabled
                cameraRef?.cameraControl?.enableTorch(flashEnabled)
            }) {
                Icon(if (flashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff, "Flash", tint = if (flashEnabled) Saffron else Color.White)
            }
            IconButton(onClick = {
                hdEnabled = !hdEnabled
                Toast.makeText(context, if (hdEnabled) "HD Max Quality ON" else "Standard Quality", Toast.LENGTH_SHORT).show()
            }) {
                Icon(Icons.Default.Hd, "HD Quality", tint = if (hdEnabled) Color(0xFF4ADE80) else Color.White)
            }
            IconButton(onClick = {
                showFilterPanel = !showFilterPanel
                if (showFilterPanel) showSettingsPanel = false
            }) {
                Icon(Icons.Default.FilterVintage, "Filters", tint = if (showFilterPanel) Color(0xFF4ADE80) else Color.White)
            }
            IconButton(onClick = { showGrid = !showGrid }) {
                Icon(Icons.Default.GridOn, "Grid", tint = if (showGrid) Color(0xFF4ADE80) else Color.White)
            }
            IconButton(onClick = {
                showSettingsPanel = !showSettingsPanel
                if (showSettingsPanel) showFilterPanel = false
            }) {
                Icon(Icons.Default.Settings, "Scanner settings", tint = if (showSettingsPanel) Color(0xFF4ADE80) else Color.White)
            }
        }

        // Camera preview area
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                            .setJpegQuality(95)
                            .build()
                        imageCaptureRef = capture

                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        var lastAnalyzeMs = 0L
                        analysis.setAnalyzer(analysisExecutor) { proxy ->
                            val now = System.currentTimeMillis()
                            if (now - lastAnalyzeMs > 300L) {
                                lastAnalyzeMs = now
                                runCatching {
                                    val bmp = proxy.toBitmap()
                                    val det = DocumentDetector.detectDocument(bmp)
                                    detectedQuad = if (det.detected) det.quad else null
                                    bmp.recycle()
                                }
                            }
                            proxy.close()
                        }
                        runCatching {
                            cameraProvider.unbindAll()
                            cameraRef = cameraProvider.bindToLifecycle(
                                lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture, analysis
                            )
                            cameraRef?.cameraControl?.enableTorch(flashEnabled)
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                }
            )

            // Grid + live edge overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (showGrid) {
                    val tw = size.width / 3f; val th = size.height / 3f
                    drawLine(Color.White.copy(alpha = 0.25f), Offset(tw, 0f), Offset(tw, size.height), 1f)
                    drawLine(Color.White.copy(alpha = 0.25f), Offset(tw * 2, 0f), Offset(tw * 2, size.height), 1f)
                    drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, th), Offset(size.width, th), 1f)
                    drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, th * 2), Offset(size.width, th * 2), 1f)
                }
                detectedQuad?.let { q ->
                    val path = Path().apply {
                        moveTo(q.topLeft.x * size.width, q.topLeft.y * size.height)
                        lineTo(q.topRight.x * size.width, q.topRight.y * size.height)
                        lineTo(q.bottomRight.x * size.width, q.bottomRight.y * size.height)
                        lineTo(q.bottomLeft.x * size.width, q.bottomLeft.y * size.height)
                        close()
                    }
                    drawPath(path, IndiaGreen.copy(alpha = 0.16f))
                    drawPath(path, Color(0xFF4ADE80), style = Stroke(width = 3.dp.toPx()))
                }
            }

            // OKEN-style Filter selector overlay
            if (showFilterPanel) {
                Surface(
                    color = Color(0xE622262E),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.align(Alignment.TopCenter).padding(16.dp).fillMaxWidth()
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(ScanFilter.entries) { filter ->
                            val selected = selectedFilter == filter
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) IndiaGreen.copy(alpha = 0.28f) else Color(0xFF313640))
                                    .border(if (selected) 2.dp else 1.dp, if (selected) Color(0xFF4ADE80) else Color.Transparent, RoundedCornerShape(10.dp))
                                    .clickable { selectedFilter = filter; showFilterPanel = false }
                                    .padding(vertical = 10.dp, horizontal = 6.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, null, tint = if (selected) Color(0xFF4ADE80) else Color.White, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.height(4.dp))
                                Text(filter.label, color = if (selected) Color(0xFF4ADE80) else Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // OKEN-style Settings dropdown overlay
            if (showSettingsPanel) {
                Surface(
                    color = Color(0xEE181B20),
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Auto crop images", color = Color.White, style = MaterialTheme.typography.bodyLarge)
                            Switch(checked = autoCropEnabled, onCheckedChange = { autoCropEnabled = it })
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Crop images after each scan", color = Color.White, style = MaterialTheme.typography.bodyLarge)
                            Switch(checked = cropAfterScan, onCheckedChange = { cropAfterScan = it })
                        }
                    }
                }
            }
        }

        // Bottom mode strip + shutter + import (OKEN layout)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
                .padding(top = 10.dp, bottom = 26.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf("Docs", "ID Card").forEach { mode ->
                    val active = currentMode == mode
                    Text(
                        text = if (mode == "ID Card" && idFrontFile != null) "ID Back" else mode,
                        color = if (active) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.78f),
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.clickable { currentMode = mode }.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Done button when batch pages exist
                Box(modifier = Modifier.width(88.dp), contentAlignment = Alignment.CenterStart) {
                    if (activeContainerId != null && capturedCount > 0) {
                        Surface(
                            color = IndiaGreen,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.clickable { onFinishToContainer(activeContainerId!!) }
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text(" $capturedCount", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Crisp white double-ring shutter button
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .border(3.5.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .background(if (isProcessing) Color.Gray else Color.White, CircleShape)
                        .clickable(enabled = !isProcessing) {
                            val capture = imageCaptureRef ?: return@clickable
                            isProcessing = true
                            val tempFile = viewModel.repository.fileManager.newTempFile("jpg")
                            val opts = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                            capture.takePicture(
                                opts,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                        if (currentMode == "ID Card") {
                                            if (idFrontFile == null) {
                                                idFrontFile = tempFile; isProcessing = false
                                                Toast.makeText(context, "Front saved. Now capture Back side.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                viewModel.saveIdCardPair(
                                                    frontFile = idFrontFile!!,
                                                    backFile = tempFile,
                                                    filter = selectedFilter,
                                                    onSaved = { cid -> isProcessing = false; onFinishToContainer(cid) },
                                                    onError = { msg -> isProcessing = false; Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
                                                )
                                            }
                                        } else {
                                            viewModel.saveCapturedFile(
                                                containerId = activeContainerId,
                                                replacePageId = replacePageId,
                                                file = tempFile,
                                                filter = selectedFilter,
                                                quad = if (autoCropEnabled) detectedQuad else QuadPoints.fullImage(),
                                                onSaved = { cid, pid ->
                                                    activeContainerId = cid; capturedCount++; isProcessing = false
                                                    if (cropAfterScan && onOpenCrop != null) onOpenCrop(pid)
                                                    else if (replacePageId != null) onFinishToContainer(cid)
                                                },
                                                onError = { msg -> isProcessing = false; Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
                                            )
                                        }
                                    }

                                    override fun onError(exc: ImageCaptureException) {
                                        isProcessing = false
                                        Toast.makeText(context, "Capture failed: ${exc.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isProcessing) CircularProgressIndicator(color = IndiaGreen, modifier = Modifier.size(28.dp))
                }

                // Import from gallery button
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(88.dp)
                        .clickable { galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                ) {
                    Icon(Icons.Default.PhotoLibrary, "Import", tint = Color.White, modifier = Modifier.size(26.dp))
                    Text("Import", color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
