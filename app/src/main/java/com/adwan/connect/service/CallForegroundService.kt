package com.adwan.connect.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.adwan.connect.MainActivity
import com.adwan.connect.R

class CallForegroundService : Service() {

    companion object {
        const val CHANNEL_ACTIVE_CALL = "adwan_active_call_channel"
        const val CHANNEL_INCOMING_CALL = "adwan_incoming_call_channel"
        const val NOTIFICATION_ID_ACTIVE = 1001
        const val NOTIFICATION_ID_INCOMING = 1002

        const val ACTION_START_CALL = "com.adwan.connect.ACTION_START_CALL"
        const val ACTION_ENABLE_SCREEN_SHARE = "com.adwan.connect.ACTION_ENABLE_SCREEN_SHARE"
        const val ACTION_SHOW_INCOMING = "com.adwan.connect.ACTION_SHOW_INCOMING"
        const val ACTION_STOP = "com.adwan.connect.ACTION_STOP"

        const val EXTRA_PEER_NAME = "extra_peer_name"
        const val EXTRA_PEER_UUID = "extra_peer_uuid"
        const val EXTRA_PEER_IP = "extra_peer_ip"
        const val EXTRA_PEER_PORT = "extra_peer_port"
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
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(activeChannel)
            nm.createNotificationChannel(incomingChannel)
        }
    }

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannels(this)
        when (intent?.action) {
            ACTION_START_CALL -> {
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME) ?: "Adwan Peer"
                val notification = buildActiveCallNotification(peerName, false)
                val types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                } else 0
                ServiceCompat.startForeground(this, NOTIFICATION_ID_ACTIVE, notification, types)
                acquireProximityOrPartialWakeLock()
            }

            ACTION_ENABLE_SCREEN_SHARE -> {
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME) ?: "Adwan Peer"
                val notification = buildActiveCallNotification(peerName, true)
                val types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                } else 0
                ServiceCompat.startForeground(this, NOTIFICATION_ID_ACTIVE, notification, types)
            }

            ACTION_SHOW_INCOMING -> {
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME) ?: "Adwan Peer"
                val peerUuid = intent.getStringExtra(EXTRA_PEER_UUID) ?: ""
                val peerIp = intent.getStringExtra(EXTRA_PEER_IP) ?: ""
                val peerPort = intent.getIntExtra(EXTRA_PEER_PORT, 8443)
                val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, true)
                acquireProximityOrPartialWakeLock()
                val notification = buildIncomingFullScreenNotification(peerName, peerUuid, peerIp, peerPort, isVideo)
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFICATION_ID_INCOMING, notification)
            }

            ACTION_STOP -> {
                releaseWakeLock()
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIFICATION_ID_INCOMING)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun buildActiveCallNotification(peerName: String, isScreenSharing: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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
            .setContentIntent(pi)
            .build()
    }

    private fun buildIncomingFullScreenNotification(
        peerName: String,
        peerUuid: String,
        peerIp: String,
        peerPort: Int,
        isVideo: Boolean
    ): Notification {
        val fullScreenIntent = Intent(this, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_PEER_NAME, peerName)
            putExtra(EXTRA_PEER_UUID, peerUuid)
            putExtra(EXTRA_PEER_IP, peerIp)
            putExtra(EXTRA_PEER_PORT, peerPort)
            putExtra(EXTRA_IS_VIDEO, isVideo)
        }
        val fullScreenPi = PendingIntent.getActivity(
            this, 200, fullScreenIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_INCOMING_CALL)
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle(peerName)
            .setContentText(getString(R.string.incoming_call_subtitle))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setFullScreenIntent(fullScreenPi, true)
            .setAutoCancel(true)
            .build()
    }

    private fun acquireProximityOrPartialWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AdwanConnect::CallWakeLock").apply {
            acquire(60 * 60 * 1000L)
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
        super.onDestroy()
    }
}
