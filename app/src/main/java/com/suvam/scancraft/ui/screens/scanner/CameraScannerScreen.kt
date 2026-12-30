package com.suvam.scancraft.ui.screens.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
    viewModel: ScannerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    var activeContainerId by remember { mutableStateOf(initialContainerId) }
    var capturedCount by remember { mutableIntStateOf(0) }
    var batchMode by remember { mutableStateOf(!idCardMode && replacePageId == null) }
    var flashEnabled by remember { mutableStateOf(false) }
    var showGrid by remember { mutableStateOf(true) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(ScanFilter.MAGIC_WHITE) }
    var isProcessing by remember { mutableStateOf(false) }

    var detectedQuad by remember { mutableStateOf<QuadPoints?>(null) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }

    // ID card capture state
    var idFrontFile by remember { mutableStateOf<File?>(null) }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isProcessing = true
            val temp = viewModel.repository.fileManager.newTempFile("jpg")
            runCatching { viewModel.repository.fileManager.copyUriToFile(uri, temp) }
                .onSuccess { file ->
                    if (idCardMode) {
                        if (idFrontFile == null) {
                            idFrontFile = file
                            isProcessing = false
                            Toast.makeText(context, "Front captured. Now scan/pick Back side.", Toast.LENGTH_SHORT).show()
                        } else {
                            viewModel.saveIdCardPair(
                                frontFile = idFrontFile!!,
                                backFile = file,
                                filter = selectedFilter,
                                onSaved = { cid ->
                                    isProcessing = false
                                    onFinishToContainer(cid)
                                },
                                onError = { msg ->
                                    isProcessing = false
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    } else {
                        viewModel.saveCapturedFile(
                            containerId = activeContainerId,
                            replacePageId = replacePageId,
                            file = file,
                            filter = selectedFilter,
                            quad = null,
                            onSaved = { cid, _ ->
                                activeContainerId = cid
                                capturedCount++
                                isProcessing = false
                                if (!batchMode || replacePageId != null) {
                                    onFinishToContainer(cid)
                                }
                            },
                            onError = { msg ->
                                isProcessing = false
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        )
                    }
                }
                .onFailure {
                    isProcessing = false
                    Toast.makeText(context, "Could not import image.", Toast.LENGTH_SHORT).show()
                }
        }
    }

    if (!hasCameraPermission) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Camera Permission Required", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                "ScanCraft uses your camera strictly offline to scan documents. No photos leave your device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                Text("Grant Camera Permission")
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = onBack) { Text("Back") }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    imageCaptureRef = capture

                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    var lastAnalyzeMs = 0L
                    analysis.setAnalyzer(analysisExecutor) { proxy ->
                        val now = System.currentTimeMillis()
                        if (now - lastAnalyzeMs > 320L) {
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

                    val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                    runCatching {
                        cameraProvider.unbindAll()
                        cameraRef = cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
                        cameraRef?.cameraControl?.enableTorch(flashEnabled)
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            }
        )

        // Real-time document edge overlay & optional rule-of-thirds grid
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (showGrid) {
                val thirdW = size.width / 3f
                val thirdH = size.height / 3f
                drawLine(Color.White.copy(alpha = 0.25f), Offset(thirdW, 0f), Offset(thirdW, size.height), 1f)
                drawLine(Color.White.copy(alpha = 0.25f), Offset(thirdW * 2, 0f), Offset(thirdW * 2, size.height), 1f)
                drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, thirdH), Offset(size.width, thirdH), 1f)
                drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, thirdH * 2), Offset(size.width, thirdH * 2), 1f)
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
                drawPath(path, Saffron, style = Stroke(width = 4.dp.toPx()))
            }
        }

        // Top toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(top = 36.dp, bottom = 10.dp, start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
            }
            Text(
                when {
                    idCardMode && idFrontFile == null -> "ID Card: Front Side"
                    idCardMode -> "ID Card: Back Side"
                    detectedQuad != null -> "Document detected"
                    else -> "Align document in frame"
                },
                color = if (detectedQuad != null) Color(0xFFB7F4AF) else Color.White,
                style = MaterialTheme.typography.titleMedium
            )
            Row {
                IconButton(onClick = { showGrid = !showGrid }) {
                    Icon(Icons.Default.GridOn, "Grid", tint = if (showGrid) Saffron else Color.White)
                }
                IconButton(onClick = {
                    flashEnabled = !flashEnabled
                    cameraRef?.cameraControl?.enableTorch(flashEnabled)
                }) {
                    Icon(if (flashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff, "Flash", tint = Color.White)
                }
                IconButton(onClick = { useFrontCamera = !useFrontCamera }) {
                    Icon(Icons.Default.Cameraswitch, "Switch camera", tint = Color.White)
                }
            }
        }

        // Bottom controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Filter quick selector
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScanFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            if (!idCardMode && replacePageId == null) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = !batchMode,
                        onClick = { batchMode = false },
                        label = { Text("Single") }
                    )
                    FilterChip(
                        selected = batchMode,
                        onClick = { batchMode = true },
                        label = { Text("Batch ($capturedCount)") }
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(
                    onClick = {
                        galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Icon(Icons.Default.PhotoLibrary, "Import gallery", tint = Color.White, modifier = Modifier.size(30.dp))
                }

                // Shutter button
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .background(if (isProcessing) Color.Gray else Saffron, CircleShape)
                        .clickable(enabled = !isProcessing) {
                            val capture = imageCaptureRef ?: return@clickable
                            isProcessing = true
                            val tempFile = viewModel.repository.fileManager.newTempFile("jpg")
                            val opts = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                            capture.takePicture(
                                opts,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        if (idCardMode) {
                                            if (idFrontFile == null) {
                                                idFrontFile = tempFile
                                                isProcessing = false
                                                Toast.makeText(context, "Front captured. Now scan Back side.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                viewModel.saveIdCardPair(
                                                    frontFile = idFrontFile!!,
                                                    backFile = tempFile,
                                                    filter = selectedFilter,
                                                    onSaved = { cid ->
                                                        isProcessing = false
                                                        onFinishToContainer(cid)
                                                    },
                                                    onError = { msg ->
                                                        isProcessing = false
                                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                    }
                                                )
                                            }
                                        } else {
                                            viewModel.saveCapturedFile(
                                                containerId = activeContainerId,
                                                replacePageId = replacePageId,
                                                file = tempFile,
                                                filter = selectedFilter,
                                                quad = detectedQuad,
                                                onSaved = { cid, _ ->
                                                    activeContainerId = cid
                                                    capturedCount++
                                                    isProcessing = false
                                                    if (!batchMode || replacePageId != null) {
                                                        onFinishToContainer(cid)
                                                    }
                                                },
                                                onError = { msg ->
                                                    isProcessing = false
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                }
                                            )
                                        }
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        isProcessing = false
                                        Toast.makeText(context, "Capture failed: ${exception.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isProcessing) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp))
                }

                if (batchMode && activeContainerId != null && capturedCount > 0) {
                    Surface(
                        color = IndiaGreen,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.clickable { onFinishToContainer(activeContainerId!!) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Done ($capturedCount)", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }
        }
    }
}
