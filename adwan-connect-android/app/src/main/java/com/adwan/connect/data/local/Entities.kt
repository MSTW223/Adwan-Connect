package com.adwan.connect.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.adwan.connect.domain.model.CallDirection
import com.adwan.connect.domain.model.ConnectionRoute
import com.adwan.connect.domain.model.MessageType

@Entity(
    tableName = "contacts",
    indices = [Index(value = ["uuid"], unique = true)]
)
data class ContactEntity(
    @PrimaryKey val uuid: String,
    val displayName: String,
    val lastKnownIp: String,
    val wsPort: Int,
    val fingerprint: String,
    val avatarUri: String? = null,
    val isVerified: Boolean = false,
    val lastConnectedEpochMs: Long,
    val signalingPublicKey: String = ""
)

@Entity(
    tableName = "call_history",
    indices = [Index(value = ["peerUuid"])]
)
data class CallHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val peerUuid: String,
    val peerName: String,
    val direction: CallDirection,
    val isVideo: Boolean,
    val durationSec: Long,
    val timestampEpochMs: Long,
    val connectionRoute: String = ConnectionRoute.LAN_LOCAL.name
)

@Entity(
    tableName = "chat_messages",
    indices = [Index(value = ["peerUuid", "timestampEpochMs"])]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val peerUuid: String,
    val senderUuid: String,
    val type: MessageType,
    val textContent: String,
    val fileName: String? = null,
    val fileSizeBytes: Long = 0L,
    val localFilePath: String? = null,
    val mimeType: String? = null,
    val timestampEpochMs: Long,
    val isOutgoing: Boolean
)
