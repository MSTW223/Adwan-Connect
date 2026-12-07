package com.adwan.connect.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.adwan.connect.BuildConfig
import com.adwan.connect.core.network.RemoteSignalingTransport
import com.adwan.connect.core.network.ReplayProtectionGuard
import com.adwan.connect.core.network.SignalCryptoHelper
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.SignalingEnvelope
import com.adwan.connect.domain.model.SignalingProviderType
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

internal data class MqttInboundPacket(
    val packetType: Int,
    val topic: String = "",
    val payload: ByteArray = ByteArray(0),
    val connAckCode: Int = -1
)

internal object MqttWsCodec {
    const val TYPE_CONNACK = 0x20
    const val TYPE_PUBLISH = 0x30
    const val TYPE_SUBACK = 0x90
    const val TYPE_PINGRESP = 0xD0

    fun buildConnectPacket(clientId: String, keepAliveSec: Int = 60): ByteArray {
        val body = ByteArrayOutputStream()
        writeUtf8(body, "MQTT")
        body.write(0x04) // MQTT 3.1.1
        body.write(0x02) // Clean Session
        body.write((keepAliveSec shr 8) and 0xFF)
        body.write(keepAliveSec and 0xFF)
        writeUtf8(body, clientId.take(23))
        return wrapPacket(0x10, body.toByteArray())
    }

    fun buildSubscribePacket(packetId: Int, topic: String): ByteArray {
        val body = ByteArrayOutputStream()
        body.write((packetId shr 8) and 0xFF)
        body.write(packetId and 0xFF)
        writeUtf8(body, topic)
        body.write(0x00) // QoS 0
        return wrapPacket(0x82, body.toByteArray())
    }

    fun buildPublishPacket(topic: String, payload: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        writeUtf8(body, topic)
        body.write(payload)
        return wrapPacket(0x30, body.toByteArray())
    }

    fun buildPingReqPacket(): ByteArray = byteArrayOf(0xC0.toByte(), 0x00)

    fun decodeFrames(streamBuffer: ByteArrayOutputStream): List<MqttInboundPacket> {
        val out = mutableListOf<MqttInboundPacket>()
        val raw = streamBuffer.toByteArray()
        var offset = 0

        while (offset + 2 <= raw.size) {
            val header = raw[offset].toInt() and 0xFF
            var multiplier = 1
            var remainingLength = 0
            var idx = offset + 1
            var varIntComplete = false

            while (idx < raw.size) {
                val encodedByte = raw[idx].toInt() and 0xFF
                remainingLength += (encodedByte and 0x7F) * multiplier
                idx++
                if ((encodedByte and 0x80) == 0) {
                    varIntComplete = true
                    break
                }
                multiplier *= 128
                if (multiplier > 128 * 128 * 128) {
                    streamBuffer.reset()
                    return out
                }
            }

            if (!varIntComplete || idx + remainingLength > raw.size) {
                break
            }

            val bodyStart = idx
            val bodyEnd = idx + remainingLength
            val packetType = header and 0xF0

            when (packetType) {
                TYPE_CONNACK -> {
                    val code = if (remainingLength >= 2) (raw[bodyStart + 1].toInt() and 0xFF) else -1
                    out.add(MqttInboundPacket(packetType = TYPE_CONNACK, connAckCode = code))
                }
                TYPE_PUBLISH -> {
                    if (remainingLength >= 2) {
                        val topicLen = ((raw[bodyStart].toInt() and 0xFF) shl 8) or
                            (raw[bodyStart + 1].toInt() and 0xFF)
                        var cursor = bodyStart + 2
                        if (cursor + topicLen <= bodyEnd) {
                            val topic = String(raw, cursor, topicLen, Charsets.UTF_8)
                            cursor += topicLen
                            val qos = (header shr 1) and 0x03
                            if (qos > 0 && cursor + 2 <= bodyEnd) {
                                cursor += 2
                            }
                            val payload = if (cursor <= bodyEnd) {
                                raw.copyOfRange(cursor, bodyEnd)
                            } else {
                                ByteArray(0)
                            }
                            out.add(MqttInboundPacket(packetType = TYPE_PUBLISH, topic = topic, payload = payload))
                        }
                    }
                }
                TYPE_SUBACK, TYPE_PINGRESP -> {
                    out.add(MqttInboundPacket(packetType = packetType))
                }
            }
            offset = bodyEnd
        }

        if (offset > 0) {
            streamBuffer.reset()
            if (offset < raw.size) {
                streamBuffer.write(raw, offset, raw.size - offset)
            }
        }
        return out
    }

