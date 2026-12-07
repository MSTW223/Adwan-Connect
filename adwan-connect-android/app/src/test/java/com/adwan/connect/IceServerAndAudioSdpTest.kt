package com.adwan.connect

import com.adwan.connect.core.audio.AudioRoutePolicy
import com.adwan.connect.core.webrtc.IceServerHelper
import com.adwan.connect.core.webrtc.IceServerSpec
import com.adwan.connect.core.webrtc.OpusSdpHelper
import com.adwan.connect.data.network.MqttWsCodec
import com.adwan.connect.data.network.SignalCryptoHelper
import com.adwan.connect.domain.model.AudioOutputRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class IceServerAndAudioSdpTest {

    @Test
    fun buildIceServerSpecs_respectsStunAndTurnToggles() {
        val stunOnly = IceServerHelper.buildIceServerSpecs(
            stunEnabled = true,
            stunUrl = "stun:stun.example.org:3478",
            turnEnabled = false,
            turnUrl = "turn:turn.example.org:3478",
            turnUsername = "user",
            turnPassword = "secret"
        )
        assertTrue(stunOnly.any { it.url == "stun:stun.example.org:3478" })
        assertTrue(stunOnly.any { it.url == "stun:stun.cloudflare.com:3478" })
        assertFalse(stunOnly.any { it.url.startsWith("turn:") })

        val turnOnly = IceServerHelper.buildIceServerSpecs(
            stunEnabled = false,
            stunUrl = "stun:stun.l.google.com:19302",
            turnEnabled = true,
            turnUrl = "turn:turn.example.org:3478",
            turnUsername = "user",
            turnPassword = "secret"
        )
        assertEquals(1, turnOnly.size)
        assertEquals("turn:turn.example.org:3478", turnOnly.first().url)
        assertEquals("user", turnOnly.first().username)
        assertEquals("secret", turnOnly.first().password)

        val disabledAll = IceServerHelper.buildIceServerSpecs(
            stunEnabled = false,
            stunUrl = "",
            turnEnabled = false,
            turnUrl = "",
            turnUsername = "",
            turnPassword = ""
        )
        assertTrue(disabledAll.isEmpty())
    }

    @Test
    fun tuneOpusAudioFmtp_mergesWithoutDuplicateParameters() {
        val sdp = listOf(
            "v=0",
            "m=audio 9 UDP/TLS/RTP/SAVPF 111 0",
            "a=rtpmap:111 opus/48000/2",
            "a=fmtp:111 minptime=10;useinbandfec=1"
        ).joinToString("\r\n")

        val tuned = OpusSdpHelper.tuneOpusAudioFmtp(sdp)
        val fmtpLine = tuned.split("\r\n").first { it.startsWith("a=fmtp:111 ") }
        val keys = fmtpLine.removePrefix("a=fmtp:111 ")
            .split(";")
            .map { it.substringBefore("=") }

        assertEquals(keys.size, keys.distinct().size)
        assertTrue(fmtpLine.contains("maxaveragebitrate=48000"))
        assertTrue(fmtpLine.contains("usedtx=0"))
        assertTrue(fmtpLine.contains("useinbandfec=1"))
    }

    @Test
    fun audioRoutePolicy_usesSpeakerForVideoAndEarpieceForVoiceCalls() {
        assertEquals(
            AudioOutputRoute.SPEAKER,
            AudioRoutePolicy.resolveInitialRoute(
                isVideoCall = true,
                hasBluetoothHeadset = false,
                hasWiredHeadset = false
            )
        )
        assertEquals(
            AudioOutputRoute.EARPIECE,
            AudioRoutePolicy.resolveInitialRoute(
                isVideoCall = false,
                hasBluetoothHeadset = false,
                hasWiredHeadset = false
            )
        )
        assertEquals(
            AudioOutputRoute.BLUETOOTH,
            AudioRoutePolicy.resolveInitialRoute(
                isVideoCall = true,
                hasBluetoothHeadset = true,
                hasWiredHeadset = false
            )
        )
        assertEquals(
            AudioOutputRoute.WIRED_HEADSET,
            AudioRoutePolicy.resolveInitialRoute(
                isVideoCall = false,
                hasBluetoothHeadset = false,
                hasWiredHeadset = true
            )
        )
    }

    @Test
    fun parseIceServersJsonArray_parsesMeteredFormatAndIntegratesWithSpecs() {
        val meteredJson = """
            [
              {"urls": "stun:stun.relay.metered.ca:80"},
              {"urls": ["turn:global.relay.metered.ca:80", "turns:global.relay.metered.ca:443?transport=tcp"], "username": "u1", "credential": "p1"}
            ]
        """.trimIndent()
        val parsed = IceServerHelper.parseIceServersJsonArray(meteredJson)
        assertEquals(3, parsed.size)
        assertEquals("turn:global.relay.metered.ca:80", parsed[1].url)
        assertEquals("u1", parsed[1].username)
        assertEquals("p1", parsed[2].password)

        val combined = IceServerHelper.buildIceServerSpecs(
            stunEnabled = true,
            stunUrl = "stun:stun.l.google.com:19302",
            turnEnabled = true,
            turnUrl = "https://demo.metered.live/api/v1/turn/credentials?apiKey=abc",
            turnUsername = "",
            turnPassword = "",
            resolvedDynamicTurnSpecs = parsed
        )
        assertTrue(combined.any { it.url == "turns:global.relay.metered.ca:443?transport=tcp" })
        assertFalse(combined.any { it.url.startsWith("https://") })
    }

    @Test
    fun signalCryptoHelper_encryptsAndDecryptsOnlyForTargetUuid() {
        val targetUuid = "550e8400-e29b-41d4-a716-446655440000"
        val wrongUuid = "111e8400-e29b-41d4-a716-446655440999"
        val secretPayload = """{"type":"RING_WAKEUP","callId":"c-1"}"""

        val encrypted = SignalCryptoHelper.encryptForPeer(targetUuid, secretPayload)
        assertTrue(encrypted.startsWith("ENC1:"))
        assertEquals(secretPayload, SignalCryptoHelper.decryptForSelf(targetUuid, encrypted))
        assertNull(SignalCryptoHelper.decryptForSelf(wrongUuid, encrypted))
        assertTrue(SignalCryptoHelper.isPrivateOrUnroutableIp("192.168.1.25"))
        assertFalse(SignalCryptoHelper.isPrivateOrUnroutableIp("185.44.12.9"))
    }

    @Test
    fun mqttWsCodec_encodesAndDecodesPublishPacketAcrossSplitChunks() {
        val topic = SignalCryptoHelper.deriveTopic("peer-123")
        val payload = "ENC1:test-payload".toByteArray(Charsets.UTF_8)
        val publishPacket = MqttWsCodec.buildPublishPacket(topic, payload)

        val stream = ByteArrayOutputStream()
        val splitPoint = publishPacket.size / 2
        stream.write(publishPacket, 0, splitPoint)
        assertTrue(MqttWsCodec.decodeFrames(stream).isEmpty())

        stream.write(publishPacket, splitPoint, publishPacket.size - splitPoint)
        val decoded = MqttWsCodec.decodeFrames(stream)
        assertEquals(1, decoded.size)
        assertEquals(MqttWsCodec.TYPE_PUBLISH, decoded.first().packetType)
        assertEquals(topic, decoded.first().topic)
        assertEquals("ENC1:test-payload", String(decoded.first().payload, Charsets.UTF_8))
    }
}
