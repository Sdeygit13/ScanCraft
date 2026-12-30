package com.suvam.scancraft.ui.screens.about

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.suvam.scancraft.BuildConfig
import com.suvam.scancraft.R
import com.suvam.scancraft.ui.components.ScanCraftTopBar
import com.suvam.scancraft.ui.theme.IndiaGreen
import com.suvam.scancraft.ui.theme.PureWhite
import com.suvam.scancraft.ui.theme.Saffron

object DeveloperConfig {
    const val NAME = "Suvam Dey"
    const val ROLE = "B.Tech CSE Student | Aspiring Software Developer"
    const val BIO = "Hello everyone, myself Suvam Dey. I am pursuing B.Tech from a well-known engineering college in Kolkata. My motto is to deliver the best quality apps at no cost—you will never see any ads in these apps, and this app is fully offline with no internet required at all. So why not use ScanCraft!"
    const val GITHUB_URL = "https://github.com/Sdeygit13"
    const val LINKEDIN_URL = "https://www.linkedin.com/in/suvamdey13"
    const val EMAIL_ADDRESS = "deysuvampocom06@gmail.com"
}

@Composable
fun AboutDeveloperScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    Scaffold(topBar = { ScanCraftTopBar("About Developer", onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(144.dp)
                    .clip(CircleShape)
                    .border(
                        width = 5.dp,
                        brush = Brush.sweepGradient(listOf(Saffron, PureWhite, IndiaGreen, Saffron)),
                        shape = CircleShape
                    )
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.developer),
                    contentDescription = DeveloperConfig.NAME,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            }

            Text(
                DeveloperConfig.NAME,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                DeveloperConfig.ROLE,
                style = MaterialTheme.typography.titleMedium,
                color = IndiaGreen,
                textAlign = TextAlign.Center
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    DeveloperConfig.BIO,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp),
                    textAlign = TextAlign.Center
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DeveloperConfig.GITHUB_URL)))
                }) {
                    Icon(Icons.Default.Code, null)
                    Text(" GitHub")
                }
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DeveloperConfig.LINKEDIN_URL)))
                }) {
                    Icon(Icons.Default.Person, null)
                    Text(" LinkedIn")
                }
            }

            OutlinedButton(onClick = {
                context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${DeveloperConfig.EMAIL_ADDRESS}")))
            }) {
                Icon(Icons.Default.Email, null)
                Text(" ${DeveloperConfig.EMAIL_ADDRESS}")
            }

            Spacer(Modifier.height(8.dp))
            Text("ScanCraft v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
            Text(
                "© 2026 ${DeveloperConfig.NAME}. All rights reserved.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
