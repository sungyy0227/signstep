package com.koreansignswipe.bootstrap

import android.content.Context
import com.koreansignswipe.data.catalog.AndroidAssetSource
import com.koreansignswipe.data.catalog.BundledCatalogAdapter
import com.koreansignswipe.data.catalog.BundledQuizBankAdapter
import com.koreansignswipe.data.storage.RoomLearningStore
import com.koreansignswipe.data.storage.RoomPreferencesStore
import com.koreansignswipe.data.storage.SignSwipeDatabase
import com.koreansignswipe.data.time.SystemClockAdapter
import com.koreansignswipe.data.time.SystemLocalDateAdapter
import com.koreansignswipe.data.time.UuidGenerator
import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.EpochClock
import com.koreansignswipe.domain.port.IdGenerator
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.LocalDateProvider
import com.koreansignswipe.domain.port.QuizBankPort
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.LearningCoordinator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers

@Module
@InstallIn(SingletonComponent::class)
object ClockModule {
    @Provides
    @Singleton
    fun provideEpochClock(): EpochClock = SystemClockAdapter()
}

/** The device database file; tests replace only this module to start from an empty file. */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SignSwipeDatabase = SignSwipeDatabase.open(context)
}

/** One command path and one navigation state per process; the core is assembled by plain constructors. */
@Module
@InstallIn(SingletonComponent::class)
object LearningModule {
    @Provides
    @Singleton
    fun provideLearningStore(database: SignSwipeDatabase): LearningStore = RoomLearningStore(database)

    @Provides
    @Singleton
    fun providePreferencesStore(database: SignSwipeDatabase): PreferencesStore = RoomPreferencesStore(database)

    @Provides
    @Singleton
    fun provideCatalog(@ApplicationContext context: Context): CatalogPort =
        BundledCatalogAdapter(AndroidAssetSource(context.assets), Dispatchers.IO)

    @Provides
    @Singleton
    fun provideQuizBank(@ApplicationContext context: Context, catalog: CatalogPort): QuizBankPort =
        BundledQuizBankAdapter(AndroidAssetSource(context.assets), catalog, Dispatchers.IO)

    @Provides
    @Singleton
    fun provideIds(): IdGenerator = UuidGenerator()

    @Provides
    @Singleton
    fun provideLocalDates(): LocalDateProvider = SystemLocalDateAdapter()

    @Provides
    @Singleton
    fun provideExecuteLearningCommand(store: LearningStore, catalog: CatalogPort, clock: EpochClock, ids: IdGenerator, dates: LocalDateProvider) =
        ExecuteLearningCommand(store, catalog, clock, ids, dates)

    @Provides
    @Singleton
    fun provideLearningCoordinator(execute: ExecuteLearningCommand) = LearningCoordinator(execute)

    @Provides
    @Singleton
    fun provideAppCoordinator(learning: LearningStore, preferences: PreferencesStore) = AppCoordinator(learning, preferences)
}
