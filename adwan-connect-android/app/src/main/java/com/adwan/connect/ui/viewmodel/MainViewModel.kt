package com.adwan.connect.ui.viewmodel

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adwan.connect.core.qr.QrCodecManager
import com.adwan.connect.core.updater.AppUpdateManager
import com.adwan.connect.core.webrtc.AdwanWebRtcManager
import com.adwan.connect.data.local.SecurityKeyManager
import com.adwan.connect.domain.model.AppUpdateInfo
import com.adwan.connect.domain.model.CallDirection
import com.adwan.connect.domain.model.CallQualityStats
import com.adwan.connect.domain.model.CallRecord
import com.adwan.connect.domain.model.ChatMessage
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.Contact
import com.adwan.connect.domain.model.FileTransferProgress
import com.adwan.connect.domain.model.LocalPeer
import com.adwan.connect.domain.model.MessageType
import com.adwan.connect.domain.model.QrConnectPayload
import com.adwan.connect.domain.model.SignalingEnvelope
import com.adwan.connect.domain.model.SignalingType
import com.adwan.connect.domain.model.VideoResolutionPreset
import com.adwan.connect.domain.repository.ContactRepository
import com.adwan.connect.domain.repository.DiscoveryRepository
import com.adwan.connect.domain.repository.SignalingRepository
import com.adwan.connect.domain.repository.UpdateDownloadState
import com.adwan.connect.service.LocalSignalingService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.webrtc.VideoTrack
import java.util.UUID
import javax.inject.Inject

