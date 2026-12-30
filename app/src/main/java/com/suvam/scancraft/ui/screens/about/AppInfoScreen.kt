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
import com.suvam.scancraft.ui.theme.Saffron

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
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ScanCraft", style = MaterialTheme.typography.headlineMedium, color = Saffron)
                    Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "100% offline • No ads • No internet required",
                        style = MaterialTheme.typography.bodyMedium,
                        color = IndiaGreen
                    )
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Updates", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Future updates are coming soon — stay tuned!",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}
