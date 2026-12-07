package com.adwan.connect

import com.adwan.connect.core.audio.AudioRoutePolicy
import com.adwan.connect.core.webrtc.IceServerHelper
import com.adwan.connect.core.webrtc.OpusSdpHelper
import com.adwan.connect.domain.model.AudioOutputRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
