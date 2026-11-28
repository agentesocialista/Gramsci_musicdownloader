package com.gramsci.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.core.app.NotificationManagerCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gramsci.app.data.SafManager
import com.gramsci.app.data.Settings
import com.gramsci.app.data.SettingsStore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    settings: Settings,
    settingsStore: SettingsStore,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saf = remember { SafManager(context) }
    var step by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val forward = targetState > initialState
                screenEnter(forward) togetherWith screenExit(forward)
            },
            label = "passaggi configurazione",
        ) { currentStep ->
            when (currentStep) {
                0 -> FolderStep(settings, settingsStore, saf, scope)
                1 -> PermissionStep()
                2 -> AppearanceStep(settings, settingsStore, scope)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step > 0) {
                OutlinedButton(onClick = { step-- }) { Text("Indietro") }
            } else {
                Spacer(Modifier.width(1.dp))
            }
            Button(
                onClick = {
                    if (step < 2) step++ else onDone()
                },
                enabled = step != 0 || settings.folderUri.isNotBlank(),
            ) {
                Text(if (step == 2) "Fine" else "Avanti")
            }
        }
    }
}

@Composable
private fun FolderStep(
    settings: Settings,
    settingsStore: SettingsStore,
    saf: SafManager,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                if (saf.persist(uri)) settingsStore.setFolder(uri.toString())
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Benvenuto in Gramsci", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Scegli la cartella in cui verranno salvati i brani scaricati.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Button(onClick = { launcher.launch(saf.suggestedFolderUri()) }) { Text("Seleziona cartella") }
        Text(
            "Percorso suggerito: Music/Gramsci-Downloads",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (settings.folderUri.isNotBlank()) {
            Text("Selezionata: ${saf.displayName(settings.folderUri)}", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PermissionStep() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var notificationsGranted by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var batteryGranted by remember {
        mutableStateOf(
            context.getSystemService(PowerManager::class.java)
                ?.isIgnoringBatteryOptimizations(context.packageName) ?: false,
        )
    }
    var batteryMessage by remember { mutableStateOf<String?>(null) }

    fun openBatteryList() {
        val intent = Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        try {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                batteryMessage = "Questo dispositivo non offre le impostazioni per la batteria."
            }
        } catch (_: Exception) {
            batteryMessage = "Impossibile aprire le impostazioni per la batteria."
        }
    }

    fun openBatterySettings() {
        val intent = Intent(
            android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        )
        try {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                // Some ROMs close this dialog immediately. If we are still here and nothing
                // changed, show the full list where the user can pick the app manually.
                Handler(Looper.getMainLooper()).postDelayed({
                    val resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    val granted = context.getSystemService(PowerManager::class.java)
                        ?.isIgnoringBatteryOptimizations(context.packageName) ?: false
                    if (resumed && !granted) openBatteryList()
                }, 1200)
                return
            }
        } catch (_: Exception) {
            // Fall through to the generic settings list.
        }
        openBatteryList()
    }

    fun refreshStates() {
        notificationsGranted = NotificationManagerCompat.from(context).areNotificationsEnabled()
        batteryGranted = context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshStates()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { refreshStates() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Permessi", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Gramsci usa una notifica per continuare a scaricare e riprodurre musica a schermo spento.",
            style = MaterialTheme.typography.bodyLarge,
        )
        PermissionRow(
            label = "Notifiche",
            granted = notificationsGranted,
            actionLabel = "Abilita notifiche",
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    refreshStates()
                }
            },
        )
        PermissionRow(
            label = "Esecuzione a schermo spento",
            granted = batteryGranted,
            actionLabel = "Ignora ottimizzazione batteria",
            onClick = { openBatterySettings() },
        )
        batteryMessage?.let { message ->
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun PermissionRow(
    label: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (granted) Icons.Default.CheckCircle else Icons.Default.Cancel,
                contentDescription = if (granted) "Attivo" else "Non attivo",
                tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.width(12.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
        OutlinedButton(onClick = onClick, enabled = !granted) {
            Text(if (granted) "Attivo" else actionLabel)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceStep(
    settings: Settings,
    settingsStore: SettingsStore,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Aspetto", style = MaterialTheme.typography.headlineMedium)
        Text("Puoi cambiarlo in qualsiasi momento dalle impostazioni.", style = MaterialTheme.typography.bodyLarge)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("system" to "Sistema", "light" to "Chiaro", "dark" to "Scuro").forEach { (value, label) ->
                FilterChip(
                    selected = settings.themeMode == value,
                    onClick = { scope.launch { settingsStore.setThemeMode(value) } },
                    label = { Text(label) },
                )
            }
        }

        ToggleRow(
            label = "Colori di sistema",
            checked = settings.dynamicColor,
            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
        ) { scope.launch { settingsStore.setDynamicColor(it) } }

        ToggleRow(
            label = "Liste compatte",
            checked = settings.compactList,
        ) { scope.launch { settingsStore.setCompactList(it) } }

        ToggleRow(
            label = "Mostra copertine",
            checked = settings.showCovers,
        ) { scope.launch { settingsStore.setShowCovers(it) } }

        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}