    private fun wrapPacket(headerByte: Int, body: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(body.size + 5)
        out.write(headerByte)
        var x = body.size
        do {
            var digit = x % 128
            x /= 128
            if (x > 0) digit = digit or 0x80
            out.write(digit)
        } while (x > 0)
        out.write(body)
        return out.toByteArray()
    }

    private fun writeUtf8(out: ByteArrayOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        out.write((bytes.size shr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }
}

@Singleton
class LocalSignalingRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : SignalingRepository, RemoteSignalingTransport {

    companion object {
        private val PUBLIC_MQTT_WSS_BROKERS = listOf(
            "wss://broker.emqx.io:8084/mqtt",
            "wss://test.mosquitto.org:8081/mqtt"
        )
    }

    override val providerName: String
        get() = signalingProvider.name

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val replayGuard = ReplayProtectionGuard()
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

    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null
    private var networkCallbackRegistered = false

    @Volatile
    private var selfUuid: String = ""

    @Volatile
    private var selfPrivateKeyB64: String = ""

    @Volatile
    private var localCallingEnabled: Boolean = true

    @Volatile
    private var internetRelayEnabled: Boolean = true

    @Volatile
    private var signalingProvider: SignalingProviderType = SignalingProviderType.AUTO_HYBRID

    @Volatile
    private var customWssUrl: String = ""

    @Volatile
    private var peerPublicKeyProvider: suspend (String) -> String? = { null }

    @Volatile
    private var relayLoopJob: Job? = null

    @Volatile
    private var activeRelaySocket: WebSocket? = null

    @Volatile
    private var activeRelayReady: Boolean = false

    @Volatile
    private var activeBrokerEndpoint: String = PUBLIC_MQTT_WSS_BROKERS.first()

    @Volatile
    private var serverRunning: Boolean = false

    private val wsClient by lazy {
        HttpClient(OkHttp) {
            install(io.ktor.client.plugins.websocket.WebSockets)
        }
    }

    private val mqttOkHttp by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .pingInterval(30, TimeUnit.SECONDS)
            .build()
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshRouteBaseline()
            _networkChangeEvents.tryEmit(Unit)
            ensureRelayRunningIfNeeded()
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            refreshRouteBaseline(capabilities)
        }

        override fun onLost(network: Network) {
            refreshRouteBaseline()
            _networkChangeEvents.tryEmit(Unit)
        }
    }

    override fun isConnected(): Boolean = _isHybridServerConnected.value

    override fun activeEndpointLabel(): String = when (signalingProvider) {
        SignalingProviderType.LAN_ONLY -> "Local LAN WebSocket (:8443)"
        SignalingProviderType.CUSTOM_WSS -> customWssUrl.ifBlank { "Custom WSS (unconfigured)" }
        SignalingProviderType.PUBLIC_MQTT_WSS,
        SignalingProviderType.AUTO_HYBRID -> activeBrokerEndpoint
    }

