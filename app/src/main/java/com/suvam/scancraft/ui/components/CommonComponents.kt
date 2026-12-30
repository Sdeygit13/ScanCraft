package com.suvam.scancraft.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.suvam.scancraft.core.pdf.PdfExportOptions
import com.suvam.scancraft.core.pdf.PdfOrientation
import com.suvam.scancraft.core.pdf.PdfPageSize
import com.suvam.scancraft.data.local.db.ImageQualityPreset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanCraftTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {}
) {
    TopAppBar(
        title = { Text(title, maxLines = 1) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back"
                )
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    )
}

@Composable
fun ExitConfirmationDialog(
    onConfirmExit: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Do you really want to quit ScanCraft?") },
        text = { Text("Are you sure you want to exit the application?") },
        confirmButton = {
            Button(onClick = onConfirmExit) {
                Text("Yes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("No")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfExportOptionsDialog(
    defaultFileName: String,
    defaultQuality: ImageQualityPreset = ImageQualityPreset.STANDARD,
    includeA3: Boolean = true,
    onConfirm: (PdfExportOptions) -> Unit,
    onDismiss: () -> Unit
) {
    var fileName by remember { mutableStateOf(defaultFileName) }
    var pageSize by remember { mutableStateOf(PdfPageSize.A4) }
    var orientation by remember { mutableStateOf(PdfOrientation.PORTRAIT) }
    var quality by remember { mutableStateOf(defaultQuality) }
    var marginPt by remember { mutableFloatStateOf(18f) }
    var password by remember { mutableStateOf("") }

    var sizeExpanded by remember { mutableStateOf(false) }
    var orientExpanded by remember { mutableStateOf(false) }
    var qualityExpanded by remember { mutableStateOf(false) }

    val availableSizes = if (includeA3) PdfPageSize.entries else listOf(PdfPageSize.A4, PdfPageSize.LETTER, PdfPageSize.FIT_IMAGE)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PDF Export Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Output filename") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                ExposedDropdownMenuBox(expanded = sizeExpanded, onExpandedChange = { sizeExpanded = it }) {
                    OutlinedTextField(
                        value = pageSize.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Page size") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sizeExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = sizeExpanded, onDismissRequest = { sizeExpanded = false }) {
                        availableSizes.forEach { size ->
                            DropdownMenuItem(
                                text = { Text(size.label) },
                                onClick = { pageSize = size; sizeExpanded = false }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(expanded = orientExpanded, onExpandedChange = { orientExpanded = it }) {
                    OutlinedTextField(
                        value = orientation.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Orientation") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = orientExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = orientExpanded, onDismissRequest = { orientExpanded = false }) {
                        PdfOrientation.entries.forEach { o ->
                            DropdownMenuItem(
                                text = { Text(o.label) },
                                onClick = { orientation = o; orientExpanded = false }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(expanded = qualityExpanded, onExpandedChange = { qualityExpanded = it }) {
                    OutlinedTextField(
                        value = quality.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Image quality") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = qualityExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = qualityExpanded, onDismissRequest = { qualityExpanded = false }) {
                        ImageQualityPreset.entries.forEach { q ->
                            DropdownMenuItem(
                                text = { Text("${q.label} (JPEG ${q.jpegQuality}%)") },
                                onClick = { quality = q; qualityExpanded = false }
                            )
                        }
                    }
                }

                Column {
                    Text("Margin: ${marginPt.toInt()} pt", style = MaterialTheme.typography.bodyMedium)
                    Slider(value = marginPt, onValueChange = { marginPt = it }, valueRange = 0f..54f)
                }

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        PdfExportOptions(
                            fileName = fileName.trim().ifBlank { defaultFileName },
                            pageSize = pageSize,
                            orientation = orientation,
                            marginPt = marginPt,
                            quality = quality,
                            password = password.takeIf { it.isNotBlank() }
                        )
                    )
                }
            ) {
                Text("Generate PDF")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
