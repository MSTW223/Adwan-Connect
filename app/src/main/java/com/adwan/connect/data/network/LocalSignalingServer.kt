package com.adwan.connect.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.adwan.connect.BuildConfig
import com.adwan.connect.data.local.SecurityKeyManager
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.FirebaseStatus
import com.adwan.connect.domain.model.SignalingEnvelope
import com.adwan.connect.domain.repository.SignalingRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

@Singleton
class LocalSignalingRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keyManager: SecurityKeyManager,
    private val firebaseClient: FirebaseRealtimeSignalingClient,
    private val authAndFcmManager: FirebaseAuthAndFcmManager
) : SignalingRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val connectivityManager by lazy {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    private val _incomingSignals = MutableSharedFlow<SignalingEnvelope>(extraBufferCapacity = 64)
    override val incomingSignals: SharedFlow<SignalingEnvelope> = _incomingSignals.asSharedFlow()

    private val _isHybridServerConnected = MutableStateFlow(false)
    override val isHybridServerConnected: StateFlow<Boolean> = _isHybridServerConnected.asStateFlow()

    private val _activeConnectionRoute = MutableStateFlow(ConnectionRoute.LAN_LOCAL)
    override val activeConnectionRoute: StateFlow<ConnectionRoute> = _activeConnectionRoute.asStateFlow()

    private val _networkChangeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    override val networkChangeEvents: SharedFlow<Unit> = _networkChangeEvents.asSharedFlow()

    override val firebaseStatus: StateFlow<FirebaseStatus> = authAndFcmManager.status

    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null
    private var activeSelfUuid: String = ""
    private var networkCallbackRegistered = false
    private val relayPreferredPeers = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private val wsClient by lazy {
        HttpClient(OkHttp) {
            install(io.ktor.client.plugins.websocket.WebSockets)
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            relayPreferredPeers.clear()
            refreshRouteBaseline()
            firebaseClient.forceReconnect()
            _networkChangeEvents.tryEmit(Unit)
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            refreshRouteBaseline(capabilities)
        }

        override fun onLost(network: Network) {
            relayPreferredPeers.clear()
            refreshRouteBaseline()
            _networkChangeEvents.tryEmit(Unit)
        }
    }

    override fun startLocalServer(port: Int) {
        registerNetworkCallbackIfNeeded()
        if (server != null) return
        server = embeddedServer(CIO, port = port, host = "0.0.0.0") {
            install(WebSockets) {
                pingPeriod = 15.seconds
                timeout = 30.seconds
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
                                _activeConnectionRoute.value = ConnectionRoute.LAN_LOCAL
                                relayPreferredPeers.remove(envelope.senderUuid)
                                _incomingSignals.emit(envelope)
                            }
                        }
                    }
                }
            }
        }.also { it.start(wait = false) }
        refreshRouteBaseline()
    }

    override fun startFirebaseSignaling(selfUuid: String) {
        activeSelfUuid = selfUuid
        val rtdbUrl = keyManager.getFirebaseRtdbUrl()
        if (rtdbUrl.isBlank()) {
            firebaseClient.stopListening()
            _isHybridServerConnected.value = false
            return
        }
        firebaseClient.startListening(rtdbUrl, selfUuid) { envelope ->
            if (!isWifiOrLanConnected()) {
                _activeConnectionRoute.value = ConnectionRoute.INTERNET_RELAY
            } else if (_activeConnectionRoute.value == ConnectionRoute.OFFLINE) {
                _activeConnectionRoute.value = ConnectionRoute.INTERNET_RELAY
            }
            _isHybridServerConnected.value = true
            _incomingSignals.emit(envelope)
        }
        _isHybridServerConnected.value = firebaseClient.isConnected.value
    }

    override fun reloadFirebaseSignaling() {
        if (activeSelfUuid.isNotBlank()) {
            startFirebaseSignaling(activeSelfUuid)
        }
    }

    override suspend fun registerDevicePresence(
        selfUuid: String,
        displayName: String,
        localIp: String,
        fcmToken: String?
    ) {
        val rtdbUrl = keyManager.getFirebaseRtdbUrl()
        if (rtdbUrl.isBlank()) return
        val resolvedFcm = fcmToken ?: authAndFcmManager.fetchFcmTokenIfAvailable()
        firebaseClient.registerUserPresence(
            rtdbBaseUrl = rtdbUrl,
            selfUuid = selfUuid,
            displayName = displayName,
            localIp = localIp,
            fcmToken = resolvedFcm
        )
    }

    override fun stopLocalServer() {
        runCatching { server?.stop(500, 1000) }
        server = null
        firebaseClient.stopListening()
        if (networkCallbackRegistered) {
            runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
            networkCallbackRegistered = false
        }
    }

    override suspend fun sendSignal(
        targetIp: String,
        targetPort: Int,
        envelope: SignalingEnvelope
    ): Boolean {
        val payload = json.encodeToString(envelope)

        // Priority 1: Direct LAN WebSocket signaling when both peers share Wi-Fi / Hotspot
        val cleanIp = targetIp.trim()
        val canTryLan = isWifiOrLanConnected() &&
            !relayPreferredPeers.contains(envelope.targetUuid) &&
            cleanIp.isNotBlank() &&
            cleanIp != "0.0.0.0" &&
            !cleanIp.startsWith("firebase:")

        if (canTryLan) {
            val lanSuccess = sendOverWebSocket(
                url = "ws://$cleanIp:$targetPort/signal",
                payload = payload,
                timeoutMs = 1_200L
            )
            if (lanSuccess) {
                _activeConnectionRoute.value = ConnectionRoute.LAN_LOCAL
                return true
            }
        }

        // Priority 2: Free Internet / 4G / 5G relay via Firebase Realtime Database
        if (hasInternetConnectivity()) {
            val rtdbUrl = keyManager.getFirebaseRtdbUrl()
            if (rtdbUrl.isNotBlank()) {
                val firebaseOk = firebaseClient.publishSignal(rtdbUrl, envelope.targetUuid, envelope)
                if (firebaseOk) {
                    if (canTryLan) {
                        relayPreferredPeers.add(envelope.targetUuid)
                    }
                    _activeConnectionRoute.value = ConnectionRoute.INTERNET_RELAY
                    _isHybridServerConnected.value = true
                    return true
                }
            }

            // Priority 3: Optional custom external WebSocket if explicitly configured
            if (
                !BuildConfig.REMOTE_SIGNALING_URL.contains(".example") &&
                BuildConfig.REMOTE_SIGNALING_URL.startsWith("wss://")
            ) {
                val remoteSuccess = sendOverWebSocket(BuildConfig.REMOTE_SIGNALING_URL, payload, 4_000L)
                _isHybridServerConnected.value = remoteSuccess
                if (remoteSuccess) {
                    _activeConnectionRoute.value = ConnectionRoute.INTERNET_RELAY
                }
                return remoteSuccess
            }
        }

        return false
    }

    private suspend fun sendOverWebSocket(url: String, payload: String, timeoutMs: Long): Boolean {
        return withTimeoutOrNull(timeoutMs) {
            runCatching {
                wsClient.webSocket(urlString = url) {
                    send(Frame.Text(payload))
                }
                true
            }.getOrDefault(false)
        } ?: false
    }

    private fun registerNetworkCallbackIfNeeded() {
        if (networkCallbackRegistered) return
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        }
    }

    private fun refreshRouteBaseline(explicitCaps: NetworkCapabilities? = null) {
        val caps = explicitCaps ?: connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
        _activeConnectionRoute.value = when {
            caps == null -> ConnectionRoute.OFFLINE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> ConnectionRoute.LAN_LOCAL
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> ConnectionRoute.INTERNET_RELAY
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> ConnectionRoute.INTERNET_RELAY
            else -> ConnectionRoute.OFFLINE
        }
    }

    private fun isWifiOrLanConnected(): Boolean {
        val caps = connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun hasInternetConnectivity(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
