package com.adwan.connect

import com.adwan.connect.core.network.CallConnectionManager
import com.adwan.connect.core.network.ReplayProtectionGuard
import com.adwan.connect.core.network.SignalCryptoHelper
import com.adwan.connect.core.qr.QrCodecManager
import com.adwan.connect.core.qr.QrDecodeResult
import com.adwan.connect.core.webrtc.IceCandidateQueue
import com.adwan.connect.core.webrtc.IceEnqueueOutcome
import com.adwan.connect.core.webrtc.QueuedIceCandidate
import com.adwan.connect.core.webrtc.TurnConfigValidator
import com.adwan.connect.domain.model.CallConnectionState
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.QrConnectPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridInfrastructureTest {

    @Test
    fun iceCandidateQueue_buffersDedupesAndFlushesInOrder() {
        val queue = IceCandidateQueue()
        val gen = queue.beginSession("call-1")
        val applied = mutableListOf<String>()

        val c1 = QueuedIceCandidate("0", 0, "candidate:1 1 udp 1 192.168.1.10 5000 typ host")
        val c2 = QueuedIceCandidate("0", 0, "candidate:2 1 udp 2 203.0.113.5 6000 typ srflx")

        assertEquals(IceEnqueueOutcome.QUEUED, queue.enqueueOrApply("call-1", gen, c1) { applied.add(it.sdp); true })
        assertEquals(IceEnqueueOutcome.DUPLICATE_IGNORED, queue.enqueueOrApply("call-1", gen, c1) { applied.add(it.sdp); true })
        assertEquals(IceEnqueueOutcome.QUEUED, queue.enqueueOrApply("call-1", gen, c2) { applied.add(it.sdp); true })
        assertEquals(2, queue.pendingCount())
        assertTrue(applied.isEmpty())

        val flushedCount = queue.flushOnRemoteDescriptionSet("call-1", gen) {
            applied.add(it.sdp)
            true
        }
        assertEquals(2, flushedCount)
        assertEquals(listOf(c1.sdp, c2.sdp), applied)
        assertEquals(0, queue.pendingCount())

        val c3 = QueuedIceCandidate("0", 0, "candidate:3 1 udp 3 198.51.100.8 7000 typ relay")
        assertEquals(IceEnqueueOutcome.APPLIED, queue.enqueueOrApply("call-1", gen, c3) { applied.add(it.sdp); true })
        assertEquals(3, applied.size)

        // Old generation candidates must be dropped after restart
        val gen2 = queue.beginRestart("call-1")
        assertEquals(IceEnqueueOutcome.STALE_IGNORED, queue.enqueueOrApply("call-1", gen, c3) { true })
        assertEquals(IceEnqueueOutcome.QUEUED, queue.enqueueOrApply("call-1", gen2, c3) { true })
    }

    @Test
    fun eciesEncryption_roundTripsOnlyWithMatchingPrivateKeyAndUuid() {
        val targetUuid = "550e8400-e29b-41d4-a716-446655440000"
        val otherUuid = "660e8400-e29b-41d4-a716-446655440111"
        val (pubB64, privB64) = SignalCryptoHelper.generateEcP256KeyPair()
        val (_, wrongPrivB64) = SignalCryptoHelper.generateEcP256KeyPair()
        val plaintext = """{"type":"SDP_OFFER","callId":"abc-123"}"""

        val cipherText = SignalCryptoHelper.encryptEnvelope(targetUuid, pubB64, plaintext)
        assertTrue(cipherText.startsWith("ENC2:"))

        assertEquals(plaintext, SignalCryptoHelper.decryptEnvelope(targetUuid, privB64, cipherText))
        assertNull(SignalCryptoHelper.decryptEnvelope(targetUuid, wrongPrivB64, cipherText))
        assertNull(SignalCryptoHelper.decryptEnvelope(otherUuid, privB64, cipherText))
    }

    @Test
    fun replayProtectionGuard_blocksDuplicatesAndExpiredTimestamps() {
        val guard = ReplayProtectionGuard(maxClockSkewMs = 60_000L, maxCacheEntries = 32)
        val now = 1_700_000_000_000L

        assertTrue(guard.validateAndRecord("msg-1", now - 5_000L, now))
        assertFalse(guard.validateAndRecord("msg-1", now - 5_000L, now))
        assertFalse(guard.validateAndRecord("msg-old", now - 120_000L, now))
        assertFalse(guard.validateAndRecord("msg-future", now + 120_000L, now))
        assertFalse(guard.validateAndRecord("", now, now))
    }

    @Test
    fun turnConfigValidator_enforcesHttpsAndRejectsDashboardOrPrivateHosts() {
        val validMetered = TurnConfigValidator.validateMeteredApiUrl(
            "https://adwan.metered.live/api/v1/turn/credentials?apiKey=secret_token_123"
        )
        assertTrue(validMetered.isValid)

        val dashboardUrl = TurnConfigValidator.validateMeteredApiUrl("https://dashboard.metered.ca/manage")
        assertFalse(dashboardUrl.isValid)
        assertTrue(dashboardUrl.errorReason?.contains("Dashboard", ignoreCase = true) == true)

        val cleartextUrl = TurnConfigValidator.validateMeteredApiUrl("http://adwan.metered.live/api/v1/turn/credentials?apiKey=abc")
        assertFalse(cleartextUrl.isValid)

        val loopbackUrl = TurnConfigValidator.validateMeteredApiUrl("https://127.0.0.1/api/v1/turn/credentials?apiKey=abc")
        assertFalse(loopbackUrl.isValid)

        val stuns = TurnConfigValidator.parseStunServerList(
            "stun:stun.l.google.com:19302\ninvalid-line\nstun:stun.cloudflare.com:3478\nstun:stun.l.google.com:19302"
        )
        assertEquals(2, stuns.size)

        val meteredPayload = """
            [
              {"urls": "stun:stun.relay.metered.ca:80"},
              {"urls": "turn:global.relay.metered.ca:80?transport=udp", "username": "u", "credential": "p"},
              {"urls": "turn:global.relay.metered.ca:443?transport=tcp", "username": "u", "credential": "p"},
              {"urls": "turns:global.relay.metered.ca:443?transport=tcp", "username": "u", "credential": "p"}
            ]
        """.trimIndent()
        val parsed = TurnConfigValidator.parseAndSummarizeMeteredJson(meteredPayload)
        assertTrue(parsed.status.isValid)
        assertEquals(3, parsed.status.serverCount)
        assertEquals(listOf("UDP", "TCP", "TLS"), parsed.status.supportedProtocols)

        val redacted = SignalCryptoHelper.redactSecrets("Error contacting https://app.metered.live/api?apiKey=topsecret123")
        assertFalse(redacted.contains("topsecret123"))
        assertTrue(redacted.contains("apiKey=***"))
    }

    @Test
    fun callConnectionManager_classifiesRoutesAndStatesAccurately() {
        val lan = CallConnectionManager.classifyCandidateTypes("host", "host")
        assertEquals(ConnectionRoute.LAN_LOCAL, lan.route)
        assertFalse(lan.isTurnRelayed)

        val stun = CallConnectionManager.classifyCandidateTypes("srflx", "prflx")
        assertEquals(ConnectionRoute.INTERNET_RELAY, stun.route)
        assertFalse(stun.isTurnRelayed)

        val turn = CallConnectionManager.classifyCandidateTypes("host", "relay")
        assertEquals(ConnectionRoute.INTERNET_RELAY, turn.route)
        assertTrue(turn.isTurnRelayed)
        assertEquals(
            CallConnectionState.USING_TURN_RELAY,
            CallConnectionManager.mapIceConnectionState("CONNECTED", isTurnRelayed = true, hadConnectedOnce = false)
        )
        assertEquals(
            CallConnectionState.RECONNECTING,
            CallConnectionManager.mapIceConnectionState("DISCONNECTED", isTurnRelayed = false, hadConnectedOnce = true)
        )
        assertEquals(
            CallConnectionState.CONNECTION_FAILED,
            CallConnectionManager.mapIceConnectionState("FAILED", isTurnRelayed = false, hadConnectedOnce = true)
        )
    }

    @Test
    fun qrCodecManager_validatesKeysAndRejectsSelfOrCorruptPayloads() {
        val codec = QrCodecManager()
        val (pubB64, _) = SignalCryptoHelper.generateEcP256KeyPair()
        val selfUuid = "11111111-2222-4333-8444-555555555555"
        val peerUuid = "99999999-2222-4333-8444-555555555555"

        val link = codec.encodeToDeepLink(
            QrConnectPayload(
                uuid = peerUuid,
                name = "Test Peer",
                ip = "192.168.1.40",
                port = 8443,
                fp = "AA:BB:CC:DD",
                pubKey = pubB64,
                codeVersion = 2
            )
        )

        val okResult = codec.decodeWithValidation(link, selfUuid)
        assertTrue(okResult is QrDecodeResult.Success)
        val parsed = (okResult as QrDecodeResult.Success).payload
        assertEquals(peerUuid, parsed.uuid)
        assertEquals(pubB64, parsed.pubKey)
        assertEquals(2, parsed.codeVersion)

        val selfResult = codec.decodeWithValidation(link, peerUuid)
        assertTrue(selfResult is QrDecodeResult.SelfCodeRejected)

        val badUuidResult = codec.decodeWithValidation("adwan://connect?uuid=not-a-uuid&name=Bad&ip=1.2.3.4&port=8443&fp=AA", selfUuid)
        assertTrue(badUuidResult is QrDecodeResult.Invalid)
    }
}
