package com.adwan.connect.service

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.adwan.connect.MainActivity
import com.adwan.connect.R
import com.adwan.connect.ui.theme.AdwanConnectTheme

class IncomingCallActivity : AppCompatActivity() {

    private var ringtone: Ringtone? = null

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

        val peerName = intent.getStringExtra(CallForegroundService.EXTRA_PEER_NAME) ?: "Adwan Peer"
        val peerUuid = intent.getStringExtra(CallForegroundService.EXTRA_PEER_UUID) ?: ""
        val peerIp = intent.getStringExtra(CallForegroundService.EXTRA_PEER_IP) ?: ""
        val peerPort = intent.getIntExtra(CallForegroundService.EXTRA_PEER_PORT, 8443)
        val isVideo = intent.getBooleanExtra(CallForegroundService.EXTRA_IS_VIDEO, true)

        startRingtone()

        setContent {
            AdwanConnectTheme(darkTheme = true) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0B132B)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(modifier = Modifier.height(48.dp))
                            Icon(
                                imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                contentDescription = null,
                                tint = Color(0xFF00B4D8),
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Text(
                                text = peerName,
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "$peerIp · ${stringResource(R.string.incoming_call_subtitle)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF94A3B8)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 40.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            FloatingActionButton(
                                onClick = {
                                    stopRingtone()
                                    startService(Intent(this@IncomingCallActivity, CallForegroundService::class.java).apply {
                                        action = CallForegroundService.ACTION_STOP
                                    })
                                    finish()
                                },
                                shape = CircleShape,
                                containerColor = Color(0xFFDC2626),
                                contentColor = Color.White,
                                modifier = Modifier.size(72.dp)
                            ) {
                                Icon(Icons.Rounded.CallEnd, contentDescription = stringResource(R.string.decline), modifier = Modifier.size(32.dp))
                            }

                            FloatingActionButton(
                                onClick = {
                                    stopRingtone()
                                    val acceptIntent = Intent(this@IncomingCallActivity, MainActivity::class.java).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                        putExtra("ACCEPT_CALL_UUID", peerUuid)
                                        putExtra("ACCEPT_CALL_NAME", peerName)
                                        putExtra("ACCEPT_CALL_IP", peerIp)
                                        putExtra("ACCEPT_CALL_PORT", peerPort)
                                        putExtra("ACCEPT_CALL_VIDEO", isVideo)
                                    }
                                    startActivity(acceptIntent)
                                    finish()
                                },
                                shape = CircleShape,
                                containerColor = Color(0xFF06D6A0),
                                contentColor = Color(0xFF080E1E),
                                modifier = Modifier.size(72.dp)
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = stringResource(R.string.accept), modifier = Modifier.size(32.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun startRingtone() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ringtone = RingtoneManager.getRingtone(applicationContext, uri)?.apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                play()
            }
        }
    }

    private fun stopRingtone() {
        runCatching { ringtone?.stop() }
        ringtone = null
    }

    override fun onDestroy() {
        stopRingtone()
        super.onDestroy()
    }
}