    override fun configureRelay(
        selfUuid: String,
        internetRelayEnabled: Boolean,
        localCallingEnabled: Boolean,
        signalingProvider: SignalingProviderType,
        customWssUrl: String,
        selfPrivateKeyB64: String,
        peerPublicKeyProvider: suspend (String) -> String?
    ) {
        val changed = this.selfUuid != selfUuid ||
            this.internetRelayEnabled != internetRelayEnabled ||
            this.signalingProvider != signalingProvider ||
            this.customWssUrl != customWssUrl ||
            this.selfPrivateKeyB64 != selfPrivateKeyB64

        this.selfUuid = selfUuid
        this.internetRelayEnabled = internetRelayEnabled
        this.localCallingEnabled = localCallingEnabled
        this.signalingProvider = signalingProvider
        this.customWssUrl = customWssUrl.trim()
        this.selfPrivateKeyB64 = selfPrivateKeyB64
        this.peerPublicKeyProvider = peerPublicKeyProvider

        val shouldRunRemote = internetRelayEnabled && signalingProvider != SignalingProviderType.LAN_ONLY
        if (!shouldRunRemote) {
            stopRelayLoop()
        } else if (serverRunning && changed) {
            stopRelayLoop()
            ensureRelayRunningIfNeeded()
        } else if (serverRunning) {
            ensureRelayRunningIfNeeded()
        }
    }

    override fun startLocalServer(port: Int) {
        serverRunning = true
        registerNetworkCallbackIfNeeded()
        if (server == null) {
            server = embeddedServer(CIO, port = port, host = "0.0.0.0") {
                install(WebSockets) {
                    pingPeriod = 15.seconds
                    timeout = 30.seconds
                    maxFrameSize = Long.MAX_VALUE
                    masking = false
                }
                routing {
                    webSocket("/signal") {
                        val remoteHost = runCatching { call.request.local.remoteAddress }.getOrNull().orEmpty()
                        for (frame in incoming) {
                            if (frame is Frame.Text) {
                                val raw = frame.readText()
                                runCatching {
                                    json.decodeFromString<SignalingEnvelope>(raw)
                                }.getOrNull()?.let { parsed ->
                                    if (!replayGuard.validateAndRecord(parsed.msgId, parsed.timestampMs)) {
                                        return@let
                                    }
                                    val normalized = if (
                                        SignalCryptoHelper.isPrivateOrUnroutableIp(parsed.senderIp) &&
                                        !SignalCryptoHelper.isPrivateOrUnroutableIp(remoteHost)
                                    ) {
                                        parsed.copy(senderIp = remoteHost)
                                    } else {
                                        parsed
                                    }
                                    _activeConnectionRoute.value =
                                        if (SignalCryptoHelper.isPrivateOrUnroutableIp(normalized.senderIp)) {
                                            ConnectionRoute.LAN_LOCAL
                                        } else {
                                            ConnectionRoute.INTERNET_RELAY
                                        }
                                    _incomingSignals.emit(normalized)
                                }
                            }
                        }
                    }
                }
            }.also { it.start(wait = false) }
        }
        refreshRouteBaseline()
        ensureRelayRunningIfNeeded()
    }

    override fun stopLocalServer() {
        serverRunning = false
        stopRelayLoop()
        runCatching { server?.stop(500, 1000) }
        server = null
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
        val cleanIp = targetIp.trim()
        val isPrivateTarget = SignalCryptoHelper.isPrivateOrUnroutableIp(cleanIp)
        val canDirectReachPrivate = !isPrivateTarget || (localCallingEnabled && hasLocalLanTransport())

        // Tier 1: Direct LAN WebSocket (or direct public IP if non-private)
        val allowDirect = when (signalingProvider) {
            SignalingProviderType.PUBLIC_MQTT_WSS -> false
            SignalingProviderType.LAN_ONLY -> localCallingEnabled && isPrivateTarget
            SignalingProviderType.CUSTOM_WSS -> localCallingEnabled && isPrivateTarget
            SignalingProviderType.AUTO_HYBRID -> localCallingEnabled || !isPrivateTarget
        }

        if (allowDirect && cleanIp.isNotBlank() && cleanIp != "0.0.0.0" && canDirectReachPrivate) {
            val timeoutMs = if (isPrivateTarget) 2_200L else 4_200L
            val directSuccess = sendOverWebSocket(
                url = "ws://$cleanIp:$targetPort/signal",
                payload = payload,
                timeoutMs = timeoutMs
            )
            if (directSuccess) {
                _activeConnectionRoute.value = if (isPrivateTarget) {
                    ConnectionRoute.LAN_LOCAL
                } else {
                    ConnectionRoute.INTERNET_RELAY
                }
                return true
            }
        }

        if (signalingProvider == SignalingProviderType.LAN_ONLY || !internetRelayEnabled) {
            return false
        }

        // Tier 2 / Tier 3: Remote pluggable encrypted transport
        val peerPubKey = runCatching { peerPublicKeyProvider(envelope.targetUuid) }.getOrNull()
        return publishSignal(
            targetUuid = envelope.targetUuid,
            targetPubKey = peerPubKey,
            envelope = envelope,
            envelopeJson = payload,
            customEndpointUrl = customWssUrl
        )
    }

