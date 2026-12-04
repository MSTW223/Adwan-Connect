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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.adwan.connect.service.CallForegroundService
import com.adwan.connect.service.LocalSignalingService
import com.adwan.connect.ui.screens.ChatScreen
import com.adwan.connect.ui.screens.HomeScreen
import com.adwan.connect.ui.screens.OnboardingProfileScreen
import com.adwan.connect.ui.screens.QrScannerScreen
import com.adwan.connect.ui.screens.SettingsScreen
import com.adwan.connect.ui.screens.VideoCallScreen
import com.adwan.connect.ui.theme.AdwanConnectTheme
import com.adwan.connect.ui.viewmodel.MainViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val signalingIntent = Intent(this, LocalSignalingService::class.java)
        ContextCompat.startForegroundService(this, signalingIntent)

        setContent {
            val viewModel: MainViewModel = hiltViewModel()
            val darkMode by viewModel.darkMode.collectAsState()
            val displayName by viewModel.displayName.collectAsState()
            val localIp by viewModel.localIp.collectAsState()
            val connectionRoute by viewModel.connectionRoute.collectAsState()
            val firebaseRtdbUrl by viewModel.firebaseRtdbUrl.collectAsState()
            val turnUrl by viewModel.turnUrl.collectAsState()
            val turnUsername by viewModel.turnUsername.collectAsState()
            val turnPassword by viewModel.turnPassword.collectAsState()
            val peers by viewModel.discoveredPeers.collectAsState()
            val contacts by viewModel.contacts.collectAsState()
            val history by viewModel.callHistory.collectAsState()
            val activeCall by viewModel.activeCall.collectAsState()
            val remoteTrack by viewModel.remoteVideoTrack.collectAsState()
            val localTrack by viewModel.localVideoTrack.collectAsState()
            val callStats by viewModel.callStats.collectAsState()
            val isScreenSharing by viewModel.isScreenSharing.collectAsState()
            val fileTransfers by viewModel.fileTransfers.collectAsState()
            val videoPreset by viewModel.videoPreset.collectAsState()
            val thermalGuard by viewModel.thermalGuardEnabled.collectAsState()
            val availableUpdate by viewModel.availableUpdate.collectAsState()
            val updateDownloadState by viewModel.updateDownloadState.collectAsState()

            val navController = rememberNavController()
            var activeChatPeerUuid by remember { mutableStateOf("") }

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

                intent?.getStringExtra("ACCEPT_CALL_UUID")?.let { peerUuid ->
                    val name = intent.getStringExtra("ACCEPT_CALL_NAME") ?: "Peer"
                    val ip = intent.getStringExtra("ACCEPT_CALL_IP") ?: ""
                    val port = intent.getIntExtra("ACCEPT_CALL_PORT", 8443)
                    val isVideo = intent.getBooleanExtra("ACCEPT_CALL_VIDEO", true)
                    viewModel.startIncomingCallSession(peerUuid, name, ip, port, isVideo)
                }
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
                        putExtra(CallForegroundService.EXTRA_PEER_NAME, activeCall?.peerName ?: "")
                    }
                    ContextCompat.startForegroundService(this@MainActivity, fgs)
                    viewModel.startScreenShare(data)
                }
            }

            AdwanConnectTheme(darkTheme = darkMode) {
                if (activeCall != null) {
                    val session = activeCall!!
                    val chatList by viewModel.observeChatMessages(session.peerUuid).collectAsState(emptyList())

                    LaunchedEffect(session.peerUuid) {
                        val fgs = Intent(this@MainActivity, CallForegroundService::class.java).apply {
                            action = CallForegroundService.ACTION_START_CALL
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
                        isScreenSharing = isScreenSharing,
                        chatMessages = chatList,
                        fileTransfers = fileTransfers,
                        onToggleMute = { viewModel.toggleMute() },
                        onToggleCamera = { viewModel.toggleCamera() },
                        onFlipCamera = { viewModel.flipCamera() },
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
                    NavHost(navController = navController, startDestination = "home") {
                        composable("home") {
                            HomeScreen(
                                localIp = localIp,
                                connectionRoute = connectionRoute,
                                discoveredPeers = peers,
                                contacts = contacts,
                                callHistory = history,
                                onScanQr = { navController.navigate("qr_scanner") },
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
                                fingerprint = viewModel.selfFingerprint,
                                firebaseRtdbUrl = firebaseRtdbUrl,
                                turnUrl = turnUrl,
                                turnUsername = turnUsername,
                                turnPassword = turnPassword,
                                availableUpdate = availableUpdate,
                                updateDownloadState = updateDownloadState,
                                onBack = { navController.popBackStack() },
                                onLanguageSelected = { viewModel.setAppLanguage(it) },
                                onDarkModeChanged = { viewModel.setDarkMode(it) },
                                onVideoPresetChanged = { viewModel.setVideoPreset(it) },
                                onThermalGuardChanged = { viewModel.setThermalGuard(it) },
                                onSaveExternalNetwork = { rtdb, turn, user, pass ->
                                    viewModel.saveExternalNetworkSettings(rtdb, turn, user, pass)
                                },
                                onCheckUpdates = { viewModel.checkForUpdates() },
                                onDownloadUpdate = { viewModel.downloadAndInstallUpdate(it) },
                                onDismissUpdate = { viewModel.dismissUpdateDialog() }
                            )
                        }
                    }
                }
            }
        }
    }
}
