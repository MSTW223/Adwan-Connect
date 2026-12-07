package com.adwan.connect.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.adwan.connect.core.network.SignalCryptoHelper
import com.adwan.connect.core.webrtc.TurnConfigValidator
import com.adwan.connect.domain.model.SignalingProviderType
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecurityKeyManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val PREFS_NAME = "adwan_secure_prefs"
        private const val KEY_DEVICE_UUID = "device_uuid"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_AVATAR_URI = "avatar_uri"
        private const val KEY_DB_PASSPHRASE_HEX = "db_passphrase_hex"
        private const val KEY_VIDEO_PRESET = "video_preset"
        private const val KEY_THERMAL_GUARD = "thermal_guard_enabled"
        private const val KEY_RING_TIMEOUT_SEC = "ring_timeout_sec"
        private const val KEY_BACKGROUND_LAN_SERVICE = "background_lan_service"
        private const val KEY_LOCAL_CALLING_ENABLED = "local_calling_enabled"
        private const val KEY_STUN_ENABLED = "stun_enabled"
        private const val KEY_STUN_URL = "stun_server_url"
        private const val KEY_TURN_ENABLED = "turn_enabled"
        private const val KEY_TURN_URL = "turn_server_url"
        private const val KEY_TURN_USER = "turn_server_user"
        private const val KEY_TURN_PASS = "turn_server_pass"
        private const val KEY_INTERNET_RELAY_ENABLED = "internet_relay_enabled"
        private const val KEY_SIGNALING_PROVIDER = "signaling_provider"
        private const val KEY_CUSTOM_WSS_URL = "custom_wss_url"
        private const val KEY_SIG_ECIES_PUB = "sig_ecies_pub_b64"
        private const val KEY_SIG_ECIES_PRIV = "sig_ecies_priv_b64"
        private const val KEY_CODE_VERSION = "invite_code_version"
        private const val KEYSTORE_ALIAS = "adwan_identity_ecdsa_key"
        const val DEFAULT_RING_TIMEOUT_SEC = 45
        const val DEFAULT_STUN_URL = "stun:stun.l.google.com:19302"
    }

    private val masterKey: MasterKey by lazy {
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    private val securePrefs by lazy {
        EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun getOrCreateDeviceUuid(): String {
        val existing = securePrefs.getString(KEY_DEVICE_UUID, null)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        securePrefs.edit().putString(KEY_DEVICE_UUID, generated).apply()
        return generated
    }

    @Synchronized
    fun getOrCreateSignalingKeyPair(): Pair<String, String> {
        val pub = securePrefs.getString(KEY_SIG_ECIES_PUB, null)
        val priv = securePrefs.getString(KEY_SIG_ECIES_PRIV, null)
        if (!pub.isNullOrBlank() && !priv.isNullOrBlank()) {
            return pub to priv
        }
        val (newPub, newPriv) = SignalCryptoHelper.generateEcP256KeyPair()
        securePrefs.edit()
            .putString(KEY_SIG_ECIES_PUB, newPub)
            .putString(KEY_SIG_ECIES_PRIV, newPriv)
            .apply()
        return newPub to newPriv
    }

    fun getSignalingPublicKeyBase64(): String = getOrCreateSignalingKeyPair().first

    fun getSignalingPrivateKeyBase64(): String = getOrCreateSignalingKeyPair().second

    @Synchronized
    fun rotateSignalingKeyPair(): Int {
        val (newPub, newPriv) = SignalCryptoHelper.generateEcP256KeyPair()
        val nextVersion = getConnectionCodeVersion() + 1
        securePrefs.edit()
            .putString(KEY_SIG_ECIES_PUB, newPub)
            .putString(KEY_SIG_ECIES_PRIV, newPriv)
            .putInt(KEY_CODE_VERSION, nextVersion)
            .apply()
        return nextVersion
    }

    fun getConnectionCodeVersion(): Int =
        securePrefs.getInt(KEY_CODE_VERSION, 1).coerceAtLeast(1)

    fun getDisplayName(): String =
        securePrefs.getString(KEY_DISPLAY_NAME, android.os.Build.MODEL ?: "Adwan User") ?: "Adwan User"

    fun setDisplayName(name: String) {
        securePrefs.edit().putString(KEY_DISPLAY_NAME, name.trim()).apply()
    }

    fun getAvatarUri(): String? = securePrefs.getString(KEY_AVATAR_URI, null)

    fun setAvatarUri(uri: String?) {
        securePrefs.edit().putString(KEY_AVATAR_URI, uri).apply()
    }

    fun getVideoPresetName(): String =
        securePrefs.getString(KEY_VIDEO_PRESET, "FHD_1080P") ?: "FHD_1080P"

    fun setVideoPresetName(preset: String) {
        securePrefs.edit().putString(KEY_VIDEO_PRESET, preset).apply()
    }

    fun isThermalGuardEnabled(): Boolean =
        securePrefs.getBoolean(KEY_THERMAL_GUARD, true)

    fun setThermalGuardEnabled(enabled: Boolean) {
        securePrefs.edit().putBoolean(KEY_THERMAL_GUARD, enabled).apply()
    }

    fun getRingingTimeoutSec(): Int =
        securePrefs.getInt(KEY_RING_TIMEOUT_SEC, DEFAULT_RING_TIMEOUT_SEC).coerceIn(15, 90)

    fun setRingingTimeoutSec(seconds: Int) {
        securePrefs.edit().putInt(KEY_RING_TIMEOUT_SEC, seconds.coerceIn(15, 90)).apply()
    }

    fun isBackgroundLanServiceEnabled(): Boolean =
        securePrefs.getBoolean(KEY_BACKGROUND_LAN_SERVICE, true)

    fun setBackgroundLanServiceEnabled(enabled: Boolean) {
        securePrefs.edit().putBoolean(KEY_BACKGROUND_LAN_SERVICE, enabled).apply()
    }

    fun isLocalCallingEnabled(): Boolean =
        securePrefs.getBoolean(KEY_LOCAL_CALLING_ENABLED, true)

    fun setLocalCallingEnabled(enabled: Boolean) {
        securePrefs.edit().putBoolean(KEY_LOCAL_CALLING_ENABLED, enabled).apply()
    }

    fun isStunEnabled(): Boolean =
        securePrefs.getBoolean(KEY_STUN_ENABLED, true)

    fun setStunEnabled(enabled: Boolean) {
        securePrefs.edit().putBoolean(KEY_STUN_ENABLED, enabled).apply()
    }

    fun getStunUrl(): String {
        val saved = securePrefs.getString(KEY_STUN_URL, null)?.trim()
        return if (!saved.isNullOrBlank()) saved else TurnConfigValidator.DEFAULT_STUN_LIST_TEXT
    }

    fun setStunUrl(url: String) {
        securePrefs.edit().putString(KEY_STUN_URL, url.trim()).apply()
    }

    fun isTurnEnabled(): Boolean =
        securePrefs.getBoolean(KEY_TURN_ENABLED, false)

    fun setTurnEnabled(enabled: Boolean) {
        securePrefs.edit().putBoolean(KEY_TURN_ENABLED, enabled).apply()
    }

    fun getTurnUrl(): String = securePrefs.getString(KEY_TURN_URL, "")?.trim() ?: ""

    fun setTurnUrl(url: String) {
        securePrefs.edit().putString(KEY_TURN_URL, url.trim()).apply()
    }

    fun getTurnUsername(): String = securePrefs.getString(KEY_TURN_USER, "")?.trim() ?: ""

    fun setTurnUsername(username: String) {
        securePrefs.edit().putString(KEY_TURN_USER, username.trim()).apply()
    }

    fun getTurnPassword(): String = securePrefs.getString(KEY_TURN_PASS, "") ?: ""

    fun setTurnPassword(password: String) {
        securePrefs.edit().putString(KEY_TURN_PASS, password).apply()
    }

    fun isInternetRelayEnabled(): Boolean =
        securePrefs.getBoolean(KEY_INTERNET_RELAY_ENABLED, true)

    fun setInternetRelayEnabled(enabled: Boolean) {
        securePrefs.edit().putBoolean(KEY_INTERNET_RELAY_ENABLED, enabled).apply()
    }

    fun getSignalingProvider(): SignalingProviderType {
        val raw = securePrefs.getString(KEY_SIGNALING_PROVIDER, SignalingProviderType.AUTO_HYBRID.name)
        return runCatching { SignalingProviderType.valueOf(raw ?: SignalingProviderType.AUTO_HYBRID.name) }
            .getOrDefault(SignalingProviderType.AUTO_HYBRID)
    }

    fun setSignalingProvider(provider: SignalingProviderType) {
        securePrefs.edit().putString(KEY_SIGNALING_PROVIDER, provider.name).apply()
    }

    fun getCustomWssUrl(): String =
        securePrefs.getString(KEY_CUSTOM_WSS_URL, "")?.trim() ?: ""

    fun setCustomWssUrl(url: String) {
        securePrefs.edit().putString(KEY_CUSTOM_WSS_URL, url.trim()).apply()
    }

    /**
     * Resets only network/ICE settings while strictly preserving identity, contacts, keys, and chat DB.
     */
    fun resetNetworkSettings() {
        securePrefs.edit()
            .putBoolean(KEY_LOCAL_CALLING_ENABLED, true)
            .putBoolean(KEY_INTERNET_RELAY_ENABLED, true)
            .putBoolean(KEY_STUN_ENABLED, true)
            .putString(KEY_STUN_URL, TurnConfigValidator.DEFAULT_STUN_LIST_TEXT)
            .putBoolean(KEY_TURN_ENABLED, false)
            .putString(KEY_TURN_URL, "")
            .putString(KEY_TURN_USER, "")
            .putString(KEY_TURN_PASS, "")
            .putString(KEY_SIGNALING_PROVIDER, SignalingProviderType.AUTO_HYBRID.name)
            .putString(KEY_CUSTOM_WSS_URL, "")
            .apply()
    }

    fun getOrCreateSqlCipherPassphrase(): ByteArray {
        val existingHex = securePrefs.getString(KEY_DB_PASSPHRASE_HEX, null)
        if (!existingHex.isNullOrBlank()) {
            return existingHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        }
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val hex = bytes.joinToString("") { "%02x".format(it) }
        securePrefs.edit().putString(KEY_DB_PASSPHRASE_HEX, hex).apply()
        return bytes
    }

    fun getIdentityFingerprint(): String {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!ks.containsAlias(KEYSTORE_ALIAS)) {
            val kpg = KeyPairGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_EC,
                "AndroidKeyStore"
            )
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            )
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
            kpg.initialize(spec)
            kpg.generateKeyPair()
        }
        val cert = ks.getCertificate(KEYSTORE_ALIAS)
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.publicKey.encoded)
        return digest.take(16).joinToString(":") { "%02X".format(it) }
    }
}
