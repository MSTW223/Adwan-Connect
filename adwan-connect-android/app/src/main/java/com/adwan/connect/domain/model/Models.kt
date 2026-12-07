package com.adwan.connect.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

enum class VideoResolutionPreset(
    val width: Int,
    val height: Int,
    val targetFps: Int,
    val maxBitrateBps: Int,
    val minBitrateBps: Int
) {
    FHD_1080P(
        width = 1920,
        height = 1080,
        targetFps = 30,
        maxBitrateBps = 3_500_000,
        minBitrateBps = 1_500_000
    ),
    HD_720P(
        width = 1280,
        height = 720,
        targetFps = 30,
        maxBitrateBps = 2_000_000,
        minBitrateBps = 800_000
    )
}

enum class PeerTransportMode {
    LOCAL_LAN,
    HYBRID_WAN,
    OFFLINE
}

enum class ConnectionRoute {
    LAN_LOCAL,
    INTERNET_RELAY,
    OFFLINE
}

enum class SignalingProviderType {
    AUTO_HYBRID,
    LAN_ONLY,
    PUBLIC_MQTT_WSS,
    CUSTOM_WSS
}

enum class CallConnectionState {
    CONNECTING,
    RINGING,
    CONNECTED,
    RECONNECTING,
    USING_TURN_RELAY,
    CONNECTION_FAILED,
    CALL_ENDED
}

enum class NetworkProbeStatus {
    IDLE,
    TESTING,
    PASSED,
    PARTIAL,
    FAILED
}

enum class AudioOutputRoute {
    EARPIECE,
    SPEAKER,
    BLUETOOTH,
    WIRED_HEADSET
}

enum class CallLifecycleState {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    CONNECTED
}

enum class ThermalGuardLevel {
    NOMINAL,
    MODERATE_THROTTLE,
    SEVERE_THROTTLE
}

enum class CallDirection {
    OUTGOING,
    INCOMING,
    MISSED
}

enum class MessageType {
    TEXT,
    FILE
}

@Serializable
data class LocalPeer(
    val uuid: String,
    val displayName: String,
    val ipAddress: String,
    val wsPort: Int,
    val fingerprint: String,
    val isOnline: Boolean = true,
    val transportMode: PeerTransportMode = PeerTransportMode.LOCAL_LAN,
    val lastSeenEpochMs: Long = System.currentTimeMillis()
)

data class Contact(
    val uuid: String,
    val displayName: String,
    val lastKnownIp: String,
    val wsPort: Int,
    val fingerprint: String,
    val avatarUri: String? = null,
    val isVerified: Boolean = false,
    val lastConnectedEpochMs: Long = System.currentTimeMillis(),
    val signalingPublicKey: String = ""
)

data class CallRecord(
    val id: Long = 0L,
    val peerUuid: String,
    val peerName: String,
    val direction: CallDirection,
    val isVideo: Boolean,
    val durationSec: Long,
    val timestampEpochMs: Long,
    val connectionRoute: String = ConnectionRoute.LAN_LOCAL.name
)

data class IncomingCallInvitation(
    val callId: String,
    val peerUuid: String,
    val peerName: String,
    val peerIp: String,
    val peerPort: Int,
    val peerFingerprint: String,
    val peerAvatarUri: String? = null,
    val isVideoCall: Boolean = true,
    val receivedAtMs: Long = System.currentTimeMillis(),
    val route: ConnectionRoute = ConnectionRoute.LAN_LOCAL
)

data class ChatMessage(
    val id: String,
    val peerUuid: String,
    val senderUuid: String,
    val type: MessageType,
    val textContent: String,
    val fileName: String? = null,
    val fileSizeBytes: Long = 0L,
    val localFilePath: String? = null,
    val mimeType: String? = null,
    val timestampEpochMs: Long,
    val isOutgoing: Boolean
)

data class FileTransferProgress(
    val transferId: String,
    val fileName: String,
    val totalBytes: Long,
    val transferredBytes: Long,
    val isOutgoing: Boolean,
    val isCompleted: Boolean = false,
    val localSavedPath: String? = null,
    val error: String? = null
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class CallQualityStats(
    val currentBitrateKbps: Int = 0,
    val currentFps: Int = 0,
    val resolutionLabel: String = "1920x1080",
    val packetLossPercent: Float = 0f,
    val rttMs: Int = 0,
    val thermalLevel: ThermalGuardLevel = ThermalGuardLevel.NOMINAL,
    val activeCodec: String = "H.264",
    val isDtlsEncrypted: Boolean = true,
    val connectionRoute: ConnectionRoute = ConnectionRoute.LAN_LOCAL,
    val audioOutputRoute: AudioOutputRoute = AudioOutputRoute.EARPIECE,
    val isTurnRelayed: Boolean = false,
    val candidateTypeLabel: String = "",
    val connectionState: CallConnectionState = CallConnectionState.CONNECTING
)

data class TurnServerStatus(
    val isConfigured: Boolean = false,
    val isValid: Boolean = false,
    val isDynamicMetered: Boolean = false,
    val serverCount: Int = 0,
    val supportedProtocols: List<String> = emptyList(),
    val summaryMessage: String = "",
    val lastFetchedEpochMs: Long = 0L
)

data class NetworkDiagnosticsSnapshot(
    val status: NetworkProbeStatus = NetworkProbeStatus.IDLE,
    val localLanAvailable: Boolean = false,
    val localIp: String = "0.0.0.0",
    val signalingConnected: Boolean = false,
    val signalingProviderLabel: String = "AUTO_HYBRID",
    val stunReachable: Boolean = false,
    val stunServersConfigured: Int = 0,
    val turnReachable: Boolean = false,
    val turnStatus: TurnServerStatus = TurnServerStatus(),
    val summaryMessage: String = "",
    val testedAtEpochMs: Long = 0L
)

@Serializable
data class QrConnectPayload(
    val uuid: String,
    val name: String,
    val ip: String,
    val port: Int,
    val fp: String,
    val pubKey: String = "",
    val codeVersion: Int = 1
)

@Serializable
data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val releaseDate: String = "",
    val releaseNotes: String = "",
    val changelogAr: String = "",
    val changelogEn: String = "",
    val changelogTr: String = "",
    val apkUrl: String,
    val minimumSupportedVersion: Int = 1,
    val sha256Checksum: String = ""
)

@Serializable
data class SignalingEnvelope(
    val type: SignalingType,
    val callId: String = "",
    val senderUuid: String,
    val senderName: String,
    val senderIp: String,
    val senderPort: Int,
    val senderFingerprint: String,
    val senderAvatarUri: String? = null,
    val targetUuid: String,
    val sdp: String? = null,
    val sdpType: String? = null,
    val iceCandidateSdp: String? = null,
    val iceSdpMid: String? = null,
    val iceSdpMLineIndex: Int? = null,
    val isVideoCall: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis(),
    val msgId: String = UUID.randomUUID().toString(),
    val senderPubKey: String = ""
)

@Serializable
enum class SignalingType {
    RING_WAKEUP,
    CALL_ACCEPT,
    CALL_REJECT,
    CALL_CANCEL,
    CALL_TIMEOUT,
    CALL_BUSY,
    CALL_END,
    SDP_OFFER,
    SDP_ANSWER,
    ICE_CANDIDATE
}
