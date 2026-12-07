package com.adwan.connect

import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.adwan.connect.domain.repository.UpdateDownloadState
import com.adwan.connect.service.CallForegroundService
import com.adwan.connect.service.IncomingCallCoordinator
import com.adwan.connect.service.IncomingCallView
import com.adwan.connect.service.LocalSignalingService
import com.adwan.connect.ui.screens.ChatScreen
import com.adwan.connect.ui.screens.HomeScreen
import com.adwan.connect.ui.screens.NetworkSettingsScreen
import com.adwan.connect.ui.screens.OnboardingProfileScreen
import com.adwan.connect.ui.screens.QrScannerScreen
import com.adwan.connect.ui.screens.SettingsScreen
import com.adwan.connect.ui.screens.VideoCallScreen
import com.adwan.connect.ui.theme.AdwanConnectTheme
import com.adwan.connect.ui.viewmodel.MainViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    companion object {
        const val ACTION_ACCEPT_CALL = "com.adwan.connect.ACTION_ACCEPT_CALL"
        const val ACTION_HANGUP_CALL = "com.adwan.connect.ACTION_HANGUP_CALL"
        const val EXTRA_ACCEPT_CALL_ID = "ACCEPT_CALL_ID"
        const val EXTRA_ACCEPT_UUID = "ACCEPT_CALL_UUID"
        const val EXTRA_ACCEPT_NAME = "ACCEPT_CALL_NAME"
        const val EXTRA_ACCEPT_IP = "ACCEPT_CALL_IP"
        const val EXTRA_ACCEPT_PORT = "ACCEPT_CALL_PORT"
        const val EXTRA_ACCEPT_FP = "ACCEPT_CALL_FP"
        const val EXTRA_ACCEPT_AVATAR = "ACCEPT_CALL_AVATAR"
        const val EXTRA_ACCEPT_VIDEO = "ACCEPT_CALL_VIDEO"
    }

    @Inject lateinit var incomingCallCoordinator: IncomingCallCoordinator

    private val pendingIntentFlow = MutableStateFlow<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingIntentFlow.value = intent

        val signalingIntent = Intent(this, LocalSignalingService::class.java)
        ContextCompat.startForegroundService(this, signalingIntent)

        setContent {
            val viewModel: MainViewModel = hiltViewModel()
            val darkMode by viewModel.darkMode.collectAsState()
            val displayName by viewModel.displayName.collectAsState()
            val localIp by viewModel.localIp.collectAsState()
            val connectionRoute by viewModel.connectionRoute.collectAsState()
            val localCallingEnabled by viewModel.localCallingEnabled.collectAsState()
            val signalingProvider by viewModel.signalingProvider.collectAsState()
            val customWssUrl by viewModel.customWssUrl.collectAsState()
            val stunEnabled by viewModel.stunEnabled.collectAsState()
            val stunUrl by viewModel.stunUrl.collectAsState()
            val turnEnabled by viewModel.turnEnabled.collectAsState()
            val turnUrl by viewModel.turnUrl.collectAsState()
            val turnUsername by viewModel.turnUsername.collectAsState()
            val turnPassword by viewModel.turnPassword.collectAsState()
            val internetRelayEnabled by viewModel.internetRelayEnabled.collectAsState()
            val turnStatus by viewModel.turnServerStatus.collectAsState()
            val diagnosticsSnapshot by viewModel.diagnosticsSnapshot.collectAsState()
            val isTestingNetwork by viewModel.isTestingNetwork.collectAsState()
            val peers by viewModel.discoveredPeers.collectAsState()
            val contacts by viewModel.contacts.collectAsState()
            val history by viewModel.callHistory.collectAsState()
            val incomingInvitation by viewModel.incomingInvitation.collectAsState()
            val activeCall by viewModel.activeCall.collectAsState()
            val callNotice by viewModel.callNoticeMessage.collectAsState()
            val remoteTrack by viewModel.remoteVideoTrack.collectAsState()
            val localTrack by viewModel.localVideoTrack.collectAsState()
            val callStats by viewModel.callStats.collectAsState()
            val audioRoute by viewModel.audioOutputRoute.collectAsState()
            val isScreenSharing by viewModel.isScreenSharing.collectAsState()
            val fileTransfers by viewModel.fileTransfers.collectAsState()
            val videoPreset by viewModel.videoPreset.collectAsState()
            val thermalGuard by viewModel.thermalGuardEnabled.collectAsState()
            val ringingTimeoutSec by viewModel.ringingTimeoutSec.collectAsState()
            val availableUpdate by viewModel.availableUpdate.collectAsState()
            val updateCheckError by viewModel.updateCheckError.collectAsState()
            val updateDownloadState by viewModel.updateDownloadState.collectAsState()
            val latestIntent by pendingIntentFlow.collectAsState()

            val navController = rememberNavController()
            var activeChatPeerUuid by remember { mutableStateOf("") }
            val snackbarHostState = remember { SnackbarHostState() }

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { _ -> }

            LaunchedEffect(Unit) {
                val perms = mutableListOf(
                    Manifest.permission.CAMERA,
                    Manifest.permission.RECORD_AUDIO
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    perms.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    perms.add(Manifest.permission.BLUETOOTH_CONNECT)
                }
                permissionLauncher.launch(perms.toTypedArray())
                viewModel.checkForUpdates()
            }

            LaunchedEffect(latestIntent) {
                val incomingIntent = latestIntent ?: return@LaunchedEffect
                when (incomingIntent.action) {
                    ACTION_ACCEPT_CALL -> {
                        incomingIntent.getStringExtra(EXTRA_ACCEPT_UUID)?.let { peerUuid ->
                            val callId = incomingIntent.getStringExtra(EXTRA_ACCEPT_CALL_ID) ?: ""
                            val name = incomingIntent.getStringExtra(EXTRA_ACCEPT_NAME) ?: "Peer"
                            val ip = incomingIntent.getStringExtra(EXTRA_ACCEPT_IP) ?: ""
                            val port = incomingIntent.getIntExtra(EXTRA_ACCEPT_PORT, 8443)
                            val fp = incomingIntent.getStringExtra(EXTRA_ACCEPT_FP) ?: ""
                            val avatar = incomingIntent.getStringExtra(EXTRA_ACCEPT_AVATAR)
                            val isVideo = incomingIntent.getBooleanExtra(EXTRA_ACCEPT_VIDEO, true)
                            viewModel.acceptIncomingFromIntent(callId, peerUuid, name, ip, port, fp, avatar, isVideo)
                        }
                        pendingIntentFlow.value = null
                    }
                    ACTION_HANGUP_CALL -> {
                        startService(Intent(this@MainActivity, CallForegroundService::class.java).apply {
                            action = CallForegroundService.ACTION_STOP
                        })
                        viewModel.endActiveCall(sendSignal = true)
                        pendingIntentFlow.value = null
                    }
                }
            }

            LaunchedEffect(callNotice) {
                val msg = callNotice ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(msg)
                viewModel.dismissCallNotice()
            }

            val filePickerLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                val targetPeer = activeCall?.peerUuid ?: activeChatPeerUuid
                if (uri != null && targetPeer.isNotBlank()) {
                    viewModel.sendChatFile(targetPeer, uri)
                }
            }

            val screenShareLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val data = result.data
                if (result.resultCode == RESULT_OK && data != null) {
                    val fgs = Intent(this@MainActivity, CallForegroundService::class.java).apply {
                        action = CallForegroundService.ACTION_ENABLE_SCREEN_SHARE
                        putExtra(CallForegroundService.EXTRA_CALL_ID, activeCall?.callId ?: "")
                        putExtra(CallForegroundService.EXTRA_PEER_NAME, activeCall?.peerName ?: "")
                    }
                    ContextCompat.startForegroundService(this@MainActivity, fgs)
                    viewModel.startScreenShare(data)
                }
            }

            AdwanConnectTheme(darkTheme = darkMode) {
                if (incomingInvitation != null && activeCall == null) {
                    val inv = incomingInvitation!!
                    IncomingCallView(
                        callerName = inv.peerName,
                        callerId = inv.peerUuid,
                        callerAvatarUri = inv.peerAvatarUri,
                        isVideoCall = inv.isVideoCall,
                        route = inv.route,
                        onDecline = {
                            startService(Intent(this@MainActivity, CallForegroundService::class.java).apply {
                                action = CallForegroundService.ACTION_STOP_INCOMING
                            })
                            viewModel.declineIncomingCall()
                        },
                        onAnswer = {
                            viewModel.acceptIncomingCall(inv)
                        }
                    )
                } else if (activeCall != null) {
                    val session = activeCall!!
                    val chatList by viewModel.observeChatMessages(session.peerUuid).collectAsState(emptyList())

                    LaunchedEffect(session.callId) {
                        val fgs = Intent(this@MainActivity, CallForegroundService::class.java).apply {
                            action = CallForegroundService.ACTION_START_CALL
                            putExtra(CallForegroundService.EXTRA_CALL_ID, session.callId)
                            putExtra(CallForegroundService.EXTRA_PEER_NAME, session.peerName)
                        }
                        ContextCompat.startForegroundService(this@MainActivity, fgs)
                    }

                    VideoCallScreen(
                        session = session,
                        eglBase = viewModel.webRtcManager.eglBase,
                        remoteVideoTrack = remoteTrack,
                        localVideoTrack = localTrack,
                        stats = callStats,
                        audioOutputRoute = audioRoute,
                        isScreenSharing = isScreenSharing,
                        chatMessages = chatList,
                        fileTransfers = fileTransfers,
                        onToggleMute = { viewModel.toggleMute() },
                        onToggleCamera = { viewModel.toggleCamera() },
                        onFlipCamera = { viewModel.flipCamera() },
                        onToggleSpeakerphone = { viewModel.toggleSpeakerphone() },
                        onCycleAudioRoute = { viewModel.cycleAudioRoute() },
                        onToggleScreenShare = {
                            if (isScreenSharing) {
                                viewModel.stopScreenShare()
                            } else {
                                val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                screenShareLauncher.launch(mpm.createScreenCaptureIntent())
                            }
                        },
                        onEndCall = {
                            startService(Intent(this@MainActivity, CallForegroundService::class.java).apply {
                                action = CallForegroundService.ACTION_STOP
                            })
                            viewModel.endActiveCall()
                        },
                        onSendText = { viewModel.sendChatText(session.peerUuid, it) },
                        onAttachFile = { filePickerLauncher.launch(arrayOf("*/*")) }
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        NavHost(navController = navController, startDestination = "home") {
                        composable("home") {
                            HomeScreen(
                                localIp = localIp,
                                connectionRoute = connectionRoute,
                                discoveredPeers = peers,
                                contacts = contacts,
                                callHistory = history,
                                onScanQr = { navController.navigate("qr_scanner") },
                                onImportQrImage = { uri ->
                                    viewModel.importQrFromImageUri(uri)
                                },
                                onOpenProfile = { navController.navigate("profile") },
                                onOpenSettings = { navController.navigate("settings") },
                                onCallPeer = { uuid, name, ip, port, isVideo ->
                                    viewModel.startOutgoingCall(uuid, name, ip, port, isVideo)
                                },
                                onOpenChat = { uuid, name ->
                                    activeChatPeerUuid = uuid
                                    navController.navigate("chat/$uuid/${Uri.encode(name)}")
                                },
                                onSavePeer = { viewModel.savePeerAsContact(it) },
                                onAddManualContact = { name, ip -> viewModel.addManualContact(name, ip) }
                            )
                        }

                        composable("profile") {
                            OnboardingProfileScreen(
                                viewModel = viewModel,
                                initialName = displayName,
                                localIp = localIp,
                                onContinue = { navController.popBackStack() }
                            )
                        }

                        composable("qr_scanner") {
                            QrScannerScreen(
                                onQrDetected = { raw ->
                                    val payload = viewModel.handleScannedQr(raw)
                                    if (payload != null) {
                                        navController.popBackStack()
                                        viewModel.startOutgoingCall(
                                            payload.uuid,
                                            payload.name,
                                            payload.ip,
                                            payload.port,
                                            true
                                        )
                                    }
                                },
                                onImportImageUri = { uri ->
                                    viewModel.importQrFromImageUri(uri) { payload ->
                                        navController.popBackStack()
                                        viewModel.startOutgoingCall(
                                            payload.uuid,
                                            payload.name,
                                            payload.ip,
                                            payload.port,
                                            true
                                        )
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = "chat/{uuid}/{name}",
                            arguments = listOf(
                                navArgument("uuid") { type = NavType.StringType },
                                navArgument("name") { type = NavType.StringType }
                            )
                        ) { entry ->
                            val uuid = entry.arguments?.getString("uuid") ?: ""
                            val name = Uri.decode(entry.arguments?.getString("name") ?: "")
                            val messages by viewModel.observeChatMessages(uuid).collectAsState(emptyList())
                            ChatScreen(
                                peerName = name,
                                messages = messages,
                                fileTransfers = fileTransfers,
                                onBack = { navController.popBackStack() },
                                onSendText = { viewModel.sendChatText(uuid, it) },
                                onAttachFile = { filePickerLauncher.launch(arrayOf("*/*")) }
                            )
                        }

                        composable("settings") {
                            SettingsScreen(
                                darkMode = darkMode,
                                videoPreset = videoPreset,
                                thermalGuardEnabled = thermalGuard,
                                ringingTimeoutSec = ringingTimeoutSec,
                                fingerprint = viewModel.selfFingerprint,
                                localCallingEnabled = localCallingEnabled,
                                internetRelayEnabled = internetRelayEnabled,
                                signalingProvider = signalingProvider,
                                stunEnabled = stunEnabled,
                                turnEnabled = turnEnabled,
                                availableUpdate = availableUpdate,
                                updateCheckError = updateCheckError,
                                updateDownloadState = updateDownloadState,
                                onBack = { navController.popBackStack() },
                                onOpenNetworkSettings = { navController.navigate("network_settings") },
                                onLanguageSelected = { viewModel.setAppLanguage(it) },
                                onDarkModeChanged = { viewModel.setDarkMode(it) },
                                onVideoPresetChanged = { viewModel.setVideoPreset(it) },
                                onThermalGuardChanged = { viewModel.setThermalGuard(it) },
                                onRingingTimeoutChanged = { viewModel.setRingingTimeoutSec(it) },
                                onCheckUpdates = { viewModel.checkForUpdates() },
                                onDownloadUpdate = { viewModel.downloadAndInstallUpdate(it) },
                                onDismissUpdate = { viewModel.dismissUpdateDialog() }
                            )
                        }

                        composable("network_settings") {
                            NetworkSettingsScreen(
                                localIp = localIp,
                                localCallingEnabled = localCallingEnabled,
                                internetRelayEnabled = internetRelayEnabled,
                                signalingProvider = signalingProvider,
                                customWssUrl = customWssUrl,
                                stunEnabled = stunEnabled,
                                stunServersText = stunUrl,
                                turnEnabled = turnEnabled,
                                turnUrl = turnUrl,
                                turnUsername = turnUsername,
                                turnPassword = turnPassword,
                                turnStatus = turnStatus,
                                diagnostics = diagnosticsSnapshot,
                                isTestingNetwork = isTestingNetwork,
                                onBack = { navController.popBackStack() },
                                onSaveNetworkSettings = { localEn, netEn, prov, customWss, stunEn, stunTxt, turnEn, tUrl, tUser, tPass ->
                                    viewModel.saveNetworkSettings(
                                        localCallingEnabled = localEn,
                                        internetRelayEnabled = netEn,
                                        signalingProvider = prov,
                                        customWssUrl = customWss,
                                        stunEnabled = stunEn,
                                        stunText = stunTxt,
                                        turnEnabled = turnEn,
                                        turnUrl = tUrl,
                                        turnUsername = tUser,
                                        turnPassword = tPass
                                    )
                                },
                                onFetchMeteredTurn = { url -> viewModel.fetchAndVerifyMeteredTurn(url) },
                                onTestNetwork = { viewModel.runNetworkDiagnostics() },
                                onResetNetworkDefaults = { viewModel.resetNetworkSettingsToDefaults() }
                            )
                        }
                        }

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(16.dp)
                        )
                    }

                    if (availableUpdate != null) {
                        val upd = availableUpdate!!
                        val lang = Locale.getDefault().language
                        val changelog = when (lang) {
                            "ar" -> upd.changelogAr.ifBlank { upd.releaseNotes }
                            "tr" -> upd.changelogTr.ifBlank { upd.releaseNotes }
                            else -> upd.changelogEn.ifBlank { upd.releaseNotes }
                        }
                        AlertDialog(
                            onDismissRequest = { viewModel.dismissUpdateDialog() },
                            title = { Text(stringResource(R.string.update_available_title, upd.versionName)) },
                            text = {
                                Column {
                                    if (upd.releaseDate.isNotBlank()) {
                                        Text(
                                            text = "${upd.releaseDate} · v${upd.versionName} (${upd.versionCode})",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }
                                    Text(changelog, style = MaterialTheme.typography.bodyMedium)
                                    when (val dl = updateDownloadState) {
                                        is UpdateDownloadState.Progress -> {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            LinearProgressIndicator(
                                                progress = { dl.percent / 100f },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Text("${dl.percent}%", style = MaterialTheme.typography.labelMedium)
                                        }
                                        is UpdateDownloadState.Failed -> {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(dl.message, color = MaterialTheme.colorScheme.error)
                                        }
                                        else -> Unit
                                    }
                                }
                            },
                            confirmButton = {
                                val isDownloading = updateDownloadState is UpdateDownloadState.Progress
                                Button(
                                    onClick = { viewModel.downloadAndInstallUpdate(upd) },
                                    enabled = !isDownloading
                                ) {
                                    Text(stringResource(R.string.update_now))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                                    Text(stringResource(R.string.update_later))
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIntentFlow.value = intent
    }

    override fun onResume() {
        super.onResume()
        incomingCallCoordinator.setForegroundUiActive(true)
    }

    override fun onPause() {
        incomingCallCoordinator.setForegroundUiActive(false)
        super.onPause()
    }
}
