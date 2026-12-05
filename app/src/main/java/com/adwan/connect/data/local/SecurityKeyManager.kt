package com.adwan.connect.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.adwan.connect.BuildConfig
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
        private const val KEY_FIREBASE_RTDB_URL = "firebase_rtdb_url"
        private const val KEY_FIREBASE_API_KEY = "firebase_api_key"
        private const val KEY_FIREBASE_APP_ID = "firebase_app_id"
        private const val KEY_FIREBASE_PROJECT_ID = "firebase_project_id"
        private const val KEY_FIREBASE_SENDER_ID = "firebase_sender_id"
        private const val KEY_FIREBASE_AUTH_UID = "firebase_auth_uid"
        private const val KEY_FIREBASE_ID_TOKEN = "firebase_id_token"
        private const val KEY_FIREBASE_REFRESH_TOKEN = "firebase_refresh_token"
        private const val KEY_FIREBASE_TOKEN_EXPIRY = "firebase_token_expiry"
        private const val KEY_FCM_TOKEN = "firebase_fcm_token"
        private const val KEY_TURN_URL = "turn_server_url"
        private const val KEY_TURN_USER = "turn_server_user"
        private const val KEY_TURN_PASS = "turn_server_pass"
        private const val KEYSTORE_ALIAS = "adwan_identity_ecdsa_key"
        const val DEFAULT_RING_TIMEOUT_SEC = 45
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

    fun getFirebaseRtdbUrl(): String {
        val saved = securePrefs.getString(KEY_FIREBASE_RTDB_URL, null)?.trim()
        return if (!saved.isNullOrBlank()) saved else BuildConfig.FIREBASE_RTDB_URL
    }

    fun setFirebaseRtdbUrl(url: String) {
        securePrefs.edit().putString(KEY_FIREBASE_RTDB_URL, url.trim().trimEnd('/')).apply()
    }

    fun getFirebaseApiKey(): String {
        val saved = securePrefs.getString(KEY_FIREBASE_API_KEY, null)?.trim()
        return if (!saved.isNullOrBlank()) saved else BuildConfig.FIREBASE_API_KEY
    }

    fun setFirebaseApiKey(apiKey: String) {
        securePrefs.edit().putString(KEY_FIREBASE_API_KEY, apiKey.trim()).apply()
    }

    fun getFirebaseAppId(): String {
        val saved = securePrefs.getString(KEY_FIREBASE_APP_ID, null)?.trim()
        return if (!saved.isNullOrBlank()) saved else BuildConfig.FIREBASE_APP_ID
    }

    fun setFirebaseAppId(appId: String) {
        securePrefs.edit().putString(KEY_FIREBASE_APP_ID, appId.trim()).apply()
    }

    fun getFirebaseProjectId(): String {
        val saved = securePrefs.getString(KEY_FIREBASE_PROJECT_ID, null)?.trim()
        return if (!saved.isNullOrBlank()) saved else BuildConfig.FIREBASE_PROJECT_ID
    }

    fun setFirebaseProjectId(projectId: String) {
        securePrefs.edit().putString(KEY_FIREBASE_PROJECT_ID, projectId.trim()).apply()
    }

    fun getFirebaseSenderId(): String {
        val saved = securePrefs.getString(KEY_FIREBASE_SENDER_ID, null)?.trim()
        return if (!saved.isNullOrBlank()) saved else BuildConfig.FIREBASE_SENDER_ID
    }

    fun setFirebaseSenderId(senderId: String) {
        securePrefs.edit().putString(KEY_FIREBASE_SENDER_ID, senderId.trim()).apply()
    }

    fun getFirebaseAuthSession(): Triple<String, String, Long> {
        val uid = securePrefs.getString(KEY_FIREBASE_AUTH_UID, "") ?: ""
        val token = securePrefs.getString(KEY_FIREBASE_ID_TOKEN, "") ?: ""
        val expiry = securePrefs.getLong(KEY_FIREBASE_TOKEN_EXPIRY, 0L)
        return Triple(uid, token, expiry)
    }

    fun getFirebaseRefreshToken(): String =
        securePrefs.getString(KEY_FIREBASE_REFRESH_TOKEN, "") ?: ""

    fun saveFirebaseAuthSession(uid: String, idToken: String, refreshToken: String, expiresAtMs: Long) {
        securePrefs.edit()
            .putString(KEY_FIREBASE_AUTH_UID, uid)
            .putString(KEY_FIREBASE_ID_TOKEN, idToken)
            .putString(KEY_FIREBASE_REFRESH_TOKEN, refreshToken)
            .putLong(KEY_FIREBASE_TOKEN_EXPIRY, expiresAtMs)
            .apply()
    }

    fun clearFirebaseAuthSession() {
        securePrefs.edit()
            .remove(KEY_FIREBASE_AUTH_UID)
            .remove(KEY_FIREBASE_ID_TOKEN)
            .remove(KEY_FIREBASE_REFRESH_TOKEN)
            .remove(KEY_FIREBASE_TOKEN_EXPIRY)
            .apply()
    }

    fun getFcmToken(): String = securePrefs.getString(KEY_FCM_TOKEN, "") ?: ""

    fun setFcmToken(token: String) {
        securePrefs.edit().putString(KEY_FCM_TOKEN, token.trim()).apply()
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
