package com.adwan.connect

import android.content.ContextWrapper
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.IncomingCallInvitation
import com.adwan.connect.domain.model.SignalingEnvelope
import com.adwan.connect.domain.model.SignalingType
import com.adwan.connect.service.IncomingCallCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CallLifecycleAndCoordinatorTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var coordinator: IncomingCallCoordinator

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        coordinator = IncomingCallCoordinator(ContextWrapper(null))
    }

    @After
    fun tearDown() {
        coordinator.stopRingingOnly()
        Dispatchers.resetMain()
    }

    @Test
    fun registerInvitation_deduplicatesSameCallIdAndSamePeer() {
        val inv = IncomingCallInvitation(
            callId = "call-101",
            peerUuid = "peer-uuid-1",
            peerName = "Adwan Caller",
            peerIp = "192.168.1.45",
            peerPort = 8443,
            peerFingerprint = "AA:BB:CC",
            isVideoCall = true,
            route = ConnectionRoute.LAN_LOCAL
        )

        assertTrue(coordinator.registerInvitation(inv, timeoutSec = 45, hasActiveOngoingCall = false))
        assertEquals("call-101", coordinator.activeInvitation.value?.callId)

        // Duplicate callId or same caller while ringing must be suppressed
        assertFalse(coordinator.registerInvitation(inv, timeoutSec = 45, hasActiveOngoingCall = false))
        val secondAttemptSamePeer = inv.copy(callId = "call-102")
        assertFalse(coordinator.registerInvitation(secondAttemptSamePeer, timeoutSec = 45, hasActiveOngoingCall = false))
    }

    @Test
    fun registerInvitation_rejectedWhenAlreadyInOngoingCall() {
        val inv = IncomingCallInvitation(
            callId = "call-busy",
            peerUuid = "peer-uuid-2",
            peerName = "Busy Test",
            peerIp = "192.168.1.50",
            peerPort = 8443,
            peerFingerprint = "11:22:33",
            isVideoCall = false,
            route = ConnectionRoute.INTERNET_RELAY
        )
        assertFalse(coordinator.registerInvitation(inv, timeoutSec = 45, hasActiveOngoingCall = true))
        assertNull(coordinator.activeInvitation.value)
    }

    @Test
    fun earlySdpOffer_bufferedUntilUserAcceptsAndConsumedOnce() {
        val inv = IncomingCallInvitation(
            callId = "call-early",
            peerUuid = "peer-early",
            peerName = "Caller Two",
            peerIp = "10.0.0.5",
            peerPort = 8443,
            peerFingerprint = "DE:AD:BE:EF",
            isVideoCall = true
        )
        assertTrue(coordinator.registerInvitation(inv, timeoutSec = 45, hasActiveOngoingCall = false))

        val offer = SignalingEnvelope(
            type = SignalingType.SDP_OFFER,
            callId = "call-early",
            senderUuid = "peer-early",
            senderName = "Caller Two",
            senderIp = "10.0.0.5",
            senderPort = 8443,
            senderFingerprint = "DE:AD:BE:EF",
            targetUuid = "self-uuid",
            sdp = "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
            sdpType = "offer"
        )
        coordinator.bufferEarlyOffer("call-early", offer)

        // Invitation stays ringing until user answers
        assertNotNull(coordinator.activeInvitation.value)

        val answered = coordinator.requestAnswer()
        assertEquals("call-early", answered?.callId)
        assertNull(coordinator.activeInvitation.value)

        val consumed = coordinator.consumeEarlyOffer("call-early", "peer-early")
        assertEquals(SignalingType.SDP_OFFER, consumed?.type)
        assertNull(coordinator.consumeEarlyOffer("call-early", "peer-early"))
    }

    @Test
    fun declineAndRemoteCancel_clearInvitationAndBufferedOffer() {
        val inv = IncomingCallInvitation(
            callId = "call-cancel",
            peerUuid = "peer-cancel",
            peerName = "Remote User",
            peerIp = "10.0.0.8",
            peerPort = 8443,
            peerFingerprint = "FF:EE:DD"
        )
        coordinator.registerInvitation(inv, timeoutSec = 30, hasActiveOngoingCall = false)
        coordinator.bufferEarlyOffer(
            "call-cancel",
            SignalingEnvelope(
                type = SignalingType.SDP_OFFER,
                callId = "call-cancel",
                senderUuid = "peer-cancel",
                senderName = "Remote User",
                senderIp = "10.0.0.8",
                senderPort = 8443,
                senderFingerprint = "FF:EE:DD",
                targetUuid = "self"
            )
        )

        val cancelled = coordinator.cancelFromRemote("call-cancel", "peer-cancel")
        assertEquals("call-cancel", cancelled?.callId)
        assertNull(coordinator.activeInvitation.value)
        assertNull(coordinator.consumeEarlyOffer("call-cancel", "peer-cancel"))
    }
}
