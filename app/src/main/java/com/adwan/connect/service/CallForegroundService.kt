package com.adwan.connect.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.ServiceCompat
import com.adwan.connect.MainActivity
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
class CallForegroundService : Service() {

    companion object {
        const val CHANNEL_ACTIVE_CALL = "adwan_active_call_channel"
        const val CHANNEL_INCOMING_CALL = "adwan_incoming_call_channel_v2"
        const val NOTIFICATION_ID_ACTIVE = 1001
        const val NOTIFICATION_ID_INCOMING = 1002

        const val ACTION_START_CALL = "com.adwan.connect.ACTION_START_CALL"
        const val ACTION_ENABLE_SCREEN_SHARE = "com.adwan.connect.ACTION_ENABLE_SCREEN_SHARE"
        const val ACTION_SHOW_INCOMING = "com.adwan.connect.ACTION_SHOW_INCOMING"
        const val ACTION_DECLINE_INCOMING = "com.adwan.connect.ACTION_DECLINE_INCOMING"
        const val ACTION_STOP_INCOMING = "com.adwan.connect.ACTION_STOP_INCOMING"
        const val ACTION_HANGUP_FROM_NOTIFICATION = "com.adwan.connect.ACTION_HANGUP_FROM_NOTIFICATION"
        const val ACTION_STOP = "com.adwan.connect.ACTION_STOP"

        const val EXTRA_CALL_ID = "extra_call_id"
        const val EXTRA_PEER_NAME = "extra_peer_name"
        const val EXTRA_PEER_UUID = "extra_peer_uuid"
        const val EXTRA_PEER_IP = "extra_peer_ip"
        const val EXTRA_PEER_PORT = "extra_peer_port"
        const val EXTRA_PEER_FP = "extra_peer_fp"
        const val EXTRA_PEER_AVATAR = "extra_peer_avatar"
        const val EXTRA_IS_VIDEO = "extra_is_video"

        fun createChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val activeChannel = NotificationChannel(
                CHANNEL_ACTIVE_CALL,
                context.getString(R.string.notification_channel_active_call),
                NotificationManager.IMPORTANCE_LOW
            )
            val incomingChannel = NotificationChannel(
                CHANNEL_INCOMING_CALL,
                context.getString(R.string.notification_channel_incoming_call),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 600L, 400L, 600L)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                val ringUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                setSound(ringUri, attrs)
            }
            nm.createNotificationChannel(activeChannel)
            nm.createNotificationChannel(incomingChannel)
        }
    }

    @Inject lateinit var incomingCallCoordinator: IncomingCallCoordinator
    @Inject lateinit var signalingRepository: SignalingRepository
    @Inject lateinit var contactRepository: ContactRepository
    @Inject lateinit var discoveryRepository: DiscoveryRepository
    @Inject lateinit var keyManager: SecurityKeyManager
    @Inject lateinit var telecomController: AdwanCallTelecomController

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannels(this)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        when (intent?.action) {
            ACTION_START_CALL -> {
                incomingCallCoordinator.stopRingingOnly()
                nm.cancel(NOTIFICATION_ID_INCOMING)
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME) ?: "Adwan Peer"
                val callId = intent.getStringExtra(EXTRA_CALL_ID) ?: ""
                val notification = buildActiveCallNotification(peerName, callId, false)
                val types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                } else 0
                ServiceCompat.startForeground(this, NOTIFICATION_ID_ACTIVE, notification, types)
                acquirePartialWakeLock()
            }

            ACTION_ENABLE_SCREEN_SHARE -> {
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME) ?: "Adwan Peer"
                val callId = intent.getStringExtra(EXTRA_CALL_ID) ?: ""
                val notification = buildActiveCallNotification(peerName, callId, true)
                val types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                } else 0
                ServiceCompat.startForeground(this, NOTIFICATION_ID_ACTIVE, notification, types)
            }

            ACTION_SHOW_INCOMING -> {
                val callId = intent.getStringExtra(EXTRA_CALL_ID) ?: ""
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME) ?: "Adwan Peer"
                val peerUuid = intent.getStringExtra(EXTRA_PEER_UUID) ?: ""
                val peerIp = intent.getStringExtra(EXTRA_PEER_IP) ?: ""
                val peerPort = intent.getIntExtra(EXTRA_PEER_PORT, 8443)
                val peerFp = intent.getStringExtra(EXTRA_PEER_FP) ?: ""
                val peerAvatar = intent.getStringExtra(EXTRA_PEER_AVATAR)
                val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, true)

                acquirePartialWakeLock()
                val notification = buildIncomingCallStyleNotification(
                    callId = callId,
                    peerName = peerName,
                    peerUuid = peerUuid,
                    peerIp = peerIp,
                    peerPort = peerPort,
                    peerFp = peerFp,
                    peerAvatar = peerAvatar,
                    isVideo = isVideo
                )
                val types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                } else 0
                runCatching {
                    ServiceCompat.startForeground(this, NOTIFICATION_ID_INCOMING, notification, types)
                }.onFailure {
                    nm.notify(NOTIFICATION_ID_INCOMING, notification)
                }
            }

            ACTION_DECLINE_INCOMING -> {
                val inv = incomingCallCoordinator.requestDecline(reasonTimeout = false)
                val callId = inv?.callId ?: intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
                val peerUuid = inv?.peerUuid ?: intent.getStringExtra(EXTRA_PEER_UUID).orEmpty()
                val peerName = inv?.peerName ?: intent.getStringExtra(EXTRA_PEER_NAME).orEmpty().ifBlank { "Adwan Peer" }
                val peerIp = inv?.peerIp ?: intent.getStringExtra(EXTRA_PEER_IP).orEmpty()
                val peerPort = inv?.peerPort ?: intent.getIntExtra(EXTRA_PEER_PORT, 8443)
                val isVideo = inv?.isVideoCall ?: intent.getBooleanExtra(EXTRA_IS_VIDEO, true)

                nm.cancel(NOTIFICATION_ID_INCOMING)
                telecomController.endCall(callId, rejected = true)

                if (peerUuid.isNotBlank()) {
                    serviceScope.launch {
                        signalingRepository.sendSignal(
                            peerIp,
                            peerPort,
                            SignalingEnvelope(
                                type = SignalingType.CALL_REJECT,
                                callId = callId,
                                senderUuid = keyManager.getOrCreateDeviceUuid(),
                                senderName = keyManager.getDisplayName(),
                                senderIp = discoveryRepository.localIpAddress.value,
                                senderPort = LocalSignalingService.LOCAL_WS_PORT,
                                senderFingerprint = keyManager.getIdentityFingerprint(),
                                targetUuid = peerUuid,
                                isVideoCall = isVideo
                            )
                        )
                        contactRepository.insertCallRecord(
                            CallRecord(
                                peerUuid = peerUuid,
                                peerName = peerName,
                                direction = CallDirection.MISSED,
                                isVideo = isVideo,
                                durationSec = 0L,
                                timestampEpochMs = System.currentTimeMillis()
                            )
                        )
                    }
                }
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            ACTION_STOP_INCOMING -> {
                incomingCallCoordinator.stopRingingOnly()
                nm.cancel(NOTIFICATION_ID_INCOMING)
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            ACTION_STOP -> {
                incomingCallCoordinator.stopRingingOnly()
                releaseWakeLock()
                nm.cancel(NOTIFICATION_ID_INCOMING)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun buildActiveCallNotification(
        peerName: String,
        callId: String,
        isScreenSharing: Boolean
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val hangUpIntent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_HANGUP_CALL
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_CALL_ID, callId)
        }
        val hangUpPi = PendingIntent.getActivity(
            this, 101, hangUpIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val callerPerson = Person.Builder()
            .setName(peerName)
            .setImportant(true)
            .build()

        val contentText = if (isScreenSharing) {
            getString(R.string.notification_screen_sharing_active, peerName)
        } else {
            getString(R.string.notification_call_active, peerName)
        }

        return NotificationCompat.Builder(this, CHANNEL_ACTIVE_CALL)
            .setSmallIcon(android.R.drawable.stat_sys_phone_call)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(contentText)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setStyle(NotificationCompat.CallStyle.forOngoingCall(callerPerson, hangUpPi))
            .setContentIntent(pi)
            .build()
    }

    private fun buildIncomingCallStyleNotification(
        callId: String,
        peerName: String,
        peerUuid: String,
        peerIp: String,
        peerPort: Int,
        peerFp: String,
        peerAvatar: String?,
        isVideo: Boolean
    ): Notification {
        val fullScreenIntent = Intent(this, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_PEER_NAME, peerName)
            putExtra(EXTRA_PEER_UUID, peerUuid)
            putExtra(EXTRA_PEER_IP, peerIp)
            putExtra(EXTRA_PEER_PORT, peerPort)
            putExtra(EXTRA_PEER_FP, peerFp)
            putExtra(EXTRA_PEER_AVATAR, peerAvatar)
            putExtra(EXTRA_IS_VIDEO, isVideo)
        }
        val fullScreenPi = PendingIntent.getActivity(
            this, 200, fullScreenIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val answerIntent = Intent(this, MainActivity::class.java).apply {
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
        val answerPi = PendingIntent.getActivity(
            this, 201, answerIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineIntent = Intent(this, CallForegroundService::class.java).apply {
            action = ACTION_DECLINE_INCOMING
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_PEER_UUID, peerUuid)
            putExtra(EXTRA_PEER_NAME, peerName)
            putExtra(EXTRA_PEER_IP, peerIp)
            putExtra(EXTRA_PEER_PORT, peerPort)
            putExtra(EXTRA_IS_VIDEO, isVideo)
        }
        val declinePi = PendingIntent.getService(
            this, 202, declineIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callerPerson = Person.Builder()
            .setName(peerName)
            .setKey(peerUuid)
            .setImportant(true)
            .build()

        val subtitleRes = if (isVideo) R.string.incoming_video_call_status else R.string.incoming_audio_call_status

        return NotificationCompat.Builder(this, CHANNEL_INCOMING_CALL)
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle(peerName)
            .setContentText(getString(subtitleRes))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .addPerson(callerPerson)
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(callerPerson, declinePi, answerPi))
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .build()
    }

    private fun acquirePartialWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AdwanConnect::CallWakeLock").apply {
            acquire(30 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    override fun onDestroy() {
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }
}