    override suspend fun publishSignal(
        targetUuid: String,
        targetPubKey: String?,
        envelope: SignalingEnvelope,
        envelopeJson: String,
        customEndpointUrl: String
    ): Boolean {
        if (!hasInternetConnectivity()) return false

        // Custom WSS relay when selected or configured
        val effectiveCustom = customEndpointUrl.ifBlank {
            if (!BuildConfig.REMOTE_SIGNALING_URL.contains(".example")) BuildConfig.REMOTE_SIGNALING_URL else ""
        }
        if ((signalingProvider == SignalingProviderType.CUSTOM_WSS || effectiveCustom.isNotBlank()) &&
            effectiveCustom.startsWith("wss://", ignoreCase = true)
        ) {
            val customOk = sendOverWebSocket(effectiveCustom, envelopeJson, 4_000L)
            if (customOk) {
                _isHybridServerConnected.value = true
                _activeConnectionRoute.value = ConnectionRoute.INTERNET_RELAY
                return true
            }
            if (signalingProvider == SignalingProviderType.CUSTOM_WSS) {
                return false
            }
        }

        if (SignalCryptoHelper.isRealDeviceUuid(targetUuid)) {
            val relaySuccess = publishOverMqttRelay(targetUuid, targetPubKey, envelopeJson)
            if (relaySuccess) {
                _isHybridServerConnected.value = true
                _activeConnectionRoute.value = ConnectionRoute.INTERNET_RELAY
                return true
            }
        }
        return false
    }

    override suspend fun testRelayConnectivity(): Pair<Boolean, String> {
        if (signalingProvider == SignalingProviderType.LAN_ONLY || !internetRelayEnabled) {
            val lan = hasLocalLanTransport()
            return lan to if (lan) "LAN Direct Mode Active" else "No Wi-Fi/Ethernet LAN interface active"
        }
        if (!hasInternetConnectivity()) {
            return false to "No internet connectivity"
        }
        if (signalingProvider == SignalingProviderType.CUSTOM_WSS) {
            val valid = customWssUrl.startsWith("wss://", ignoreCase = true)
            if (!valid) return false to "Invalid custom WSS URL (must start with wss://)"
            val ok = sendOverWebSocket(customWssUrl, "{\"type\":\"PING\"}", 3_500L)
            return ok to if (ok) "Custom WSS reachable" else "Custom WSS unreachable"
        }
        if (_isHybridServerConnected.value && activeRelayReady) {
            return true to "Connected: $activeBrokerEndpoint"
        }
        for (broker in PUBLIC_MQTT_WSS_BROKERS) {
            val pingOk = probeMqttBroker(broker)
            if (pingOk) {
                activeBrokerEndpoint = broker
                return true to "Reachable: $broker"
            }
        }
        return false to "Public MQTT WSS relays unreachable"
    }

