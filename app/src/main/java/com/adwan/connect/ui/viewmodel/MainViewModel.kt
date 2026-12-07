package com.adwan.connect.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adwan.connect.core.qr.QrCodecManager
import com.adwan.connect.core.qr.QrDecodeResult
import com.adwan.connect.core.updater.AppUpdateManager
import com.adwan.connect.core.webrtc.AdwanWebRtcManager
import com.adwan.connect.core.webrtc.TurnConfigValidator
import com.adwan.connect.data.local.SecurityKeyManager
import com.adwan.connect.domain.model.AppUpdateInfo
import com.adwan.connect.domain.model.AudioOutputRoute
import com.adwan.connect.domain.model.CallDirection
import com.adwan.connect.domain.model.CallLifecycleState
import com.adwan.connect.domain.model.CallQualityStats
import com.adwan.connect.domain.model.CallRecord
import com.adwan.connect.domain.model.ChatMessage
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.Contact
import com.adwan.connect.domain.model.FileTransferProgress
import com.adwan.connect.domain.model.IncomingCallInvitation
import com.adwan.connect.domain.model.LocalPeer
import com.adwan.connect.domain.model.MessageType
import com.adwan.connect.domain.model.NetworkDiagnosticsSnapshot
import com.adwan.connect.domain.model.NetworkProbeStatus
import com.adwan.connect.domain.model.QrConnectPayload
import com.adwan.connect.domain.model.SignalingEnvelope
import com.adwan.connect.domain.model.SignalingProviderType
import com.adwan.connect.domain.model.SignalingType
import com.adwan.connect.domain.model.TurnServerStatus
import com.adwan.connect.domain.model.VideoResolutionPreset
import com.adwan.connect.domain.repository.ContactRepository
import com.adwan.connect.domain.repository.DiscoveryRepository
import com.adwan.connect.domain.repository.SignalingRepository
import com.adwan.connect.domain.repository.UpdateDownloadState
import com.adwan.connect.service.AdwanCallTelecomController
import com.adwan.connect.service.AdwanTelecomRegistry
import com.adwan.connect.service.IncomingCallCoordinator
import com.adwan.connect.service.IncomingCallEvent
import com.adwan.connect.service.IncomingCallSessionState
import com.adwan.connect.service.LocalSignalingService
import com.adwan.connect.service.TelecomActionCallbacks
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.webrtc.VideoTrack
import java.util.UUID
import javax.inject.Inject

