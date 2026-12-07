package com.adwan.connect.core.webrtc

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes as AndroidAudioAttributes
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.OpenableColumns
import com.adwan.connect.core.audio.AdwanAudioManager
import com.adwan.connect.domain.model.AudioOutputRoute
import com.adwan.connect.domain.model.CallQualityStats
import com.adwan.connect.domain.model.ChatMessage
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.FileTransferProgress
import com.adwan.connect.domain.model.MessageType
import com.adwan.connect.domain.model.SignalingEnvelope
import com.adwan.connect.domain.model.SignalingType
import com.adwan.connect.domain.model.ThermalGuardLevel
import com.adwan.connect.domain.model.VideoResolutionPreset
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private sealed interface DataChannelPacket {
    @Serializable
    data class TextPayload(
        val messageId: String,
        val senderUuid: String,
        val text: String,
        val timestampMs: Long
    ) : DataChannelPacket

    @Serializable
    data class FileHeader(
        val transferId: String,
        val senderUuid: String,
        val fileName: String,
        val mimeType: String,
        val totalBytes: Long,
        val timestampMs: Long
    ) : DataChannelPacket

    @Serializable
    data class FileChunk(
        val transferId: String,
        val offset: Long,
        val base64Data: String,
        val isLast: Boolean
    ) : DataChannelPacket
}

data class IceServerSpec(
    val url: String,
    val username: String = "",
    val password: String = ""
)

internal object IceServerHelper {
    const val DEFAULT_STUN_URL = "stun:stun.l.google.com:19302"
    private val FALLBACK_STUNS = listOf(
        "stun:stun1.l.google.com:19302",
        "stun:stun2.l.google.com:19302",
        "stun:stun.cloudflare.com:3478",
        "stun:stun.relay.metered.ca:80"
    )

    fun isCredentialsEndpointUrl(url: String): Boolean {
        val clean = url.trim().lowercase()
        return clean.startsWith("https://") || clean.startsWith("http://")
    }

    fun parseIceServersJsonArray(rawJson: String): List<IceServerSpec> {
        val specs = mutableListOf<IceServerSpec>()
        val trimmed = rawJson.trim()
        val array = when {
            trimmed.startsWith("[") -> runCatching { JSONArray(trimmed) }.getOrNull()
            trimmed.startsWith("{") -> runCatching {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("iceServers") ?: obj.optJSONArray("servers")
            }.getOrNull()
            else -> null
        } ?: return emptyList()

        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val username = item.optString("username", "").trim()
            val credential = item.optString("credential", "")
            val urlsVal = item.opt("urls") ?: item.opt("url") ?: continue
            when (urlsVal) {
                is String -> {
                    val u = urlsVal.trim()
                    if (u.startsWith("stun:") || u.startsWith("turn:") || u.startsWith("turns:")) {
                        specs.add(IceServerSpec(url = u, username = username, password = credential))
                    }
                }
                is JSONArray -> {
                    for (j in 0 until urlsVal.length()) {
                        val u = urlsVal.optString(j, "").trim()
                        if (u.startsWith("stun:") || u.startsWith("turn:") || u.startsWith("turns:")) {
                            specs.add(IceServerSpec(url = u, username = username, password = credential))
                        }
                    }
                }
            }
        }
        return specs
    }

    fun buildIceServerSpecs(
        stunEnabled: Boolean,
        stunUrl: String,
        turnEnabled: Boolean,
        turnUrl: String,
        turnUsername: String,
        turnPassword: String,
        resolvedDynamicTurnSpecs: List<IceServerSpec> = emptyList()
    ): List<IceServerSpec> {
        val list = mutableListOf<IceServerSpec>()
        if (stunEnabled) {
            val primary = stunUrl.trim().ifBlank { DEFAULT_STUN_URL }
            list.add(IceServerSpec(primary))
            FALLBACK_STUNS.forEach { fallback ->
                if (!fallback.equals(primary, ignoreCase = true)) {
                    list.add(IceServerSpec(fallback))
                }
            }
        }
        if (turnEnabled) {
            val cleanTurn = turnUrl.trim()
            if (isCredentialsEndpointUrl(cleanTurn)) {
                list.addAll(resolvedDynamicTurnSpecs)
            } else if (cleanTurn.isNotBlank()) {
                cleanTurn.split(',', '\n', ';')
                    .map { it.trim() }
                    .filter { it.startsWith("turn:") || it.startsWith("turns:") }
                    .forEach { singleTurn ->
                        list.add(
                            IceServerSpec(
                                url = singleTurn,
                                username = turnUsername.trim(),
                                password = turnPassword
                            )
                        )
                    }
            }
        }
        return list
    }
}

