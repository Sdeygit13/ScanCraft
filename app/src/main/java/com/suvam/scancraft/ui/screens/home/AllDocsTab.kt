package com.suvam.scancraft.ui.screens.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.suvam.scancraft.data.local.db.ContainerWithMeta
import com.suvam.scancraft.data.local.db.DocumentFolderEntity
import com.suvam.scancraft.ui.theme.IndiaGreen
import com.suvam.scancraft.ui.theme.NavyBlue
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AllDocsTab(
    containers: List<ContainerWithMeta>,
    folders: List<DocumentFolderEntity>,
    searchQuery: String,
    sortMode: DocSortMode,
    selectedIds: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    onOpenContainer: (String) -> Unit,
    onCreateContainer: (String, String?) -> Unit,
    onRenameContainer: (String, String) -> Unit,
    onDeleteContainers: (Collection<String>) -> Unit,
    onMoveContainer: (String, String?) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    var activeFolderId by remember { mutableStateOf<String?>(null) }
    var showCreateDocDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ContainerWithMeta?>(null) }
    var moveTarget by remember { mutableStateOf<ContainerWithMeta?>(null) }
    var deleteConfirmIds by remember { mutableStateOf<Set<String>?>(null) }

    val filtered = remember(containers, searchQuery, sortMode, activeFolderId) {
        containers
            .filter { activeFolderId == null || it.folderId == activeFolderId }
            .filter { searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true) }
            .let { list ->
                when (sortMode) {
                    DocSortMode.MODIFIED -> list.sortedByDescending { it.modifiedAt }
                    DocSortMode.CREATED -> list.sortedByDescending { it.createdAt }
                    DocSortMode.NAME -> list.sortedBy { it.name.lowercase() }
                }
            }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Multi-select action bar
        if (selectedIds.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${selectedIds.size} selected", fontWeight = FontWeight.SemiBold)
                    Row {
                        IconButton(onClick = { deleteConfirmIds = selectedIds }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete selected")
                        }
                        TextButton(onClick = { onSelectionChange(emptySet()) }) {
                            Text("Clear")
                        }
                    }
                }
            }
        }

        // Folder filter chips + New Folder / New Doc buttons
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                FilterChip(
                    selected = activeFolderId == null,
                    onClick = { activeFolderId = null },
                    label = { Text("All (${containers.size})") }
                )
            }
            items(folders, key = { it.id }) { folder ->
                FilterChip(
                    selected = activeFolderId == folder.id,
                    onClick = { activeFolderId = if (activeFolderId == folder.id) null else folder.id },
                    label = { Text(folder.name) },
                    leadingIcon = { Icon(Icons.Default.Folder, null, modifier = Modifier.size(16.dp)) }
                )
            }
            item {
                FilterChip(
                    selected = false,
                    onClick = { showCreateFolderDialog = true },
                    label = { Text("New Folder") },
                    leadingIcon = { Icon(Icons.Default.CreateNewFolder, null, modifier = Modifier.size(16.dp)) }
                )
            }
            item {
                FilterChip(
                    selected = false,
                    onClick = { showCreateDocDialog = true },
                    label = { Text("New Doc") },
                    leadingIcon = { Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp)) }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Description,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("No documents yet", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tap Scan Document to capture your first page offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { doc ->
                    val isSelected = doc.id in selectedIds
                    var menuOpen by remember { mutableStateOf(false) }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (selectedIds.isNotEmpty()) {
                                        onSelectionChange(if (isSelected) selectedIds - doc.id else selectedIds + doc.id)
                                    } else {
                                        onOpenContainer(doc.id)
                                    }
                                },
                                onLongClick = {
                                    onSelectionChange(if (isSelected) selectedIds - doc.id else selectedIds + doc.id)
                                }
                            ),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 58.dp, height = 74.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                val thumb = doc.coverThumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                                if (thumb != null) {
                                    AsyncImage(
                                        model = thumb,
                                        contentDescription = doc.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Default.Description, null, tint = NavyBlue)
                                }
                                if (isSelected) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = IndiaGreen,
                                        modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    doc.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "${doc.pageCount} page${if (doc.pageCount == 1) "" else "s"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = IndiaGreen,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "Created: ${dateFmt.format(Date(doc.createdAt))}  •  Updated: ${dateFmt.format(Date(doc.modifiedAt))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Options")
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Rename") },
                                        leadingIcon = { Icon(Icons.Default.Edit, null) },
                                        onClick = { menuOpen = false; renameTarget = doc }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move to Folder") },
                                        leadingIcon = { Icon(Icons.Default.DriveFileMove, null) },
                                        onClick = { menuOpen = false; moveTarget = doc }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete") },
                                        leadingIcon = { Icon(Icons.Default.Delete, null) },
                                        onClick = { menuOpen = false; deleteConfirmIds = setOf(doc.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDocDialog) {
        TextInputDialog(
            title = "Create Document Container",
            label = "Document name",
            initial = "",
            onConfirm = { name ->
                showCreateDocDialog = false
                onCreateContainer(name, activeFolderId)
            },
            onDismiss = { showCreateDocDialog = false }
        )
    }

    if (showCreateFolderDialog) {
        TextInputDialog(
            title = "Create Folder",
            label = "Folder name",
            initial = "",
            onConfirm = { name ->
                showCreateFolderDialog = false
                onCreateFolder(name)
            },
            onDismiss = { showCreateFolderDialog = false }
        )
    }

    renameTarget?.let { target ->
        TextInputDialog(
            title = "Rename Document",
            label = "New name",
            initial = target.name,
            onConfirm = { name ->
                renameTarget = null
                onRenameContainer(target.id, name)
            },
            onDismiss = { renameTarget = null }
        )
    }

    moveTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            title = { Text("Move to Folder") },
            text = {
                Column {
                    TextButton(onClick = { onMoveContainer(target.id, null); moveTarget = null }) {
                        Text("No Folder (Root)")
                    }
                    folders.forEach { folder ->
                        TextButton(onClick = { onMoveContainer(target.id, folder.id); moveTarget = null }) {
                            Text(folder.name)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { moveTarget = null }) { Text("Cancel") } }
        )
    }

    deleteConfirmIds?.let { ids ->
        AlertDialog(
            onDismissRequest = { deleteConfirmIds = null },
            title = { Text("Delete Document${if (ids.size > 1) "s" else ""}?") },
            text = { Text("This will permanently remove ${ids.size} container(s) and their scanned pages from local storage.") },
            confirmButton = {
                Button(onClick = { onDeleteContainers(ids); deleteConfirmIds = null }) {
                    Text("Delete")
                }
            },
            dismissButton = { TextButton(onClick = { deleteConfirmIds = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    label: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(value.trim().ifBlank { "Untitled" }) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
