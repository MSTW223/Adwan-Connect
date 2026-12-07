package com.adwan.connect.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.adwan.connect.R
import com.adwan.connect.data.local.SecurityKeyManager
import com.adwan.connect.domain.model.CallDirection
import com.adwan.connect.domain.model.CallRecord
import com.adwan.connect.domain.model.SignalingEnvelope
import com.adwan.connect.domain.model.SignalingType
import com.adwan.connect.domain.repository.ContactRepository
import com.adwan.connect.domain.repository.DiscoveryRepository
import com.adwan.connect.domain.repository.SignalingRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class LocalSignalingService : Service() {

    companion object {
        private const val CHANNEL_ID = "adwan_lan_signaling_channel"
        private const val NOTIFICATION_ID = 1000
        const val LOCAL_WS_PORT = 8443
    }

    @Inject lateinit var discoveryRepository: DiscoveryRepository
    @Inject lateinit var signalingRepository: SignalingRepository
    @Inject lateinit var keyManager: SecurityKeyManager
    @Inject lateinit var contactRepository: ContactRepository
    @Inject lateinit var incomingCallCoordinator: IncomingCallCoordinator
    @Inject lateinit var telecomController: AdwanCallTelecomController

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        telecomController.ensurePhoneAccountRegistered()

        val uuid = keyManager.getOrCreateDeviceUuid()
        val name = keyManager.getDisplayName()
        val fp = keyManager.getIdentityFingerprint()
        val privKey = keyManager.getSignalingPrivateKeyBase64()

        signalingRepository.configureRelay(
            selfUuid = uuid,
            internetRelayEnabled = keyManager.isInternetRelayEnabled(),
            localCallingEnabled = keyManager.isLocalCallingEnabled(),
            signalingProvider = keyManager.getSignalingProvider(),
            customWssUrl = keyManager.getCustomWssUrl(),
            selfPrivateKeyB64 = privKey,
            peerPublicKeyProvider = { targetUuid ->
                contactRepository.getContactByUuid(targetUuid)?.signalingPublicKey
            }
        )
        signalingRepository.startLocalServer(LOCAL_WS_PORT)
        if (keyManager.isLocalCallingEnabled()) {
            discoveryRepository.startDiscovery(uuid, name, LOCAL_WS_PORT, fp)
        }

        scope.launch {
            signalingRepository.incomingSignals.collect { envelope ->
                if (envelope.senderPubKey.isNotBlank()) {
                    contactRepository.updatePeerPublicKey(envelope.senderUuid, envelope.senderPubKey)
                }

                when (envelope.type) {
                    SignalingType.RING_WAKEUP -> {
                        handleIncomingInvitation(envelope)
                    }

                    SignalingType.SDP_OFFER -> {
                        val key = envelope.callId.ifBlank { envelope.senderUuid }
                        incomingCallCoordinator.bufferEarlyOffer(key, envelope)
                        if (incomingCallCoordinator.activeInvitation.value == null &&
                            !IncomingCallSessionState.hasOngoingCall
                        ) {
                            handleIncomingInvitation(envelope)
                        }
                    }

                    SignalingType.CALL_CANCEL,
                    SignalingType.CALL_TIMEOUT,
                    SignalingType.CALL_END -> {
                        val cancelled = incomingCallCoordinator.cancelFromRemote(
                            callId = envelope.callId,
                            peerUuid = envelope.senderUuid
                        )
                        if (cancelled != null) {
                            telecomController.endCall(cancelled.callId)
                            stopIncomingNotification()
                            contactRepository.insertCallRecord(
                                CallRecord(
                                    peerUuid = cancelled.peerUuid,
                                    peerName = cancelled.peerName,
                                    direction = CallDirection.MISSED,
                                    isVideo = cancelled.isVideoCall,
                                    durationSec = 0L,
                                    timestampEpochMs = System.currentTimeMillis(),
                                    connectionRoute = cancelled.route.name
                                )
                            )
                        }
                    }

                    else -> Unit
                }
            }
        }
    }

    private suspend fun handleIncomingInvitation(envelope: SignalingEnvelope) {
        if (IncomingCallSessionState.hasOngoingCall) {
            signalingRepository.sendSignal(
                envelope.senderIp,
                envelope.senderPort,
                SignalingEnvelope(
                    type = SignalingType.CALL_BUSY,
                    callId = envelope.callId,
                    senderUuid = keyManager.getOrCreateDeviceUuid(),
                    senderName = keyManager.getDisplayName(),
                    senderIp = discoveryRepository.localIpAddress.value,
                    senderPort = LOCAL_WS_PORT,
                    senderFingerprint = keyManager.getIdentityFingerprint(),
                    targetUuid = envelope.senderUuid,
                    isVideoCall = envelope.isVideoCall,
                    senderPubKey = keyManager.getSignalingPublicKeyBase64()
                )
            )
            return
        }

        val route = signalingRepository.activeConnectionRoute.value
        val invitation = incomingCallCoordinator.buildInvitationFromEnvelope(envelope, route)
        val registered = incomingCallCoordinator.registerInvitation(
            invitation = invitation,
            timeoutSec = keyManager.getRingingTimeoutSec(),
            hasActiveOngoingCall = IncomingCallSessionState.hasOngoingCall
        )
        if (!registered) return

        telecomController.addIncomingCall(invitation.callId, invitation.peerName, invitation.isVideoCall)

        val showIntent = Intent(this@LocalSignalingService, CallForegroundService::class.java).apply {
            action = CallForegroundService.ACTION_SHOW_INCOMING
            putExtra(CallForegroundService.EXTRA_CALL_ID, invitation.callId)
            putExtra(CallForegroundService.EXTRA_PEER_NAME, invitation.peerName)
            putExtra(CallForegroundService.EXTRA_PEER_UUID, invitation.peerUuid)
            putExtra(CallForegroundService.EXTRA_PEER_IP, invitation.peerIp)
            putExtra(CallForegroundService.EXTRA_PEER_PORT, invitation.peerPort)
            putExtra(CallForegroundService.EXTRA_PEER_FP, invitation.peerFingerprint)
            putExtra(CallForegroundService.EXTRA_PEER_AVATAR, invitation.peerAvatarUri)
            putExtra(CallForegroundService.EXTRA_IS_VIDEO, invitation.isVideoCall)
        }
        runCatching { startService(showIntent) }
    }

    private fun stopIncomingNotification() {
        val stopIntent = Intent(this, CallForegroundService::class.java).apply {
            action = CallForegroundService.ACTION_STOP_INCOMING
        }
        runCatching { startService(stopIntent) }
    }

    private fun startForegroundNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_lan_service),
            NotificationManager.IMPORTANCE_MIN
        )
        nm.createNotificationChannel(channel)

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_lan_discovery_running))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        } else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    override fun onDestroy() {
        discoveryRepository.stopDiscovery()
        signalingRepository.stopLocalServer()
        scope.cancel()
        super.onDestroy()
    }
}

object IncomingCallSessionState {
    @Volatile
    var hasOngoingCall: Boolean = false
}
