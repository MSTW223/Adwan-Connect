package com.adwan.connect.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.adwan.connect.domain.model.CallDirection
import com.adwan.connect.domain.model.MessageType
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

class AdwanTypeConverters {
    @TypeConverter
    fun fromCallDirection(value: CallDirection): String = value.name

    @TypeConverter
    fun toCallDirection(value: String): CallDirection = CallDirection.valueOf(value)

    @TypeConverter
    fun fromMessageType(value: MessageType): String = value.name

    @TypeConverter
    fun toMessageType(value: String): MessageType = MessageType.valueOf(value)
}

@Database(
    entities = [
        ContactEntity::class,
        CallHistoryEntity::class,
        ChatMessageEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(AdwanTypeConverters::class)
abstract class AdwanDatabase : RoomDatabase() {
    abstract fun contactDao(): ContactDao
    abstract fun callHistoryDao(): CallHistoryDao
    abstract fun chatMessageDao(): ChatMessageDao

    companion object {
        private const val DB_NAME = "adwan_connect_encrypted.db"

        fun create(context: Context, keyManager: SecurityKeyManager): AdwanDatabase {
            System.loadLibrary("sqlcipher")
            val passphrase = keyManager.getOrCreateSqlCipherPassphrase()
            val factory = SupportOpenHelperFactory(passphrase)
            return Room.databaseBuilder(
                context.applicationContext,
                AdwanDatabase::class.java,
                DB_NAME
            )
                .openHelperFactory(factory)
                .fallbackToDestructiveMigration()
                .build()
        }
    }
}
