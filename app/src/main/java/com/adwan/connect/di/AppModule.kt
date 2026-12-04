package com.adwan.connect.di

import android.content.Context
import com.adwan.connect.core.updater.AppUpdateManager
import com.adwan.connect.data.local.AdwanDatabase
import com.adwan.connect.data.local.CallHistoryDao
import com.adwan.connect.data.local.ChatMessageDao
import com.adwan.connect.data.local.ContactDao
import com.adwan.connect.data.local.SecurityKeyManager
import com.adwan.connect.data.network.LanDiscoveryEngine
import com.adwan.connect.data.network.LocalSignalingRepositoryImpl
import com.adwan.connect.data.repository.ContactRepositoryImpl
import com.adwan.connect.domain.repository.ContactRepository
import com.adwan.connect.domain.repository.DiscoveryRepository
import com.adwan.connect.domain.repository.SignalingRepository
import com.adwan.connect.domain.repository.UpdaterRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseAndNetworkModule {

    @Provides
    @Singleton
    fun provideAdwanDatabase(
        @ApplicationContext context: Context,
        keyManager: SecurityKeyManager
    ): AdwanDatabase = AdwanDatabase.create(context, keyManager)

    @Provides
    fun provideContactDao(db: AdwanDatabase): ContactDao = db.contactDao()

    @Provides
    fun provideCallHistoryDao(db: AdwanDatabase): CallHistoryDao = db.callHistoryDao()

    @Provides
    fun provideChatMessageDao(db: AdwanDatabase): ChatMessageDao = db.chatMessageDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindingsModule {

    @Binds
    @Singleton
    abstract fun bindContactRepository(impl: ContactRepositoryImpl): ContactRepository

    @Binds
    @Singleton
    abstract fun bindDiscoveryRepository(impl: LanDiscoveryEngine): DiscoveryRepository

    @Binds
    @Singleton
    abstract fun bindSignalingRepository(impl: LocalSignalingRepositoryImpl): SignalingRepository

    @Binds
    @Singleton
    abstract fun bindUpdaterRepository(impl: AppUpdateManager): UpdaterRepository
}
