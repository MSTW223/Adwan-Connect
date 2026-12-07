package com.adwan.connect.core.network

import com.adwan.connect.domain.model.SignalingEnvelope
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pluggable transport interface separating signaling delivery from WebRTC media.
 */
interface RemoteSignalingTransport {
    val providerName: String
    fun isConnected(): Boolean
    fun activeEndpointLabel(): String
    suspend fun publishSignal(
        targetUuid: String,
        targetPubKey: String?,
        envelope: SignalingEnvelope,
        envelopeJson: String,
        customEndpointUrl: String
    ): Boolean
}

/**
 * Bounded anti-replay guard validating envelope timestamps and deduplicating message IDs.
 */
class ReplayProtectionGuard(
    private val maxClockSkewMs: Long = 120_000L,
    private val maxCacheEntries: Int = 512
) {
    private val seenIds = object : LinkedHashMap<String, Long>(maxCacheEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > maxCacheEntries
    }

    @Synchronized
    fun validateAndRecord(
        msgId: String,
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val cleanId = msgId.trim()
        if (cleanId.isEmpty()) return false
        val skew = kotlin.math.abs(nowMs - timestampMs)
        if (skew > maxClockSkewMs) return false
        if (seenIds.containsKey(cleanId)) return false
        seenIds[cleanId] = nowMs
        return true
    }

    @Synchronized
    fun clear() {
        seenIds.clear()
    }
}

/**
 * Signaling layer cryptography:
 * - ENC2: ECIES using per-message ephemeral ECDH P-256 + HKDF-SHA256 + AES-256-GCM with AAD.
 * - ENC1: Legacy deterministic fallback strictly for backward compatibility when peer pubKey is absent.
 * WebRTC audio/video media streams are independently protected by DTLS-SRTP.
 */
object SignalCryptoHelper {
    private const val PREFIX_LEGACY = "ENC1:"
    private const val PREFIX_ECIES = "ENC2:"
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private val random = SecureRandom()

    fun deriveTopic(uuid: String): String {
        val hash = sha256("adwan-topic:$uuid").joinToString("") { "%02x".format(it) }
        return "adwan/v1/sig/${hash.take(24)}"
    }

    fun isRealDeviceUuid(uuid: String): Boolean {
        val clean = uuid.trim()
        return clean.isNotBlank() && !clean.startsWith("manual-")
    }

    fun isPrivateOrUnroutableIp(ip: String): Boolean {
        val clean = ip.trim()
        if (clean.isBlank() || clean == "0.0.0.0" || clean == "127.0.0.1" || clean == "::1") return true
        if (clean.startsWith("10.") || clean.startsWith("192.168.") || clean.startsWith("169.254.")) return true
        if (clean.startsWith("172.")) {
            val secondOctet = clean.removePrefix("172.").substringBefore('.').toIntOrNull()
            if (secondOctet != null && secondOctet in 16..31) return true
        }
        return false
    }

