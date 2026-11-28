package com.gramsci.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.gramsci.app.data.Settings
import com.gramsci.app.data.SettingsStore
import com.gramsci.app.update.UpdateInfo
import com.gramsci.app.update.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun UpdateSection(
    settings: Settings,
    settingsStore: SettingsStore,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    var repo by remember(settings.updateRepo) { mutableStateOf(settings.updateRepo) }
    var status by remember { mutableStateOf("") }
    var info by remember { mutableStateOf<UpdateInfo?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(-1f) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Aggiornamenti", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = repo,
            onValueChange = { value ->
                repo = value
                scope.launch { settingsStore.setUpdateRepo(value.trim()) }
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Repository GitHub (owner/repo)") },
            singleLine = true,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Controlla all'avvio", style = MaterialTheme.typography.bodyLarge)
            Switch(
                checked = settings.autoUpdate,
                onCheckedChange = { scope.launch { settingsStore.setAutoUpdate(it) } },
            )
        }
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    status = "Ricerca in corso"
                    info = UpdateManager.check(repo)
                    status = if (info != null) {
                        "Aggiornamento ${info!!.version} disponibile"
                    } else {
                        "Nessun aggiornamento disponibile"
                    }
                    busy = false
                }
            },
            enabled = repo.isNotBlank() && !busy,
        ) { Text("Controlla aggiornamenti") }

        if (status.isNotBlank()) {
            Text(status, style = MaterialTheme.typography.bodyMedium)
        }
        if (info != null) {
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        UpdateManager.downloadAndInstall(context, info!!) { progress = it }
                        busy = false
                    }
                },
                enabled = !busy,
            ) { Text("Scarica e installa") }
        }
        if (busy && progress >= 0f) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun UpdateDialog(
    info: UpdateInfo,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(-1f) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Aggiornamento disponibile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Versione ${info.version}")
                if (info.notes.isNotBlank()) {
                    Text(info.notes.take(400), style = MaterialTheme.typography.bodySmall)
                }
                if (busy && progress >= 0f) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    busy = true
                    scope.launch {
                        UpdateManager.downloadAndInstall(context, info) { progress = it }
                        busy = false
                        onDismiss()
                    }
                },
                enabled = !busy,
            ) { Text("Installa") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Chiudi") }
        },
    )
}

