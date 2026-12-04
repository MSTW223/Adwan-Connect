package com.adwan.connect.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.adwan.connect.BuildConfig
import com.adwan.connect.domain.model.SignalingEnvelope
import com.adwan.connect.domain.repository.SignalingRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalSignalingRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : SignalingRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private val _incomingSignals = MutableSharedFlow<SignalingEnvelope>(extraBufferCapacity = 64)
    override val incomingSignals: SharedFlow<SignalingEnvelope> = _incomingSignals.asSharedFlow()

    private val _isHybridServerConnected = MutableStateFlow(false)
    override val isHybridServerConnected: StateFlow<Boolean> = _isHybridServerConnected.asStateFlow()

    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null

    private val wsClient by lazy {
        HttpClient(OkHttp) {
            install(io.ktor.client.plugins.websocket.WebSockets)
        }
    }

    override fun startLocalServer(port: Int) {
        if (server != null) return
        server = embeddedServer(CIO, port = port, host = "0.0.0.0") {
            install(WebSockets) {
                pingPeriodMillis = 15_000
                timeoutMillis = 30_000
                maxFrameSize = Long.MAX_VALUE
                masking = false
            }
            routing {
                webSocket("/signal") {
                    for (frame in incoming) {
                        if (frame is Frame.Text) {
                            val raw = frame.readText()
                            runCatching {
                                json.decodeFromString<SignalingEnvelope>(raw)
                            }.getOrNull()?.let { envelope ->
                                _incomingSignals.emit(envelope)
                            }
                        }
                    }
                }
            }
        }.also { it.start(wait = false) }
    }

    override fun stopLocalServer() {
        runCatching { server?.stop(500, 1000) }
        server = null
    }

    override suspend fun sendSignal(
        targetIp: String,
        targetPort: Int,
        envelope: SignalingEnvelope
    ): Boolean {
        val payload = json.encodeToString(envelope)
        // Prefer direct LAN WebSocket when peer IP is private/reachable; fallback to hybrid remote WSS if internet is available
        val lanSuccess = sendOverWebSocket("ws://$targetIp:$targetPort/signal", payload)
        if (lanSuccess) return true

        if (hasInternetConnectivity() && BuildConfig.REMOTE_SIGNALING_URL.startsWith("wss://")) {
            val remoteSuccess = sendOverWebSocket(BuildConfig.REMOTE_SIGNALING_URL, payload)
            _isHybridServerConnected.value = remoteSuccess
            return remoteSuccess
        }
        return false
    }

    private suspend fun sendOverWebSocket(url: String, payload: String): Boolean {
        return withTimeoutOrNull(4_000L) {
            runCatching {
                wsClient.webSocket(urlString = url) {
                    send(Frame.Text(payload))
                }
                true
            }.getOrDefault(false)
        } ?: false
    }

    private fun hasInternetConnectivity(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
