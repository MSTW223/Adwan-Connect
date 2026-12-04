package com.adwan.connect.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.adwan.connect.BuildConfig
import com.adwan.connect.R
import com.adwan.connect.domain.model.AppUpdateInfo
import com.adwan.connect.domain.model.VideoResolutionPreset
import com.adwan.connect.domain.repository.UpdateDownloadState
import java.util.Locale

@Composable
fun SettingsScreen(
    darkMode: Boolean,
    videoPreset: VideoResolutionPreset,
    thermalGuardEnabled: Boolean,
    fingerprint: String,
    firebaseRtdbUrl: String,
    turnUrl: String,
    turnUsername: String,
    turnPassword: String,
    availableUpdate: AppUpdateInfo?,
    updateDownloadState: UpdateDownloadState?,
    onBack: () -> Unit,
    onLanguageSelected: (String) -> Unit,
    onDarkModeChanged: (Boolean) -> Unit,
    onVideoPresetChanged: (VideoResolutionPreset) -> Unit,
    onThermalGuardChanged: (Boolean) -> Unit,
    onSaveExternalNetwork: (String, String, String, String) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (AppUpdateInfo) -> Unit,
    onDismissUpdate: () -> Unit
) {
    var checkedOnce by remember { mutableStateOf(false) }
    var rtdbDraft by remember(firebaseRtdbUrl) { mutableStateOf(firebaseRtdbUrl) }
    var turnUrlDraft by remember(turnUrl) { mutableStateOf(turnUrl) }
    var turnUserDraft by remember(turnUsername) { mutableStateOf(turnUsername) }
    var turnPassDraft by remember(turnPassword) { mutableStateOf(turnPassword) }
    var networkSavedNotice by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                title = { Text(stringResource(R.string.settings_title)) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SettingsSectionCard(title = stringResource(R.string.language_setting)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { onLanguageSelected("ar") }, modifier = Modifier.weight(1f)) {
                        Text("العربية")
                    }
                    OutlinedButton(onClick = { onLanguageSelected("tr") }, modifier = Modifier.weight(1f)) {
                        Text("Türkçe")
                    }
                    OutlinedButton(onClick = { onLanguageSelected("en") }, modifier = Modifier.weight(1f)) {
                        Text("English")
                    }
                }
            }

            SettingsSectionCard(title = stringResource(R.string.video_quality_setting)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    RadioButton(
                        selected = videoPreset == VideoResolutionPreset.FHD_1080P,
                        onClick = { onVideoPresetChanged(VideoResolutionPreset.FHD_1080P) }
                    )
                    Text(stringResource(R.string.quality_1080p), style = MaterialTheme.typography.bodyMedium)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    RadioButton(
                        selected = videoPreset == VideoResolutionPreset.HD_720P,
                        onClick = { onVideoPresetChanged(VideoResolutionPreset.HD_720P) }
                    )
                    Text(stringResource(R.string.quality_720p), style = MaterialTheme.typography.bodyMedium)
                }
            }

            SettingsSectionCard(title = stringResource(R.string.thermal_guard_setting)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.thermal_guard_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    )
                    Switch(checked = thermalGuardEnabled, onCheckedChange = onThermalGuardChanged)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.dark_mode_setting), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = darkMode, onCheckedChange = onDarkModeChanged)
                }
            }

            SettingsSectionCard(title = stringResource(R.string.external_signaling_title)) {
                Text(
                    text = stringResource(R.string.external_signaling_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = rtdbDraft,
                    onValueChange = {
                        rtdbDraft = it
                        networkSavedNotice = false
                    },
                    label = { Text(stringResource(R.string.firebase_rtdb_label)) },
                    placeholder = { Text(stringResource(R.string.firebase_rtdb_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = turnUrlDraft,
                    onValueChange = {
                        turnUrlDraft = it
                        networkSavedNotice = false
                    },
                    label = { Text(stringResource(R.string.turn_server_label)) },
                    placeholder = { Text(stringResource(R.string.turn_server_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = turnUserDraft,
                        onValueChange = {
                            turnUserDraft = it
                            networkSavedNotice = false
                        },
                        label = { Text(stringResource(R.string.turn_user_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = turnPassDraft,
                        onValueChange = {
                            turnPassDraft = it
                            networkSavedNotice = false
                        },
                        label = { Text(stringResource(R.string.turn_pass_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        onSaveExternalNetwork(rtdbDraft, turnUrlDraft, turnUserDraft, turnPassDraft)
                        networkSavedNotice = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.save_network_settings))
                }
                if (networkSavedNotice) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.saved_network_toast),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            SettingsSectionCard(title = stringResource(R.string.encryption_fingerprint_label)) {
                Text(
                    text = fingerprint,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        checkedOnce = true
                        onCheckUpdates()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                    Text(
                        text = " ${stringResource(R.string.check_updates)} (v${BuildConfig.VERSION_NAME})"
                    )
                }
                if (checkedOnce && availableUpdate == null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.update_up_to_date),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }

    if (availableUpdate != null) {
        val lang = Locale.getDefault().language
        val changelog = when (lang) {
            "ar" -> availableUpdate.changelogAr
            "tr" -> availableUpdate.changelogTr
            else -> availableUpdate.changelogEn
        }
        AlertDialog(
            onDismissRequest = onDismissUpdate,
            title = { Text(stringResource(R.string.update_available_title, availableUpdate.versionName)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(changelog, style = MaterialTheme.typography.bodyMedium)
                    when (updateDownloadState) {
                        is UpdateDownloadState.Progress -> {
                            LinearProgressIndicator(
                                progress = { updateDownloadState.percent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("${updateDownloadState.percent}%", style = MaterialTheme.typography.labelMedium)
                        }
                        is UpdateDownloadState.Failed -> {
                            Text(updateDownloadState.message, color = MaterialTheme.colorScheme.error)
                        }
                        else -> Unit
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onDownloadUpdate(availableUpdate) }) {
                    Text(stringResource(R.string.download_and_install))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissUpdate) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}
