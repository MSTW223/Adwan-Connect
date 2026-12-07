package com.adwan.connect.ui.screens

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.adwan.connect.BuildConfig
import com.adwan.connect.R
import com.adwan.connect.domain.model.AppUpdateInfo
import com.adwan.connect.domain.model.VideoResolutionPreset
import com.adwan.connect.domain.repository.UpdateDownloadState

@Composable
fun SettingsScreen(
    darkMode: Boolean,
    videoPreset: VideoResolutionPreset,
    thermalGuardEnabled: Boolean,
    ringingTimeoutSec: Int,
    fingerprint: String,
    internetRelayEnabled: Boolean,
    stunEnabled: Boolean,
    stunUrl: String,
    turnEnabled: Boolean,
    turnUrl: String,
    turnUsername: String,
    turnPassword: String,
    availableUpdate: AppUpdateInfo?,
    updateCheckError: String?,
    updateDownloadState: UpdateDownloadState?,
    onBack: () -> Unit,
    onLanguageSelected: (String) -> Unit,
    onDarkModeChanged: (Boolean) -> Unit,
    onVideoPresetChanged: (VideoResolutionPreset) -> Unit,
    onThermalGuardChanged: (Boolean) -> Unit,
    onRingingTimeoutChanged: (Int) -> Unit,
    onSaveIceSettings: (Boolean, Boolean, String, Boolean, String, String, String) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (AppUpdateInfo) -> Unit,
    onDismissUpdate: () -> Unit
) {
    val context = LocalContext.current
    var checkedOnce by remember { mutableStateOf(false) }
    var relayEnabledDraft by remember(internetRelayEnabled) { mutableStateOf(internetRelayEnabled) }
    var stunEnabledDraft by remember(stunEnabled) { mutableStateOf(stunEnabled) }
    var stunUrlDraft by remember(stunUrl) { mutableStateOf(stunUrl) }
    var turnEnabledDraft by remember(turnEnabled) { mutableStateOf(turnEnabled) }
    var turnUrlDraft by remember(turnUrl) { mutableStateOf(turnUrl) }
    var turnUserDraft by remember(turnUsername) { mutableStateOf(turnUsername) }
    var turnPassDraft by remember(turnPassword) { mutableStateOf(turnPassword) }
    var networkSavedNotice by remember { mutableStateOf(false) }

    val canUseFullScreenIntent = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.canUseFullScreenIntent()
        } else {
            true
        }
    }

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

            SettingsSectionCard(title = stringResource(R.string.ring_timeout_setting, ringingTimeoutSec)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(30, 45, 60).forEach { sec ->
                        OutlinedButton(
                            onClick = { onRingingTimeoutChanged(sec) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("${sec}s${if (ringingTimeoutSec == sec) " ✓" else ""}")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(
                        if (canUseFullScreenIntent) R.string.lockscreen_permission_ok else R.string.lockscreen_permission_needed
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (canUseFullScreenIntent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                )
                if (!canUseFullScreenIntent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.grant_permission_btn))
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

            SettingsSectionCard(title = stringResource(R.string.stun_turn_title)) {
                Text(
                    text = stringResource(R.string.stun_turn_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.internet_relay_enable_label),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    )
                    Switch(
                        checked = relayEnabledDraft,
                        onCheckedChange = { enabled ->
                            relayEnabledDraft = enabled
                            onSaveIceSettings(
                                enabled,
                                stunEnabledDraft,
                                stunUrlDraft,
                                turnEnabledDraft,
                                turnUrlDraft,
                                turnUserDraft,
                                turnPassDraft
                            )
                            networkSavedNotice = true
                        }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.stun_enable_label),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    )
                    Switch(
                        checked = stunEnabledDraft,
                        onCheckedChange = { enabled ->
                            stunEnabledDraft = enabled
                            onSaveIceSettings(
                                relayEnabledDraft,
                                enabled,
                                stunUrlDraft,
                                turnEnabledDraft,
                                turnUrlDraft,
                                turnUserDraft,
                                turnPassDraft
                            )
                            networkSavedNotice = true
                        }
                    )
                }
                if (stunEnabledDraft) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = stunUrlDraft,
                        onValueChange = {
                            stunUrlDraft = it
                            networkSavedNotice = false
                        },
                        label = { Text(stringResource(R.string.stun_server_label)) },
                        placeholder = { Text(stringResource(R.string.stun_server_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.turn_enable_label),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    )
                    Switch(
                        checked = turnEnabledDraft,
                        onCheckedChange = { enabled ->
                            turnEnabledDraft = enabled
                            onSaveIceSettings(
                                relayEnabledDraft,
                                stunEnabledDraft,
                                stunUrlDraft,
                                enabled,
                                turnUrlDraft,
                                turnUserDraft,
                                turnPassDraft
                            )
                            networkSavedNotice = true
                        }
                    )
                }
                if (turnEnabledDraft) {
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
                    if (!turnUrlDraft.trim().startsWith("http", ignoreCase = true)) {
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
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        onSaveIceSettings(
                            relayEnabledDraft,
                            stunEnabledDraft,
                            stunUrlDraft,
                            turnEnabledDraft,
                            turnUrlDraft,
                            turnUserDraft,
                            turnPassDraft
                        )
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
                if (updateCheckError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = updateCheckError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (checkedOnce && availableUpdate == null) {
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
