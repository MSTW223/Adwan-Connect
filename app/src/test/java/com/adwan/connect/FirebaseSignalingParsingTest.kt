package com.adwan.connect

import com.adwan.connect.data.network.RtdbUrlUtils
import com.adwan.connect.domain.model.SignalingEnvelope
import com.adwan.connect.domain.model.SignalingType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FirebaseSignalingParsingTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun normalizeRtdbUrl_convertsConsoleLinkToFirebaseIoEndpoint() {
        val consoleUrl = "https://console.firebase.google.com/project/adwan-connect/database/adwan-connect-default-rtdb/data/~2F"
        assertEquals(
            "https://adwan-connect-default-rtdb.firebaseio.com",
            RtdbUrlUtils.normalizeBaseUrl(consoleUrl)
        )
        assertEquals(
            "https://adwan-connect-default-rtdb.firebaseio.com",
            RtdbUrlUtils.normalizeBaseUrl("adwan-connect-default-rtdb.firebaseio.com/")
        )
    }

    @Test
    fun buildAuthedUrl_appendsIdTokenOnlyWhenNonBlank() {
        val base = "https://adwan-connect-default-rtdb.firebaseio.com/adwan_signaling/user-1.json"
        assertEquals("$base?auth=tok-123", RtdbUrlUtils.buildAuthedUrl(base, "tok-123"))
        assertEquals(base, RtdbUrlUtils.buildAuthedUrl(base, ""))
        assertEquals(base, RtdbUrlUtils.buildAuthedUrl(base, null))
    }

    @Test
    fun signalingEnvelope_roundTripsCallLifecycleAndMediaFields() {
        val original = SignalingEnvelope(
            type = SignalingType.RING_WAKEUP,
            callId = "call-999",
            senderUuid = "sender-1",
            senderName = "Tariq",
            senderIp = "192.168.1.25",
            senderPort = 8443,
            senderFingerprint = "AB:CD:EF",
            senderAvatarUri = "https://example.com/avatar.jpg",
            targetUuid = "target-2",
            isVideoCall = true,
            timestampMs = 1765000000000L
        )
        val serialized = json.encodeToString(original)
        val decoded = json.decodeFromString<SignalingEnvelope>(serialized)
        assertEquals(SignalingType.RING_WAKEUP, decoded.type)
        assertEquals("call-999", decoded.callId)
        assertEquals("https://example.com/avatar.jpg", decoded.senderAvatarUri)
        assertEquals(1765000000000L, decoded.timestampMs)

        // Ensure legacy payloads without callId/senderAvatarUri still decode cleanly
        val legacyJson = """{"type":"CALL_BUSY","senderUuid":"s1","senderName":"Ali","senderIp":"1.2.3.4","senderPort":8443,"senderFingerprint":"FP","targetUuid":"t1"}"""
        val legacyDecoded = json.decodeFromString<SignalingEnvelope>(legacyJson)
        assertEquals(SignalingType.CALL_BUSY, legacyDecoded.type)
        assertEquals("", legacyDecoded.callId)
        assertNull(legacyDecoded.senderAvatarUri)
    }
}
