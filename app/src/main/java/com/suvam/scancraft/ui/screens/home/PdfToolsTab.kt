package com.suvam.scancraft.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.suvam.scancraft.ui.navigation.Screen
import com.suvam.scancraft.ui.theme.IndiaGreen
import com.suvam.scancraft.ui.theme.NavyBlue
import com.suvam.scancraft.ui.theme.Saffron

private data class ToolCardItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit
)

@Composable
fun PdfToolsTab(
    onOpenTool: (String) -> Unit,
    onOpenIdScanner: () -> Unit
) {
    val primaryTools = listOf(
        ToolCardItem("PDF Merge", "Combine multiple PDFs into one", Icons.Default.MergeType, Saffron) { onOpenTool(Screen.PdfMerge.route) },
        ToolCardItem("PDF Split", "Split by page, range, or extract all", Icons.Default.CallSplit, IndiaGreen) { onOpenTool(Screen.PdfSplit.route) },
        ToolCardItem("PDF Page Reorder", "Reorder, rotate & delete pages", Icons.Default.Reorder, NavyBlue) { onOpenTool(Screen.PdfReorder.route) },
        ToolCardItem("PDF Watermark", "Add text or image watermarks", Icons.Default.BrandingWatermark, Saffron) { onOpenTool(Screen.PdfWatermark.route) },
        ToolCardItem("PDF to Word", "Extract text or OCR into .docx", Icons.Default.Description, NavyBlue) { onOpenTool(Screen.Convert.createRoute("PDF_TO_WORD")) },
        ToolCardItem("Word to PDF", "Convert .docx files offline", Icons.Default.PictureAsPdf, IndiaGreen) { onOpenTool(Screen.Convert.createRoute("WORD_TO_PDF")) },
        ToolCardItem("PPT to PDF", "Convert .pptx slides to PDF", Icons.Default.Slideshow, Saffron) { onOpenTool(Screen.Convert.createRoute("PPT_TO_PDF")) }
    )

    val extraTools = listOf(
        ToolCardItem("PDF Compress", "Reduce PDF size offline", Icons.Default.Compress, IndiaGreen) { onOpenTool(Screen.PdfCompress.route) },
        ToolCardItem("Offline OCR", "Extract text from images", Icons.Default.TextSnippet, NavyBlue) { onOpenTool(Screen.Ocr.createRoute()) },
        ToolCardItem("ID Card Scanner", "Front & back on one A4 page", Icons.Default.Badge, Saffron) { onOpenIdScanner() },
        ToolCardItem("QR Scanner", "Scan QR codes safely offline", Icons.Default.QrCodeScanner, IndiaGreen) { onOpenTool(Screen.QrScanner.route) }
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(2) }) {
            Text("PDF & Conversion Tools", style = MaterialTheme.typography.titleMedium, color = NavyBlue)
        }
        items(primaryTools) { item -> ToolCard(item) }

        item(span = { GridItemSpan(2) }) {
            Spacer(Modifier.height(6.dp))
            Text("Scanner Utilities", style = MaterialTheme.typography.titleMedium, color = NavyBlue)
        }
        items(extraTools) { item -> ToolCard(item) }
    }
}

@Composable
private fun ToolCard(item: ToolCardItem) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { item.onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(item.icon, contentDescription = null, tint = item.tint, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(10.dp))
            Text(item.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(item.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}