    private fun ensureRelayRunningIfNeeded() {
        val shouldRun = serverRunning &&
            internetRelayEnabled &&
            signalingProvider != SignalingProviderType.LAN_ONLY &&
            SignalCryptoHelper.isRealDeviceUuid(selfUuid)
        if (!shouldRun) return
        if (relayLoopJob?.isActive == true) return

        relayLoopJob = scope.launch {
            var brokerIndex = 0
            var backoffMs = 2_000L
            while (isActive && serverRunning && internetRelayEnabled && signalingProvider != SignalingProviderType.LAN_ONLY) {
                if (!hasInternetConnectivity()) {
                    _isHybridServerConnected.value = false
                    delay(3_000L)
                    continue
                }

                val brokerUrl = PUBLIC_MQTT_WSS_BROKERS[brokerIndex % PUBLIC_MQTT_WSS_BROKERS.size]
                activeBrokerEndpoint = brokerUrl
                val connectedCleanly = runMqttSubscriberSession(brokerUrl)
                _isHybridServerConnected.value = false
                activeRelayReady = false
                activeRelaySocket = null

                if (connectedCleanly) {
                    backoffMs = 2_000L
                } else {
                    brokerIndex++
                    backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
                }
                delay(backoffMs)
            }
        }
    }

    private fun stopRelayLoop() {
        relayLoopJob?.cancel()
        relayLoopJob = null
        activeRelayReady = false
        runCatching { activeRelaySocket?.close(1000, "Relay disabled") }
        activeRelaySocket = null
        _isHybridServerConnected.value = false
    }

