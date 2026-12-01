package com.nakibul.hassan.reelsblocker.core.datastore.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import com.nakibul.hassan.reelsblocker.core.common.dispatchers.Dispatcher
import com.nakibul.hassan.reelsblocker.core.common.dispatchers.ReelsDispatcher
import com.nakibul.hassan.reelsblocker.core.datastore.ProtoSerializer
import com.nakibul.hassan.reelsblocker.core.datastore.StoredCounter
import com.nakibul.hassan.reelsblocker.core.datastore.StoredPolicy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/**
 * File names are referenced by the backup rules in `app/src/main/res/xml` — keep them in sync.
 * Corrupted files are replaced by safe defaults rather than crashing (protection off, no lock).
 */
@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    const val SETTINGS_FILE = "settings.pb"
    const val SECURE_FILE = "secure.pb"

    @Provides
    @Singleton
    fun policyStore(
        @ApplicationContext context: Context,
        @Dispatcher(ReelsDispatcher.IO) io: CoroutineDispatcher
    ): DataStore<StoredPolicy> =
        DataStoreFactory.create(
            serializer = ProtoSerializer(StoredPolicy.serializer(), StoredPolicy()),
            corruptionHandler = ReplaceFileCorruptionHandler { StoredPolicy() },
            scope = CoroutineScope(io + SupervisorJob()),
            produceFile = { context.dataStoreFile(SETTINGS_FILE) }
        )

    @Provides
    @Singleton
    fun counterStore(
        @ApplicationContext context: Context,
        @Dispatcher(ReelsDispatcher.IO) io: CoroutineDispatcher
    ): DataStore<StoredCounter> =
        DataStoreFactory.create(
            serializer = ProtoSerializer(StoredCounter.serializer(), StoredCounter()),
            corruptionHandler = ReplaceFileCorruptionHandler { StoredCounter() },
            scope = CoroutineScope(io + SupervisorJob()),
            produceFile = { context.dataStoreFile(SECURE_FILE) }
        )
}
