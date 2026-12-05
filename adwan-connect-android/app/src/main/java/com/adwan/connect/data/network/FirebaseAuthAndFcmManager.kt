package com.adwan.connect.data.network

import android.content.Context
import com.adwan.connect.data.local.SecurityKeyManager
import com.adwan.connect.domain.model.FirebaseStatus
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Coordinates programmatic FirebaseApp initialization (works with or without google-services.json),
 * Firebase Anonymous Auth token acquisition/refresh, and FCM device token retrieval.
 * Never embeds admin credentials or service account secrets inside the APK.
 */
@Singleton
class FirebaseAuthAndFcmManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keyManager: SecurityKeyManager,
    private val okHttpClient: OkHttpClient
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val _status = MutableStateFlow(
        FirebaseStatus(
            rtdbConfigured = keyManager.getFirebaseRtdbUrl().isNotBlank()
        )
    )
    val status: StateFlow<FirebaseStatus> = _status.asStateFlow()

    @Synchronized
    fun ensureFirebaseAppInitialized(): Boolean {
        if (FirebaseApp.getApps(context).isNotEmpty()) {
            return true
        }
        val apiKey = keyManager.getFirebaseApiKey()
        val appId = keyManager.getFirebaseAppId()
        val projectId = keyManager.getFirebaseProjectId()
        val rtdbUrl = normalizeRtdbUrl(keyManager.getFirebaseRtdbUrl())
        val senderId = keyManager.getFirebaseSenderId()

        if (apiKey.isBlank() || appId.isBlank() || projectId.isBlank()) {
            return false
        }

        return runCatching {
            val builder = FirebaseOptions.Builder()
                .setApiKey(apiKey)
                .setApplicationId(appId)
                .setProjectId(projectId)
            if (rtdbUrl.isNotBlank()) builder.setDatabaseUrl(rtdbUrl)
            if (senderId.isNotBlank()) builder.setGcmSenderId(senderId)
            FirebaseApp.initializeApp(context, builder.build())
            true
        }.getOrDefault(false)
    }

    suspend fun getValidIdToken(forceRefresh: Boolean = false): String? = withContext(Dispatchers.IO) {
        val sdkReady = ensureFirebaseAppInitialized()
        if (sdkReady) {
            val sdkToken = authenticateWithFirebaseAuthSdk(forceRefresh)
            if (!sdkToken.isNullOrBlank()) {
                return@withContext sdkToken
            }
        }

        // Fallback to Firebase Auth REST IdentityToolkit when only Web API key + RTDB URL are provided
        val apiKey = keyManager.getFirebaseApiKey()
        if (apiKey.isBlank()) {
            updateStatus(
                rtdbConfigured = keyManager.getFirebaseRtdbUrl().isNotBlank(),
                sdkInitialized = sdkReady,
                isAuthenticated = false,
                lastError = _status.value.lastError
            )
            return@withContext null
        }

        val (savedUid, savedToken, expiryMs) = keyManager.getFirebaseAuthSession()
        val now = System.currentTimeMillis()
        if (!forceRefresh && savedToken.isNotBlank() && expiryMs > now + 60_000L) {
            updateStatus(
                rtdbConfigured = keyManager.getFirebaseRtdbUrl().isNotBlank(),
                sdkInitialized = sdkReady,
                isAuthenticated = true,
                firebaseUid = savedUid,
                lastError = null
            )
            return@withContext savedToken
        }

        val refreshToken = keyManager.getFirebaseRefreshToken()
        if (refreshToken.isNotBlank()) {
            val refreshed = refreshIdTokenRest(apiKey, refreshToken)
            if (refreshed != null) return@withContext refreshed
        }

        signInAnonymouslyRest(apiKey, sdkReady)
    }

    suspend fun fetchFcmTokenIfAvailable(): String? = withContext(Dispatchers.IO) {
        val sdkReady = ensureFirebaseAppInitialized()
        if (!sdkReady) {
            return@withContext keyManager.getFcmToken().ifBlank { null }
        }
        val token = suspendCancellableCoroutine<String?> { cont ->
            runCatching {
                FirebaseMessaging.getInstance().token
                    .addOnSuccessListener { tok ->
                        if (cont.isActive) cont.resume(tok)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }
        if (!token.isNullOrBlank()) {
            keyManager.setFcmToken(token)
            _status.value = _status.value.copy(hasFcmToken = true)
        }
        token ?: keyManager.getFcmToken().ifBlank { null }
    }

    fun reportRtdbState(connected: Boolean, errorMessage: String? = null) {
        _status.value = _status.value.copy(
            rtdbConfigured = keyManager.getFirebaseRtdbUrl().isNotBlank(),
            rtdbConnected = connected,
            lastError = errorMessage
        )
    }

    private suspend fun authenticateWithFirebaseAuthSdk(forceRefresh: Boolean): String? {
        val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull() ?: return null
        val user = auth.currentUser ?: suspendCancellableCoroutine { cont ->
            auth.signInAnonymously()
                .addOnSuccessListener { res ->
                    if (cont.isActive) cont.resume(res.user)
                }
                .addOnFailureListener { e ->
                    updateStatus(
                        rtdbConfigured = keyManager.getFirebaseRtdbUrl().isNotBlank(),
                        sdkInitialized = true,
                        isAuthenticated = false,
                        lastError = e.localizedMessage
                    )
                    if (cont.isActive) cont.resume(null)
                }
        } ?: return null

        val token = suspendCancellableCoroutine<String?> { cont ->
            user.getIdToken(forceRefresh)
                .addOnSuccessListener { res -> if (cont.isActive) cont.resume(res.token) }
                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        }
        if (!token.isNullOrBlank()) {
            keyManager.saveFirebaseAuthSession(user.uid, token, "", System.currentTimeMillis() + 50 * 60_000L)
            updateStatus(
                rtdbConfigured = keyManager.getFirebaseRtdbUrl().isNotBlank(),
                sdkInitialized = true,
                isAuthenticated = true,
                firebaseUid = user.uid,
                lastError = null
            )
        }
        return token
    }

    private fun signInAnonymouslyRest(apiKey: String, sdkReady: Boolean): String? {
        return runCatching {
            val reqBody = """{"returnSecureToken":true}""".toRequestBody(jsonMediaType)
            val request = Request.Builder()
                .url("https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=$apiKey")
                .post(reqBody)
                .build()
            okHttpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = parseGoogleError(raw) ?: "Auth HTTP ${resp.code}"
                    updateStatus(
                        rtdbConfigured = keyManager.getFirebaseRtdbUrl().isNotBlank(),
                        sdkInitialized = sdkReady,
                        isAuthenticated = false,
                        lastError = msg
                    )
                    return@use null
                }
                val json = JSONObject(raw)
                val idToken = json.optString("idToken")
                val refreshToken = json.optString("refreshToken")
                val uid = json.optString("localId")
                val expiresInSec = json.optString("expiresIn").toLongOrNull() ?: 3600L
                val expiresAt = System.currentTimeMillis() + expiresInSec * 1000L
                if (idToken.isNotBlank()) {
                    keyManager.saveFirebaseAuthSession(uid, idToken, refreshToken, expiresAt)
                    updateStatus(
                        rtdbConfigured = keyManager.getFirebaseRtdbUrl().isNotBlank(),
                        sdkInitialized = sdkReady,
                        isAuthenticated = true,
                        firebaseUid = uid,
                        lastError = null
                    )
                    idToken
                } else {
                    null
                }
            }
        }.getOrElse { err ->
            updateStatus(
                rtdbConfigured = keyManager.getFirebaseRtdbUrl().isNotBlank(),
                sdkInitialized = sdkReady,
                isAuthenticated = false,
                lastError = err.localizedMessage
            )
            null
        }
    }

    private fun refreshIdTokenRest(apiKey: String, refreshToken: String): String? {
        return runCatching {
            val bodyJson = JSONObject().apply {
                put("grant_type", "refresh_token")
                put("refresh_token", refreshToken)
            }
            val request = Request.Builder()
                .url("https://securetoken.googleapis.com/v1/token?key=$apiKey")
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .build()
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                val idToken = json.optString("id_token")
                val newRefresh = json.optString("refresh_token", refreshToken)
                val uid = json.optString("user_id")
                val expiresInSec = json.optString("expires_in").toLongOrNull() ?: 3600L
                if (idToken.isNotBlank()) {
                    keyManager.saveFirebaseAuthSession(
                        uid,
                        idToken,
                        newRefresh,
                        System.currentTimeMillis() + expiresInSec * 1000L
                    )
                    idToken
                } else null
            }
        }.getOrNull()
    }

    private fun parseGoogleError(raw: String): String? = runCatching {
        JSONObject(raw).optJSONObject("error")?.optString("message")
    }.getOrNull()

    private fun updateStatus(
        rtdbConfigured: Boolean,
        sdkInitialized: Boolean,
        isAuthenticated: Boolean,
        firebaseUid: String = _status.value.firebaseUid,
        lastError: String?
    ) {
        _status.value = _status.value.copy(
            rtdbConfigured = rtdbConfigured,
            sdkInitialized = sdkInitialized,
            isAuthenticated = isAuthenticated,
            firebaseUid = firebaseUid,
            hasFcmToken = keyManager.getFcmToken().isNotBlank(),
            lastError = lastError
        )
    }

    private fun normalizeRtdbUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        val consoleMatch = Regex("""console\.firebase\.google\.com/project/[^/]+/database/([^/]+)""")
            .find(trimmed)
        return if (consoleMatch != null) {
            "https://${consoleMatch.groupValues[1]}.firebaseio.com"
        } else trimmed
    }
}