    fun generateEcP256KeyPair(): Pair<String, String> {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), random)
        val kp = kpg.generateKeyPair()
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return encoder.encodeToString(kp.public.encoded) to encoder.encodeToString(kp.private.encoded)
    }

    fun decodePublicKey(base64Url: String): PublicKey? = runCatching {
        val clean = base64Url.trim()
        if (clean.isEmpty()) return null
        val bytes = Base64.getUrlDecoder().decode(clean)
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
    }.getOrNull()

    fun decodePrivateKey(base64Url: String): PrivateKey? = runCatching {
        val clean = base64Url.trim()
        if (clean.isEmpty()) return null
        val bytes = Base64.getUrlDecoder().decode(clean)
        KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes))
    }.getOrNull()

    fun encryptEnvelope(
        targetUuid: String,
        targetPublicKeyB64: String?,
        plaintextJson: String
    ): String {
        val recipientPub = targetPublicKeyB64?.let { decodePublicKey(it) }
        if (recipientPub == null) {
            return encryptForPeer(targetUuid, plaintextJson)
        }

        val ephGen = KeyPairGenerator.getInstance("EC")
        ephGen.initialize(ECGenParameterSpec("secp256r1"), random)
        val ephKeyPair = ephGen.generateKeyPair()

        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(ephKeyPair.private)
        ka.doPhase(recipientPub, true)
        val sharedSecret = ka.generateSecret()

        val aesKeyBytes = hkdfSha256(
            ikm = sharedSecret,
            salt = "adwan-ecies-salt-v2".toByteArray(Charsets.UTF_8),
            info = "adwan-sig-v2:$targetUuid".toByteArray(Charsets.UTF_8),
            length = 32
        )

        val iv = ByteArray(GCM_IV_LEN).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKeyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD("adwan-v2:$targetUuid".toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(plaintextJson.toByteArray(Charsets.UTF_8))

        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)

        val encoder = Base64.getUrlEncoder().withoutPadding()
        val ephPubB64 = encoder.encodeToString(ephKeyPair.public.encoded)
        val cipherB64 = encoder.encodeToString(combined)
        return "$PREFIX_ECIES$ephPubB64.$cipherB64"
    }

    fun decryptEnvelope(
        selfUuid: String,
        selfPrivateKeyB64: String?,
        payload: String
    ): String? {
        return when {
            payload.startsWith(PREFIX_ECIES) -> {
                val privKey = selfPrivateKeyB64?.let { decodePrivateKey(it) } ?: return null
                runCatching {
                    val body = payload.removePrefix(PREFIX_ECIES)
                    val dotIdx = body.indexOf('.')
                    if (dotIdx <= 0) return null
                    val ephPubBytes = Base64.getUrlDecoder().decode(body.substring(0, dotIdx))
                    val combined = Base64.getUrlDecoder().decode(body.substring(dotIdx + 1))
                    if (combined.size <= GCM_IV_LEN) return null

                    val ephPub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(ephPubBytes))
                    val ka = KeyAgreement.getInstance("ECDH")
                    ka.init(privKey)
                    ka.doPhase(ephPub, true)
                    val sharedSecret = ka.generateSecret()

                    val aesKeyBytes = hkdfSha256(
                        ikm = sharedSecret,
                        salt = "adwan-ecies-salt-v2".toByteArray(Charsets.UTF_8),
                        info = "adwan-sig-v2:$selfUuid".toByteArray(Charsets.UTF_8),
                        length = 32
                    )

                    val iv = combined.copyOfRange(0, GCM_IV_LEN)
                    val cipherBytes = combined.copyOfRange(GCM_IV_LEN, combined.size)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(
                        Cipher.DECRYPT_MODE,
                        SecretKeySpec(aesKeyBytes, "AES"),
                        GCMParameterSpec(GCM_TAG_BITS, iv)
                    )
                    cipher.updateAAD("adwan-v2:$selfUuid".toByteArray(Charsets.UTF_8))
                    String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
                }.getOrNull()
            }
            payload.startsWith(PREFIX_LEGACY) -> decryptForSelf(selfUuid, payload)
            else -> null
        }
    }

    fun encryptForPeer(targetUuid: String, plaintext: String): String {
        val key = SecretKeySpec(sha256("adwan-sig-v1:$targetUuid"), "AES")
        val iv = ByteArray(GCM_IV_LEN).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return PREFIX_LEGACY + Base64.getEncoder().encodeToString(combined)
    }

    fun decryptForSelf(selfUuid: String, payload: String): String? {
        if (!payload.startsWith(PREFIX_LEGACY)) return null
        return runCatching {
            val combined = Base64.getDecoder().decode(payload.removePrefix(PREFIX_LEGACY))
            if (combined.size <= GCM_IV_LEN) return null
            val iv = combined.copyOfRange(0, GCM_IV_LEN)
            val cipherBytes = combined.copyOfRange(GCM_IV_LEN, combined.size)
            val key = SecretKeySpec(sha256("adwan-sig-v1:$selfUuid"), "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    fun redactSecrets(raw: String): String {
        return raw
            .replace(Regex("(apiKey|credential|password|token)=([^&\\s\"']+)", RegexOption.IGNORE_CASE), "$1=***")
            .replace(Regex("\"credential\"\\s*:\\s*\"[^\"]+\""), "\"credential\":\"***\"")
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val prkMac = Mac.getInstance("HmacSHA256")
        prkMac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = prkMac.doFinal(ikm)

        val okmMac = Mac.getInstance("HmacSHA256")
        okmMac.init(SecretKeySpec(prk, "HmacSHA256"))
        val out = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            okmMac.reset()
            okmMac.update(t)
            okmMac.update(info)
            okmMac.update(counter.toByte())
            t = okmMac.doFinal()
            val copyLen = minOf(t.size, length - offset)
            System.arraycopy(t, 0, out, offset, copyLen)
            offset += copyLen
            counter++
        }
        return out
    }

    private fun sha256(input: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
}
