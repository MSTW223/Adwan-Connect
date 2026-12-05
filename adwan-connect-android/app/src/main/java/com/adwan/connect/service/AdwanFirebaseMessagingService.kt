package com.adwan.connect.service

import android.content.Intent
import com.adwan.connect.data.local.SecurityKeyManager
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.IncomingCallInvitation
import com.adwan.connect.domain.repository.DiscoveryRepository
import com.adwan.connect.domain.repository.SignalingRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Handles high-priority FCM wake-up data payloads for incoming VoIP calls when the device
 * is locked, asleep (Doze), or the app process was terminated, plus FCM token refreshes.
 */
@AndroidEntryPoint
class AdwanFirebaseMessagingService : FirebaseMessagingService() {

    @Inject lateinit var keyManager: SecurityKeyManager
    @Inject lateinit var incomingCallCoordinator: IncomingCallCoordinator
    @Inject lateinit var telecomController: AdwanCallTelecomController
    @Inject lateinit var signalingRepository: SignalingRepository
    @Inject lateinit var discoveryRepository: DiscoveryRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        keyManager.setFcmToken(token)
        val selfUuid = keyManager.getOrCreateDeviceUuid()
        val displayName = keyManager.getDisplayName()
        scope.launch {
            signalingRepository.registerDevicePresence(
                selfUuid = selfUuid,
                displayName = displayName,
                localIp = discoveryRepository.localIpAddress.value,
                fcmToken = token
            )
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        if (data.isEmpty()) return

        when (data["type"]) {
            "RING_WAKEUP", "INCOMING_CALL" -> {
                val callId = data["callId"].orEmpty().ifBlank { "${data["senderUuid"]}_${System.currentTimeMillis()}" }
                val senderUuid = data["senderUuid"].orEmpty()
                if (senderUuid.isBlank()) return

                val peerName = data["senderName"].orEmpty().ifBlank { "Adwan Peer" }
                val peerIp = data["senderIp"].orEmpty()
                val peerPort = data["senderPort"]?.toIntOrNull() ?: LocalSignalingService.LOCAL_WS_PORT
                val peerFp = data["senderFingerprint"].orEmpty()
                val peerAvatar = data["senderAvatarUri"]
                val isVideo = data["isVideoCall"]?.toBooleanStrictOrNull() ?: true

                val invitation = IncomingCallInvitation(
                    callId = callId,
                    peerUuid = senderUuid,
                    peerName = peerName,
                    peerIp = peerIp,
                    peerPort = peerPort,
                    peerFingerprint = peerFp,
                    peerAvatarUri = peerAvatar,
                    isVideoCall = isVideo,
                    route = ConnectionRoute.INTERNET_RELAY
                )

                val accepted = incomingCallCoordinator.registerInvitation(
                    invitation = invitation,
                    timeoutSec = keyManager.getRingingTimeoutSec(),
                    hasActiveOngoingCall = IncomingCallSessionState.hasOngoingCall
                )
                if (!accepted) return

                // Re-attach Firebase RTDB SSE listener immediately if OS woke up process cold
                signalingRepository.startFirebaseSignaling(keyManager.getOrCreateDeviceUuid())
                telecomController.addIncomingCall(callId, peerName, isVideo)

                val showIntent = Intent(this, CallForegroundService::class.java).apply {
                    action = CallForegroundService.ACTION_SHOW_INCOMING
                    putExtra(CallForegroundService.EXTRA_CALL_ID, callId)
                    putExtra(CallForegroundService.EXTRA_PEER_NAME, peerName)
                    putExtra(CallForegroundService.EXTRA_PEER_UUID, senderUuid)
                    putExtra(CallForegroundService.EXTRA_PEER_IP, peerIp)
                    putExtra(CallForegroundService.EXTRA_PEER_PORT, peerPort)
                    putExtra(CallForegroundService.EXTRA_PEER_FP, peerFp)
                    putExtra(CallForegroundService.EXTRA_PEER_AVATAR, peerAvatar)
                    putExtra(CallForegroundService.EXTRA_IS_VIDEO, isVideo)
                }
                runCatching { startService(showIntent) }
            }

            "CALL_CANCEL", "CALL_END", "CALL_TIMEOUT" -> {
                val callId = data["callId"].orEmpty()
                val senderUuid = data["senderUuid"].orEmpty()
                val cancelled = incomingCallCoordinator.cancelFromRemote(callId, senderUuid)
                if (cancelled != null) {
                    telecomController.endCall(cancelled.callId)
                    startService(Intent(this, CallForegroundService::class.java).apply {
                        action = CallForegroundService.ACTION_STOP_INCOMING
                    })
                }
            }
        }
    }
}
