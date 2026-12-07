package com.adwan.connect.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adwan.connect.R
import com.adwan.connect.domain.model.CallRecord
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.Contact
import com.adwan.connect.domain.model.LocalPeer
import java.text.DateFormat
import java.util.Date

@Composable
fun HomeScreen(
    localIp: String,
    connectionRoute: ConnectionRoute,
    discoveredPeers: List<LocalPeer>,
    contacts: List<Contact>,
    callHistory: List<CallRecord>,
    onScanQr: () -> Unit,
    onImportQrImage: (Uri) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onCallPeer: (uuid: String, name: String, ip: String, port: Int, isVideo: Boolean) -> Unit,
    onOpenChat: (uuid: String, name: String) -> Unit,
    onSavePeer: (LocalPeer) -> Unit,
    onAddManualContact: (name: String, ip: String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddManualDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val qrImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            showAddManualDialog = false
            onImportQrImage(uri)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "LAN IP: $localIp",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary
                        )
                        val routeRes = when (connectionRoute) {
                            ConnectionRoute.LAN_LOCAL -> R.string.route_lan_label
                            ConnectionRoute.INTERNET_RELAY -> R.string.route_internet_label
                            ConnectionRoute.OFFLINE -> R.string.route_offline_label
                        }
                        val routeColor = when (connectionRoute) {
                            ConnectionRoute.LAN_LOCAL -> MaterialTheme.colorScheme.secondary
                            ConnectionRoute.INTERNET_RELAY -> MaterialTheme.colorScheme.primary
                            ConnectionRoute.OFFLINE -> MaterialTheme.colorScheme.error
                        }
                        Text(
                            text = stringResource(routeRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = routeColor
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showAddManualDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = stringResource(R.string.add_contact_manual)
                        )
                    }
                    IconButton(onClick = onOpenProfile) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = stringResource(R.string.nav_profile)
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.nav_settings)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onScanQr,
                icon = { Icon(Icons.Rounded.QrCodeScanner, contentDescription = null) },
                text = { Text(stringResource(R.string.scan_qr_button)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            text = stringResource(R.string.tab_lan_devices),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            text = stringResource(R.string.tab_contacts),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = {
                        Text(
                            text = stringResource(R.string.tab_history),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }

            when (selectedTab) {
                0 -> LanDevicesList(
                    peers = discoveredPeers,
                    onCall = onCallPeer,
                    onChat = onOpenChat,
                    onSave = onSavePeer
                )
                1 -> SavedContactsList(
                    contacts = contacts,
                    onCall = onCallPeer,
                    onChat = onOpenChat
                )
                2 -> CallHistoryList(records = callHistory)
            }
        }
    }

    if (showAddManualDialog) {
        var name by remember { mutableStateOf("") }
        var ipOrInvite by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddManualDialog = false },
            title = { Text(stringResource(R.string.add_contact_manual)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.display_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ipOrInvite,
                        onValueChange = { ipOrInvite = it },
                        label = { Text(stringResource(R.string.ip_or_invite_label)) },
                        placeholder = { Text("192.168.1.50 / adwan://connect?...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotEmpty()) ipOrInvite = pasted
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.paste_link), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { qrImageLauncher.launch("image/*") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.import_qr_image), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = ipOrInvite.trim()
                    val isInvite = trimmed.startsWith("adwan://connect") || trimmed.startsWith("{")
                    if (trimmed.isNotBlank() && (name.isNotBlank() || isInvite)) {
                        onAddManualContact(name, trimmed)
                        showAddManualDialog = false
                    }
                }) {
                    Text(stringResource(R.string.save_contact))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddManualDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun LanDevicesList(
    peers: List<LocalPeer>,
    onCall: (String, String, String, Int, Boolean) -> Unit,
    onChat: (String, String) -> Unit,
    onSave: (LocalPeer) -> Unit
) {
    if (peers.isEmpty()) {
        EmptyStateBox(text = stringResource(R.string.no_lan_peers))
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(peers, key = { it.uuid }) { peer ->
            PeerRowCard(
                title = peer.displayName,
                subtitle = "${peer.ipAddress}:${peer.wsPort} · ${stringResource(R.string.online_lan)}",
                isVerified = false,
                onVideoCall = { onCall(peer.uuid, peer.displayName, peer.ipAddress, peer.wsPort, true) },
                onAudioCall = { onCall(peer.uuid, peer.displayName, peer.ipAddress, peer.wsPort, false) },
                onChat = { onChat(peer.uuid, peer.displayName) },
                onSave = { onSave(peer) }
            )
        }
    }
}

@Composable
private fun SavedContactsList(
    contacts: List<Contact>,
    onCall: (String, String, String, Int, Boolean) -> Unit,
    onChat: (String, String) -> Unit
) {
    if (contacts.isEmpty()) {
        EmptyStateBox(text = stringResource(R.string.no_contacts_yet))
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(contacts, key = { it.uuid }) { contact ->
            PeerRowCard(
                title = contact.displayName,
                subtitle = "${contact.lastKnownIp}:${contact.wsPort}",
                isVerified = contact.isVerified,
                onVideoCall = { onCall(contact.uuid, contact.displayName, contact.lastKnownIp, contact.wsPort, true) },
                onAudioCall = { onCall(contact.uuid, contact.displayName, contact.lastKnownIp, contact.wsPort, false) },
                onChat = { onChat(contact.uuid, contact.displayName) },
                onSave = null
            )
        }
    }
}

@Composable
private fun CallHistoryList(records: List<CallRecord>) {
    if (records.isEmpty()) {
        EmptyStateBox(text = stringResource(R.string.no_history_yet))
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(records, key = { it.id }) { record ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record.peerName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val dateStr = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                            .format(Date(record.timestampEpochMs))
                        Text(
                            text = "${record.direction.name} · ${record.durationSec}s · $dateStr",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (record.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun PeerRowCard(
    title: String,
    subtitle: String,
    isVerified: Boolean,
    onVideoCall: () -> Unit,
    onAudioCall: () -> Unit,
    onChat: () -> Unit,
    onSave: (() -> Unit)?
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isVerified) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = stringResource(R.string.saved_verified),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (onSave != null) {
                    IconButton(onClick = onSave) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = stringResource(R.string.save_contact))
                    }
                }
                IconButton(onClick = onChat) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = stringResource(R.string.open_chat))
                }
                IconButton(onClick = onAudioCall) {
                    Icon(Icons.Rounded.Call, contentDescription = stringResource(R.string.call_audio))
                }
                IconButton(onClick = onVideoCall) {
                    Icon(
                        Icons.Rounded.Videocam,
                        contentDescription = stringResource(R.string.call_video),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyStateBox(text: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
