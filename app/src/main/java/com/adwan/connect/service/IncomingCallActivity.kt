package com.adwan.connect.service

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.adwan.connect.MainActivity
import com.adwan.connect.R
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.ui.theme.AdwanConnectTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Dedicated lock-screen / full-screen incoming call Activity.
 * Never enters the active call screen automatically — stays on ringing UI
 * until the user taps Answer, taps Decline, caller cancels, or timeout expires.
 */
@AndroidEntryPoint
class IncomingCallActivity : AppCompatActivity() {

    @Inject lateinit var incomingCallCoordinator: IncomingCallCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val kg = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            kg.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        val fallbackCallId = intent.getStringExtra(CallForegroundService.EXTRA_CALL_ID) ?: ""
        val fallbackName = intent.getStringExtra(CallForegroundService.EXTRA_PEER_NAME) ?: "Adwan Peer"
        val fallbackUuid = intent.getStringExtra(CallForegroundService.EXTRA_PEER_UUID) ?: ""
        val fallbackIp = intent.getStringExtra(CallForegroundService.EXTRA_PEER_IP) ?: ""
        val fallbackPort = intent.getIntExtra(CallForegroundService.EXTRA_PEER_PORT, 8443)
        val fallbackFp = intent.getStringExtra(CallForegroundService.EXTRA_PEER_FP) ?: ""
        val fallbackAvatar = intent.getStringExtra(CallForegroundService.EXTRA_PEER_AVATAR)
        val fallbackVideo = intent.getBooleanExtra(CallForegroundService.EXTRA_IS_VIDEO, true)

        setContent {
            val liveInvitation by incomingCallCoordinator.activeInvitation.collectAsState()

            // Automatically close this Activity if invitation was cancelled, answered, declined, or timed out
            LaunchedEffect(liveInvitation) {
                if (liveInvitation == null) {
                    finish()
                }
            }

            val callId = liveInvitation?.callId ?: fallbackCallId
            val peerName = liveInvitation?.peerName ?: fallbackName
            val peerUuid = liveInvitation?.peerUuid ?: fallbackUuid
            val peerIp = liveInvitation?.peerIp ?: fallbackIp
            val peerPort = liveInvitation?.peerPort ?: fallbackPort
            val peerFp = liveInvitation?.peerFingerprint ?: fallbackFp
            val peerAvatar = liveInvitation?.peerAvatarUri ?: fallbackAvatar
            val isVideo = liveInvitation?.isVideoCall ?: fallbackVideo
            val route = liveInvitation?.route ?: ConnectionRoute.LAN_LOCAL

            AdwanConnectTheme(darkTheme = true) {
                IncomingCallView(
                    callerName = peerName,
                    callerId = peerUuid,
                    callerAvatarUri = peerAvatar,
                    isVideoCall = isVideo,
                    route = route,
                    onDecline = {
                        startService(Intent(this@IncomingCallActivity, CallForegroundService::class.java).apply {
                            action = CallForegroundService.ACTION_DECLINE_INCOMING
                            putExtra(CallForegroundService.EXTRA_CALL_ID, callId)
                            putExtra(CallForegroundService.EXTRA_PEER_UUID, peerUuid)
                            putExtra(CallForegroundService.EXTRA_PEER_NAME, peerName)
                            putExtra(CallForegroundService.EXTRA_PEER_IP, peerIp)
                            putExtra(CallForegroundService.EXTRA_PEER_PORT, peerPort)
                            putExtra(CallForegroundService.EXTRA_IS_VIDEO, isVideo)
                        })
                        finish()
                    },
                    onAnswer = {
                        val acceptIntent = Intent(this@IncomingCallActivity, MainActivity::class.java).apply {
                            action = MainActivity.ACTION_ACCEPT_CALL
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(MainActivity.EXTRA_ACCEPT_CALL_ID, callId)
                            putExtra(MainActivity.EXTRA_ACCEPT_UUID, peerUuid)
                            putExtra(MainActivity.EXTRA_ACCEPT_NAME, peerName)
                            putExtra(MainActivity.EXTRA_ACCEPT_IP, peerIp)
                            putExtra(MainActivity.EXTRA_ACCEPT_PORT, peerPort)
                            putExtra(MainActivity.EXTRA_ACCEPT_FP, peerFp)
                            putExtra(MainActivity.EXTRA_ACCEPT_AVATAR, peerAvatar)
                            putExtra(MainActivity.EXTRA_ACCEPT_VIDEO, isVideo)
                        }
                        startActivity(acceptIntent)
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
fun IncomingCallView(
    callerName: String,
    callerId: String,
    callerAvatarUri: String?,
    isVideoCall: Boolean,
    route: ConnectionRoute,
    onDecline: () -> Unit,
    onAnswer: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF080E1E)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Spacer(modifier = Modifier.height(24.dp))

                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1C2541))
                        .border(2.5.dp, Color(0xFF00B4D8), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (!callerAvatarUri.isNullOrBlank()) {
                        AsyncImage(
                            model = callerAvatarUri,
                            contentDescription = callerName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = callerName,
                            tint = Color(0xFF00B4D8),
                            modifier = Modifier.size(64.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = callerName,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "ID: ${callerId.take(12).ifBlank { "Adwan Peer" }}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = Color(0xFF94A3B8)
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1C2541))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isVideoCall) Icons.Rounded.Videocam else Icons.Rounded.Call,
                        contentDescription = null,
                        tint = Color(0xFF06D6A0),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(
                            if (isVideoCall) R.string.incoming_video_call_status else R.string.incoming_audio_call_status
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF06D6A0),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                val routeRes = when (route) {
                    ConnectionRoute.LAN_LOCAL -> R.string.route_lan_label
                    ConnectionRoute.INTERNET_RELAY -> R.string.route_internet_label
                    ConnectionRoute.OFFLINE -> R.string.route_offline_label
                }
                Text(
                    text = stringResource(routeRes),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF93C5FD)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FloatingActionButton(
                        onClick = onDecline,
                        shape = CircleShape,
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = stringResource(R.string.decline),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.decline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFFCA5A5)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FloatingActionButton(
                        onClick = onAnswer,
                        shape = CircleShape,
                        containerColor = Color(0xFF06D6A0),
                        contentColor = Color(0xFF080E1E),
                        modifier = Modifier.size(72.dp)
                    ) {
                        Icon(
                            imageVector = if (isVideoCall) Icons.Rounded.Videocam else Icons.Rounded.Call,
                            contentDescription = stringResource(R.string.accept),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.accept),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF6EE7B7)
                    )
                }
            }
        }
    }
}
