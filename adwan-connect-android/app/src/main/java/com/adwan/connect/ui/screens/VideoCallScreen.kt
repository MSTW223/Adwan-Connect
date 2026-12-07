package com.adwan.connect.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PresentToAll
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.adwan.connect.R
import com.adwan.connect.domain.model.AudioOutputRoute
import com.adwan.connect.domain.model.CallLifecycleState
import com.adwan.connect.domain.model.CallQualityStats
import com.adwan.connect.domain.model.ChatMessage
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.FileTransferProgress
import com.adwan.connect.domain.model.ThermalGuardLevel
import com.adwan.connect.ui.viewmodel.ActiveCallSession
import kotlinx.coroutines.delay
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.util.Locale

@Composable
fun VideoCallScreen(
    session: ActiveCallSession,
    eglBase: EglBase,
    remoteVideoTrack: VideoTrack?,
    localVideoTrack: VideoTrack?,
    stats: CallQualityStats,
    audioOutputRoute: AudioOutputRoute,
    isScreenSharing: Boolean,
    chatMessages: List<ChatMessage>,
    fileTransfers: Map<String, FileTransferProgress>,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onToggleSpeakerphone: () -> Unit,
    onCycleAudioRoute: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onEndCall: () -> Unit,
    onSendText: (String) -> Unit,
    onAttachFile: () -> Unit
) {
    var showSideChat by remember { mutableStateOf(false) }
    var elapsedSec by remember(session.connectedAtMs) { mutableLongStateOf(0L) }

    LaunchedEffect(session.connectedAtMs, session.lifecycleState) {
        val connectedMs = session.connectedAtMs
        if (session.lifecycleState == CallLifecycleState.CONNECTED && connectedMs != null) {
            while (true) {
                elapsedSec = ((System.currentTimeMillis() - connectedMs) / 1000L).coerceAtLeast(0L)
                delay(1_000L)
            }
        } else {
            elapsedSec = 0L
        }
    }

    val statusLabel = when {
        stats.connectionState == com.adwan.connect.domain.model.CallConnectionState.RECONNECTING ->
            stringResource(R.string.call_status_reconnecting)
        stats.connectionState == com.adwan.connect.domain.model.CallConnectionState.CONNECTION_FAILED ->
            stringResource(R.string.call_status_failed)
        session.lifecycleState == CallLifecycleState.OUTGOING_RINGING ||
            session.lifecycleState == CallLifecycleState.INCOMING_RINGING ->
            stringResource(R.string.call_status_ringing)
        session.lifecycleState == CallLifecycleState.CONNECTING ->
            stringResource(R.string.call_status_connecting)
        session.lifecycleState == CallLifecycleState.CONNECTED -> {
            val mins = elapsedSec / 60L
            val secs = elapsedSec % 60L
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
        else -> ""
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050814))
    ) {
        if (remoteVideoTrack != null) {
            WebRtcVideoSurface(
                track = remoteVideoTrack,
                eglBase = eglBase,
                mirror = false,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1C2541))
                        .border(2.dp, Color(0xFF00B4D8), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = session.peerName,
                        tint = Color(0xFF00B4D8),
                        modifier = Modifier.size(56.dp)
                    )
                }
                Spacer(modifier = Modifier.size(14.dp))
                Text(
                    text = session.peerName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                    color = Color(0xFF06D6A0)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x990B132B))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = session.peerName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = Color(0xFF00B4D8)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = Color(0xFF06D6A0),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.dtls_encrypted_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF06D6A0)
                    )
                }
                val routeTextRes = when {
                    stats.isTurnRelayed -> R.string.route_turn_relay_label
                    stats.connectionRoute == ConnectionRoute.LAN_LOCAL -> R.string.route_lan_label
                    stats.connectionRoute == ConnectionRoute.INTERNET_RELAY -> R.string.route_internet_label
                    else -> R.string.route_offline_label
                }
                Text(
                    text = stringResource(routeTextRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (stats.isTurnRelayed) Color(0xFFFBBF24) else Color(0xFF93C5FD)
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${stats.resolutionLabel} · ${stats.currentFps}fps · ${stats.currentBitrateKbps} kbps",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = Color(0xFF00B4D8)
                )
                val audioLabelRes = when (audioOutputRoute) {
                    AudioOutputRoute.EARPIECE -> R.string.audio_route_earpiece
                    AudioOutputRoute.SPEAKER -> R.string.audio_route_speaker
                    AudioOutputRoute.BLUETOOTH -> R.string.audio_route_bluetooth
                    AudioOutputRoute.WIRED_HEADSET -> R.string.audio_route_wired
                }
                Text(
                    text = stringResource(audioLabelRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFE2E8F0)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val thermalColor = when (stats.thermalLevel) {
                        ThermalGuardLevel.NOMINAL -> Color(0xFF94A3B8)
                        ThermalGuardLevel.MODERATE_THROTTLE -> Color(0xFFF59E0B)
                        ThermalGuardLevel.SEVERE_THROTTLE -> Color(0xFFEF4444)
                    }
                    Icon(
                        imageVector = Icons.Rounded.Thermostat,
                        contentDescription = null,
                        tint = thermalColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (stats.thermalLevel == ThermalGuardLevel.NOMINAL) {
                            stringResource(R.string.thermal_nominal)
                        } else {
                            stringResource(R.string.thermal_throttled)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = thermalColor
                    )
                }
            }
        }

        if (localVideoTrack != null && session.isCameraEnabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 122.dp, end = 16.dp)
                    .size(width = 112.dp, height = 160.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.5.dp, Color(0xFF00B4D8), RoundedCornerShape(14.dp))
            ) {
                WebRtcVideoSurface(
                    track = localVideoTrack,
                    eglBase = eglBase,
                    mirror = !isScreenSharing,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        AnimatedVisibility(
            visible = showSideChat,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(0.68f)
                .fillMaxWidth(0.85f)
                .padding(end = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 6.dp
            ) {
                ChatPanelContent(
                    peerName = session.peerName,
                    messages = chatMessages,
                    fileTransfers = fileTransfers,
                    onSendText = onSendText,
                    onAttachFile = onAttachFile,
                    onClose = { showSideChat = false }
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xCC0B132B))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallControlButton(
                    active = audioOutputRoute == AudioOutputRoute.SPEAKER,
                    icon = if (audioOutputRoute == AudioOutputRoute.SPEAKER) Icons.Rounded.VolumeUp else Icons.Rounded.Hearing,
                    contentDesc = stringResource(R.string.speakerphone_toggle),
                    onClick = onToggleSpeakerphone
                )
                CallControlButton(
                    active = audioOutputRoute == AudioOutputRoute.BLUETOOTH || audioOutputRoute == AudioOutputRoute.WIRED_HEADSET,
                    icon = when (audioOutputRoute) {
                        AudioOutputRoute.BLUETOOTH -> Icons.Rounded.BluetoothAudio
                        AudioOutputRoute.WIRED_HEADSET -> Icons.Rounded.Headset
                        else -> Icons.Rounded.BluetoothAudio
                    },
                    contentDesc = stringResource(R.string.audio_route_toggle),
                    onClick = onCycleAudioRoute
                )
                if (session.isVideoCall) {
                    CallControlButton(
                        active = true,
                        icon = Icons.Rounded.Cameraswitch,
                        contentDesc = stringResource(R.string.switch_camera),
                        onClick = onFlipCamera
                    )
                    CallControlButton(
                        active = isScreenSharing,
                        icon = if (isScreenSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.PresentToAll,
                        contentDesc = stringResource(if (isScreenSharing) R.string.stop_screen_share else R.string.share_screen),
                        onClick = onToggleScreenShare
                    )
                }
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xCC0B132B))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CallControlButton(
                    active = !session.isMuted,
                    icon = if (session.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDesc = stringResource(if (session.isMuted) R.string.unmute_mic else R.string.mute_mic),
                    onClick = onToggleMute
                )
                if (session.isVideoCall) {
                    CallControlButton(
                        active = session.isCameraEnabled,
                        icon = if (session.isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        contentDesc = stringResource(if (session.isCameraEnabled) R.string.disable_camera else R.string.enable_camera),
                        onClick = onToggleCamera
                    )
                }
                CallControlButton(
                    active = showSideChat,
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    contentDesc = stringResource(R.string.in_call_chat),
                    onClick = { showSideChat = !showSideChat }
                )
                Spacer(modifier = Modifier.width(4.dp))
                FloatingActionButton(
                    onClick = onEndCall,
                    shape = CircleShape,
                    containerColor = Color(0xFFDC2626),
                    contentColor = Color.White,
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = stringResource(R.string.end_call))
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(
    active: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(if (active) Color(0x3300B4D8) else Color(0x33EF4444))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = Color.White
        )
    }
}

@Composable
private fun WebRtcVideoSurface(
    track: VideoTrack,
    eglBase: EglBase,
    mirror: Boolean,
    modifier: Modifier = Modifier
) {
    var rendererRef by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    DisposableEffect(track) {
        onDispose {
            rendererRef?.let { renderer ->
                runCatching { track.removeSink(renderer) }
                runCatching { renderer.release() }
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceViewRenderer(context).apply {
                init(eglBase.eglBaseContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                setMirror(mirror)
                track.addSink(this)
                rendererRef = this
            }
        },
        update = { view ->
            view.setMirror(mirror)
        }
    )
}
