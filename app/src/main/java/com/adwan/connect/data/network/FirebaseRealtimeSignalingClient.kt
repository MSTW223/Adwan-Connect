package com.adwan.connect.data.network

import com.adwan.connect.domain.model.SignalingEnvelope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Collections
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Zero-VPS internet & cellular signaling client backed by Firebase Realtime Database
 * over low-latency HTTP/2 Server-Sent Events (SSE) and REST push/cleanup.
 * Does not require google-services.json and works across Wi-Fi and 4G/5G networks.
 */
@Singleton
class FirebaseRealtimeSignalingClient @Inject constructor(
    baseOkHttpClient: OkHttpClient
) {
    companion object {
        private const val SIGNAL_NODE = "adwan_signaling"
        private const val MAX_SEEN_KEYS = 256
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val restClient: OkHttpClient = baseOkHttpClient
    private val sseClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .readTimeout(0L, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val seenPushKeys: MutableSet<String> = Collections.synchronizedSet(
        object : LinkedHashMap<String, Boolean>(MAX_SEEN_KEYS, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean {
                return size > MAX_SEEN_KEYS
            }
        }.keys
    )

    private var listenerJob: Job? = null
    private var activeSseCall: Call? = null

    @Volatile
    private var currentSelfUuid: String = ""

    @Volatile
    private var currentRtdbUrl: String = ""

    private var onSignalReceived: (suspend (SignalingEnvelope) -> Unit)? = null

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        val consoleMatch = Regex("""console\.firebase\.google\.com/project/[^/]+/database/([^/]+)""")
            .find(trimmed)
        if (consoleMatch != null) {
            val dbName = consoleMatch.groupValues[1]
            return "https://$dbName.firebaseio.com"
        }
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun startListening(
        rtdbBaseUrl: String,
        selfUuid: String,
        onSignal: suspend (SignalingEnvelope) -> Unit
    ) {
        val normalized = normalizeBaseUrl(rtdbBaseUrl)
        currentSelfUuid = selfUuid
        currentRtdbUrl = normalized
        onSignalReceived = onSignal

        listenerJob?.cancel()
        runCatching { activeSseCall?.cancel() }
        activeSseCall = null

        if (normalized.isBlank() || selfUuid.isBlank()) {
            _isConnected.value = false
            return
        }

        listenerJob = scope.launch {
            var backoffMs = 1_500L
            while (isActive) {
                try {
                    val inboxUrl = "$normalized/$SIGNAL_NODE/$selfUuid.json"
                    val request = Request.Builder()
                        .url(inboxUrl)
                        .header("Accept", "text/event-stream")
                        .header("Cache-Control", "no-cache")
                        .get()
                        .build()

                    val call = sseClient.newCall(request)
                    activeSseCall = call
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            _isConnected.value = false
                        } else {
                            _isConnected.value = true
                            backoffMs = 1_500L
                            val body = response.body
                            if (body != null) {
                                val reader = BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8))
                                var eventName = ""
                                val dataBuilder = StringBuilder()

                                while (isActive) {
                                    val line = reader.readLine() ?: break
                                    when {
                                        line.startsWith("event:") -> {
                                            eventName = line.substringAfter("event:").trim()
                                        }
                                        line.startsWith("data:") -> {
                                            dataBuilder.append(line.substringAfter("data:").trim())
                                        }
                                        line.isEmpty() -> {
                                            if (dataBuilder.isNotEmpty()) {
                                                handleSseEvent(
                                                    baseUrl = normalized,
                                                    selfUuid = selfUuid,
                                                    eventName = eventName,
                                                    rawData = dataBuilder.toString()
                                                )
                                            }
                                            eventName = ""
                                            dataBuilder.clear()
                                        }
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    _isConnected.value = false
                }
                if (!isActive) break
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
            }
        }
    }

    fun forceReconnect() {
        val cb = onSignalReceived ?: return
        if (currentRtdbUrl.isNotBlank() && currentSelfUuid.isNotBlank()) {
            startListening(currentRtdbUrl, currentSelfUuid, cb)
        }
    }

    fun stopListening() {
        listenerJob?.cancel()
        listenerJob = null
        runCatching { activeSseCall?.cancel() }
        activeSseCall = null
        _isConnected.value = false
    }

    suspend fun publishSignal(
        rtdbBaseUrl: String,
        targetUuid: String,
        envelope: SignalingEnvelope
    ): Boolean = withContext(Dispatchers.IO) {
        val normalized = normalizeBaseUrl(rtdbBaseUrl)
        if (normalized.isBlank() || targetUuid.isBlank()) return@withContext false

        runCatching {
            val payload = json.encodeToString(envelope).toRequestBody(jsonMediaType)
            val url = "$normalized/$SIGNAL_NODE/$targetUuid.json"
            val request = Request.Builder()
                .url(url)
                .post(payload)
                .build()
            restClient.newCall(request).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private suspend fun handleSseEvent(
        baseUrl: String,
        selfUuid: String,
        eventName: String,
        rawData: String
    ) {
        if (eventName != "put" && eventName != "patch") return
        val root = runCatching { json.parseToJsonElement(rawData) as? JsonObject }.getOrNull() ?: return
        val path = root["path"]?.toString()?.trim('"') ?: "/"
        val dataElement = root["data"] ?: return
        if (dataElement !is JsonObject) return

        if (path == "/" || path.isBlank()) {
            for ((pushKey, value) in dataElement) {
                emitAndCleanup(baseUrl, selfUuid, pushKey, value)
            }
        } else {
            val pushKey = path.trimStart('/').substringBefore('/')
            if (pushKey.isNotBlank()) {
                emitAndCleanup(baseUrl, selfUuid, pushKey, dataElement)
            }
        }
    }

    private suspend fun emitAndCleanup(
        baseUrl: String,
        selfUuid: String,
        pushKey: String,
        element: JsonElement
    ) {
        if (element !is JsonObject) return
        if (!seenPushKeys.add(pushKey)) return

        val envelope = runCatching {
            json.decodeFromJsonElement<SignalingEnvelope>(element)
        }.getOrNull()

        if (envelope != null) {
            onSignalReceived?.invoke(envelope)
        }

        scope.launch {
            runCatching {
                val deleteReq = Request.Builder()
                    .url("$baseUrl/$SIGNAL_NODE/$selfUuid/$pushKey.json")
                    .delete()
                    .build()
                restClient.newCall(deleteReq).execute().close()
            }
        }
    }
}
