package com.suvam.scancraft.ui.screens.settings

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.suvam.scancraft.core.security.AppLockManager
import com.suvam.scancraft.data.local.db.ImageQualityPreset
import com.suvam.scancraft.data.local.prefs.AppSettingsState
import com.suvam.scancraft.data.local.prefs.SettingsDataStore
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    val settingsDataStore: SettingsDataStore
) : ViewModel()

@Composable
fun SettingsScreen(
    initialSection: String = "all",
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settingsDataStore.settings.collectAsState(initial = AppSettingsState())
    var showPinDialog by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            val label = uri.lastPathSegment?.substringAfter(":") ?: uri.toString()
            scope.launch {
                viewModel.settingsDataStore.setOutputFolder(uri.toString(), label)
                Toast.makeText(context, "Output folder updated", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(topBar = { ScanCraftTopBar("Settings", onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Image Quality
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Image Quality", style = MaterialTheme.typography.titleLarge)
                    Text("Controls export resolution and JPEG compression. Originals stay preserved.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ImageQualityPreset.entries.forEach { preset ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.imageQuality == preset,
                                onClick = { scope.launch { viewModel.settingsDataStore.setImageQuality(preset) } }
                            )
                            Column {
                                Text(preset.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (preset.maxEdgePx == 0) "Original edge • JPEG ${preset.jpegQuality}" else "Max ${preset.maxEdgePx} px • JPEG ${preset.jpegQuality}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Scanned PDF Path
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Scanned PDF Path", style = MaterialTheme.typography.titleLarge)
                    Text("Current: ${settings.outputFolderLabel}", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { folderPicker.launch(null) }) { Text("Choose Folder") }
                        if (settings.outputFolderUri != null) {
                            OutlinedButton(onClick = {
                                scope.launch { viewModel.settingsDataStore.setOutputFolder(null, "Documents/ScanCraft/") }
                            }) { Text("Reset Default") }
                        }
                    }
                }
            }

            // Theme
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.darkThemeEnabled == null,
                            onClick = { scope.launch { viewModel.settingsDataStore.setDarkThemeMode(null) } },
                            label = { Text("System") }
                        )
                        FilterChip(
                            selected = settings.darkThemeEnabled == false,
                            onClick = { scope.launch { viewModel.settingsDataStore.setDarkThemeMode(false) } },
                            label = { Text("Light") }
                        )
                        FilterChip(
                            selected = settings.darkThemeEnabled == true,
                            onClick = { scope.launch { viewModel.settingsDataStore.setDarkThemeMode(true) } },
                            label = { Text("Dark") }
                        )
                    }
                }
            }

            // Application Lock
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Application Lock", style = MaterialTheme.typography.titleLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Require PIN / Biometric on launch")
                        Switch(
                            checked = settings.appLockEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) showPinDialog = true
                                else scope.launch { viewModel.settingsDataStore.setAppLock(false, false) }
                            }
                        )
                    }
                    Text("PINs are stored using salted SHA-256 hashing — never in plain text.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        var bio by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Set App Lock PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it.filter { ch -> ch.isDigit() }.take(8) },
                        label = { Text("4-8 digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = bio, onCheckedChange = { bio = it })
                        Text("  Allow Fingerprint / Biometrics")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = newPin.length >= 4,
                    onClick = {
                        val salt = AppLockManager.generateSalt()
                        val hash = AppLockManager.hashPin(newPin, salt)
                        scope.launch {
                            viewModel.settingsDataStore.setAppLock(true, bio, hash, salt)
                        }
                        showPinDialog = false
                    }
                ) { Text("Enable Lock") }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("Cancel") } }
        )
    }
}
