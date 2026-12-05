package com.adwan.connect.service

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.IncomingCallInvitation
import com.adwan.connect.domain.model.SignalingEnvelope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

sealed interface IncomingCallEvent {
    data class AnswerRequested(val invitation: IncomingCallInvitation) : IncomingCallEvent
    data class DeclineRequested(val invitation: IncomingCallInvitation, val reasonTimeout: Boolean = false) : IncomingCallEvent
    data class CancelledRemotely(val callId: String, val peerUuid: String) : IncomingCallEvent
}

/**
 * Single source of truth for incoming call invitations across LocalSignalingService,
 * AdwanFirebaseMessagingService, CallForegroundService, AdwanConnectionService,
 * IncomingCallActivity, and MainViewModel. Prevents duplicate screens and orphan ringing.
 */
@Singleton
class IncomingCallCoordinator @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _activeInvitation = MutableStateFlow<IncomingCallInvitation?>(null)
    val activeInvitation: StateFlow<IncomingCallInvitation?> = _activeInvitation.asStateFlow()

    private val _events = MutableSharedFlow<IncomingCallEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<IncomingCallEvent> = _events.asSharedFlow()

    private val handledCallIds = object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean = size > 64
    }

    private val bufferedEarlyOffers = mutableMapOf<String, SignalingEnvelope>()
    private var timeoutJob: Job? = null
    private var ringtone: Ringtone? = null
    private var isForegroundUiActive: Boolean = false

    @Synchronized
    fun setForegroundUiActive(active: Boolean) {
        isForegroundUiActive = active
    }

    fun isAppInForeground(): Boolean = isForegroundUiActive

    /**
     * Registers an incoming call invitation only once per callId.
     * Returns true if this is a brand-new invitation that should notify/ring.
     */
    @Synchronized
    fun registerInvitation(
        invitation: IncomingCallInvitation,
        timeoutSec: Int,
        hasActiveOngoingCall: Boolean
    ): Boolean {
        val current = _activeInvitation.value
        if (hasActiveOngoingCall) {
            return false
        }
        if (current != null && (current.callId == invitation.callId || current.peerUuid == invitation.peerUuid)) {
            return false
        }
        if (invitation.callId.isNotBlank() && handledCallIds.containsKey(invitation.callId)) {
            return false
        }
        if (invitation.callId.isNotBlank()) {
            handledCallIds[invitation.callId] = true
        }
        _activeInvitation.value = invitation
        startRingingToneAndVibration()
        scheduleRingingTimeout(invitation, timeoutSec)
        return true
    }

    @Synchronized
    fun bufferEarlyOffer(key: String, envelope: SignalingEnvelope) {
        bufferedEarlyOffers[key] = envelope
    }

    @Synchronized
    fun consumeEarlyOffer(callId: String, peerUuid: String): SignalingEnvelope? {
        return bufferedEarlyOffers.remove(callId) ?: bufferedEarlyOffers.remove(peerUuid)
    }

    @Synchronized
    fun requestAnswer(): IncomingCallInvitation? {
        val current = _activeInvitation.value ?: return null
        clearRingingStateOnly()
        _activeInvitation.value = null
        _events.tryEmit(IncomingCallEvent.AnswerRequested(current))
        return current
    }

    @Synchronized
    fun requestDecline(reasonTimeout: Boolean = false): IncomingCallInvitation? {
        val current = _activeInvitation.value ?: return null
        bufferedEarlyOffers.remove(current.callId)
        bufferedEarlyOffers.remove(current.peerUuid)
        clearRingingStateOnly()
        _activeInvitation.value = null
        _events.tryEmit(IncomingCallEvent.DeclineRequested(current, reasonTimeout))
        return current
    }

    @Synchronized
    fun cancelFromRemote(callId: String, peerUuid: String): IncomingCallInvitation? {
        val current = _activeInvitation.value ?: return null
        val matches = (callId.isNotBlank() && current.callId == callId) ||
            (peerUuid.isNotBlank() && current.peerUuid == peerUuid)
        if (!matches) return null

        bufferedEarlyOffers.remove(current.callId)
        bufferedEarlyOffers.remove(current.peerUuid)
        clearRingingStateOnly()
        _activeInvitation.value = null
        _events.tryEmit(IncomingCallEvent.CancelledRemotely(current.callId, current.peerUuid))
        return current
    }

    fun stopRingingOnly() {
        clearRingingStateOnly()
    }

    private fun scheduleRingingTimeout(invitation: IncomingCallInvitation, timeoutSec: Int) {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(timeoutSec.coerceIn(15, 90) * 1_000L)
            val current = _activeInvitation.value
            if (current != null && current.callId == invitation.callId) {
                requestDecline(reasonTimeout = true)
            }
        }
    }

    private fun clearRingingStateOnly() {
        timeoutJob?.cancel()
        timeoutJob = null
        runCatching { ringtone?.stop() }
        ringtone = null
        stopVibrator()
    }

    private fun startRingingToneAndVibration() {
        clearRingingStateOnly()
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ringtone = RingtoneManager.getRingtone(context, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                play()
            }
        }
        runCatching {
            val vibrator = obtainVibrator()
            val pattern = longArrayOf(0L, 600L, 500L, 600L)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }

    private fun stopVibrator() {
        runCatching { obtainVibrator()?.cancel() }
    }

    private fun obtainVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun buildInvitationFromEnvelope(envelope: SignalingEnvelope, route: ConnectionRoute): IncomingCallInvitation {
        val cid = envelope.callId.ifBlank { "${envelope.senderUuid}_${envelope.timestampMs}" }
        return IncomingCallInvitation(
            callId = cid,
            peerUuid = envelope.senderUuid,
            peerName = envelope.senderName,
            peerIp = envelope.senderIp,
            peerPort = envelope.senderPort,
            peerFingerprint = envelope.senderFingerprint,
            peerAvatarUri = envelope.senderAvatarUri,
            isVideoCall = envelope.isVideoCall,
            receivedAtMs = System.currentTimeMillis(),
            route = route
        )
    }
}
