package com.suvam.scancraft.ui.screens.viewer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FilterBAndW
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.suvam.scancraft.data.local.db.ScanFilter
import com.suvam.scancraft.data.repository.TextAnnotationPayload
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import com.suvam.scancraft.ui.screens.container.ContainerDetailViewModel
import com.suvam.scancraft.ui.theme.IndiaGreen
import com.suvam.scancraft.ui.theme.NavyBlue
import com.suvam.scancraft.ui.theme.Saffron
import kotlinx.coroutines.launch
import java.io.File

private data class DrawStroke(
    val points: List<Offset>,
    val color: Color,
    val widthPx: Float,
    val alpha: Float = 1f
)

@Composable
fun PageViewerScreen(
    containerId: String,
    initialPageId: String,
    onBack: () -> Unit,
    onCrop: (String) -> Unit,
    onRetake: (String) -> Unit,
    onOpenOcr: (String) -> Unit,
    viewModel: ContainerDetailViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pages by viewModel.observePages(containerId).collectAsState(initial = emptyList())
    val settings by viewModel.settings.collectAsState()

    val startIdx = remember(pages, initialPageId) { pages.indexOfFirst { it.id == initialPageId }.coerceAtLeast(0) }
    val pagerState = rememberPagerState(initialPage = startIdx, pageCount = { pages.size.coerceAtLeast(1) })
    val activePage = pages.getOrNull(pagerState.currentPage)

    var showFilterBar by remember { mutableStateOf(false) }
    var showDoodleMode by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showSignatureDialog by remember { mutableStateOf(false) }
    var isHighlighter by remember { mutableStateOf(false) }

    val strokes = remember { mutableStateListOf<DrawStroke>() }
    val redoStack = remember { mutableStateListOf<DrawStroke>() }
    var currentPoints by remember { mutableStateOf(listOf<Offset>()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var activeColor by remember { mutableStateOf(Color.Black) }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var renderVersion by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            ScanCraftTopBar(
                title = if (pages.isNotEmpty()) "Page ${pagerState.currentPage + 1} / ${pages.size}" else "Page Viewer",
                onBack = onBack,
                actions = {
                    if (showDoodleMode) {
                        IconButton(enabled = strokes.isNotEmpty(), onClick = {
                            redoStack.add(strokes.removeLast())
                        }) { Icon(Icons.Default.Undo, "Undo") }
                        IconButton(enabled = redoStack.isNotEmpty(), onClick = {
                            strokes.add(redoStack.removeLast())
                        }) { Icon(Icons.Default.Redo, "Redo") }
                        IconButton(onClick = {
                            val page = activePage ?: return@IconButton
                            if (canvasSize.width > 0 && canvasSize.height > 0 && strokes.isNotEmpty()) {
                                val bmp = Bitmap.createBitmap(canvasSize.width, canvasSize.height, Bitmap.Config.ARGB_8888)
                                val c = Canvas(bmp)
                                strokes.forEach { s ->
                                    val p = Path()
                                    s.points.forEachIndexed { idx, pt ->
                                        if (idx == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
                                    }
                                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                        style = Paint.Style.STROKE
                                        strokeWidth = s.widthPx
                                        strokeCap = Paint.Cap.ROUND
                                        strokeJoin = Paint.Join.ROUND
                                        color = android.graphics.Color.argb(
                                            (s.alpha * 255).toInt(),
                                            (s.color.red * 255).toInt(),
                                            (s.color.green * 255).toInt(),
                                            (s.color.blue * 255).toInt()
                                        )
                                    }
                                    c.drawPath(p, paint)
                                }
                                scope.launch {
                                    viewModel.repository.flattenOverlayIntoRendered(page.id, bmp)
                                    bmp.recycle()
                                    strokes.clear(); redoStack.clear()
                                    showDoodleMode = false
                                    renderVersion++
                                    Toast.makeText(context, "Drawing saved to page", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                showDoodleMode = false
                            }
                        }) { Icon(Icons.Default.Save, "Save drawing", tint = IndiaGreen) }
                    } else {
                        IconButton(enabled = activePage != null, onClick = {
                            activePage?.let { viewModel.repository.fileManager.shareFile(File(it.renderedPath), "image/jpeg") }
                        }) { Icon(Icons.Default.Share, "Share page") }
                    }
                }
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                if (showFilterBar && activePage != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ScanFilter.entries.forEach { f ->
                            FilterChip(
                                selected = activePage.filter == f.name,
                                onClick = {
                                    scope.launch {
                                        viewModel.repository.rerenderPage(activePage.id, newFilter = f, quality = settings.imageQuality)
                                        renderVersion++
                                    }
                                },
                                label = { Text(f.label) }
                            )
                        }
                    }
                }
                if (showDoodleMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        FilterChip(selected = !isHighlighter, onClick = { isHighlighter = false; activeColor = Color.Black }, label = { Text("Pen") })
                        FilterChip(selected = isHighlighter, onClick = { isHighlighter = true; activeColor = Color.Yellow }, label = { Text("Highlighter") })
                        FilterChip(selected = activeColor == Color.Red, onClick = { activeColor = Color.Red; isHighlighter = false }, label = { Text("Red") })
                        FilterChip(selected = activeColor == NavyBlue, onClick = { activeColor = NavyBlue; isHighlighter = false }, label = { Text("Blue") })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    IconButton(onClick = { activePage?.let { onCrop(it.id) } }) { Icon(Icons.Default.Crop, "Crop") }
                    IconButton(onClick = { showFilterBar = !showFilterBar }) { Icon(Icons.Default.FilterBAndW, "Filter", tint = if (showFilterBar) Saffron else MaterialTheme.colorScheme.onSurface) }
                    IconButton(onClick = {
                        activePage?.let { p ->
                            scope.launch {
                                viewModel.repository.rerenderPage(p.id, newRotationDegrees = (p.rotationDegrees + 90) % 360, quality = settings.imageQuality)
                                renderVersion++
                            }
                        }
                    }) { Icon(Icons.Default.RotateRight, "Rotate") }
                    IconButton(onClick = { showTextDialog = true }) { Icon(Icons.Default.TextFields, "Add text") }
                    IconButton(onClick = { showDoodleMode = !showDoodleMode }) { Icon(Icons.Default.Brush, "Doodle", tint = if (showDoodleMode) Saffron else MaterialTheme.colorScheme.onSurface) }
                    IconButton(onClick = { showSignatureDialog = true }) { Icon(Icons.Default.Draw, "Signature") }
                    IconButton(onClick = { activePage?.let { onOpenOcr(it.id) } }) { Icon(Icons.Default.TextSnippet, "OCR") }
                }
            }
        }
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !showDoodleMode && scale == 1f,
            modifier = Modifier.fillMaxSize().padding(padding).background(Color(0xFF101318))
        ) { idx ->
            val page = pages.getOrNull(idx) ?: return@HorizontalPager
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(showDoodleMode) {
                        if (!showDoodleMode) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = newScale
                                offset = if (newScale > 1f) offset + pan else Offset.Zero
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(File(page.renderedPath)).memoryCacheKey("${page.id}_${page.modifiedAt}_$renderVersion").diskCacheKey("${page.id}_${page.modifiedAt}_$renderVersion").crossfade(false).build(),
                    contentDescription = "Page ${idx + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
                if (showDoodleMode) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(isHighlighter, activeColor) {
                                detectDragGestures(
                                    onDragStart = { p -> currentPoints = listOf(p) },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        currentPoints = currentPoints + change.position
                                    },
                                    onDragEnd = {
                                        if (currentPoints.size > 1) {
                                            strokes.add(
                                                DrawStroke(
                                                    points = currentPoints,
                                                    color = activeColor,
                                                    widthPx = if (isHighlighter) 28f else 7f,
                                                    alpha = if (isHighlighter) 0.38f else 1f
                                                )
                                            )
                                            redoStack.clear()
                                        }
                                        currentPoints = emptyList()
                                    }
                                )
                            }
                    ) {
                        fun drawOne(pts: List<Offset>, color: Color, width: Float, alpha: Float) {
                            if (pts.size < 2) return
                            val path = androidx.compose.ui.graphics.Path().apply {
                                moveTo(pts.first().x, pts.first().y)
                                pts.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            drawPath(path, color.copy(alpha = alpha), style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        strokes.forEach { s -> drawOne(s.points, s.color, s.widthPx, s.alpha) }
                        if (currentPoints.size > 1) {
                            drawOne(currentPoints, activeColor, if (isHighlighter) 28f else 7f, if (isHighlighter) 0.38f else 1f)
                        }
                    }
                }
            }
        }
    }

    if (showTextDialog && activePage != null) {
        var noteText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Add Text Annotation") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Text") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (noteText.isNotBlank()) {
                        val bmp = Bitmap.createBitmap(1080, 1520, Bitmap.Config.ARGB_8888)
                        val c = Canvas(bmp)
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.BLACK
                            textSize = 48f
                        }
                        c.drawText(noteText, 72f, 200f, paint)
                        scope.launch {
                            viewModel.repository.saveTextAnnotation(activePage.id, TextAnnotationPayload(noteText))
                            viewModel.repository.flattenOverlayIntoRendered(activePage.id, bmp)
                            bmp.recycle()
                            renderVersion++
                        }
                    }
                    showTextDialog = false
                }) { Text("Insert") }
            },
            dismissButton = { TextButton(onClick = { showTextDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSignatureDialog && activePage != null) {
        val sigPoints = remember { mutableStateListOf<List<Offset>>() }
        var curSig by remember { mutableStateOf(listOf<Offset>()) }
        var sigSize by remember { mutableStateOf(IntSize.Zero) }
        AlertDialog(
            onDismissRequest = { showSignatureDialog = false },
            title = { Text("Draw Signature") },
            text = {
                Column {
                    Text(
                        "Visual drawn signature (not a cryptographically verified PKI signature).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .background(Color.White)
                            .onSizeChanged { sigSize = it }
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { curSig = listOf(it) },
                                        onDrag = { change, _ -> change.consume(); curSig = curSig + change.position },
                                        onDragEnd = {
                                            if (curSig.size > 1) sigPoints.add(curSig)
                                            curSig = emptyList()
                                        }
                                    )
                                }
                        ) {
                            (sigPoints + listOf(curSig)).forEach { list ->
                                if (list.size > 1) {
                                    val path = androidx.compose.ui.graphics.Path().apply {
                                        moveTo(list.first().x, list.first().y)
                                        list.drop(1).forEach { lineTo(it.x, it.y) }
                                    }
                                    drawPath(path, NavyBlue, style = Stroke(width = 5f, cap = StrokeCap.Round))
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { sigPoints.clear(); curSig = emptyList() }) { Text("Clear") }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (sigPoints.isNotEmpty() && sigSize.width > 0 && sigSize.height > 0) {
                        val sigBmp = Bitmap.createBitmap(sigSize.width, sigSize.height, Bitmap.Config.ARGB_8888)
                        val sc = Canvas(sigBmp)
                        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.rgb(0, 0, 128)
                            strokeWidth = 6f
                            style = Paint.Style.STROKE
                            strokeCap = Paint.Cap.ROUND
                        }
                        sigPoints.forEach { pts ->
                            val path = Path()
                            pts.forEachIndexed { i, pt -> if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y) }
                            sc.drawPath(path, sp)
                        }
                        // Stamp signature at bottom-right of a transparent page overlay
                        val overlay = Bitmap.createBitmap(1080, 1520, Bitmap.Config.ARGB_8888)
                        val oc = Canvas(overlay)
                        val sw = 360
                        val sh = (sw * sigBmp.height.toFloat() / sigBmp.width.coerceAtLeast(1)).toInt()
                        val scaled = Bitmap.createScaledBitmap(sigBmp, sw, sh, true)
                        oc.drawBitmap(scaled, 660f, 1520f - sh - 100f, null)
                        scope.launch {
                            viewModel.repository.saveSignature("Signature", sigBmp)
                            viewModel.repository.flattenOverlayIntoRendered(activePage.id, overlay)
                            scaled.recycle(); sigBmp.recycle(); overlay.recycle()
                            renderVersion++
                            Toast.makeText(context, "Signature added", Toast.LENGTH_SHORT).show()
                        }
                    }
                    showSignatureDialog = false
                }) { Text("Insert") }
            },
            dismissButton = { TextButton(onClick = { showSignatureDialog = false }) { Text("Cancel") } }
        )
    }
}
