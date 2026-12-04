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
import com.adwan.connect.domain.model.SignalingType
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        val uuid = keyManager.getOrCreateDeviceUuid()
        val name = keyManager.getDisplayName()
        val fp = keyManager.getIdentityFingerprint()

        signalingRepository.startLocalServer(LOCAL_WS_PORT)
        signalingRepository.startFirebaseSignaling(uuid)
        discoveryRepository.startDiscovery(uuid, name, LOCAL_WS_PORT, fp)

        scope.launch {
            signalingRepository.incomingSignals.collect { envelope ->
                if (envelope.type == SignalingType.RING_WAKEUP) {
                    val intent = Intent(this@LocalSignalingService, CallForegroundService::class.java).apply {
                        action = CallForegroundService.ACTION_SHOW_INCOMING
                        putExtra(CallForegroundService.EXTRA_PEER_NAME, envelope.senderName)
                        putExtra(CallForegroundService.EXTRA_PEER_UUID, envelope.senderUuid)
                        putExtra(CallForegroundService.EXTRA_PEER_IP, envelope.senderIp)
                        putExtra(CallForegroundService.EXTRA_PEER_PORT, envelope.senderPort)
                        putExtra(CallForegroundService.EXTRA_IS_VIDEO, envelope.isVideoCall)
                    }
                    startService(intent)
                }
            }
        }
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
