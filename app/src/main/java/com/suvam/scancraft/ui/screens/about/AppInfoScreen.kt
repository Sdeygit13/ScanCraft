package com.suvam.scancraft.ui.screens.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.suvam.scancraft.BuildConfig
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import com.suvam.scancraft.ui.theme.IndiaGreen
import com.suvam.scancraft.ui.theme.NavyBlue

@Composable
fun AppInfoScreen(onBack: () -> Unit) {
    Scaffold(topBar = { ScanCraftTopBar("App Information", onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ScanCraft", style = MaterialTheme.typography.headlineMedium, color = NavyBlue)
                    Text("Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyMedium)
                    Text("Package: ${BuildConfig.APPLICATION_ID}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Privacy & Offline Verification", style = MaterialTheme.typography.titleLarge, color = IndiaGreen)
                    Text("• No INTERNET permission declared or merged.")
                    Text("• No account registration, ads, analytics, or Firebase.")
                    Text("• All scanning, OCR, PDF operations, and conversions run strictly on-device.")
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Core Open-Source Libraries", style = MaterialTheme.typography.titleLarge)
                    Text("• AndroidX Jetpack Compose, Material 3, CameraX, Room, DataStore, WorkManager, Hilt, Biometric")
                    Text("• PdfBox-Android (Apache 2.0)")
                    Text("• ZXing Core (Apache 2.0)")
                    Text("• Coil (Apache 2.0)")
                    Text("• Google ML Kit Bundled Text Recognition")
                }
            }
        }
    }
}
