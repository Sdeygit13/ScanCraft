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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.suvam.scancraft.core.cv.DocumentDetector
import com.suvam.scancraft.core.cv.ExifHelper
import com.suvam.scancraft.core.cv.ImageEnhancer
import com.suvam.scancraft.core.cv.QuadPoints
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import com.suvam.scancraft.ui.theme.IndiaGreen
import com.suvam.scancraft.ui.theme.Saffron
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot

/**
 * Computes the EXACT rendered rectangle of an image drawn with ContentScale.Fit
 * inside a container of size [boxSize]. This prevents the letterbox coordinate offset bug.
 */
private fun computeFitRect(imgW: Int, imgH: Int, boxSize: IntSize): Rect {
    if (imgW <= 0 || imgH <= 0 || boxSize.width <= 0 || boxSize.height <= 0) {
        return Rect(0f, 0f, boxSize.width.toFloat(), boxSize.height.toFloat())
    }
    val imgAspect = imgW.toFloat() / imgH.toFloat()
    val boxAspect = boxSize.width.toFloat() / boxSize.height.toFloat()
    val drawW: Float
    val drawH: Float
    if (imgAspect > boxAspect) {
        drawW = boxSize.width.toFloat()
        drawH = drawW / imgAspect
    } else {
        drawH = boxSize.height.toFloat()
        drawW = drawH * imgAspect
    }
    val left = (boxSize.width - drawW) / 2f
    val top = (boxSize.height - drawH) / 2f
    return Rect(left, top, left + drawW, top + drawH)
}

