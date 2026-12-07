package com.adwan.connect.service

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.CallAudioState
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import com.adwan.connect.domain.model.AudioOutputRoute
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Self-managed Android Telecom ConnectionService integrating VoIP calls with
 * system call audio routing, Bluetooth headset controls, and GSM call coexistence.
 */
class AdwanConnectionService : ConnectionService() {

    override fun onCreateIncomingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection {
        val extras = request?.extras ?: Bundle()
        val callId = extras.getString(EXTRA_CALL_ID).orEmpty()
        val callerName = extras.getString(EXTRA_PEER_NAME).orEmpty().ifBlank { "Adwan Peer" }
        return AdwanVoipConnection(callId, isIncoming = true).apply {
            setConnectionProperties(Connection.PROPERTY_SELF_MANAGED)
            setAudioModeIsVoip(true)
            setCallerDisplayName(callerName, TelecomManager.PRESENTATION_ALLOWED)
            setAddress(
                request?.address ?: Uri.fromParts("sip", callId.ifBlank { "adwan" }, null),
                TelecomManager.PRESENTATION_ALLOWED
            )
            setRinging()
            AdwanTelecomRegistry.register(callId, this)
        }
    }

    override fun onCreateOutgoingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection {
        val extras = request?.extras ?: Bundle()
        val callId = extras.getString(EXTRA_CALL_ID).orEmpty()
        val peerName = extras.getString(EXTRA_PEER_NAME).orEmpty().ifBlank { "Adwan Peer" }
        return AdwanVoipConnection(callId, isIncoming = false).apply {
            setConnectionProperties(Connection.PROPERTY_SELF_MANAGED)
            setAudioModeIsVoip(true)
            setCallerDisplayName(peerName, TelecomManager.PRESENTATION_ALLOWED)
            setAddress(
                request?.address ?: Uri.fromParts("sip", callId.ifBlank { "adwan" }, null),
                TelecomManager.PRESENTATION_ALLOWED
            )
            setDialing()
            AdwanTelecomRegistry.register(callId, this)
        }
    }

    class AdwanVoipConnection(
        private val callId: String,
        private val isIncoming: Boolean
    ) : Connection() {

        override fun onShowIncomingCallUi() {
            AdwanTelecomRegistry.callbacks?.onShowIncomingUiRequested(callId)
        }

        override fun onAnswer(videoState: Int) {
            setActive()
            if (isIncoming) {
                AdwanTelecomRegistry.callbacks?.onTelecomAnswer(callId)
            }
        }

        override fun onAnswer() {
            onAnswer(0)
        }

        override fun onReject() {
            setDisconnected(DisconnectCause(DisconnectCause.REJECTED))
            AdwanTelecomRegistry.unregister(callId)
            destroy()
            AdwanTelecomRegistry.callbacks?.onTelecomReject(callId)
        }

        override fun onDisconnect() {
            setDisconnected(DisconnectCause(DisconnectCause.LOCAL))
            AdwanTelecomRegistry.unregister(callId)
            destroy()
            AdwanTelecomRegistry.callbacks?.onTelecomDisconnect(callId)
        }

        override fun onAbort() {
            setDisconnected(DisconnectCause(DisconnectCause.CANCELED))
            AdwanTelecomRegistry.unregister(callId)
            destroy()
        }

        override fun onSilence() {
            AdwanTelecomRegistry.callbacks?.onTelecomSilence(callId)
        }
    }

    companion object {
        const val EXTRA_CALL_ID = "telecom_call_id"
        const val EXTRA_PEER_NAME = "telecom_peer_name"
    }
}

interface TelecomActionCallbacks {
    fun onShowIncomingUiRequested(callId: String)
    fun onTelecomAnswer(callId: String)
    fun onTelecomReject(callId: String)
    fun onTelecomDisconnect(callId: String)
    fun onTelecomSilence(callId: String)
}

object AdwanTelecomRegistry {
    private val activeConnections = ConcurrentHashMap<String, AdwanConnectionService.AdwanVoipConnection>()
    @Volatile
    var callbacks: TelecomActionCallbacks? = null

    fun register(callId: String, connection: AdwanConnectionService.AdwanVoipConnection) {
        if (callId.isNotBlank()) activeConnections[callId] = connection
    }

