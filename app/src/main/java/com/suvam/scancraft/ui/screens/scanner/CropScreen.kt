package com.suvam.scancraft.ui.screens.scanner

import android.graphics.Bitmap
import android.graphics.PointF
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.suvam.scancraft.core.cv.DocumentDetector
import com.suvam.scancraft.core.cv.ExifHelper
import com.suvam.scancraft.core.cv.QuadPoints
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import com.suvam.scancraft.ui.theme.IndiaGreen
import com.suvam.scancraft.ui.theme.Saffron
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot

@Composable
fun CropScreen(
    pageId: String,
    onBack: () -> Unit,
    viewModel: ScannerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var quad by remember { mutableStateOf(QuadPoints.fullImage()) }
    var rotationDeg by remember { mutableIntStateOf(0) }
    var activeCorner by remember { mutableStateOf<Int?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(pageId) {
        val page = viewModel.repository.getPage(pageId) ?: return@LaunchedEffect
        quad = viewModel.repository.parseQuad(page.cropPointsJson)
        rotationDeg = page.rotationDegrees
        originalBitmap = withContext(Dispatchers.IO) {
            File(page.originalPath).takeIf { it.exists() }?.let { ExifHelper.decodeOrientedBitmap(it, 1600) }
        }
    }

    Scaffold(
        topBar = {
            ScanCraftTopBar(
                title = "Adjust Crop",
                onBack = onBack,
                actions = {
                    IconButton(
                        enabled = !isSaving && originalBitmap != null,
                        onClick = {
                            if (!quad.isValidConvexQuad()) {
                                Toast.makeText(context, "Invalid crop area. Drag corners into a convex shape.", Toast.LENGTH_SHORT).show()
                                return@IconButton
                            }
                            isSaving = true
                            scope.launch {
                                viewModel.repository.rerenderPage(
                                    pageId = pageId,
                                    newQuad = quad,
                                    newRotationDegrees = rotationDeg
                                )
                                isSaving = false
                                onBack()
                            }
                        }
                    ) {
                        if (isSaving) CircularProgressIndicator() else Icon(Icons.Default.Check, "Confirm crop", tint = IndiaGreen)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFF101318))
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .onSizeChanged { boxSize = it },
                contentAlignment = Alignment.Center
            ) {
                val bmp = originalBitmap
                if (bmp == null) {
                    CircularProgressIndicator(color = Saffron)
                } else {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Crop preview",
                        modifier = Modifier.fillMaxSize()
                    )
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(boxSize) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        if (boxSize.width == 0 || boxSize.height == 0) return@detectDragGestures
                                        val pts = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
                                        val hit = pts.mapIndexed { idx, p ->
                                            idx to hypot(p.x * boxSize.width - start.x, p.y * boxSize.height - start.y)
                                        }.minByOrNull { it.second }
                                        activeCorner = if (hit != null && hit.second < 96f) hit.first else null
                                    },
                                    onDragEnd = { activeCorner = null },
                                    onDragCancel = { activeCorner = null },
                                    onDrag = { change, _ ->
                                        val idx = activeCorner ?: return@detectDragGestures
                                        if (boxSize.width == 0 || boxSize.height == 0) return@detectDragGestures
                                        change.consume()
                                        val nx = (change.position.x / boxSize.width).coerceIn(0f, 1f)
                                        val ny = (change.position.y / boxSize.height).coerceIn(0f, 1f)
                                        val np = PointF(nx, ny)
                                        val candidate = when (idx) {
                                            0 -> quad.copy(topLeft = np)
                                            1 -> quad.copy(topRight = np)
                                            2 -> quad.copy(bottomRight = np)
                                            else -> quad.copy(bottomLeft = np)
                                        }
                                        if (candidate.isValidConvexQuad()) quad = candidate
                                    }
                                )
                            }
                    ) {
                        val pts = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft).map {
                            Offset(it.x * size.width, it.y * size.height)
                        }
                        val path = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            lineTo(pts[1].x, pts[1].y)
                            lineTo(pts[2].x, pts[2].y)
                            lineTo(pts[3].x, pts[3].y)
                            close()
                        }
                        drawPath(path, Saffron.copy(alpha = 0.14f))
                        drawPath(path, Saffron, style = Stroke(width = 3.dp.toPx()))
                        pts.forEachIndexed { idx, offset ->
                            drawCircle(
                                color = if (activeCorner == idx) IndiaGreen else Color.White,
                                radius = 12.dp.toPx(),
                                center = offset
                            )
                            drawCircle(
                                color = Saffron,
                                radius = 12.dp.toPx(),
                                center = offset,
                                style = Stroke(width = 3.dp.toPx())
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { rotationDeg = (rotationDeg + 270) % 360 }) {
                    Icon(Icons.Default.RotateLeft, null)
                    Text(" Left")
                }
                TextButton(onClick = { rotationDeg = (rotationDeg + 90) % 360 }) {
                    Icon(Icons.Default.RotateRight, null)
                    Text(" Right")
                }
                TextButton(onClick = {
                    originalBitmap?.let { bmp ->
                        quad = DocumentDetector.detectDocument(bmp).quad
                    }
                }) {
                    Icon(Icons.Default.AutoFixHigh, null)
                    Text(" Auto")
                }
                TextButton(onClick = { quad = QuadPoints.fullImage() }) {
                    Icon(Icons.Default.CropFree, null)
                    Text(" Full")
                }
            }
        }
    }
}