internal object OpusSdpHelper {
    fun tuneOpusAudioFmtp(sdp: String): String {
        val lines = sdp.split("\r\n").toMutableList()
        val opusRtpmapRegex = Regex("^a=rtpmap:(\\d+) opus/48000/2", RegexOption.IGNORE_CASE)
        val opusPayload = lines.firstNotNullOfOrNull { line ->
            opusRtpmapRegex.find(line)?.groupValues?.get(1)
        } ?: return sdp

        val desired = linkedMapOf(
            "minptime" to "10",
            "useinbandfec" to "1",
            "usedtx" to "0",
            "stereo" to "0",
            "sprop-stereo" to "0",
            "maxplaybackrate" to "48000",
            "maxaveragebitrate" to "48000"
        )

        val fmtpPrefix = "a=fmtp:$opusPayload "
        val idx = lines.indexOfFirst { it.startsWith(fmtpPrefix) }
        if (idx != -1) {
            val merged = LinkedHashMap<String, String>()
            val existing = lines[idx].removePrefix(fmtpPrefix)
            existing.split(';').forEach { token ->
                val clean = token.trim()
                if (clean.isEmpty()) return@forEach
                val eq = clean.indexOf('=')
                if (eq > 0) {
                    merged[clean.substring(0, eq).trim()] = clean.substring(eq + 1).trim()
                }
            }
            desired.forEach { (k, v) -> merged[k] = v }
            lines[idx] = fmtpPrefix + merged.entries.joinToString(";") { "${it.key}=${it.value}" }
        } else {
            val rtpmapIdx = lines.indexOfFirst { it.startsWith("a=rtpmap:$opusPayload ") }
            if (rtpmapIdx != -1) {
                lines.add(
                    rtpmapIdx + 1,
                    fmtpPrefix + desired.entries.joinToString(";") { "${it.key}=${it.value}" }
                )
            }
        }
        return lines.joinToString("\r\n")
    }
}