@Composable
fun CropScreen(
    pageId: String,
    onBack: () -> Unit,
    viewModel: ScannerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var baseOriginal by remember { mutableStateOf<Bitmap?>(null) }
    var displayBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var quad by remember { mutableStateOf(QuadPoints.fullImage()) }
    var rotationDeg by remember { mutableIntStateOf(0) }
    var activeHandle by remember { mutableStateOf<Int?>(null) } // 0..3 corners, 4..7 edge midpoints
    var dragPos by remember { mutableStateOf<Offset?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(pageId) {
        val page = viewModel.repository.getPage(pageId) ?: return@LaunchedEffect
        quad = viewModel.repository.parseQuad(page.cropPointsJson)
        rotationDeg = page.rotationDegrees
        val decoded = withContext(Dispatchers.IO) {
            File(page.originalPath).takeIf { it.exists() }?.let { ExifHelper.decodeOrientedBitmap(it, 1800) }
        }
        baseOriginal = decoded
        displayBitmap = decoded?.let { ImageEnhancer.rotate(it, rotationDeg) }
    }

    LaunchedEffect(rotationDeg, baseOriginal) {
        val src = baseOriginal ?: return@LaunchedEffect
        displayBitmap = withContext(Dispatchers.Default) {
            ImageEnhancer.rotate(src, rotationDeg)
        }
    }

    val fitRect = remember(displayBitmap, boxSize) {
        val bmp = displayBitmap
        if (bmp != null) computeFitRect(bmp.width, bmp.height, boxSize) else Rect.Zero
    }

    Scaffold(
        topBar = {
            ScanCraftTopBar(
                title = "Adjust Crop",
                onBack = onBack,
                actions = {
                    IconButton(
                        enabled = !isSaving && displayBitmap != null,
                        onClick = {
                            if (!quad.isValidConvexQuad()) {
                                Toast.makeText(context, "Invalid crop shape. Keep corners in a convex rectangle.", Toast.LENGTH_SHORT).show()
                                return@IconButton
                            }
                            isSaving = true
                            scope.launch {
                                val updated = viewModel.repository.rerenderPage(
                                    pageId = pageId,
                                    newQuad = quad,
                                    newRotationDegrees = rotationDeg
                                )
                                isSaving = false
                                if (updated != null) {
                                    Toast.makeText(context, "Crop applied", Toast.LENGTH_SHORT).show()
                                    onBack()
                                } else {
                                    Toast.makeText(context, "Failed to apply crop. Please try again.", Toast.LENGTH_LONG).show()
                                }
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
                val bmp = displayBitmap
                if (bmp == null) {
                    CircularProgressIndicator(color = Saffron)
                } else {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Crop preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(fitRect) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        if (fitRect.width <= 1f || fitRect.height <= 1f) return@detectDragGestures
                                        fun toPx(p: PointF) = Offset(
                                            fitRect.left + p.x * fitRect.width,
                                            fitRect.top + p.y * fitRect.height
                                        )
                                        val c = listOf(toPx(quad.topLeft), toPx(quad.topRight), toPx(quad.bottomRight), toPx(quad.bottomLeft))
                                        val mids = listOf(
                                            Offset((c[0].x + c[1].x) / 2f, (c[0].y + c[1].y) / 2f),
                                            Offset((c[1].x + c[2].x) / 2f, (c[1].y + c[2].y) / 2f),
                                            Offset((c[2].x + c[3].x) / 2f, (c[2].y + c[3].y) / 2f),
                                            Offset((c[3].x + c[0].x) / 2f, (c[3].y + c[0].y) / 2f)
                                        )
                                        val all = c + mids
                                        val hit = all.mapIndexed { idx, pt ->
                                            idx to hypot(pt.x - start.x, pt.y - start.y)
                                        }.minByOrNull { it.second }
                                        activeHandle = if (hit != null && hit.second < 96f) hit.first else null
                                        dragPos = if (activeHandle != null) start else null
                                    },
                                    onDragEnd = { activeHandle = null; dragPos = null },
                                    onDragCancel = { activeHandle = null; dragPos = null },
                                    onDrag = { change, dragAmount ->
                                        val idx = activeHandle ?: return@detectDragGestures
                                        if (fitRect.width <= 1f || fitRect.height <= 1f) return@detectDragGestures
                                        change.consume()
                                        dragPos = change.position
                                        val nx = ((change.position.x - fitRect.left) / fitRect.width).coerceIn(0f, 1f)
                                        val ny = ((change.position.y - fitRect.top) / fitRect.height).coerceIn(0f, 1f)
                                        val dx = dragAmount.x / fitRect.width
                                        val dy = dragAmount.y / fitRect.height

                                        val candidate = when (idx) {
                                            0 -> quad.copy(topLeft = PointF(nx, ny))
                                            1 -> quad.copy(topRight = PointF(nx, ny))
                                            2 -> quad.copy(bottomRight = PointF(nx, ny))
                                            3 -> quad.copy(bottomLeft = PointF(nx, ny))
                                            4 -> quad.copy(
                                                topLeft = PointF(quad.topLeft.x, (quad.topLeft.y + dy).coerceIn(0f, 1f)),
                                                topRight = PointF(quad.topRight.x, (quad.topRight.y + dy).coerceIn(0f, 1f))
                                            )
                                            5 -> quad.copy(
                                                topRight = PointF((quad.topRight.x + dx).coerceIn(0f, 1f), quad.topRight.y),
                                                bottomRight = PointF((quad.bottomRight.x + dx).coerceIn(0f, 1f), quad.bottomRight.y)
                                            )
                                            6 -> quad.copy(
                                                bottomLeft = PointF(quad.bottomLeft.x, (quad.bottomLeft.y + dy).coerceIn(0f, 1f)),
                                                bottomRight = PointF(quad.bottomRight.x, (quad.bottomRight.y + dy).coerceIn(0f, 1f))
                                            )
                                            else -> quad.copy(
                                                topLeft = PointF((quad.topLeft.x + dx).coerceIn(0f, 1f), quad.topLeft.y),
                                                bottomLeft = PointF((quad.bottomLeft.x + dx).coerceIn(0f, 1f), quad.bottomLeft.y)
                                            )
                                        }
                                        if (candidate.isValidConvexQuad()) quad = candidate
                                    }
                                )
                            }
                    ) {
                        if (fitRect.width <= 1f || fitRect.height <= 1f) return@Canvas
                        fun toPx(p: PointF) = Offset(
                            fitRect.left + p.x * fitRect.width,
                            fitRect.top + p.y * fitRect.height
                        )
                        val pts = listOf(toPx(quad.topLeft), toPx(quad.topRight), toPx(quad.bottomRight), toPx(quad.bottomLeft))
                        val mids = listOf(
                            Offset((pts[0].x + pts[1].x) / 2f, (pts[0].y + pts[1].y) / 2f),
                            Offset((pts[1].x + pts[2].x) / 2f, (pts[1].y + pts[2].y) / 2f),
                            Offset((pts[2].x + pts[3].x) / 2f, (pts[2].y + pts[3].y) / 2f),
                            Offset((pts[3].x + pts[0].x) / 2f, (pts[3].y + pts[0].y) / 2f)
                        )
                        val path = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            lineTo(pts[1].x, pts[1].y)
                            lineTo(pts[2].x, pts[2].y)
                            lineTo(pts[3].x, pts[3].y)
                            close()
                        }
                        drawPath(path, IndiaGreen.copy(alpha = 0.14f))
                        drawPath(path, IndiaGreen, style = Stroke(width = 3.dp.toPx()))

                        // Edge midpoint handles
                        mids.forEachIndexed { idx, m ->
                            drawCircle(color = if (activeHandle == idx + 4) Saffron else Color.White, radius = 7.dp.toPx(), center = m)
                            drawCircle(color = IndiaGreen, radius = 7.dp.toPx(), center = m, style = Stroke(width = 2.dp.toPx()))
                        }
                        // Corner handles
                        pts.forEachIndexed { idx, c ->
                            drawCircle(color = if (activeHandle == idx) Saffron else Color.White, radius = 12.dp.toPx(), center = c)
                            drawCircle(color = IndiaGreen, radius = 12.dp.toPx(), center = c, style = Stroke(width = 3.dp.toPx()))
                        }
                        // Precision crosshair target above dragged corner
                        dragPos?.let { p ->
                            val target = Offset(p.x.coerceIn(fitRect.left, fitRect.right), (p.y - 56.dp.toPx()).coerceAtLeast(36.dp.toPx()))
                            drawCircle(Color.Black.copy(alpha = 0.65f), 26.dp.toPx(), target)
                            drawCircle(Saffron, 26.dp.toPx(), target, style = Stroke(width = 2.5.dp.toPx()))
                            drawLine(Color.White, Offset(target.x - 10.dp.toPx(), target.y), Offset(target.x + 10.dp.toPx(), target.y), 2f)
                            drawLine(Color.White, Offset(target.x, target.y - 10.dp.toPx()), Offset(target.x, target.y + 10.dp.toPx()), 2f)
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
                    displayBitmap?.let { bmp ->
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