data class ActiveCallSession(
    val callId: String,
    val peerUuid: String,
    val peerName: String,
    val peerIp: String,
    val peerPort: Int,
    val peerAvatarUri: String? = null,
    val direction: CallDirection = CallDirection.OUTGOING,
    val isVideoCall: Boolean,
    val lifecycleState: CallLifecycleState = CallLifecycleState.OUTGOING_RINGING,
    val startedAtMs: Long = System.currentTimeMillis(),
    val connectedAtMs: Long? = null,
    val isMuted: Boolean = false,
    val isCameraEnabled: Boolean = true
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val app: Application,
    private val keyManager: SecurityKeyManager,
    private val contactRepository: ContactRepository,
    private val discoveryRepository: DiscoveryRepository,
    private val signalingRepository: SignalingRepository,
    val webRtcManager: AdwanWebRtcManager,
    private val qrCodecManager: QrCodecManager,
    val updateManager: AppUpdateManager,
    val incomingCallCoordinator: IncomingCallCoordinator,
    private val telecomController: AdwanCallTelecomController
) : ViewModel() {

    val selfUuid: String = keyManager.getOrCreateDeviceUuid()
    val selfFingerprint: String = keyManager.getIdentityFingerprint()
    private val selfSignalingPubKey: String get() = keyManager.getSignalingPublicKeyBase64()

    private val _connectionCodeVersion = MutableStateFlow(keyManager.getConnectionCodeVersion())
    val connectionCodeVersion: StateFlow<Int> = _connectionCodeVersion.asStateFlow()

    private val _displayName = MutableStateFlow(keyManager.getDisplayName())
    val displayName: StateFlow<String> = _displayName.asStateFlow()

    private val _darkMode = MutableStateFlow(true)
    val darkMode: StateFlow<Boolean> = _darkMode.asStateFlow()

    private val _videoPreset = MutableStateFlow(
        runCatching { VideoResolutionPreset.valueOf(keyManager.getVideoPresetName()) }
            .getOrDefault(VideoResolutionPreset.FHD_1080P)
    )
    val videoPreset: StateFlow<VideoResolutionPreset> = _videoPreset.asStateFlow()

    private val _thermalGuardEnabled = MutableStateFlow(keyManager.isThermalGuardEnabled())
    val thermalGuardEnabled: StateFlow<Boolean> = _thermalGuardEnabled.asStateFlow()

    private val _ringingTimeoutSec = MutableStateFlow(keyManager.getRingingTimeoutSec())
    val ringingTimeoutSec: StateFlow<Int> = _ringingTimeoutSec.asStateFlow()

    private val _localCallingEnabled = MutableStateFlow(keyManager.isLocalCallingEnabled())
    val localCallingEnabled: StateFlow<Boolean> = _localCallingEnabled.asStateFlow()

    private val _signalingProvider = MutableStateFlow(keyManager.getSignalingProvider())
    val signalingProvider: StateFlow<SignalingProviderType> = _signalingProvider.asStateFlow()

    private val _customWssUrl = MutableStateFlow(keyManager.getCustomWssUrl())
    val customWssUrl: StateFlow<String> = _customWssUrl.asStateFlow()

    private val _stunEnabled = MutableStateFlow(keyManager.isStunEnabled())
    val stunEnabled: StateFlow<Boolean> = _stunEnabled.asStateFlow()

    private val _stunUrl = MutableStateFlow(keyManager.getStunUrl())
    val stunUrl: StateFlow<String> = _stunUrl.asStateFlow()

    private val _turnEnabled = MutableStateFlow(keyManager.isTurnEnabled())
    val turnEnabled: StateFlow<Boolean> = _turnEnabled.asStateFlow()

    private val _turnUrl = MutableStateFlow(keyManager.getTurnUrl())
    val turnUrl: StateFlow<String> = _turnUrl.asStateFlow()

    private val _turnUsername = MutableStateFlow(keyManager.getTurnUsername())
    val turnUsername: StateFlow<String> = _turnUsername.asStateFlow()

    private val _turnPassword = MutableStateFlow(keyManager.getTurnPassword())
    val turnPassword: StateFlow<String> = _turnPassword.asStateFlow()

    private val _internetRelayEnabled = MutableStateFlow(keyManager.isInternetRelayEnabled())
    val internetRelayEnabled: StateFlow<Boolean> = _internetRelayEnabled.asStateFlow()

    private val _diagnosticsSnapshot = MutableStateFlow(NetworkDiagnosticsSnapshot())
    val diagnosticsSnapshot: StateFlow<NetworkDiagnosticsSnapshot> = _diagnosticsSnapshot.asStateFlow()

    private val _isTestingNetwork = MutableStateFlow(false)
    val isTestingNetwork: StateFlow<Boolean> = _isTestingNetwork.asStateFlow()

    private val _activeCall = MutableStateFlow<ActiveCallSession?>(null)
    val activeCall: StateFlow<ActiveCallSession?> = _activeCall.asStateFlow()

    private val _callNoticeMessage = MutableStateFlow<String?>(null)
    val callNoticeMessage: StateFlow<String?> = _callNoticeMessage.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _updateCheckError = MutableStateFlow<String?>(null)
    val updateCheckError: StateFlow<String?> = _updateCheckError.asStateFlow()

    private val _updateDownloadState = MutableStateFlow<UpdateDownloadState?>(null)
    val updateDownloadState: StateFlow<UpdateDownloadState?> = _updateDownloadState.asStateFlow()

    val incomingInvitation: StateFlow<IncomingCallInvitation?> = incomingCallCoordinator.activeInvitation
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
    val turnServerStatus: StateFlow<TurnServerStatus> = webRtcManager.turnServerStatus
    val isScreenSharing: StateFlow<Boolean> = webRtcManager.isScreenSharing
    val fileTransfers: StateFlow<Map<String, FileTransferProgress>> = webRtcManager.fileTransferProgress
    val audioOutputRoute: StateFlow<AudioOutputRoute> = webRtcManager.selectedAudioRoute
    val availableAudioRoutes: StateFlow<List<AudioOutputRoute>> = webRtcManager.availableAudioRoutes

    private var outgoingTimeoutJob: Job? = null
    private var webRtcStartedForOutgoing: Boolean = false

    init {
        applySignalingConfiguration()
        if (_turnEnabled.value && _turnUrl.value.isNotBlank()) {
            webRtcManager.refreshDynamicTurnCredentialsAsync(_turnUrl.value)
        }
        observeIncomingSignals()
        observeIncomingDataChannelMessages()
        observeRouteAndNetworkChanges()
        observeWebRtcConnectionState()
        observeIncomingCoordinatorEvents()
        bindTelecomCallbacks()
    }

    private fun applySignalingConfiguration() {
        signalingRepository.configureRelay(
            selfUuid = selfUuid,
            internetRelayEnabled = _internetRelayEnabled.value,
            localCallingEnabled = _localCallingEnabled.value,
            signalingProvider = _signalingProvider.value,
            customWssUrl = _customWssUrl.value,
            selfPrivateKeyB64 = keyManager.getSignalingPrivateKeyBase64(),
            peerPublicKeyProvider = { targetUuid ->
                contactRepository.getContactByUuid(targetUuid)?.signalingPublicKey
            }
        )
    }

    private fun bindTelecomCallbacks() {
        AdwanTelecomRegistry.callbacks = object : TelecomActionCallbacks {
            override fun onShowIncomingUiRequested(callId: String) = Unit
            override fun onTelecomAnswer(callId: String) {
                val inv = incomingCallCoordinator.activeInvitation.value
                if (inv != null && inv.callId == callId) {
                    acceptIncomingCall(inv)
                }
            }
            override fun onTelecomReject(callId: String) {
                val inv = incomingCallCoordinator.activeInvitation.value
                if (inv != null && inv.callId == callId) {
                    declineIncomingCall()
                }
            }
            override fun onTelecomDisconnect(callId: String) {
                if (_activeCall.value?.callId == callId) {
                    endActiveCall(sendSignal = true)
                }
            }
            override fun onTelecomSilence(callId: String) {
                incomingCallCoordinator.stopRingingOnly()
            }
        }
    }

    private fun observeIncomingCoordinatorEvents() {
        viewModelScope.launch {
            incomingCallCoordinator.events.collect { evt ->
                when (evt) {
                    is IncomingCallEvent.DeclineRequested -> {
                        val inv = evt.invitation
                        val sigType = if (evt.reasonTimeout) SignalingType.CALL_TIMEOUT else SignalingType.CALL_REJECT
                        sendReplySignal(inv.peerIp, inv.peerPort, inv.peerUuid, inv.callId, sigType, inv.isVideoCall)
                        telecomController.endCall(inv.callId, rejected = true)
                        contactRepository.insertCallRecord(
                            CallRecord(
                                peerUuid = inv.peerUuid,
                                peerName = inv.peerName,
                                direction = CallDirection.MISSED,
                                isVideo = inv.isVideoCall,
                                durationSec = 0L,
                                timestampEpochMs = System.currentTimeMillis(),
                                connectionRoute = inv.route.name
                            )
                        )
                    }
                    is IncomingCallEvent.CancelledRemotely -> {
                        telecomController.endCall(evt.callId)
                    }
                    is IncomingCallEvent.AnswerRequested -> Unit
                }
            }
        }
    }

    private fun observeWebRtcConnectionState() {
        viewModelScope.launch {
            webRtcManager.connectedOnce.collect { connected ->
                val current = _activeCall.value ?: return@collect
                if (connected && current.lifecycleState != CallLifecycleState.CONNECTED) {
                    outgoingTimeoutJob?.cancel()
                    _activeCall.value = current.copy(
                        lifecycleState = CallLifecycleState.CONNECTED,
                        connectedAtMs = current.connectedAtMs ?: System.currentTimeMillis()
                    )
                    telecomController.markCallActive(current.callId, audioOutputRoute.value)
                    webRtcManager.reapplyAudioRoute()
                }
            }
        }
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
                if (active.lifecycleState == CallLifecycleState.CONNECTING ||
                    active.lifecycleState == CallLifecycleState.CONNECTED
                ) {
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
    }

    private fun observeIncomingSignals() {
        viewModelScope.launch {
            signalingRepository.incomingSignals.collect { envelope ->
                if (envelope.senderPubKey.isNotBlank()) {
                    contactRepository.updatePeerPublicKey(envelope.senderUuid, envelope.senderPubKey)
                }

                when (envelope.type) {
                    SignalingType.CALL_ACCEPT -> {
                        val active = _activeCall.value ?: return@collect
                        if (envelope.senderUuid != active.peerUuid) return@collect
                        outgoingTimeoutJob?.cancel()
                        _activeCall.value = active.copy(lifecycleState = CallLifecycleState.CONNECTING)
                        if (!webRtcStartedForOutgoing) {
                            webRtcStartedForOutgoing = true
                            startOutgoingWebRtcEngine(active)
                        }
                    }

                    SignalingType.CALL_REJECT,
                    SignalingType.CALL_BUSY,
                    SignalingType.CALL_TIMEOUT -> {
                        val active = _activeCall.value ?: return@collect
                        if (envelope.senderUuid != active.peerUuid) return@collect
                        _callNoticeMessage.value = when (envelope.type) {
                            SignalingType.CALL_BUSY -> "${active.peerName} is busy on another call"
                            SignalingType.CALL_TIMEOUT -> "No answer from ${active.peerName}"
                            else -> "${active.peerName} declined the call"
                        }
                        endActiveCall(sendSignal = false)
                    }

                    SignalingType.SDP_OFFER,
                    SignalingType.SDP_ANSWER,
                    SignalingType.ICE_CANDIDATE -> {
                        val active = _activeCall.value
                        if (active == null || active.peerUuid != envelope.senderUuid) {
                            return@collect
                        }
                        if (envelope.type == SignalingType.SDP_ANSWER && active.lifecycleState == CallLifecycleState.OUTGOING_RINGING) {
                            outgoingTimeoutJob?.cancel()
                            _activeCall.value = active.copy(lifecycleState = CallLifecycleState.CONNECTING)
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

                    SignalingType.CALL_END,
                    SignalingType.CALL_CANCEL -> {
                        val active = _activeCall.value
                        if (active != null && active.peerUuid == envelope.senderUuid) {
                            endActiveCall(sendSignal = false)
                        }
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

    fun dismissCallNotice() {
        _callNoticeMessage.value = null
    }

    fun updateProfileName(name: String) {
        keyManager.setDisplayName(name)
        _displayName.value = name.trim()
        discoveryRepository.updateBroadcastIdentity(name.trim())
    }

    fun rotateConnectionCode() {
        val nextVer = keyManager.rotateSignalingKeyPair()
        _connectionCodeVersion.value = nextVer
        applySignalingConfiguration()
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

    fun addManualContact(name: String, ipOrInviteLink: String, port: Int = LocalSignalingService.LOCAL_WS_PORT) {
        val trimmedInput = ipOrInviteLink.trim()
        if (trimmedInput.startsWith("adwan://connect") || trimmedInput.startsWith("{")) {
            when (val res = qrCodecManager.decodeWithValidation(trimmedInput, selfUuid)) {
                is QrDecodeResult.Success -> {
                    val p = res.payload
                    viewModelScope.launch {
                        contactRepository.upsertContact(
                            Contact(
                                uuid = p.uuid,
                                displayName = name.trim().ifBlank { p.name },
                                lastKnownIp = p.ip,
                                wsPort = p.port,
                                fingerprint = p.fp,
                                isVerified = p.fp.isNotBlank(),
                                signalingPublicKey = p.pubKey
                            )
                        )
                    }
                }
                is QrDecodeResult.SelfCodeRejected -> {
                    _callNoticeMessage.value = "Cannot add your own device code"
                }
                is QrDecodeResult.Invalid -> {
                    _callNoticeMessage.value = res.reason
                }
            }
            return
        }

        viewModelScope.launch {
            val syntheticUuid = "manual-${trimmedInput.replace('.', '-').replace(':', '-')}"
            contactRepository.upsertContact(
                Contact(
                    uuid = syntheticUuid,
                    displayName = name.trim(),
                    lastKnownIp = trimmedInput,
                    wsPort = port,
                    fingerprint = "PENDING_VERIFICATION",
                    isVerified = false
                )
            )
        }
    }

    fun handleScannedQr(rawQr: String): QrConnectPayload? {
        return when (val res = qrCodecManager.decodeWithValidation(rawQr, selfUuid)) {
            is QrDecodeResult.Success -> {
                val payload = res.payload
                viewModelScope.launch {
                    contactRepository.upsertContact(
                        Contact(
                            uuid = payload.uuid,
                            displayName = payload.name,
                            lastKnownIp = payload.ip,
                            wsPort = payload.port,
                            fingerprint = payload.fp,
                            isVerified = true,
                            signalingPublicKey = payload.pubKey
                        )
                    )
                }
                payload
            }
            is QrDecodeResult.SelfCodeRejected -> {
                _callNoticeMessage.value = "Cannot add your own device QR code"
                null
            }
            is QrDecodeResult.Invalid -> {
                _callNoticeMessage.value = res.reason
                null
            }
        }
    }

    fun importQrFromImageUri(uri: Uri, onImported: (QrConnectPayload) -> Unit = {}) {
        viewModelScope.launch {
            val rawText = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                        val bmp = BitmapFactory.decodeStream(stream, null, options) ?: return@use null
                        qrCodecManager.decodeQrFromBitmap(bmp)
                    }
                }.getOrNull()
            }
            if (rawText.isNullOrBlank()) {
                _callNoticeMessage.value = "No valid Adwan Connect QR code found in image"
                return@launch
            }
            handleScannedQr(rawText)?.let { payload ->
                onImported(payload)
            }
        }
    }

    fun buildMyInviteDeepLink(): String = qrCodecManager.encodeToDeepLink(
        QrConnectPayload(
            uuid = selfUuid,
            name = _displayName.value,
            ip = localIp.value,
            port = LocalSignalingService.LOCAL_WS_PORT,
            fp = selfFingerprint,
            pubKey = selfSignalingPubKey,
            codeVersion = _connectionCodeVersion.value
        )
    )

    fun generateMyQrBitmap(): Bitmap {
        return qrCodecManager.generateQrBitmap(buildMyInviteDeepLink(), 512)
    }

    fun startOutgoingCall(peerUuid: String, peerName: String, peerIp: String, peerPort: Int, isVideo: Boolean) {
        if (_activeCall.value != null) return
        val callId = UUID.randomUUID().toString()
        val session = ActiveCallSession(
            callId = callId,
            peerUuid = peerUuid,
            peerName = peerName,
            peerIp = peerIp,
            peerPort = peerPort,
            direction = CallDirection.OUTGOING,
            isVideoCall = isVideo,
            lifecycleState = CallLifecycleState.OUTGOING_RINGING,
            isCameraEnabled = isVideo
        )
        IncomingCallSessionState.hasOngoingCall = true
        webRtcStartedForOutgoing = false
        _activeCall.value = session
        _callNoticeMessage.value = null

        telecomController.addOutgoingCall(callId, peerName, isVideo)

        viewModelScope.launch {
            val sent = signalingRepository.sendSignal(
                peerIp,
                peerPort,
                SignalingEnvelope(
                    type = SignalingType.RING_WAKEUP,
                    callId = callId,
                    senderUuid = selfUuid,
                    senderName = _displayName.value,
                    senderIp = localIp.value,
                    senderPort = LocalSignalingService.LOCAL_WS_PORT,
                    senderFingerprint = selfFingerprint,
                    senderAvatarUri = keyManager.getAvatarUri(),
                    targetUuid = peerUuid,
                    isVideoCall = isVideo,
                    senderPubKey = selfSignalingPubKey
                )
            )
            if (!sent) {
                _callNoticeMessage.value = "Unable to reach $peerName on network"
                endActiveCall(sendSignal = false)
                return@launch
            }
        }

        outgoingTimeoutJob?.cancel()
        outgoingTimeoutJob = viewModelScope.launch {
            delay(_ringingTimeoutSec.value * 1_000L)
            val current = _activeCall.value
            if (current != null &&
                current.callId == callId &&
                current.lifecycleState == CallLifecycleState.OUTGOING_RINGING
            ) {
                _callNoticeMessage.value = "No answer from ${current.peerName}"
                endActiveCall(sendSignal = true)
            }
        }
    }

    private fun startOutgoingWebRtcEngine(session: ActiveCallSession) {
        webRtcManager.startSession(
            callId = session.callId,
            selfUuid = selfUuid,
            selfName = _displayName.value,
            selfIp = localIp.value,
            selfPort = LocalSignalingService.LOCAL_WS_PORT,
            selfFingerprint = selfFingerprint,
            selfPubKey = selfSignalingPubKey,
            targetPeerUuid = session.peerUuid,
            preset = _videoPreset.value,
            enableThermalGuard = _thermalGuardEnabled.value,
            isVideoCall = session.isVideoCall,
            isCaller = true,
            stunEnabled = _stunEnabled.value,
            stunUrl = _stunUrl.value,
            turnEnabled = _turnEnabled.value,
            turnUrl = _turnUrl.value,
            turnUsername = _turnUsername.value,
            turnPassword = _turnPassword.value,
            initialRoute = connectionRoute.value
        ) { signal ->
            viewModelScope.launch {
                signalingRepository.sendSignal(session.peerIp, session.peerPort, signal)
            }
        }
    }

    fun acceptIncomingCall(invitation: IncomingCallInvitation) {
        if (_activeCall.value != null) return
        incomingCallCoordinator.requestAnswer()
        IncomingCallSessionState.hasOngoingCall = true

        val session = ActiveCallSession(
            callId = invitation.callId,
            peerUuid = invitation.peerUuid,
            peerName = invitation.peerName,
            peerIp = invitation.peerIp,
            peerPort = invitation.peerPort,
            peerAvatarUri = invitation.peerAvatarUri,
            direction = CallDirection.INCOMING,
            isVideoCall = invitation.isVideoCall,
            lifecycleState = CallLifecycleState.CONNECTING,
            isCameraEnabled = invitation.isVideoCall
        )
        _activeCall.value = session

        webRtcManager.startSession(
            callId = invitation.callId,
            selfUuid = selfUuid,
            selfName = _displayName.value,
            selfIp = localIp.value,
            selfPort = LocalSignalingService.LOCAL_WS_PORT,
            selfFingerprint = selfFingerprint,
            selfPubKey = selfSignalingPubKey,
            targetPeerUuid = invitation.peerUuid,
            preset = _videoPreset.value,
            enableThermalGuard = _thermalGuardEnabled.value,
            isVideoCall = invitation.isVideoCall,
            isCaller = false,
            stunEnabled = _stunEnabled.value,
            stunUrl = _stunUrl.value,
            turnEnabled = _turnEnabled.value,
            turnUrl = _turnUrl.value,
            turnUsername = _turnUsername.value,
            turnPassword = _turnPassword.value,
            initialRoute = invitation.route
        ) { signal ->
            viewModelScope.launch {
                signalingRepository.sendSignal(invitation.peerIp, invitation.peerPort, signal)
            }
        }

        telecomController.markCallActive(invitation.callId, audioOutputRoute.value)
        webRtcManager.reapplyAudioRoute()

        sendReplySignal(
            invitation.peerIp,
            invitation.peerPort,
            invitation.peerUuid,
            invitation.callId,
            SignalingType.CALL_ACCEPT,
            invitation.isVideoCall
        )

        incomingCallCoordinator.consumeEarlyOffer(invitation.callId, invitation.peerUuid)?.let { earlyOffer ->
            webRtcManager.handleRemoteSignal(
                envelope = earlyOffer,
                selfUuid = selfUuid,
                selfName = _displayName.value,
                selfIp = localIp.value,
                selfPort = LocalSignalingService.LOCAL_WS_PORT,
                selfFingerprint = selfFingerprint
            ) { reply ->
                viewModelScope.launch {
                    signalingRepository.sendSignal(invitation.peerIp, invitation.peerPort, reply)
                }
            }
        }
    }

    fun acceptIncomingFromIntent(
        callId: String,
        peerUuid: String,
        peerName: String,
        peerIp: String,
        peerPort: Int,
        peerFp: String,
        peerAvatar: String?,
        isVideo: Boolean
    ) {
        val currentInv = incomingCallCoordinator.activeInvitation.value
        val resolved = if (currentInv != null && (currentInv.callId == callId || currentInv.peerUuid == peerUuid)) {
            currentInv
        } else {
            IncomingCallInvitation(
                callId = callId.ifBlank { UUID.randomUUID().toString() },
                peerUuid = peerUuid,
                peerName = peerName,
                peerIp = peerIp,
                peerPort = peerPort,
                peerFingerprint = peerFp,
                peerAvatarUri = peerAvatar,
                isVideoCall = isVideo,
                route = connectionRoute.value
            )
        }
        acceptIncomingCall(resolved)
    }

    fun declineIncomingCall() {
        incomingCallCoordinator.requestDecline(reasonTimeout = false)
    }

    private fun sendReplySignal(
        peerIp: String,
        peerPort: Int,
        peerUuid: String,
        callId: String,
        type: SignalingType,
        isVideoCall: Boolean
    ) {
        viewModelScope.launch {
            signalingRepository.sendSignal(
                peerIp,
                peerPort,
                SignalingEnvelope(
                    type = type,
                    callId = callId,
                    senderUuid = selfUuid,
                    senderName = _displayName.value,
                    senderIp = localIp.value,
                    senderPort = LocalSignalingService.LOCAL_WS_PORT,
                    senderFingerprint = selfFingerprint,
                    targetUuid = peerUuid,
                    isVideoCall = isVideoCall,
                    senderPubKey = selfSignalingPubKey
                )
            )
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

    fun toggleSpeakerphone() {
        val next = webRtcManager.toggleSpeakerphone()
        _activeCall.value?.let { telecomController.syncAudioRoute(it.callId, next) }
    }

    fun selectAudioOutputRoute(route: AudioOutputRoute) {
        webRtcManager.selectAudioOutputRoute(route)
        _activeCall.value?.let { telecomController.syncAudioRoute(it.callId, route) }
    }

    fun cycleAudioRoute() {
        val next = webRtcManager.cycleAudioRoute()
        _activeCall.value?.let { telecomController.syncAudioRoute(it.callId, next) }
    }

    fun flipCamera() = webRtcManager.switchCamera()

    fun startScreenShare(permissionIntent: Intent) =
        webRtcManager.startScreenSharing(permissionIntent)

    fun stopScreenShare() = webRtcManager.stopScreenSharing()

    fun endActiveCall(sendSignal: Boolean = true) {
        val current = _activeCall.value ?: return
        outgoingTimeoutJob?.cancel()
        outgoingTimeoutJob = null
        webRtcStartedForOutgoing = false
        IncomingCallSessionState.hasOngoingCall = false

        val connectedAt = current.connectedAtMs
        val durationSec = if (connectedAt != null) {
            ((System.currentTimeMillis() - connectedAt) / 1000L).coerceAtLeast(1L)
        } else {
            0L
        }

        val endSignalType = if (current.lifecycleState == CallLifecycleState.OUTGOING_RINGING) {
            SignalingType.CALL_CANCEL
        } else {
            SignalingType.CALL_END
        }

        val routeLabel = callStats.value.candidateTypeLabel.ifBlank { connectionRoute.value.name }

        viewModelScope.launch {
            if (sendSignal) {
                signalingRepository.sendSignal(
                    current.peerIp,
                    current.peerPort,
                    SignalingEnvelope(
                        type = endSignalType,
                        callId = current.callId,
                        senderUuid = selfUuid,
                        senderName = _displayName.value,
                        senderIp = localIp.value,
                        senderPort = LocalSignalingService.LOCAL_WS_PORT,
                        senderFingerprint = selfFingerprint,
                        targetUuid = current.peerUuid,
                        isVideoCall = current.isVideoCall,
                        senderPubKey = selfSignalingPubKey
                    )
                )
            }
            contactRepository.insertCallRecord(
                CallRecord(
                    peerUuid = current.peerUuid,
                    peerName = current.peerName,
                    direction = current.direction,
                    isVideo = current.isVideoCall,
                    durationSec = durationSec,
                    timestampEpochMs = current.startedAtMs,
                    connectionRoute = routeLabel
                )
            )
        }

        telecomController.endCall(current.callId)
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

    fun setRingingTimeoutSec(seconds: Int) {
        keyManager.setRingingTimeoutSec(seconds)
        _ringingTimeoutSec.value = keyManager.getRingingTimeoutSec()
    }

    fun setDarkMode(enabled: Boolean) {
        _darkMode.value = enabled
    }

    fun saveNetworkSettings(
        localCallingEnabled: Boolean,
        internetRelayEnabled: Boolean,
        signalingProvider: SignalingProviderType,
        customWssUrl: String,
        stunEnabled: Boolean,
        stunText: String,
        turnEnabled: Boolean,
        turnUrl: String,
        turnUsername: String,
        turnPassword: String
    ) {
        val cleanStun = stunText.trim().ifBlank { TurnConfigValidator.DEFAULT_STUN_LIST_TEXT }
        val cleanTurn = turnUrl.trim()
        val cleanUser = turnUsername.trim()
        val cleanCustomWss = customWssUrl.trim()

        keyManager.setLocalCallingEnabled(localCallingEnabled)
        keyManager.setInternetRelayEnabled(internetRelayEnabled)
        keyManager.setSignalingProvider(signalingProvider)
        keyManager.setCustomWssUrl(cleanCustomWss)
        keyManager.setStunEnabled(stunEnabled)
        keyManager.setStunUrl(cleanStun)
        keyManager.setTurnEnabled(turnEnabled)
        keyManager.setTurnUrl(cleanTurn)
        keyManager.setTurnUsername(cleanUser)
        keyManager.setTurnPassword(turnPassword)

        _localCallingEnabled.value = localCallingEnabled
        _internetRelayEnabled.value = internetRelayEnabled
        _signalingProvider.value = signalingProvider
        _customWssUrl.value = cleanCustomWss
        _stunEnabled.value = stunEnabled
        _stunUrl.value = cleanStun
        _turnEnabled.value = turnEnabled
        _turnUrl.value = cleanTurn
        _turnUsername.value = cleanUser
        _turnPassword.value = turnPassword

        if (localCallingEnabled) {
            discoveryRepository.startDiscovery(selfUuid, _displayName.value, LocalSignalingService.LOCAL_WS_PORT, selfFingerprint)
        } else {
            discoveryRepository.stopDiscovery()
        }

        applySignalingConfiguration()

        if (turnEnabled && cleanTurn.isNotBlank()) {
            webRtcManager.refreshDynamicTurnCredentialsAsync(cleanTurn)
        }
    }

    fun fetchAndVerifyMeteredTurn(url: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                webRtcManager.fetchAndVerifyMeteredTurn(url)
            }
        }
    }

    fun runNetworkDiagnostics() {
        if (_isTestingNetwork.value) return
        _isTestingNetwork.value = true
        _diagnosticsSnapshot.value = _diagnosticsSnapshot.value.copy(status = NetworkProbeStatus.TESTING)

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                webRtcManager.testNetworkConnectivity(
                    localIp = localIp.value,
                    stunEnabled = _stunEnabled.value,
                    stunUrl = _stunUrl.value,
                    turnEnabled = _turnEnabled.value,
                    turnUrl = _turnUrl.value,
                    turnUsername = _turnUsername.value,
                    turnPassword = _turnPassword.value,
                    signalingProviderLabel = _signalingProvider.value.name,
                    signalingProbe = { signalingRepository.testRelayConnectivity() }
                )
            }
            _diagnosticsSnapshot.value = result
            _isTestingNetwork.value = false
        }
    }

    fun resetNetworkSettingsToDefaults() {
        keyManager.resetNetworkSettings()
        _localCallingEnabled.value = keyManager.isLocalCallingEnabled()
        _internetRelayEnabled.value = keyManager.isInternetRelayEnabled()
        _signalingProvider.value = keyManager.getSignalingProvider()
        _customWssUrl.value = keyManager.getCustomWssUrl()
        _stunEnabled.value = keyManager.isStunEnabled()
        _stunUrl.value = keyManager.getStunUrl()
        _turnEnabled.value = keyManager.isTurnEnabled()
        _turnUrl.value = keyManager.getTurnUrl()
        _turnUsername.value = keyManager.getTurnUsername()
        _turnPassword.value = keyManager.getTurnPassword()
        _diagnosticsSnapshot.value = NetworkDiagnosticsSnapshot()
        discoveryRepository.startDiscovery(selfUuid, _displayName.value, LocalSignalingService.LOCAL_WS_PORT, selfFingerprint)
        applySignalingConfiguration()
    }

    fun checkForUpdates() {
        _updateCheckError.value = null
        viewModelScope.launch {
            updateManager.checkForUpdate()
                .onSuccess { info ->
                    _availableUpdate.value = info
                }
                .onFailure { err ->
                    _availableUpdate.value = null
                    _updateCheckError.value = err.message ?: "Update check failed"
                }
        }
    }

    fun downloadAndInstallUpdate(info: AppUpdateInfo) {
        if (!updateManager.canRequestPackageInstalls()) {
            updateManager.openInstallUnknownAppsSettings()
            return
        }
        viewModelScope.launch {
            updateManager.downloadApk(info.apkUrl, info.versionName, info.sha256Checksum).collect { state ->
                _updateDownloadState.value = state
                if (state is UpdateDownloadState.Completed && state.signatureVerified) {
                    updateManager.launchApkInstaller(state.apkFile)
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
        _updateDownloadState.value = null
    }
}