    fun unregister(callId: String) {
        if (callId.isNotBlank()) activeConnections.remove(callId)
    }

    fun markActive(callId: String) {
        activeConnections[callId]?.setActive()
    }

    @Suppress("DEPRECATION")
    fun setAudioRoute(callId: String, route: AudioOutputRoute) {
        val conn = activeConnections[callId] ?: return
        runCatching {
            val telecomRoute = when (route) {
                AudioOutputRoute.SPEAKER -> CallAudioState.ROUTE_SPEAKER
                AudioOutputRoute.EARPIECE -> CallAudioState.ROUTE_EARPIECE
                AudioOutputRoute.WIRED_HEADSET -> CallAudioState.ROUTE_WIRED_HEADSET
                AudioOutputRoute.BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
            }
            conn.setAudioRoute(telecomRoute)
        }
    }

    fun disconnect(callId: String, causeCode: Int = DisconnectCause.LOCAL) {
        val conn = activeConnections.remove(callId) ?: return
        runCatching {
            conn.setDisconnected(DisconnectCause(causeCode))
            conn.destroy()
        }
    }
}

@Singleton
class AdwanCallTelecomController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val ACCOUNT_ID = "adwan_self_managed_voip"
    }

    private val telecomManager by lazy {
        context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    }

    private val accountHandle: PhoneAccountHandle by lazy {
        PhoneAccountHandle(
            ComponentName(context, AdwanConnectionService::class.java),
            ACCOUNT_ID
        )
    }

    fun ensurePhoneAccountRegistered() {
        val tm = telecomManager ?: return
        runCatching {
            val builder = PhoneAccount.builder(accountHandle, "Adwan Connect")
                .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
            tm.registerPhoneAccount(builder.build())
        }
    }

    fun addIncomingCall(callId: String, callerName: String, isVideo: Boolean): Boolean {
        val tm = telecomManager ?: return false
        ensurePhoneAccountRegistered()
        return runCatching {
            val extras = Bundle().apply {
                putString(AdwanConnectionService.EXTRA_CALL_ID, callId)
                putString(AdwanConnectionService.EXTRA_PEER_NAME, callerName)
                putParcelable(
                    TelecomManager.EXTRA_INCOMING_CALL_ADDRESS,
                    Uri.fromParts("sip", callId.ifBlank { "peer" }, null)
                )
                if (isVideo && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    putInt(TelecomManager.EXTRA_INCOMING_VIDEO_STATE, android.telecom.VideoProfile.STATE_BIDIRECTIONAL)
                }
            }
            tm.addNewIncomingCall(accountHandle, extras)
            true
        }.getOrDefault(false)
    }

    fun addOutgoingCall(callId: String, peerName: String, isVideo: Boolean): Boolean {
        val tm = telecomManager ?: return false
        ensurePhoneAccountRegistered()
        return runCatching {
            val extras = Bundle().apply {
                putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, accountHandle)
                putParcelable(
                    TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS,
                    Bundle().apply {
                        putString(AdwanConnectionService.EXTRA_CALL_ID, callId)
                        putString(AdwanConnectionService.EXTRA_PEER_NAME, peerName)
                        if (isVideo) {
                            putInt(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, android.telecom.VideoProfile.STATE_BIDIRECTIONAL)
                        }
                    }
                )
            }
            tm.placeCall(Uri.fromParts("sip", callId.ifBlank { "peer" }, null), extras)
            true
        }.getOrDefault(false)
    }

    fun markCallActive(callId: String, preferredAudioRoute: AudioOutputRoute? = null) {
        AdwanTelecomRegistry.markActive(callId)
        if (preferredAudioRoute != null) {
            AdwanTelecomRegistry.setAudioRoute(callId, preferredAudioRoute)
        }
    }

    fun syncAudioRoute(callId: String, route: AudioOutputRoute) {
        AdwanTelecomRegistry.setAudioRoute(callId, route)
    }

    fun endCall(callId: String, rejected: Boolean = false) {
        val cause = if (rejected) DisconnectCause.REJECTED else DisconnectCause.LOCAL
        AdwanTelecomRegistry.disconnect(callId, cause)
    }
}
