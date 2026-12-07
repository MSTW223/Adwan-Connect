package com.adwan.connect.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts ORDER BY lastConnectedEpochMs DESC")
    fun observeAll(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE uuid = :uuid LIMIT 1")
    suspend fun getByUuid(uuid: String): ContactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(contact: ContactEntity)

    @Query(
        "UPDATE contacts SET lastKnownIp = :newIp, wsPort = :newPort, displayName = :name, fingerprint = :fingerprint, lastConnectedEpochMs = :seenAt WHERE uuid = :uuid"
    )
    suspend fun updateIpByUuid(
        uuid: String,
        newIp: String,
        newPort: Int,
        name: String,
        fingerprint: String,
        seenAt: Long
    ): Int

    @Query("UPDATE contacts SET signalingPublicKey = :publicKey WHERE uuid = :uuid AND :publicKey != ''")
    suspend fun updatePublicKeyByUuid(uuid: String, publicKey: String): Int

    @Query("UPDATE contacts SET isVerified = :verified WHERE uuid = :uuid")
    suspend fun updateVerified(uuid: String, verified: Boolean)

    @Query("DELETE FROM contacts WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)
}

@Dao
interface CallHistoryDao {
    @Query("SELECT * FROM call_history ORDER BY timestampEpochMs DESC LIMIT 200")
    fun observeAll(): Flow<List<CallHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CallHistoryEntity)
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages WHERE peerUuid = :peerUuid ORDER BY timestampEpochMs ASC")
    fun observeByPeer(peerUuid: String): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ChatMessageEntity)
}