    private suspend fun runMqttSubscriberSession(brokerUrl: String): Boolean {
        val currentUuid = selfUuid
        if (!SignalCryptoHelper.isRealDeviceUuid(currentUuid)) return false

        val topic = SignalCryptoHelper.deriveTopic(currentUuid)
        val clientId = "adw_${currentUuid.replace("-", "").take(16)}"
        val sessionClosed = CompletableDeferred<Boolean>()
        val frameBuffer = ByteArrayOutputStream()
        var pingJob: Job? = null

        val request = Request.Builder()
            .url(brokerUrl)
            .header("Sec-WebSocket-Protocol", "mqtt")
            .build()

        val ws = mqttOkHttp.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                activeRelaySocket = webSocket
                webSocket.send(MqttWsCodec.buildConnectPacket(clientId).toByteString())
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val packets = synchronized(frameBuffer) {
                    frameBuffer.write(bytes.toByteArray())
                    MqttWsCodec.decodeFrames(frameBuffer)
                }
                for (pkt in packets) {
                    when (pkt.packetType) {
                        MqttWsCodec.TYPE_CONNACK -> {
                            if (pkt.connAckCode == 0) {
                                webSocket.send(MqttWsCodec.buildSubscribePacket(1, topic).toByteString())
                                activeRelayReady = true
                                _isHybridServerConnected.value = true
                                pingJob?.cancel()
                                pingJob = scope.launch {
                                    while (isActive && activeRelayReady) {
                                        delay(35_000L)
                                        runCatching {
                                            webSocket.send(MqttWsCodec.buildPingReqPacket().toByteString())
                                        }
                                    }
                                }
                            } else {
                                webSocket.close(1002, "CONNACK rejected")
                            }
                        }
                        MqttWsCodec.TYPE_PUBLISH -> {
                            val encryptedText = String(pkt.payload, Charsets.UTF_8)
                            val decrypted = SignalCryptoHelper.decryptEnvelope(
                                selfUuid = currentUuid,
                                selfPrivateKeyB64 = selfPrivateKeyB64,
                                payload = encryptedText
                            )
                            if (decrypted != null) {
                                runCatching {
                                    json.decodeFromString<SignalingEnvelope>(decrypted)
                                }.getOrNull()?.let { env ->
                                    if (env.targetUuid == currentUuid &&
                                        replayGuard.validateAndRecord(env.msgId, env.timestampMs)
                                    ) {
                                        _activeConnectionRoute.value = ConnectionRoute.INTERNET_RELAY
                                        scope.launch { _incomingSignals.emit(env) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                sessionClosed.complete(code == 1000)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                sessionClosed.complete(false)
            }
        })

        val result = runCatching { sessionClosed.await() }.getOrDefault(false)
        pingJob?.cancel()
        runCatching { ws.cancel() }
        return result
    }

    private suspend fun publishOverMqttRelay(
        targetUuid: String,
        targetPubKey: String?,
        rawJson: String
    ): Boolean {
        val topic = SignalCryptoHelper.deriveTopic(targetUuid)
        val encrypted = SignalCryptoHelper.encryptEnvelope(targetUuid, targetPubKey, rawJson)
        val publishFrame = MqttWsCodec.buildPublishPacket(topic, encrypted.toByteArray(Charsets.UTF_8))

        val existing = activeRelaySocket
        if (existing != null && activeRelayReady) {
            if (runCatching { existing.send(publishFrame.toByteString()) }.getOrDefault(false)) {
                return true
            }
        }

        for (brokerUrl in PUBLIC_MQTT_WSS_BROKERS) {
            val sent = publishViaOneShotMqtt(brokerUrl, publishFrame)
            if (sent) return true
        }
        return false
    }

    private suspend fun probeMqttBroker(brokerUrl: String): Boolean {
        val done = CompletableDeferred<Boolean>()
        val frameBuffer = ByteArrayOutputStream()
        val clientId = "adwt_${System.nanoTime().toString(16).take(14)}"
        val request = Request.Builder()
            .url(brokerUrl)
            .header("Sec-WebSocket-Protocol", "mqtt")
            .build()

        val ws = mqttOkHttp.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(MqttWsCodec.buildConnectPacket(clientId, 15).toByteString())
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val packets = synchronized(frameBuffer) {
                    frameBuffer.write(bytes.toByteArray())
                    MqttWsCodec.decodeFrames(frameBuffer)
                }
                for (pkt in packets) {
                    if (pkt.packetType == MqttWsCodec.TYPE_CONNACK) {
                        webSocket.close(1000, "Probe OK")
                        done.complete(pkt.connAckCode == 0)
                        break
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                done.complete(false)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!done.isCompleted) done.complete(false)
            }
        })

        val ok = withTimeoutOrNull(3_500L) { done.await() } ?: false
        if (!ok) runCatching { ws.cancel() }
        return ok
    }

    private suspend fun publishViaOneShotMqtt(brokerUrl: String, publishFrame: ByteArray): Boolean {
        val done = CompletableDeferred<Boolean>()
        val frameBuffer = ByteArrayOutputStream()
        val clientId = "adwp_${System.nanoTime().toString(16).take(14)}"
        val request = Request.Builder()
            .url(brokerUrl)
            .header("Sec-WebSocket-Protocol", "mqtt")
            .build()

        val ws = mqttOkHttp.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(MqttWsCodec.buildConnectPacket(clientId, 30).toByteString())
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val packets = synchronized(frameBuffer) {
                    frameBuffer.write(bytes.toByteArray())
                    MqttWsCodec.decodeFrames(frameBuffer)
                }
                for (pkt in packets) {
                    if (pkt.packetType == MqttWsCodec.TYPE_CONNACK) {
                        if (pkt.connAckCode == 0) {
                            val ok = webSocket.send(publishFrame.toByteString())
                            webSocket.close(1000, "Published")
                            done.complete(ok)
                        } else {
                            webSocket.close(1002, "CONNACK error")
                            done.complete(false)
                        }
                        break
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                done.complete(false)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!done.isCompleted) done.complete(false)
            }
        })

        val outcome = withTimeoutOrNull(4_000L) { done.await() } ?: false
        if (!outcome) {
            runCatching { ws.cancel() }
        }
        return outcome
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
            localCallingEnabled && (
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                ) -> ConnectionRoute.LAN_LOCAL
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> ConnectionRoute.INTERNET_RELAY
            else -> ConnectionRoute.OFFLINE
        }
    }

    private fun hasLocalLanTransport(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun hasInternetConnectivity(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
