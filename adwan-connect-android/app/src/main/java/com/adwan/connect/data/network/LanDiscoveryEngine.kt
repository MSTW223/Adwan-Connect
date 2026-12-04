package com.adwan.connect.data.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.adwan.connect.domain.model.LocalPeer
import com.adwan.connect.domain.model.PeerTransportMode
import com.adwan.connect.domain.repository.ContactRepository
import com.adwan.connect.domain.repository.DiscoveryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class LanBeaconPacket(
    val magic: String = "ADWAN_LAN_V1",
    val uuid: String,
    val name: String,
    val port: Int,
    val fp: String
)

@Singleton
class LanDiscoveryEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val contactRepository: ContactRepository
) : DiscoveryRepository {

    companion object {
        private const val NSD_SERVICE_TYPE = "_adwanconnect._tcp."
        private const val UDP_BROADCAST_PORT = 45678
        private const val PEER_STALE_TIMEOUT_MS = 12_000L
        private const val BEACON_INTERVAL_MS = 2_500L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val nsdManager by lazy { context.getSystemService(Context.NSD_SERVICE) as NsdManager }
    private val wifiManager by lazy { context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager }

    private val peerMap = ConcurrentHashMap<String, LocalPeer>()
    private val _discoveredPeers = MutableStateFlow<List<LocalPeer>>(emptyList())
    override val discoveredPeers: StateFlow<List<LocalPeer>> = _discoveredPeers.asStateFlow()

    private val _localIpAddress = MutableStateFlow("0.0.0.0")
    override val localIpAddress: StateFlow<String> = _localIpAddress.asStateFlow()

    private var multicastLock: WifiManager.MulticastLock? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var udpJobs: MutableList<Job> = mutableListOf()

    @Volatile
    private var selfUuid: String = ""
    @Volatile
    private var selfName: String = ""
    @Volatile
    private var selfPort: Int = 8443
    @Volatile
    private var selfFingerprint: String = ""
    @Volatile
    private var running = false

    override fun startDiscovery(myUuid: String, myName: String, myPort: Int, myFingerprint: String) {
        if (running) return
        running = true
        selfUuid = myUuid
        selfName = myName
        selfPort = myPort
        selfFingerprint = myFingerprint
        _localIpAddress.value = resolveLocalIpv4Address()

        acquireMulticastLock()
        registerNsdService()
        startNsdDiscovery()
        startUdpBroadcaster()
        startUdpListener()
        startStalePeerSweeper()
    }

    override fun updateBroadcastIdentity(myName: String) {
        selfName = myName
    }

    override fun stopDiscovery() {
        running = false
        udpJobs.forEach { it.cancel() }
        udpJobs.clear()

        runCatching {
            registrationListener?.let { nsdManager.unregisterService(it) }
        }
        runCatching {
            discoveryListener?.let { nsdManager.stopServiceDiscovery(it) }
        }
        registrationListener = null
        discoveryListener = null
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    private fun acquireMulticastLock() {
        runCatching {
            multicastLock = wifiManager.createMulticastLock("AdwanLanMulticast").apply {
                setReferenceCounted(true)
                acquire()
            }
        }
    }

    private fun registerNsdService() {
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "Adwan-${selfUuid.take(8)}"
            serviceType = NSD_SERVICE_TYPE
            port = selfPort
            setAttribute("uuid", selfUuid)
            setAttribute("name", selfName)
            setAttribute("fp", selfFingerprint)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceUnregistered(arg0: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = listener
        runCatching {
            nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private fun startNsdDiscovery() {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(service: NsdServiceInfo) {
                if (!service.serviceType.contains("adwanconnect")) return
                if (service.serviceName == "Adwan-${selfUuid.take(8)}") return
                @Suppress("DEPRECATION")
                nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        val ip = resolved.host?.hostAddress ?: return
                        val uuid = resolved.attributes["uuid"]?.decodeToString() ?: return
                        if (uuid == selfUuid) return
                        val name = resolved.attributes["name"]?.decodeToString() ?: resolved.serviceName
                        val fp = resolved.attributes["fp"]?.decodeToString() ?: ""
                        handlePeerDiscovered(uuid, name, ip, resolved.port, fp)
                    }
                })
            }

            override fun onServiceLost(service: NsdServiceInfo) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        discoveryListener = listener
        runCatching {
            nsdManager.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private fun startUdpBroadcaster() {
        val job = scope.launch {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket().apply { broadcast = true }
                while (isActive && running) {
                    _localIpAddress.value = resolveLocalIpv4Address()
                    val packetObj = LanBeaconPacket(
                        uuid = selfUuid,
                        name = selfName,
                        port = selfPort,
                        fp = selfFingerprint
                    )
                    val payload = json.encodeToString(packetObj).toByteArray(Charsets.UTF_8)
                    val broadcastTargets = resolveBroadcastAddresses()
                    for (addr in broadcastTargets) {
                        runCatching {
                            val packet = DatagramPacket(payload, payload.size, addr, UDP_BROADCAST_PORT)
                            socket.send(packet)
                        }
                    }
                    delay(BEACON_INTERVAL_MS)
                }
            } finally {
                runCatching { socket?.close() }
            }
        }
        udpJobs.add(job)
    }

    private fun startUdpListener() {
        val job = scope.launch {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket(UDP_BROADCAST_PORT).apply {
                    reuseAddress = true
                    broadcast = true
                }
                val buffer = ByteArray(2048)
                while (isActive && running) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val beacon = runCatching { json.decodeFromString<LanBeaconPacket>(raw) }.getOrNull()
                        ?: continue
                    if (beacon.magic != "ADWAN_LAN_V1" || beacon.uuid == selfUuid) continue
                    val senderIp = packet.address?.hostAddress ?: continue
                    handlePeerDiscovered(
                        uuid = beacon.uuid,
                        name = beacon.name,
                        ip = senderIp,
                        port = beacon.port,
                        fingerprint = beacon.fp
                    )
                }
            } catch (_: Exception) {
                // Socket closed on stopDiscovery
            } finally {
                runCatching { socket?.close() }
            }
        }
        udpJobs.add(job)
    }

    private fun startStalePeerSweeper() {
        val job = scope.launch {
            while (isActive && running) {
                delay(4_000L)
                val now = System.currentTimeMillis()
                var changed = false
                val iterator = peerMap.entries.iterator()
                while (iterator.hasNext()) {
                    val entry = iterator.next()
                    if (now - entry.value.lastSeenEpochMs > PEER_STALE_TIMEOUT_MS) {
                        iterator.remove()
                        changed = true
                    }
                }
                if (changed) {
                    _discoveredPeers.value = peerMap.values.sortedBy { it.displayName }
                }
            }
        }
        udpJobs.add(job)
    }

    private fun handlePeerDiscovered(
        uuid: String,
        name: String,
        ip: String,
        port: Int,
        fingerprint: String
    ) {
        val peer = LocalPeer(
            uuid = uuid,
            displayName = name,
            ipAddress = ip,
            wsPort = port,
            fingerprint = fingerprint,
            isOnline = true,
            transportMode = PeerTransportMode.LOCAL_LAN,
            lastSeenEpochMs = System.currentTimeMillis()
        )
        peerMap[uuid] = peer
        _discoveredPeers.value = peerMap.values.sortedBy { it.displayName }

        // Automatic UUID-to-IP sync in encrypted Room database when DHCP reassigns router IP
        scope.launch {
            contactRepository.syncPeerIpByUuid(
                uuid = uuid,
                newIp = ip,
                newPort = port,
                displayName = name,
                fingerprint = fingerprint
            )
        }
    }

    fun resolveLocalIpv4Address(): String {
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
                ?.hostAddress ?: "0.0.0.0"
        }.getOrDefault("0.0.0.0")
    }

    private fun resolveBroadcastAddresses(): List<InetAddress> {
        val addresses = mutableSetOf<InetAddress>()
        runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.interfaceAddresses }
                .mapNotNull { it.broadcast }
                .forEach { addresses.add(it) }
        }
        if (addresses.isEmpty()) {
            runCatching { addresses.add(InetAddress.getByName("255.255.255.255")) }
        }
        return addresses.toList()
    }
}
