package com.clipto.sync

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    CliptoScreen(this)
                }
            }
        }
        requestPermissions()
    }

    private fun requestPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
        }
    }
}

fun isAccessibilityEnabled(context: Context): Boolean {
    var enabled = false
    try {
        val serviceName = ComponentName(context, CliptoAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val colonSplitter = TextUtils.SimpleStringSplitter(':')
        colonSplitter.setString(enabledServices)

        while (colonSplitter.hasNext()) {
            val componentString = colonSplitter.next()
            val component = ComponentName.unflattenFromString(componentString)
            if (component != null && component == serviceName) {
                enabled = true
                break
            }
        }
    } catch (e: Exception) { }
    return enabled
}

@Composable
fun CliptoScreen(activity: ComponentActivity) {
    val context = LocalContext.current

    // Read the state directly from the Service Companion Object!
    val statusText = CliptoSyncService.connectionStatus

    val sharedPref = activity.getSharedPreferences("CliptoPrefs", Context.MODE_PRIVATE)
    var ipText by remember { mutableStateOf(sharedPref.getString("LinuxIP", "10.87.176.72") ?: "") }

    val isAccessibilityOn = isAccessibilityEnabled(context)
    var showSetup by remember { mutableStateOf(!isAccessibilityOn) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Clipto",
            style = MaterialTheme.typography.headlineLarge
        )
        Spacer(modifier = Modifier.height(8.dp))

        val statusColor = when {
            statusText.startsWith("Connected") -> MaterialTheme.colorScheme.primary
            statusText.startsWith("Connecting") -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.error
        }

        Text(
            text = statusText,
            style = MaterialTheme.typography.bodyLarge,
            color = statusColor
        )

        Spacer(modifier = Modifier.height(24.dp))

        if (showSetup || !isAccessibilityOn) {
            Text("First Time Setup", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(16.dp))
            Text("Clipto requires Accessibility permission to read your clipboard in the background (Android 10+ restriction).")
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    activity.startActivity(intent)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Enable Accessibility")
            }
            Spacer(modifier = Modifier.height(24.dp))
            OutlinedTextField(
                value = ipText,
                onValueChange = { ipText = it },
                label = { Text("Linux PC IP Address") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = {
                    with(sharedPref.edit()) {
                        putString("LinuxIP", ipText)
                        apply()
                    }
                    showSetup = false
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = ipText.isNotEmpty()
            ) {
                Text("Save & Continue")
            }
        } else {
            OutlinedTextField(
                value = ipText,
                onValueChange = { ipText = it },
                label = { Text("Linux PC IP Address") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    if (statusText == "Disconnected" || statusText.startsWith("Retrying")) {
                        with(sharedPref.edit()) {
                            putString("LinuxIP", ipText)
                            apply()
                        }

                        val intent = Intent(activity, CliptoSyncService::class.java)
                        intent.putExtra("IP", ipText)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            activity.startForegroundService(intent)
                        } else {
                            activity.startService(intent)
                        }
                    } else {
                        val intent = Intent(activity, CliptoSyncService::class.java)
                        activity.stopService(intent)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (statusText.startsWith("Connected") || statusText.startsWith("Connecting")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (statusText.startsWith("Connected") || statusText.startsWith("Connecting")) "Stop Sync" else "Start Sync")
            }
        }
    }
}