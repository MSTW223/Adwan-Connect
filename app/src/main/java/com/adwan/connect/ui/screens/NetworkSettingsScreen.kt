package com.adwan.connect.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.adwan.connect.R
import com.adwan.connect.core.webrtc.TurnConfigValidator
import com.adwan.connect.domain.model.NetworkDiagnosticsSnapshot
import com.adwan.connect.domain.model.NetworkProbeStatus
import com.adwan.connect.domain.model.SignalingProviderType
import com.adwan.connect.domain.model.TurnServerStatus

@Composable
fun NetworkSettingsScreen(
    localIp: String,
    localCallingEnabled: Boolean,
    internetRelayEnabled: Boolean,
    signalingProvider: SignalingProviderType,
    customWssUrl: String,
    stunEnabled: Boolean,
    stunServersText: String,
    turnEnabled: Boolean,
    turnUrl: String,
    turnUsername: String,
    turnPassword: String,
    turnStatus: TurnServerStatus,
    diagnostics: NetworkDiagnosticsSnapshot,
    isTestingNetwork: Boolean,
    onBack: () -> Unit,
    onSaveNetworkSettings: (
        localEnabled: Boolean,
        internetEnabled: Boolean,
        provider: SignalingProviderType,
        customWss: String,
        stunEnabled: Boolean,
        stunText: String,
        turnEnabled: Boolean,
        turnUrl: String,
        turnUser: String,
        turnPass: String
    ) -> Unit,
    onFetchMeteredTurn: (String) -> Unit,
    onTestNetwork: () -> Unit,
    onResetNetworkDefaults: () -> Unit
) {
    var localDraft by remember(localCallingEnabled) { mutableStateOf(localCallingEnabled) }
    var internetDraft by remember(internetRelayEnabled) { mutableStateOf(internetRelayEnabled) }
    var providerDraft by remember(signalingProvider) { mutableStateOf(signalingProvider) }
    var customWssDraft by remember(customWssUrl) { mutableStateOf(customWssUrl) }
    var stunEnabledDraft by remember(stunEnabled) { mutableStateOf(stunEnabled) }
    var stunTextDraft by remember(stunServersText) { mutableStateOf(stunServersText) }
    var turnEnabledDraft by remember(turnEnabled) { mutableStateOf(turnEnabled) }
    var turnUrlDraft by remember(turnUrl) { mutableStateOf(turnUrl) }
    var turnUserDraft by remember(turnUsername) { mutableStateOf(turnUsername) }
    var turnPassDraft by remember(turnPassword) { mutableStateOf(turnPassword) }
    var showAdvanced by remember { mutableStateOf(false) }
    var savedNotice by remember { mutableStateOf(false) }

    fun persistDrafts() {
        onSaveNetworkSettings(
            localDraft,
            internetDraft,
            providerDraft,
            customWssDraft,
            stunEnabledDraft,
            stunTextDraft,
            turnEnabledDraft,
            turnUrlDraft,
            turnUserDraft,
            turnPassDraft
        )
        savedNotice = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                title = { Text(stringResource(R.string.network_settings_title)) }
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
            NetworkCard(title = stringResource(R.string.network_essentials_title)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.local_calling_enable_label),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "LAN IP: $localIp",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Switch(
                        checked = localDraft,
                        onCheckedChange = {
                            localDraft = it
                            persistDrafts()
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.internet_relay_enable_label),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = stringResource(R.string.stun_turn_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = internetDraft,
                        onCheckedChange = {
                            internetDraft = it
                            persistDrafts()
                        }
                    )
                }
            }

            NetworkCard(title = stringResource(R.string.connection_status_title)) {
                val stunList = remember(stunTextDraft) { TurnConfigValidator.parseStunServerList(stunTextDraft) }
                StatusMetricRow(
                    label = stringResource(R.string.status_signaling_label),
                    value = if (diagnostics.testedAtEpochMs > 0L) {
                        "${providerDraft.name} · ${if (diagnostics.signalingConnected) "OK" else "Offline"}"
                    } else {
                        providerDraft.name
                    }
                )
                StatusMetricRow(
                    label = stringResource(R.string.status_stun_label),
                    value = if (stunEnabledDraft) "${stunList.size} servers" else "Off"
                )
                StatusMetricRow(
                    label = stringResource(R.string.status_turn_label),
                    value = when {
                        !turnEnabledDraft -> "Off"
                        turnStatus.isValid -> "${turnStatus.serverCount} relays (${turnStatus.supportedProtocols.joinToString("/")})"
                        turnUrlDraft.isNotBlank() -> turnStatus.summaryMessage.ifBlank { "Configured (Unverified)" }
                        else -> "Not configured"
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        persistDrafts()
                        onTestNetwork()
                    },
                    enabled = !isTestingNetwork,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isTestingNetwork) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null)
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(
                            if (isTestingNetwork) R.string.testing_network_btn else R.string.test_network_btn
                        )
                    )
                }

                if (diagnostics.status != NetworkProbeStatus.IDLE && diagnostics.summaryMessage.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = diagnostics.summaryMessage,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = when (diagnostics.status) {
                            NetworkProbeStatus.PASSED -> MaterialTheme.colorScheme.secondary
                            NetworkProbeStatus.PARTIAL -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.error
                        }
                    )
                }
            }

            OutlinedButton(
                onClick = { showAdvanced = !showAdvanced },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(stringResource(R.string.advanced_network_settings))
            }

            AnimatedVisibility(visible = showAdvanced) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    NetworkCard(title = stringResource(R.string.signaling_provider_title)) {
                        SignalingProviderType.entries.forEach { option ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RadioButton(
                                    selected = providerDraft == option,
                                    onClick = {
                                        providerDraft = option
                                        savedNotice = false
                                    }
                                )
                                Text(
                                    text = when (option) {
                                        SignalingProviderType.AUTO_HYBRID -> stringResource(R.string.provider_auto_hybrid)
                                        SignalingProviderType.LAN_ONLY -> stringResource(R.string.provider_lan_only)
                                        SignalingProviderType.PUBLIC_MQTT_WSS -> stringResource(R.string.provider_public_mqtt)
                                        SignalingProviderType.CUSTOM_WSS -> stringResource(R.string.provider_custom_wss)
                                    },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        if (providerDraft == SignalingProviderType.CUSTOM_WSS) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = customWssDraft,
                                onValueChange = {
                                    customWssDraft = it
                                    savedNotice = false
                                },
                                label = { Text(stringResource(R.string.custom_wss_label)) },
                                placeholder = { Text("wss://signal.yourdomain.com/ws") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    NetworkCard(title = stringResource(R.string.stun_servers_title)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.stun_enable_label), style = MaterialTheme.typography.bodyLarge)
                            Switch(
                                checked = stunEnabledDraft,
                                onCheckedChange = {
                                    stunEnabledDraft = it
                                    savedNotice = false
                                }
                            )
                        }
                        if (stunEnabledDraft) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = stunTextDraft,
                                onValueChange = {
                                    stunTextDraft = it
                                    savedNotice = false
                                },
                                label = { Text(stringResource(R.string.stun_server_label)) },
                                placeholder = { Text(TurnConfigValidator.DEFAULT_STUN_LIST_TEXT) },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = {
                                    stunTextDraft = TurnConfigValidator.DEFAULT_STUN_LIST_TEXT
                                    savedNotice = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.restore_default_stun_btn))
                            }
                        }
                    }

                    NetworkCard(title = stringResource(R.string.turn_server_config_title)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.turn_enable_label), style = MaterialTheme.typography.bodyLarge)
                            Switch(
                                checked = turnEnabledDraft,
                                onCheckedChange = {
                                    turnEnabledDraft = it
                                    savedNotice = false
                                }
                            )
                        }
                        if (turnEnabledDraft) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = turnUrlDraft,
                                onValueChange = {
                                    turnUrlDraft = it
                                    savedNotice = false
                                },
                                label = { Text(stringResource(R.string.turn_server_label)) },
                                placeholder = { Text(stringResource(R.string.turn_server_hint)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (turnUrlDraft.trim().startsWith("http", ignoreCase = true)) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        persistDrafts()
                                        onFetchMeteredTurn(turnUrlDraft)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.fetch_verify_metered_btn))
                                }
                            } else {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = turnUserDraft,
                                        onValueChange = {
                                            turnUserDraft = it
                                            savedNotice = false
                                        },
                                        label = { Text(stringResource(R.string.turn_user_label)) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = turnPassDraft,
                                        onValueChange = {
                                            turnPassDraft = it
                                            savedNotice = false
                                        },
                                        label = { Text(stringResource(R.string.turn_pass_label)) },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            if (turnStatus.summaryMessage.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = turnStatus.summaryMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (turnStatus.isValid) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { persistDrafts() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.save_network_settings))
                    }

                    OutlinedButton(
                        onClick = {
                            onResetNetworkDefaults()
                            savedNotice = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(stringResource(R.string.reset_network_defaults_btn))
                    }
                }
            }

            if (savedNotice) {
                Text(
                    text = stringResource(R.string.saved_network_toast),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun NetworkCard(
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

@Composable
private fun StatusMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
