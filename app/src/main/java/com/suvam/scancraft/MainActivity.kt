package com.suvam.scancraft

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import com.suvam.scancraft.core.security.AppLockManager
import com.suvam.scancraft.data.local.prefs.AppSettingsState
import com.suvam.scancraft.data.local.prefs.SettingsDataStore
import com.suvam.scancraft.ui.navigation.ScanCraftNavHost
import com.suvam.scancraft.ui.theme.IndiaGreen
import com.suvam.scancraft.ui.theme.NavyBlue
import com.suvam.scancraft.ui.theme.ScanCraftTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by settingsDataStore.settings.collectAsState(initial = AppSettingsState())
            val isDark = settings.darkThemeEnabled ?: isSystemInDarkTheme()
            var isUnlocked by remember { mutableStateOf(false) }

            val needsLock = settings.appLockEnabled && !isUnlocked

            ScanCraftTheme(darkTheme = isDark) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (needsLock) {
                        AppLockGateScreen(
                            activity = this@MainActivity,
                            settings = settings,
                            onUnlocked = { isUnlocked = true }
                        )
                    } else {
                        ScanCraftNavHost()
                    }
                }
            }
        }
    }
}

@Composable
private fun AppLockGateScreen(
    activity: FragmentActivity,
    settings: AppSettingsState,
    onUnlocked: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val bioAvailable = remember { settings.useBiometricLock && AppLockManager.isBiometricAvailable(activity) }

    LaunchedEffect(bioAvailable) {
        if (bioAvailable) {
            AppLockManager.promptBiometric(
                activity = activity,
                onSuccess = onUnlocked,
                onError = { errorMsg = it }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = "Locked",
            tint = NavyBlue,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text("ScanCraft is Locked", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Enter your PIN or use biometrics to access your local documents.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = pinInput,
            onValueChange = {
                pinInput = it.filter { ch -> ch.isDigit() }.take(8)
                errorMsg = null
            },
            label = { Text("Enter PIN") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        if (errorMsg != null) {
            Spacer(Modifier.height(8.dp))
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                if (settings.pinHash == null || AppLockManager.verifyPin(pinInput, settings.pinHash, settings.pinSalt)) {
                    onUnlocked()
                } else {
                    errorMsg = "Incorrect PIN. Please try again."
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Unlock")
        }
        if (bioAvailable) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = {
                    AppLockManager.promptBiometric(
                        activity = activity,
                        onSuccess = onUnlocked,
                        onError = { errorMsg = it }
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Fingerprint, contentDescription = null, tint = IndiaGreen)
                Spacer(Modifier.size(8.dp))
                Text("Use Biometrics")
            }
        }
    }
}
