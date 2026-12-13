package com.leilani.bolsillo.feature.settings.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.leilani.bolsillo.core.time.MEXICO_CITY
import androidx.compose.ui.unit.dp
import com.leilani.bolsillo.BuildConfigInfo
import com.leilani.bolsillo.R
import com.leilani.bolsillo.core.designsystem.BolsilloTheme
import com.leilani.bolsillo.core.ui.BolsilloCard

@Composable
fun SettingsScreen(
    contentPadding: PaddingValues,
    onOpenCategories: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    Column(
        Modifier.fillMaxSize().padding(contentPadding).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)
        BolsilloCard {
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onOpenCategories).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Category, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_categories), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.settings_categories_desc), style = MaterialTheme.typography.bodySmall, color = BolsilloTheme.colors.textSecondary)
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
            }
        }
        BackupCard(viewModel)
        Text(
            stringResource(R.string.settings_version, BuildConfigInfo.versionName()),
            style = MaterialTheme.typography.bodySmall,
            color = BolsilloTheme.colors.textSecondary,
        )
    }
}

private val LAST_BACKUP_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.forLanguageTag("es-MX")).withZone(MEXICO_CITY)

@Composable
private fun BackupCard(viewModel: SettingsViewModel) {
    val prefs by viewModel.backupPrefs.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    var url by rememberSaveable { mutableStateOf<String?>(null) }
    var key by rememberSaveable { mutableStateOf<String?>(null) }
    var showKey by rememberSaveable { mutableStateOf(false) }

    // Rellena los campos con lo guardado la primera vez que llega.
    LaunchedEffect(prefs) {
        prefs?.let {
            if (url == null) url = it.url
            if (key == null) key = it.key
        }
    }

    BolsilloCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CloudUpload, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.backup_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.backup_desc), style = MaterialTheme.typography.bodySmall, color = BolsilloTheme.colors.textSecondary)
                }
            }
            OutlinedTextField(
                value = url.orEmpty(),
                onValueChange = { url = it },
                label = { Text(stringResource(R.string.backup_url)) },
                placeholder = { Text("bolsillo.tu-cuenta.workers.dev") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = key.orEmpty(),
                onValueChange = { key = it },
                label = { Text(stringResource(R.string.backup_key)) },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, stringResource(R.string.backup_show_key))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            val running = status == BackupStatus.Running
            Button(
                onClick = { viewModel.saveAndBackup(url.orEmpty(), key.orEmpty()) },
                enabled = !running && !url.isNullOrBlank() && !key.isNullOrBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (running) {
                    CircularProgressIndicator(Modifier.padding(end = 8.dp).size(18.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.backup_running))
                } else {
                    Text(stringResource(R.string.backup_now))
                }
            }
            when (val s = status) {
                is BackupStatus.Done -> Text(
                    stringResource(R.string.backup_done, s.movements, s.loans, s.categories),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                is BackupStatus.Failed -> Text(s.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                else -> Unit
            }
            prefs?.lastBackupAt?.let {
                Text(
                    stringResource(R.string.backup_last, LAST_BACKUP_FORMAT.format(Instant.ofEpochMilli(it))),
                    style = MaterialTheme.typography.bodySmall,
                    color = BolsilloTheme.colors.textSecondary,
                )
            }
        }
    }
}