data class ActiveCallSession(
    val peerUuid: String,
    val peerName: String,
    val peerIp: String,
    val peerPort: Int,
    val isVideoCall: Boolean,
    val startedAtMs: Long = System.currentTimeMillis(),
    val isMuted: Boolean = false,
    val isCameraEnabled: Boolean = true
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val keyManager: SecurityKeyManager,
    private val contactRepository: ContactRepository,
    private val discoveryRepository: DiscoveryRepository,
    private val signalingRepository: SignalingRepository,
    val webRtcManager: AdwanWebRtcManager,
    private val qrCodecManager: QrCodecManager,
    private val updateManager: AppUpdateManager
) : ViewModel() {

    val selfUuid: String = keyManager.getOrCreateDeviceUuid()
    val selfFingerprint: String = keyManager.getIdentityFingerprint()

    private val _displayName = MutableStateFlow(keyManager.getDisplayName())
    val displayName: StateFlow<String> = _displayName.asStateFlow()

    private val _darkMode = MutableStateFlow(true)
    val darkMode: StateFlow<Boolean> = _darkMode.asStateFlow()

    private val _videoPreset = MutableStateFlow(
        VideoResolutionPreset.valueOf(keyManager.getVideoPresetName())
    )
    val videoPreset: StateFlow<VideoResolutionPreset> = _videoPreset.asStateFlow()

    private val _thermalGuardEnabled = MutableStateFlow(keyManager.isThermalGuardEnabled())
    val thermalGuardEnabled: StateFlow<Boolean> = _thermalGuardEnabled.asStateFlow()

    private val _firebaseRtdbUrl = MutableStateFlow(keyManager.getFirebaseRtdbUrl())
    val firebaseRtdbUrl: StateFlow<String> = _firebaseRtdbUrl.asStateFlow()

    private val _turnUrl = MutableStateFlow(keyManager.getTurnUrl())
    val turnUrl: StateFlow<String> = _turnUrl.asStateFlow()

    private val _turnUsername = MutableStateFlow(keyManager.getTurnUsername())
    val turnUsername: StateFlow<String> = _turnUsername.asStateFlow()

    private val _turnPassword = MutableStateFlow(keyManager.getTurnPassword())
    val turnPassword: StateFlow<String> = _turnPassword.asStateFlow()

    private val _activeCall = MutableStateFlow<ActiveCallSession?>(null)
    val activeCall: StateFlow<ActiveCallSession?> = _activeCall.asStateFlow()

    private val _updateState = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _updateState.asStateFlow()

    private val _updateDownloadState = MutableStateFlow<UpdateDownloadState?>(null)
    val updateDownloadState: StateFlow<UpdateDownloadState?> = _updateDownloadState.asStateFlow()

    val discoveredPeers: StateFlow<List<LocalPeer>> = discoveryRepository.discoveredPeers
    val localIp: StateFlow<String> = discoveryRepository.localIpAddress
    val connectionRoute: StateFlow<ConnectionRoute> = signalingRepository.activeConnectionRoute
    val contacts: StateFlow<List<Contact>> = contactRepository.observeContacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val callHistory: StateFlow<List<CallRecord>> = contactRepository.observeCallHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val remoteVideoTrack: StateFlow<VideoTrack?> = webRtcManager.remoteVideoTrack
    val localVideoTrack: StateFlow<VideoTrack?> = webRtcManager.localVideoTrackFlow
    val callStats: StateFlow<CallQualityStats> = webRtcManager.callStats
    val isScreenSharing: StateFlow<Boolean> = webRtcManager.isScreenSharing
    val fileTransfers: StateFlow<Map<String, FileTransferProgress>> = webRtcManager.fileTransferProgress

    init {
        observeIncomingSignals()
        observeIncomingDataChannelMessages()
        observeRouteAndNetworkChanges()
    }

    private fun observeRouteAndNetworkChanges() {
        viewModelScope.launch {
            signalingRepository.activeConnectionRoute.collect { route ->
                webRtcManager.updateConnectionRoute(route)
            }
        }
        viewModelScope.launch {
            signalingRepository.networkChangeEvents.collect {
                discoveryRepository.refreshNetworkInterface()
                val active = _activeCall.value ?: return@collect
                webRtcManager.triggerIceRestart(
                    selfUuid = selfUuid,
                    selfName = _displayName.value,
                    selfIp = localIp.value,
                    selfPort = LocalSignalingService.LOCAL_WS_PORT,
                    selfFingerprint = selfFingerprint,
                    targetPeerUuid = active.peerUuid,
                    isVideoCall = active.isVideoCall
                ) { reply ->
                    viewModelScope.launch {
                        signalingRepository.sendSignal(active.peerIp, active.peerPort, reply)
                    }
                }
            }
        }
    }

    private fun observeIncomingSignals() {
        viewModelScope.launch {
            signalingRepository.incomingSignals.collect { envelope ->
                when (envelope.type) {
                    SignalingType.SDP_OFFER,
                    SignalingType.SDP_ANSWER,
                    SignalingType.ICE_CANDIDATE -> {
                        if (_activeCall.value == null && envelope.type == SignalingType.SDP_OFFER) {
                            startIncomingCallSession(
                                peerUuid = envelope.senderUuid,
                                peerName = envelope.senderName,
                                peerIp = envelope.senderIp,
                                peerPort = envelope.senderPort,
                                isVideoCall = envelope.isVideoCall
                            )
                        }
                        webRtcManager.handleRemoteSignal(
                            envelope = envelope,
                            selfUuid = selfUuid,
                            selfName = _displayName.value,
                            selfIp = localIp.value,
                            selfPort = LocalSignalingService.LOCAL_WS_PORT,
                            selfFingerprint = selfFingerprint
                        ) { reply ->
                            viewModelScope.launch {
                                signalingRepository.sendSignal(envelope.senderIp, envelope.senderPort, reply)
                            }
                        }
                    }

                    SignalingType.CALL_END -> {
                        endActiveCall(sendSignal = false)
                    }

                    else -> Unit
                }
            }
        }
    }

    private fun observeIncomingDataChannelMessages() {
        viewModelScope.launch {
            webRtcManager.incomingMessages.collect { msg ->
                contactRepository.insertChatMessage(msg)
            }
        }
    }

    fun observeChatMessages(peerUuid: String): Flow<List<ChatMessage>> =
        contactRepository.observeMessages(peerUuid)

    fun updateProfileName(name: String) {
        keyManager.setDisplayName(name)
        _displayName.value = name.trim()
        discoveryRepository.updateBroadcastIdentity(name.trim())
    }

    fun savePeerAsContact(peer: LocalPeer) {
        viewModelScope.launch {
            contactRepository.upsertContact(
                Contact(
                    uuid = peer.uuid,
                    displayName = peer.displayName,
                    lastKnownIp = peer.ipAddress,
                    wsPort = peer.wsPort,
                    fingerprint = peer.fingerprint,
                    isVerified = true
                )
            )
        }
    }

    fun addManualContact(name: String, ip: String, port: Int = LocalSignalingService.LOCAL_WS_PORT) {
        viewModelScope.launch {
            val syntheticUuid = "manual-${ip.replace('.', '-')}"
            contactRepository.upsertContact(
                Contact(
                    uuid = syntheticUuid,
                    displayName = name.trim(),
                    lastKnownIp = ip.trim(),
                    wsPort = port,
                    fingerprint = "PENDING_VERIFICATION",
                    isVerified = false
                )
            )
        }
    }

    fun handleScannedQr(rawQr: String): QrConnectPayload? {
        val payload = qrCodecManager.decodeFromRawQr(rawQr) ?: return null
        val sharedRtdb = payload.rtdbUrl?.trim()
        if (!sharedRtdb.isNullOrBlank() && _firebaseRtdbUrl.value.isBlank()) {
            keyManager.setFirebaseRtdbUrl(sharedRtdb)
            _firebaseRtdbUrl.value = sharedRtdb
            signalingRepository.reloadFirebaseSignaling()
        }
        viewModelScope.launch {
            contactRepository.upsertContact(
                Contact(
                    uuid = payload.uuid,
                    displayName = payload.name,
                    lastKnownIp = payload.ip,
                    wsPort = payload.port,
                    fingerprint = payload.fp,
                    isVerified = true
                )
            )
        }
        return payload
    }

    fun generateMyQrBitmap(): Bitmap {
        val deepLink = qrCodecManager.encodeToDeepLink(
            QrConnectPayload(
                uuid = selfUuid,
                name = _displayName.value,
                ip = localIp.value,
                port = LocalSignalingService.LOCAL_WS_PORT,
                fp = selfFingerprint,
                rtdbUrl = _firebaseRtdbUrl.value.ifBlank { null }
            )
        )
        return qrCodecManager.generateQrBitmap(deepLink, 512)
    }

    fun startOutgoingCall(peerUuid: String, peerName: String, peerIp: String, peerPort: Int, isVideo: Boolean) {
        val session = ActiveCallSession(peerUuid, peerName, peerIp, peerPort, isVideo)
        _activeCall.value = session
        viewModelScope.launch {
            signalingRepository.sendSignal(
                peerIp,
                peerPort,
                SignalingEnvelope(
                    type = SignalingType.RING_WAKEUP,
                    senderUuid = selfUuid,
                    senderName = _displayName.value,
                    senderIp = localIp.value,
                    senderPort = LocalSignalingService.LOCAL_WS_PORT,
                    senderFingerprint = selfFingerprint,
                    targetUuid = peerUuid,
                    isVideoCall = isVideo
                )
            )
            webRtcManager.startSession(
                selfUuid = selfUuid,
                selfName = _displayName.value,
                selfIp = localIp.value,
                selfPort = LocalSignalingService.LOCAL_WS_PORT,
                selfFingerprint = selfFingerprint,
                targetPeerUuid = peerUuid,
                preset = _videoPreset.value,
                enableThermalGuard = _thermalGuardEnabled.value,
                isVideoCall = isVideo,
                isCaller = true,
                turnUrl = _turnUrl.value,
                turnUsername = _turnUsername.value,
                turnPassword = _turnPassword.value,
                initialRoute = connectionRoute.value
            ) { signal ->
                viewModelScope.launch {
                    signalingRepository.sendSignal(peerIp, peerPort, signal)
                }
            }
        }
    }

    fun startIncomingCallSession(peerUuid: String, peerName: String, peerIp: String, peerPort: Int, isVideoCall: Boolean) {
        val session = ActiveCallSession(peerUuid, peerName, peerIp, peerPort, isVideoCall)
        _activeCall.value = session
        webRtcManager.startSession(
            selfUuid = selfUuid,
            selfName = _displayName.value,
            selfIp = localIp.value,
            selfPort = LocalSignalingService.LOCAL_WS_PORT,
            selfFingerprint = selfFingerprint,
            targetPeerUuid = peerUuid,
            preset = _videoPreset.value,
            enableThermalGuard = _thermalGuardEnabled.value,
            isVideoCall = isVideoCall,
            isCaller = false,
            turnUrl = _turnUrl.value,
            turnUsername = _turnUsername.value,
            turnPassword = _turnPassword.value,
            initialRoute = connectionRoute.value
        ) { signal ->
            viewModelScope.launch {
                signalingRepository.sendSignal(peerIp, peerPort, signal)
            }
        }
    }

    fun toggleMute() {
        val current = _activeCall.value ?: return
        val next = !current.isMuted
        webRtcManager.toggleMicrophone(next)
        _activeCall.value = current.copy(isMuted = next)
    }

    fun toggleCamera() {
        val current = _activeCall.value ?: return
        val next = !current.isCameraEnabled
        webRtcManager.toggleCamera(next)
        _activeCall.value = current.copy(isCameraEnabled = next)
    }

    fun flipCamera() = webRtcManager.switchCamera()

    fun startScreenShare(permissionIntent: Intent) =
        webRtcManager.startScreenSharing(permissionIntent)

    fun stopScreenShare() = webRtcManager.stopScreenSharing()

    fun endActiveCall(sendSignal: Boolean = true) {
        val current = _activeCall.value ?: return
        val durationSec = ((System.currentTimeMillis() - current.startedAtMs) / 1000L).coerceAtLeast(0L)
        viewModelScope.launch {
            if (sendSignal) {
                signalingRepository.sendSignal(
                    current.peerIp,
                    current.peerPort,
                    SignalingEnvelope(
                        type = SignalingType.CALL_END,
                        senderUuid = selfUuid,
                        senderName = _displayName.value,
                        senderIp = localIp.value,
                        senderPort = LocalSignalingService.LOCAL_WS_PORT,
                        senderFingerprint = selfFingerprint,
                        targetUuid = current.peerUuid
                    )
                )
            }
            contactRepository.insertCallRecord(
                CallRecord(
                    peerUuid = current.peerUuid,
                    peerName = current.peerName,
                    direction = CallDirection.OUTGOING,
                    isVideo = current.isVideoCall,
                    durationSec = durationSec,
                    timestampEpochMs = current.startedAtMs
                )
            )
        }
        webRtcManager.endSession()
        _activeCall.value = null
    }

    fun sendChatText(peerUuid: String, text: String) {
        if (text.isBlank()) return
        val sentMsg = webRtcManager.sendTextOverDataChannel(selfUuid, text.trim()) ?: ChatMessage(
            id = UUID.randomUUID().toString(),
            peerUuid = peerUuid,
            senderUuid = selfUuid,
            type = MessageType.TEXT,
            textContent = text.trim(),
            timestampEpochMs = System.currentTimeMillis(),
            isOutgoing = true
        )
        viewModelScope.launch {
            contactRepository.insertChatMessage(sentMsg.copy(peerUuid = peerUuid))
        }
    }

    fun sendChatFile(peerUuid: String, uri: Uri) {
        webRtcManager.sendFileOverDataChannel(selfUuid, uri) { msg ->
            viewModelScope.launch {
                contactRepository.insertChatMessage(msg.copy(peerUuid = peerUuid))
            }
        }
    }

    fun setAppLanguage(tag: String) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }

    fun setVideoPreset(preset: VideoResolutionPreset) {
        keyManager.setVideoPresetName(preset.name)
        _videoPreset.value = preset
    }

    fun setThermalGuard(enabled: Boolean) {
        keyManager.setThermalGuardEnabled(enabled)
        _thermalGuardEnabled.value = enabled
    }

    fun setDarkMode(enabled: Boolean) {
        _darkMode.value = enabled
    }

    fun saveExternalNetworkSettings(
        rtdbUrl: String,
        turnUrl: String,
        turnUsername: String,
        turnPassword: String
    ) {
        val cleanRtdb = rtdbUrl.trim().trimEnd('/')
        val cleanTurn = turnUrl.trim()
        val cleanUser = turnUsername.trim()
        keyManager.setFirebaseRtdbUrl(cleanRtdb)
        keyManager.setTurnUrl(cleanTurn)
        keyManager.setTurnUsername(cleanUser)
        keyManager.setTurnPassword(turnPassword)
        _firebaseRtdbUrl.value = cleanRtdb
        _turnUrl.value = cleanTurn
        _turnUsername.value = cleanUser
        _turnPassword.value = turnPassword
        signalingRepository.reloadFirebaseSignaling()
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            updateManager.checkForUpdate().onSuccess { info ->
                _updateState.value = info
            }
        }
    }

    fun downloadAndInstallUpdate(info: AppUpdateInfo) {
        viewModelScope.launch {
            updateManager.downloadApk(info.apkUrl, info.versionName).collect { state ->
                _updateDownloadState.value = state
                if (state is UpdateDownloadState.Completed) {
                    updateManager.launchApkInstaller(state.apkFile)
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _updateState.value = null
        _updateDownloadState.value = null
    }
}