@Singleton
class AdwanWebRtcManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioManager: AdwanAudioManager
) {
    companion object {
        private const val FILE_CHUNK_SIZE = 48 * 1024
        private const val DATA_CHANNEL_LABEL = "adwan_dtls_p2p_channel"
        private const val DEFAULT_REMOTE_AUDIO_GAIN = 1.5
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    val eglBase: EglBase = EglBase.create()

    private val powerManager by lazy {
        context.getSystemService(Context.POWER_SERVICE) as PowerManager
    }

    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var peerConnection: PeerConnection? = null
    private var dataChannel: DataChannel? = null

    private var localVideoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var remoteAudioTrack: AudioTrack? = null
    private var videoCapturer: VideoCapturer? = null
    private var screenCapturer: ScreenCapturerAndroid? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSender: RtpSender? = null

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private val _localVideoTrackFlow = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrackFlow: StateFlow<VideoTrack?> = _localVideoTrackFlow.asStateFlow()

    private val _callStats = MutableStateFlow(CallQualityStats())
    val callStats: StateFlow<CallQualityStats> = _callStats.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<ChatMessage>(extraBufferCapacity = 32)
    val incomingMessages: SharedFlow<ChatMessage> = _incomingMessages.asSharedFlow()

    private val _fileTransferProgress = MutableStateFlow<Map<String, FileTransferProgress>>(emptyMap())
    val fileTransferProgress: StateFlow<Map<String, FileTransferProgress>> = _fileTransferProgress.asStateFlow()

    private val _isScreenSharing = MutableStateFlow(false)
    val isScreenSharing: StateFlow<Boolean> = _isScreenSharing.asStateFlow()

    private val _connectedOnce = MutableStateFlow(false)
    val connectedOnce: StateFlow<Boolean> = _connectedOnce.asStateFlow()

    val selectedAudioRoute: StateFlow<AudioOutputRoute> = audioManager.selectedRoute
    val availableAudioRoutes: StateFlow<List<AudioOutputRoute>> = audioManager.availableRoutes

    private var statsMonitorJob: Job? = null
    private var activePreset: VideoResolutionPreset = VideoResolutionPreset.FHD_1080P
    private var thermalGuardEnabled: Boolean = true
    private var activeRoute: ConnectionRoute = ConnectionRoute.LAN_LOCAL
    private var prevBytesSent: Long = 0L
    private var prevTimestampMs: Long = 0L
    private var activeCallId: String = ""

    private val iceQueueLock = Any()
    private val pendingRemoteIceCandidates = mutableListOf<IceCandidate>()
    @Volatile
    private var hasRemoteDescription: Boolean = false

    @Volatile
    private var cachedDynamicTurnUrl: String = ""
    @Volatile
    private var cachedDynamicTurnSpecs: List<IceServerSpec> = emptyList()

    private val turnApiClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private val incomingFileBuffers = mutableMapOf<String, IncomingFileState>()

    private data class IncomingFileState(
        val header: DataChannelPacket.FileHeader,
        val targetFile: File,
        val fos: FileOutputStream,
        var receivedBytes: Long = 0L
    )

    @Synchronized
    fun initializeFactoryIfNeeded() {
        if (peerConnectionFactory != null) return

        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )

        val encoderFactory = DefaultVideoEncoderFactory(
            eglBase.eglBaseContext,
            true,
            true
        )
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)

        val voiceAttrs = AndroidAudioAttributes.Builder()
            .setUsage(AndroidAudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AndroidAudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        // Let JavaAudioDeviceModule use native OS HAL sample rate (avoids 48k/16k resampler static)
        // and avoid stacking OEM hardware AEC/NS on top of WebRTC's software AEC/NS.
        val adm = JavaAudioDeviceModule.builder(context)
            .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
            .setAudioAttributes(voiceAttrs)
            .setUseStereoInput(false)
            .setUseStereoOutput(false)
            .setUseHardwareAcousticEchoCanceler(false)
            .setUseHardwareNoiseSuppressor(false)
            .createAudioDeviceModule()
        audioDeviceModule = adm

        peerConnectionFactory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    fun startSession(
        callId: String,
        selfUuid: String,
        selfName: String,
        selfIp: String,
        selfPort: Int,
        selfFingerprint: String,
        targetPeerUuid: String,
        preset: VideoResolutionPreset,
        enableThermalGuard: Boolean,
        isVideoCall: Boolean,
        isCaller: Boolean,
        stunEnabled: Boolean = true,
        stunUrl: String = IceServerHelper.DEFAULT_STUN_URL,
        turnEnabled: Boolean = false,
        turnUrl: String = "",
        turnUsername: String = "",
        turnPassword: String = "",
        initialRoute: ConnectionRoute = ConnectionRoute.LAN_LOCAL,
        onSignalGenerated: (SignalingEnvelope) -> Unit
    ) {
        // Prevent duplicate audio/PeerConnection sessions if a previous call hadn't fully torn down
        if (peerConnection != null) {
            endSession()
        }

        // Engage MODE_IN_COMMUNICATION & Voice AudioFocus BEFORE initializing AudioDeviceModule
        audioManager.startCallAudioSession(preferSpeakerInitially = isVideoCall)
        initializeFactoryIfNeeded()
        activeCallId = callId
        activePreset = preset
        thermalGuardEnabled = enableThermalGuard
        activeRoute = initialRoute
        _connectedOnce.value = false
        synchronized(iceQueueLock) {
            hasRemoteDescription = false
            pendingRemoteIceCandidates.clear()
        }
        _callStats.value = _callStats.value.copy(
            connectionRoute = initialRoute,
            audioOutputRoute = audioManager.selectedRoute.value
        )

        val iceServers = buildIceServers(
            stunEnabled = stunEnabled,
            stunUrl = stunUrl,
            turnEnabled = turnEnabled,
            turnUrl = turnUrl,
            turnUsername = turnUsername,
            turnPassword = turnPassword
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
        }

        peerConnection = peerConnectionFactory?.createPeerConnection(
            rtcConfig,
            object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) {
                    onSignalGenerated(
                        SignalingEnvelope(
                            type = SignalingType.ICE_CANDIDATE,
                            callId = activeCallId,
                            senderUuid = selfUuid,
                            senderName = selfName,
                            senderIp = selfIp,
                            senderPort = selfPort,
                            senderFingerprint = selfFingerprint,
                            targetUuid = targetPeerUuid,
                            iceCandidateSdp = candidate.sdp,
                            iceSdpMid = candidate.sdpMid,
                            iceSdpMLineIndex = candidate.sdpMLineIndex,
                            isVideoCall = isVideoCall
                        )
                    )
                }

                override fun onTrack(transceiver: RtpTransceiver?) {
                    handleRemoteTrack(transceiver?.receiver?.track())
                }

                override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                    handleRemoteTrack(receiver?.track())
                }

                override fun onDataChannel(dc: DataChannel) {
                    attachDataChannel(dc)
                }

                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    if (state == PeerConnection.IceConnectionState.CONNECTED ||
                        state == PeerConnection.IceConnectionState.COMPLETED
                    ) {
                        _connectedOnce.value = true
                    }
                }

                override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                override fun onAddStream(stream: MediaStream?) = Unit
                override fun onRemoveStream(stream: MediaStream?) = Unit
                override fun onRenegotiationNeeded() = Unit
            }
        )

        setupAudioTrack()
        if (isVideoCall) {
            setupCameraVideoTrack(preset)
        }

        if (isCaller) {
            val dcInit = DataChannel.Init().apply { ordered = true }
            peerConnection?.createDataChannel(DATA_CHANNEL_LABEL, dcInit)?.let {
                attachDataChannel(it)
            }
            createAndSendOffer(
                callId, selfUuid, selfName, selfIp, selfPort, selfFingerprint, targetPeerUuid, isVideoCall, onSignalGenerated
            )
        }

        startAdaptiveStatsAndThermalMonitor()
    }

    private fun handleRemoteTrack(track: org.webrtc.MediaStreamTrack?) {
        when (track) {
            is VideoTrack -> {
                track.setEnabled(true)
                _remoteVideoTrack.value = track
            }
            is AudioTrack -> {
                track.setEnabled(true)
                runCatching { track.setVolume(DEFAULT_REMOTE_AUDIO_GAIN) }
                remoteAudioTrack = track
            }
        }
    }

    fun refreshDynamicTurnCredentialsAsync(turnUrl: String) {
        val clean = turnUrl.trim()
        if (!IceServerHelper.isCredentialsEndpointUrl(clean)) {
            cachedDynamicTurnUrl = ""
            cachedDynamicTurnSpecs = emptyList()
            return
        }
        scope.launch {
            runCatching {
                val req = Request.Builder().url(clean).get().build()
                turnApiClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val parsed = IceServerHelper.parseIceServersJsonArray(body)
                        if (parsed.isNotEmpty()) {
                            cachedDynamicTurnUrl = clean
                            cachedDynamicTurnSpecs = parsed
                        }
                    }
                }
            }
        }
    }

    private fun buildIceServers(
        stunEnabled: Boolean,
        stunUrl: String,
        turnEnabled: Boolean,
        turnUrl: String,
        turnUsername: String,
        turnPassword: String
    ): List<PeerConnection.IceServer> {
        val dynamic = if (
            turnEnabled &&
            IceServerHelper.isCredentialsEndpointUrl(turnUrl) &&
            cachedDynamicTurnUrl == turnUrl.trim()
        ) {
            cachedDynamicTurnSpecs
        } else {
            if (turnEnabled && IceServerHelper.isCredentialsEndpointUrl(turnUrl)) {
                refreshDynamicTurnCredentialsAsync(turnUrl)
            }
            emptyList()
        }

        return IceServerHelper.buildIceServerSpecs(
            stunEnabled = stunEnabled,
            stunUrl = stunUrl,
            turnEnabled = turnEnabled,
            turnUrl = turnUrl,
            turnUsername = turnUsername,
            turnPassword = turnPassword,
            resolvedDynamicTurnSpecs = dynamic
        ).map { spec ->
            PeerConnection.IceServer.builder(spec.url).apply {
                if (spec.username.isNotBlank()) setUsername(spec.username)
                if (spec.password.isNotBlank()) setPassword(spec.password)
            }.createIceServer()
        }
    }

    fun updateConnectionRoute(route: ConnectionRoute) {
        activeRoute = route
        _callStats.value = _callStats.value.copy(
            connectionRoute = route,
            audioOutputRoute = audioManager.selectedRoute.value
        )
    }

    fun toggleSpeakerphone(): AudioOutputRoute {
        val next = audioManager.toggleSpeaker()
        _callStats.value = _callStats.value.copy(audioOutputRoute = next)
        return next
    }

    fun selectAudioOutputRoute(route: AudioOutputRoute) {
        audioManager.selectRoute(route)
        _callStats.value = _callStats.value.copy(audioOutputRoute = route)
    }

    fun cycleAudioRoute(): AudioOutputRoute {
        val next = audioManager.cycleBluetoothOrEarpiece()
        _callStats.value = _callStats.value.copy(audioOutputRoute = next)
        return next
    }

    fun reapplyAudioRoute() {
        audioManager.reapplyActiveRoute()
        _callStats.value = _callStats.value.copy(audioOutputRoute = audioManager.selectedRoute.value)
    }

    fun triggerIceRestart(
        selfUuid: String,
        selfName: String,
        selfIp: String,
        selfPort: Int,
        selfFingerprint: String,
        targetPeerUuid: String,
        isVideoCall: Boolean,
        onSignalGenerated: (SignalingEnvelope) -> Unit
    ) {
        val pc = peerConnection ?: return
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", isVideoCall.toString()))
        }
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription) {
                val preferredSdp = optimizeMediaSdp(desc.description)
                val finalDesc = SessionDescription(desc.type, preferredSdp)
                pc.setLocalDescription(SimpleSdpObserver(), finalDesc)
                onSignalGenerated(
                    SignalingEnvelope(
                        type = SignalingType.SDP_OFFER,
                        callId = activeCallId,
                        senderUuid = selfUuid,
                        senderName = selfName,
                        senderIp = selfIp,
                        senderPort = selfPort,
                        senderFingerprint = selfFingerprint,
                        targetUuid = targetPeerUuid,
                        sdp = finalDesc.description,
                        sdpType = finalDesc.type.canonicalForm(),
                        isVideoCall = isVideoCall
                    )
                )
            }

            override fun onSetSuccess() = Unit
            override fun onCreateFailure(error: String?) = Unit
            override fun onSetFailure(error: String?) = Unit
        }, constraints)
    }

    private fun setupAudioTrack() {
        val factory = peerConnectionFactory ?: return
        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        val source = factory.createAudioSource(audioConstraints)
        localAudioSource = source
        localAudioTrack = factory.createAudioTrack("ADWAN_AUDIO_0", source)?.apply {
            setEnabled(true)
            peerConnection?.addTrack(this, listOf("ADWAN_STREAM"))
        }
    }

    private fun setupCameraVideoTrack(preset: VideoResolutionPreset) {
        val factory = peerConnectionFactory ?: return
        val enumerator = Camera2Enumerator(context)
        val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
            ?: return

        val capturer = enumerator.createCapturer(deviceName, null) ?: return
        videoCapturer = capturer
        surfaceTextureHelper = SurfaceTextureHelper.create("AdwanCaptureThread", eglBase.eglBaseContext)
        localVideoSource = factory.createVideoSource(capturer.isScreencast)
        capturer.initialize(surfaceTextureHelper, context, localVideoSource?.capturerObserver)
        capturer.startCapture(preset.width, preset.height, preset.targetFps)

        val track = factory.createVideoTrack("ADWAN_VIDEO_0", localVideoSource).apply {
            setEnabled(true)
        }
        localVideoTrack = track
        _localVideoTrackFlow.value = track
        videoSender = peerConnection?.addTrack(track, listOf("ADWAN_STREAM"))
        applySenderBitrateCap(preset.maxBitrateBps, preset.minBitrateBps, preset.targetFps)
    }

    private fun applySenderBitrateCap(maxBitrateBps: Int, minBitrateBps: Int, maxFramerate: Int) {
        val sender = videoSender ?: return
        val params = sender.parameters
        if (params.encodings.isNotEmpty()) {
            params.encodings.forEach { encoding ->
                encoding.maxBitrateBps = maxBitrateBps
                encoding.minBitrateBps = minBitrateBps
                encoding.maxFramerate = maxFramerate
                encoding.bitratePriority = 1.0
            }
            sender.parameters = params
        }
    }

    fun switchCamera() {
        (videoCapturer as? CameraVideoCapturer)?.switchCamera(null)
    }

    fun toggleMicrophone(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
        audioDeviceModule?.setMicrophoneMute(muted)
    }

    fun toggleCamera(enabled: Boolean) {
        localVideoTrack?.setEnabled(enabled)
    }

    fun startScreenSharing(mediaProjectionPermissionResultData: Intent) {
        val factory = peerConnectionFactory ?: return
        if (_isScreenSharing.value) return

        runCatching { videoCapturer?.stopCapture() }
        val screenCap = ScreenCapturerAndroid(
            mediaProjectionPermissionResultData,
            object : MediaProjection.Callback() {
                override fun onStop() {
                    stopScreenSharing()
                }
            }
        )
        screenCapturer = screenCap
        val helper = surfaceTextureHelper ?: SurfaceTextureHelper.create("AdwanScreenThread", eglBase.eglBaseContext)
        surfaceTextureHelper = helper
        val screenSource = factory.createVideoSource(true)
        screenCap.initialize(helper, context, screenSource.capturerObserver)
        screenCap.startCapture(1920, 1080, 24)

        val screenTrack = factory.createVideoTrack("ADWAN_SCREEN_0", screenSource).apply {
            setEnabled(true)
        }
        videoSender?.setTrack(screenTrack, false)
        _localVideoTrackFlow.value = screenTrack
        _isScreenSharing.value = true
    }

    fun stopScreenSharing() {
        if (!_isScreenSharing.value) return
        runCatching {
            screenCapturer?.stopCapture()
            screenCapturer?.dispose()
        }
        screenCapturer = null
        _isScreenSharing.value = false

        localVideoTrack?.let { camTrack ->
            videoSender?.setTrack(camTrack, false)
            _localVideoTrackFlow.value = camTrack
            runCatching {
                videoCapturer?.startCapture(activePreset.width, activePreset.height, activePreset.targetFps)
            }
        }
    }

    private fun createAndSendOffer(
        callId: String,
        selfUuid: String,
        selfName: String,
        selfIp: String,
        selfPort: Int,
        selfFingerprint: String,
        targetPeerUuid: String,
        isVideoCall: Boolean,
        onSignalGenerated: (SignalingEnvelope) -> Unit
    ) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", isVideoCall.toString()))
        }
        peerConnection?.createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription) {
                val preferredSdp = optimizeMediaSdp(desc.description)
                val finalDesc = SessionDescription(desc.type, preferredSdp)
                peerConnection?.setLocalDescription(SimpleSdpObserver(), finalDesc)
                onSignalGenerated(
                    SignalingEnvelope(
                        type = SignalingType.SDP_OFFER,
                        callId = callId,
                        senderUuid = selfUuid,
                        senderName = selfName,
                        senderIp = selfIp,
                        senderPort = selfPort,
                        senderFingerprint = selfFingerprint,
                        targetUuid = targetPeerUuid,
                        sdp = finalDesc.description,
                        sdpType = finalDesc.type.canonicalForm(),
                        isVideoCall = isVideoCall
                    )
                )
            }

            override fun onSetSuccess() = Unit
            override fun onCreateFailure(error: String?) = Unit
            override fun onSetFailure(error: String?) = Unit
        }, constraints)
    }

    private fun flushPendingRemoteIceCandidates() {
        val queued = synchronized(iceQueueLock) {
            hasRemoteDescription = true
            if (pendingRemoteIceCandidates.isEmpty()) emptyList()
            else pendingRemoteIceCandidates.toList().also { pendingRemoteIceCandidates.clear() }
        }
        val pc = peerConnection ?: return
        queued.forEach { pc.addIceCandidate(it) }
    }

    fun handleRemoteSignal(
        envelope: SignalingEnvelope,
        selfUuid: String,
        selfName: String,
        selfIp: String,
        selfPort: Int,
        selfFingerprint: String,
        onSignalGenerated: (SignalingEnvelope) -> Unit
    ) {
        when (envelope.type) {
            SignalingType.SDP_OFFER -> {
                val rawSdp = envelope.sdp ?: return
                val desc = SessionDescription(SessionDescription.Type.OFFER, optimizeMediaSdp(rawSdp))
                peerConnection?.setRemoteDescription(object : SdpObserver {
                    override fun onSetSuccess() {
                        flushPendingRemoteIceCandidates()
                        val constraints = MediaConstraints().apply {
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", envelope.isVideoCall.toString()))
                        }
                        peerConnection?.createAnswer(object : SdpObserver {
                            override fun onCreateSuccess(answer: SessionDescription) {
                                val finalAnswer = SessionDescription(answer.type, optimizeMediaSdp(answer.description))
                                peerConnection?.setLocalDescription(SimpleSdpObserver(), finalAnswer)
                                onSignalGenerated(
                                    SignalingEnvelope(
                                        type = SignalingType.SDP_ANSWER,
                                        callId = envelope.callId.ifBlank { activeCallId },
                                        senderUuid = selfUuid,
                                        senderName = selfName,
                                        senderIp = selfIp,
                                        senderPort = selfPort,
                                        senderFingerprint = selfFingerprint,
                                        targetUuid = envelope.senderUuid,
                                        sdp = finalAnswer.description,
                                        sdpType = finalAnswer.type.canonicalForm(),
                                        isVideoCall = envelope.isVideoCall
                                    )
                                )
                            }
                            override fun onSetSuccess() = Unit
                            override fun onCreateFailure(error: String?) = Unit
                            override fun onSetFailure(error: String?) = Unit
                        }, constraints)
                    }
                    override fun onCreateSuccess(p0: SessionDescription?) = Unit
                    override fun onCreateFailure(p0: String?) = Unit
                    override fun onSetFailure(p0: String?) = Unit
                }, desc)
            }

            SignalingType.SDP_ANSWER -> {
                val rawSdp = envelope.sdp ?: return
                val desc = SessionDescription(SessionDescription.Type.ANSWER, optimizeMediaSdp(rawSdp))
                peerConnection?.setRemoteDescription(object : SdpObserver {
                    override fun onSetSuccess() {
                        flushPendingRemoteIceCandidates()
                    }
                    override fun onCreateSuccess(p0: SessionDescription?) = Unit
                    override fun onCreateFailure(p0: String?) = Unit
                    override fun onSetFailure(p0: String?) = Unit
                }, desc)
            }

            SignalingType.ICE_CANDIDATE -> {
                val sdp = envelope.iceCandidateSdp ?: return
                val mid = envelope.iceSdpMid ?: return
                val idx = envelope.iceSdpMLineIndex ?: return
                val candidate = IceCandidate(mid, idx, sdp)
                val ready = synchronized(iceQueueLock) {
                    if (hasRemoteDescription && peerConnection != null) {
                        true
                    } else {
                        pendingRemoteIceCandidates.add(candidate)
                        false
                    }
                }
                if (ready) {
                    peerConnection?.addIceCandidate(candidate)
                }
            }

            else -> Unit
        }
    }

    /**
     * Tunes both Opus audio parameters (48kHz fullband bitrate + in-band FEC for cellular loss resilience)
     * and hardware video codecs (H.264 / VP9).
     */
    private fun optimizeMediaSdp(sdp: String): String {
        val withOpus = OpusSdpHelper.tuneOpusAudioFmtp(sdp)
        val lines = withOpus.split("\r\n").toMutableList()
        val mVideoIndex = lines.indexOfFirst { it.startsWith("m=video ") }
        if (mVideoIndex == -1) return withOpus

        val preferredPayloads = mutableListOf<String>()
        val regex = Regex("^a=rtpmap:(\\d+) (H264|VP9)/\\d+", RegexOption.IGNORE_CASE)
        for (line in lines) {
            val match = regex.find(line)
            if (match != null) {
                preferredPayloads.add(match.groupValues[1])
            }
        }
        if (preferredPayloads.isEmpty()) return withOpus

        val parts = lines[mVideoIndex].split(" ").toMutableList()
        if (parts.size <= 3) return withOpus
        val header = parts.take(3)
        val payloads = parts.drop(3)
        val reordered = preferredPayloads.filter { it in payloads } + payloads.filterNot { it in preferredPayloads }
        lines[mVideoIndex] = (header + reordered).joinToString(" ")
        return lines.joinToString("\r\n")
    }

    private fun attachDataChannel(dc: DataChannel) {
        dataChannel = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit
            override fun onStateChange() = Unit
            override fun onMessage(buffer: DataChannel.Buffer) {
                val bytes = ByteArray(buffer.data.remaining())
                buffer.data.get(bytes)
                val raw = String(bytes, Charsets.UTF_8)
                handleDataChannelJson(raw)
            }
        })
    }

    private fun handleDataChannelJson(raw: String) {
        val packet = runCatching { json.decodeFromString<DataChannelPacket>(raw) }.getOrNull() ?: return
        when (packet) {
            is DataChannelPacket.TextPayload -> {
                scope.launch {
                    _incomingMessages.emit(
                        ChatMessage(
                            id = packet.messageId,
                            peerUuid = packet.senderUuid,
                            senderUuid = packet.senderUuid,
                            type = MessageType.TEXT,
                            textContent = packet.text,
                            timestampEpochMs = packet.timestampMs,
                            isOutgoing = false
                        )
                    )
                }
            }

            is DataChannelPacket.FileHeader -> {
                val dir = File(context.filesDir, "received_files").apply { mkdirs() }
                val safeName = packet.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val targetFile = File(dir, "${System.currentTimeMillis()}_$safeName")
                incomingFileBuffers[packet.transferId] = IncomingFileState(
                    header = packet,
                    targetFile = targetFile,
                    fos = FileOutputStream(targetFile)
                )
                updateTransferState(
                    FileTransferProgress(
                        transferId = packet.transferId,
                        fileName = packet.fileName,
                        totalBytes = packet.totalBytes,
                        transferredBytes = 0L,
                        isOutgoing = false
                    )
                )
            }

            is DataChannelPacket.FileChunk -> {
                val state = incomingFileBuffers[packet.transferId] ?: return
                val decoded = android.util.Base64.decode(packet.base64Data, android.util.Base64.NO_WRAP)
                state.fos.write(decoded)
                state.receivedBytes += decoded.size
                updateTransferState(
                    FileTransferProgress(
                        transferId = packet.transferId,
                        fileName = state.header.fileName,
                        totalBytes = state.header.totalBytes,
                        transferredBytes = state.receivedBytes,
                        isOutgoing = false,
                        isCompleted = packet.isLast,
                        localSavedPath = if (packet.isLast) state.targetFile.absolutePath else null
                    )
                )
                if (packet.isLast) {
                    state.fos.flush()
                    state.fos.close()
                    incomingFileBuffers.remove(packet.transferId)
                    scope.launch {
                        _incomingMessages.emit(
                            ChatMessage(
                                id = packet.transferId,
                                peerUuid = state.header.senderUuid,
                                senderUuid = state.header.senderUuid,
                                type = MessageType.FILE,
                                textContent = state.header.fileName,
                                fileName = state.header.fileName,
                                fileSizeBytes = state.header.totalBytes,
                                localFilePath = state.targetFile.absolutePath,
                                mimeType = state.header.mimeType,
                                timestampEpochMs = state.header.timestampMs,
                                isOutgoing = false
                            )
                        )
                    }
                }
            }
        }
    }

    fun sendTextOverDataChannel(selfUuid: String, text: String): ChatMessage? {
        val dc = dataChannel ?: return null
        if (dc.state() != DataChannel.State.OPEN) return null
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val packet: DataChannelPacket = DataChannelPacket.TextPayload(id, selfUuid, text, now)
        sendDataChannelPacket(dc, packet)
        return ChatMessage(
            id = id,
            peerUuid = selfUuid,
            senderUuid = selfUuid,
            type = MessageType.TEXT,
            textContent = text,
            timestampEpochMs = now,
            isOutgoing = true
        )
    }

    fun sendFileOverDataChannel(selfUuid: String, uri: Uri, onSent: (ChatMessage) -> Unit) {
        val dc = dataChannel ?: return
        if (dc.state() != DataChannel.State.OPEN) return

        scope.launch {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            var fileName = "file_${System.currentTimeMillis()}"
            var totalBytes = 0L

            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIndex >= 0) fileName = cursor.getString(nameIndex)
                    if (sizeIndex >= 0) totalBytes = cursor.getLong(sizeIndex)
                }
            }

            val transferId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            sendDataChannelPacket(
                dc,
                DataChannelPacket.FileHeader(transferId, selfUuid, fileName, mimeType, totalBytes, now)
            )

            resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(FILE_CHUNK_SIZE)
                var sent = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    val chunkBytes = if (read == buffer.size) buffer else buffer.copyOf(read)
                    val b64 = android.util.Base64.encodeToString(chunkBytes, android.util.Base64.NO_WRAP)
                    sent += read
                    val isLast = totalBytes > 0 && sent >= totalBytes
                    sendDataChannelPacket(
                        dc,
                        DataChannelPacket.FileChunk(transferId, sent, b64, isLast)
                    )
                    updateTransferState(
                        FileTransferProgress(
                            transferId = transferId,
                            fileName = fileName,
                            totalBytes = totalBytes,
                            transferredBytes = sent,
                            isOutgoing = true,
                            isCompleted = isLast
                        )
                    )
                    while (dc.bufferedAmount() > 1_048_576L) {
                        delay(20L)
                    }
                }
                if (totalBytes == 0L || sent < totalBytes) {
                    sendDataChannelPacket(
                        dc,
                        DataChannelPacket.FileChunk(transferId, sent, "", true)
                    )
                }
                onSent(
                    ChatMessage(
                        id = transferId,
                        peerUuid = selfUuid,
                        senderUuid = selfUuid,
                        type = MessageType.FILE,
                        textContent = fileName,
                        fileName = fileName,
                        fileSizeBytes = sent,
                        localFilePath = uri.toString(),
                        mimeType = mimeType,
                        timestampEpochMs = now,
                        isOutgoing = true
                    )
                )
            }
        }
    }

    private fun sendDataChannelPacket(dc: DataChannel, packet: DataChannelPacket) {
        val bytes = json.encodeToString(packet).toByteArray(Charsets.UTF_8)
        dc.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
    }

    private fun updateTransferState(progress: FileTransferProgress) {
        _fileTransferProgress.value = _fileTransferProgress.value.toMutableMap().apply {
            put(progress.transferId, progress)
        }
    }

    private fun startAdaptiveStatsAndThermalMonitor() {
        statsMonitorJob?.cancel()
        prevBytesSent = 0L
        prevTimestampMs = System.currentTimeMillis()

        statsMonitorJob = scope.launch {
            while (isActive && peerConnection != null) {
                delay(3_000L)
                val thermal = readThermalLevel()
                peerConnection?.getStats { report ->
                    var bytesSentNow = 0L
                    var fpsNow = activePreset.targetFps
                    var widthNow = activePreset.width
                    var heightNow = activePreset.height
                    var rttMs = 0
                    var packetsLost = 0L
                    var packetsSent = 0L

                    for (stat in report.statsMap.values) {
                        when (stat.type) {
                            "outbound-rtp" -> {
                                if (stat.members["kind"] == "video") {
                                    bytesSentNow = (stat.members["bytesSent"] as? Number)?.toLong() ?: 0L
                                    fpsNow = (stat.members["framesPerSecond"] as? Number)?.toInt() ?: fpsNow
                                    widthNow = (stat.members["frameWidth"] as? Number)?.toInt() ?: widthNow
                                    heightNow = (stat.members["frameHeight"] as? Number)?.toInt() ?: heightNow
                                    packetsSent = (stat.members["packetsSent"] as? Number)?.toLong() ?: 0L
                                }
                            }
                            "remote-inbound-rtp" -> {
                                val rttSec = (stat.members["roundTripTime"] as? Number)?.toDouble() ?: 0.0
                                rttMs = (rttSec * 1000).toInt()
                                packetsLost = (stat.members["packetsLost"] as? Number)?.toLong() ?: 0L
                            }
                        }
                    }

                    val now = System.currentTimeMillis()
                    val dtSec = ((now - prevTimestampMs).coerceAtLeast(1000L)) / 1000.0
                    val kbps = (((bytesSentNow - prevBytesSent).coerceAtLeast(0L) * 8.0) / dtSec / 1000.0).toInt()
                    prevBytesSent = bytesSentNow
                    prevTimestampMs = now

                    val totalPackets = (packetsSent + packetsLost).coerceAtLeast(1L)
                    val lossPct = (packetsLost.toFloat() / totalPackets.toFloat()) * 100f

                    if (thermalGuardEnabled) {
                        applyAdaptiveGuard(thermal, lossPct, rttMs)
                    }

                    _callStats.value = CallQualityStats(
                        currentBitrateKbps = kbps,
                        currentFps = fpsNow,
                        resolutionLabel = "${widthNow}x${heightNow}",
                        packetLossPercent = lossPct,
                        rttMs = rttMs,
                        thermalLevel = thermal,
                        activeCodec = "H.264 HW · Opus 48kHz",
                        isDtlsEncrypted = true,
                        connectionRoute = activeRoute,
                        audioOutputRoute = audioManager.selectedRoute.value
                    )
                }
            }
        }
    }

    private fun readThermalLevel(): ThermalGuardLevel {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ThermalGuardLevel.NOMINAL
        return when (powerManager.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE,
            PowerManager.THERMAL_STATUS_LIGHT -> ThermalGuardLevel.NOMINAL
            PowerManager.THERMAL_STATUS_MODERATE -> ThermalGuardLevel.MODERATE_THROTTLE
            else -> ThermalGuardLevel.SEVERE_THROTTLE
        }
    }

    private fun applyAdaptiveGuard(thermal: ThermalGuardLevel, lossPct: Float, rttMs: Int) {
        when {
            thermal == ThermalGuardLevel.SEVERE_THROTTLE || lossPct > 8f -> {
                localVideoSource?.adaptOutputFormat(1280, 720, 18)
                applySenderBitrateCap(1_000_000, 400_000, 18)
            }
            thermal == ThermalGuardLevel.MODERATE_THROTTLE || lossPct > 4f || rttMs > 250 -> {
                localVideoSource?.adaptOutputFormat(1280, 720, 20)
                applySenderBitrateCap(1_500_000, 600_000, 20)
            }
            else -> {
                localVideoSource?.adaptOutputFormat(activePreset.width, activePreset.height, activePreset.targetFps)
                applySenderBitrateCap(activePreset.maxBitrateBps, activePreset.minBitrateBps, activePreset.targetFps)
            }
        }
    }

    @Synchronized
    fun endSession() {
        statsMonitorJob?.cancel()
        statsMonitorJob = null
        stopScreenSharing()

        incomingFileBuffers.values.forEach { runCatching { it.fos.close() } }
        incomingFileBuffers.clear()

        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        runCatching { localVideoSource?.dispose() }
        localVideoSource = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching { remoteAudioTrack?.setEnabled(false) }
        remoteAudioTrack = null
        runCatching { localAudioTrack?.setEnabled(false) }
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { localAudioSource?.dispose() }
        localAudioSource = null

        runCatching { dataChannel?.close() }
        dataChannel = null
        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
        videoSender = null

        audioManager.releaseAudioSession()
        activeCallId = ""
        synchronized(iceQueueLock) {
            hasRemoteDescription = false
            pendingRemoteIceCandidates.clear()
        }
        _connectedOnce.value = false
        _remoteVideoTrack.value = null
        _localVideoTrackFlow.value = null
    }

    private class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(p0: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(p0: String?) = Unit
        override fun onSetFailure(p0: String?) = Unit
    }
}
