package com.adwan.connect.domain.repository

import com.adwan.connect.domain.model.AppUpdateInfo
import com.adwan.connect.domain.model.CallRecord
import com.adwan.connect.domain.model.ChatMessage
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.Contact
import com.adwan.connect.domain.model.LocalPeer
import com.adwan.connect.domain.model.SignalingEnvelope
import com.adwan.connect.domain.model.SignalingProviderType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

interface ContactRepository {
    fun observeContacts(): Flow<List<Contact>>
    fun observeCallHistory(): Flow<List<CallRecord>>
    fun observeMessages(peerUuid: String): Flow<List<ChatMessage>>
    suspend fun getContactByUuid(uuid: String): Contact?
    suspend fun upsertContact(contact: Contact)
    suspend fun syncPeerIpByUuid(uuid: String, newIp: String, newPort: Int, displayName: String, fingerprint: String)
    suspend fun updatePeerPublicKey(uuid: String, publicKey: String)
    suspend fun markContactVerified(uuid: String, verified: Boolean)
    suspend fun deleteContact(uuid: String)
    suspend fun insertCallRecord(record: CallRecord)
    suspend fun insertChatMessage(message: ChatMessage)
}

interface DiscoveryRepository {
    val discoveredPeers: StateFlow<List<LocalPeer>>
    val localIpAddress: StateFlow<String>
    fun startDiscovery(myUuid: String, myName: String, myPort: Int, myFingerprint: String)
    fun stopDiscovery()
    fun updateBroadcastIdentity(myName: String)
    fun refreshNetworkInterface()
}

interface SignalingRepository {
    val incomingSignals: SharedFlow<SignalingEnvelope>
    val isHybridServerConnected: StateFlow<Boolean>
    val activeConnectionRoute: StateFlow<ConnectionRoute>
    val networkChangeEvents: SharedFlow<Unit>
    fun configureRelay(
        selfUuid: String,
        internetRelayEnabled: Boolean,
        localCallingEnabled: Boolean = true,
        signalingProvider: SignalingProviderType = SignalingProviderType.AUTO_HYBRID,
        customWssUrl: String = "",
        selfPrivateKeyB64: String = "",
        peerPublicKeyProvider: suspend (String) -> String? = { null }
    )
    fun startLocalServer(port: Int = 8443)
    fun stopLocalServer()
    suspend fun sendSignal(targetIp: String, targetPort: Int, envelope: SignalingEnvelope): Boolean
    suspend fun testRelayConnectivity(): Pair<Boolean, String>
}

interface UpdaterRepository {
    suspend fun checkForUpdate(): Result<AppUpdateInfo?>
    fun downloadApk(apkUrl: String, versionName: String, expectedSha256: String = ""): Flow<UpdateDownloadState>
}

sealed interface UpdateDownloadState {
    data class Progress(val percent: Int, val downloadedBytes: Long, val totalBytes: Long) : UpdateDownloadState
    data class Completed(val apkFile: File, val signatureVerified: Boolean) : UpdateDownloadState
    data class Failed(val message: String) : UpdateDownloadState
}
