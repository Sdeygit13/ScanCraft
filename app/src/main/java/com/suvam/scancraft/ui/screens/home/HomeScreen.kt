package com.suvam.scancraft.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.suvam.scancraft.ui.components.ExitConfirmationDialog
import com.suvam.scancraft.ui.theme.IndiaGreen
import com.suvam.scancraft.ui.theme.NavyBlue
import com.suvam.scancraft.ui.theme.Saffron
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenContainer: (String) -> Unit,
    onStartScan: (containerId: String?, idMode: Boolean) -> Unit,
    onOpenTool: (String) -> Unit,
    onOpenSettings: (String) -> Unit,
    onOpenAboutDeveloper: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onExitApp: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val containers by viewModel.containers.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val settings by viewModel.settings.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(DocSortMode.MODIFIED) }
    var showSortMenu by remember { mutableStateOf(false) }
    var selectedContainerIds by remember { mutableStateOf(setOf<String>()) }
    var showExitDialog by remember { mutableStateOf(false) }

    val tabs = listOf("MY ALL DOCS", "IMAGES TO PDF", "ALL PDF TOOLS")

    // Exact Back handling: close drawer -> clear search -> clear selection -> exit confirm dialog
    BackHandler {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            searchActive -> { searchActive = false; searchQuery = "" }
            selectedContainerIds.isNotEmpty() -> selectedContainerIds = emptySet()
            else -> showExitDialog = true
        }
    }

    if (showExitDialog) {
        ExitConfirmationDialog(
            onConfirmExit = {
                showExitDialog = false
                onExitApp()
            },
            onDismiss = { showExitDialog = false }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Subtle Indian tricolour accent strip
                    Row(modifier = Modifier.fillMaxWidth().height(5.dp)) {
                        Box(Modifier.weight(1f).fillMaxSize().background(Saffron))
                        Box(Modifier.weight(1f).fillMaxSize().background(MaterialTheme.colorScheme.surface))
                        Box(Modifier.weight(1f).fillMaxSize().background(IndiaGreen))
                    }
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            "ScanCraft",
                            style = MaterialTheme.typography.headlineMedium,
                            color = NavyBlue
                        )
                        Text(
                            "100% Offline Scanner & PDF Toolkit",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    NavigationDrawerItem(
                        label = { Text("Home") },
                        selected = true,
                        icon = { Icon(Icons.Default.Home, null) },
                        onClick = { scope.launch { drawerState.close() } },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("Image Quality") },
                        selected = false,
                        icon = { Icon(Icons.Default.Settings, null) },
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenSettings("quality")
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("Scanned PDF Path") },
                        selected = false,
                        icon = { Icon(Icons.Default.Folder, null) },
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenSettings("path")
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("App Lock & Theme") },
                        selected = false,
                        icon = { Icon(Icons.Default.Settings, null) },
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenSettings("security")
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    NavigationDrawerItem(
                        label = { Text("About Developer") },
                        selected = false,
                        icon = { Icon(Icons.Default.Person, null) },
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenAboutDeveloper()
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("App Information") },
                        selected = false,
                        icon = { Icon(Icons.Default.Info, null) },
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenAppInfo()
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            if (searchActive) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Search docs & folders...") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "ScanCraft",
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(8.dp)
                                            .height(8.dp)
                                            .background(IndiaGreen, shape = MaterialTheme.shapes.extraSmall)
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, contentDescription = "Open menu")
                            }
                        },
                        actions = {
                            if (searchActive) {
                                IconButton(onClick = { searchActive = false; searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close search")
                                }
                            } else {
                                IconButton(onClick = { searchActive = true }) {
                                    Icon(Icons.Default.Search, contentDescription = "Search")
                                }
                                if (selectedTab == 0) {
                                    Box {
                                        IconButton(onClick = { showSortMenu = true }) {
                                            Icon(Icons.Default.Sort, contentDescription = "Sort")
                                        }
                                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                            DocSortMode.entries.forEach { mode ->
                                                DropdownMenuItem(
                                                    text = { Text(mode.label) },
                                                    onClick = {
                                                        sortMode = mode
                                                        showSortMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = MaterialTheme.colorScheme.surface,
                        indicator = { positions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(positions[selectedTab]),
                                color = Saffron,
                                height = 3.dp
                            )
                        }
                    ) {
                        tabs.forEachIndexed { idx, title ->
                            Tab(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                text = {
                                    Text(
                                        title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selectedTab == idx) NavyBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (selectedTab == 0) {
                    ExtendedFloatingActionButton(
                        onClick = { onStartScan(null, false) },
                        containerColor = Saffron,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        icon = { Icon(Icons.Default.DocumentScanner, contentDescription = null) },
                        text = { Text("Scan Document", fontWeight = FontWeight.SemiBold) }
                    )
                }
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                when (selectedTab) {
                    0 -> AllDocsTab(
                        containers = containers,
                        folders = folders,
                        searchQuery = searchQuery,
                        sortMode = sortMode,
                        selectedIds = selectedContainerIds,
                        onSelectionChange = { selectedContainerIds = it },
                        onOpenContainer = onOpenContainer,
                        onCreateContainer = { name, folderId ->
                            viewModel.createContainer(name, folderId) { newId -> onOpenContainer(newId) }
                        },
                        onRenameContainer = { id, name -> viewModel.renameContainer(id, name) },
                        onDeleteContainers = { ids ->
                            viewModel.deleteContainers(ids)
                            selectedContainerIds = emptySet()
                        },
                        onMoveContainer = { id, folderId -> viewModel.moveContainerToFolder(id, folderId) },
                        onCreateFolder = { viewModel.createFolder(it) },
                        onRenameFolder = { id, name -> viewModel.renameFolder(id, name) },
                        onDeleteFolder = { viewModel.deleteFolder(it) }
                    )
                    1 -> ImagesToPdfTab(
                        defaultQuality = settings.imageQuality,
                        outputFolderUri = settings.outputFolderUri,
                        fileManager = viewModel.repository.fileManager,
                        onRecordExport = { name, uri, size ->
                            viewModel.repository.fileManager.let {}
                        }
                    )
                    2 -> PdfToolsTab(
                        onOpenTool = onOpenTool,
                        onOpenIdScanner = { onStartScan(null, true) }
                    )
                }
            }
        }
    }
}
