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
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PresentToAll
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import com.adwan.connect.domain.model.CallQualityStats
import com.adwan.connect.domain.model.ChatMessage
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.FileTransferProgress
import com.adwan.connect.domain.model.ThermalGuardLevel
import com.adwan.connect.ui.viewmodel.ActiveCallSession
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun VideoCallScreen(
    session: ActiveCallSession,
    eglBase: EglBase,
    remoteVideoTrack: VideoTrack?,
    localVideoTrack: VideoTrack?,
    stats: CallQualityStats,
    isScreenSharing: Boolean,
    chatMessages: List<ChatMessage>,
    fileTransfers: Map<String, FileTransferProgress>,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onEndCall: () -> Unit,
    onSendText: (String) -> Unit,
    onAttachFile: () -> Unit
) {
    var showSideChat by remember { mutableStateOf(false) }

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
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = session.peerName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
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
                Text(
                    text = session.peerName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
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
                val routeTextRes = when (stats.connectionRoute) {
                    ConnectionRoute.LAN_LOCAL -> R.string.route_lan_label
                    ConnectionRoute.INTERNET_RELAY -> R.string.route_internet_label
                    ConnectionRoute.OFFLINE -> R.string.route_offline_label
                }
                Text(
                    text = stringResource(routeTextRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF93C5FD)
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${stats.resolutionLabel} · ${stats.currentFps}fps · ${stats.currentBitrateKbps} kbps",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = Color(0xFF00B4D8)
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
                    .padding(top = 112.dp, end = 16.dp)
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

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 28.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xCC0B132B))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CallControlButton(
                active = !session.isMuted,
                icon = if (session.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                contentDesc = stringResource(if (session.isMuted) R.string.unmute_mic else R.string.mute_mic),
                onClick = onToggleMute
            )
            CallControlButton(
                active = session.isCameraEnabled,
                icon = if (session.isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                contentDesc = stringResource(if (session.isCameraEnabled) R.string.disable_camera else R.string.enable_camera),
                onClick = onToggleCamera
            )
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
