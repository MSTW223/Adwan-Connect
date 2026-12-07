package com.adwan.connect.data.repository

import com.adwan.connect.data.local.CallHistoryDao
import com.adwan.connect.data.local.CallHistoryEntity
import com.adwan.connect.data.local.ChatMessageDao
import com.adwan.connect.data.local.ChatMessageEntity
import com.adwan.connect.data.local.ContactDao
import com.adwan.connect.data.local.ContactEntity
import com.adwan.connect.domain.model.CallRecord
import com.adwan.connect.domain.model.ChatMessage
import com.adwan.connect.domain.model.Contact
import com.adwan.connect.domain.repository.ContactRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContactRepositoryImpl @Inject constructor(
    private val contactDao: ContactDao,
    private val callHistoryDao: CallHistoryDao,
    private val chatMessageDao: ChatMessageDao
) : ContactRepository {

    override fun observeContacts(): Flow<List<Contact>> =
        contactDao.observeAll().map { list ->
            list.map {
                Contact(
                    uuid = it.uuid,
                    displayName = it.displayName,
                    lastKnownIp = it.lastKnownIp,
                    wsPort = it.wsPort,
                    fingerprint = it.fingerprint,
                    avatarUri = it.avatarUri,
                    isVerified = it.isVerified,
                    lastConnectedEpochMs = it.lastConnectedEpochMs,
                    signalingPublicKey = it.signalingPublicKey
                )
            }
        }

    override fun observeCallHistory(): Flow<List<CallRecord>> =
        callHistoryDao.observeAll().map { list ->
            list.map {
                CallRecord(
                    id = it.id,
                    peerUuid = it.peerUuid,
                    peerName = it.peerName,
                    direction = it.direction,
                    isVideo = it.isVideo,
                    durationSec = it.durationSec,
                    timestampEpochMs = it.timestampEpochMs,
                    connectionRoute = it.connectionRoute
                )
            }
        }

    override fun observeMessages(peerUuid: String): Flow<List<ChatMessage>> =
        chatMessageDao.observeByPeer(peerUuid).map { list ->
            list.map {
                ChatMessage(
                    id = it.id,
                    peerUuid = it.peerUuid,
                    senderUuid = it.senderUuid,
                    type = it.type,
                    textContent = it.textContent,
                    fileName = it.fileName,
                    fileSizeBytes = it.fileSizeBytes,
                    localFilePath = it.localFilePath,
                    mimeType = it.mimeType,
                    timestampEpochMs = it.timestampEpochMs,
                    isOutgoing = it.isOutgoing
                )
            }
        }

    override suspend fun getContactByUuid(uuid: String): Contact? {
        val e = contactDao.getByUuid(uuid) ?: return null
        return Contact(
            uuid = e.uuid,
            displayName = e.displayName,
            lastKnownIp = e.lastKnownIp,
            wsPort = e.wsPort,
            fingerprint = e.fingerprint,
            avatarUri = e.avatarUri,
            isVerified = e.isVerified,
            lastConnectedEpochMs = e.lastConnectedEpochMs,
            signalingPublicKey = e.signalingPublicKey
        )
    }

    override suspend fun upsertContact(contact: Contact) {
        val existingPubKey = if (contact.signalingPublicKey.isBlank()) {
            contactDao.getByUuid(contact.uuid)?.signalingPublicKey.orEmpty()
        } else {
            contact.signalingPublicKey
        }
        contactDao.upsert(
            ContactEntity(
                uuid = contact.uuid,
                displayName = contact.displayName,
                lastKnownIp = contact.lastKnownIp,
                wsPort = contact.wsPort,
                fingerprint = contact.fingerprint,
                avatarUri = contact.avatarUri,
                isVerified = contact.isVerified,
                lastConnectedEpochMs = contact.lastConnectedEpochMs,
                signalingPublicKey = existingPubKey
            )
        )
    }

    override suspend fun syncPeerIpByUuid(
        uuid: String,
        newIp: String,
        newPort: Int,
        displayName: String,
        fingerprint: String
    ) {
        contactDao.updateIpByUuid(
            uuid = uuid,
            newIp = newIp,
            newPort = newPort,
            name = displayName,
            fingerprint = fingerprint,
            seenAt = System.currentTimeMillis()
        )
    }

    override suspend fun updatePeerPublicKey(uuid: String, publicKey: String) {
        if (publicKey.isNotBlank()) {
            contactDao.updatePublicKeyByUuid(uuid, publicKey)
        }
    }

    override suspend fun markContactVerified(uuid: String, verified: Boolean) {
        contactDao.updateVerified(uuid, verified)
    }

    override suspend fun deleteContact(uuid: String) {
        contactDao.deleteByUuid(uuid)
    }

    override suspend fun insertCallRecord(record: CallRecord) {
        callHistoryDao.insert(
            CallHistoryEntity(
                id = record.id,
                peerUuid = record.peerUuid,
                peerName = record.peerName,
                direction = record.direction,
                isVideo = record.isVideo,
                durationSec = record.durationSec,
                timestampEpochMs = record.timestampEpochMs,
                connectionRoute = record.connectionRoute
            )
        )
    }

    override suspend fun insertChatMessage(message: ChatMessage) {
        chatMessageDao.insert(
            ChatMessageEntity(
                id = message.id,
                peerUuid = message.peerUuid,
                senderUuid = message.senderUuid,
                type = message.type,
                textContent = message.textContent,
                fileName = message.fileName,
                fileSizeBytes = message.fileSizeBytes,
                localFilePath = message.localFilePath,
                mimeType = message.mimeType,
                timestampEpochMs = message.timestampEpochMs,
                isOutgoing = message.isOutgoing
            )
        )
    }
}
