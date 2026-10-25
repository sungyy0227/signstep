package com.koreansignswipe.bootstrap

import android.content.Context
import com.koreansignswipe.data.audio.Media3SpeechAdapter
import com.koreansignswipe.data.catalog.AndroidAssetSource
import com.koreansignswipe.data.catalog.BundledCatalogAdapter
import com.koreansignswipe.data.catalog.BundledQuizBankAdapter
import com.koreansignswipe.data.storage.RoomLearningStore
import com.koreansignswipe.data.storage.RoomPreferencesStore
import com.koreansignswipe.data.storage.SignSwipeDatabase
import com.koreansignswipe.data.time.SystemClockAdapter
import com.koreansignswipe.data.time.SystemLocalDateAdapter
import com.koreansignswipe.data.time.UuidGenerator
import com.koreansignswipe.domain.application.ChangeVoice
import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.application.PlayKorean
import com.koreansignswipe.domain.application.PreferencesCoordinator
import com.koreansignswipe.domain.application.StopKorean
import com.koreansignswipe.domain.port.CatalogPort
import com.koreansignswipe.domain.port.EpochClock
import com.koreansignswipe.domain.port.IdGenerator
import com.koreansignswipe.domain.port.KoreanSpeechPort
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.domain.port.LocalDateProvider
import com.koreansignswipe.domain.port.QuizBankPort
import com.koreansignswipe.domain.port.PreferencesStore
import com.koreansignswipe.platform.locale.AppCompatLanguageAdapter
import com.koreansignswipe.platform.locale.AppLanguagePort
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

    /** Every preference read and write goes through the one coordinator (AUD-06). */
    @Provides
    @Singleton
    fun providePreferencesCoordinator(database: SignSwipeDatabase) = PreferencesCoordinator(RoomPreferencesStore(database))

    @Provides
    fun providePreferencesStore(coordinator: PreferencesCoordinator): PreferencesStore = coordinator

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

    /** The one local player for every Listen button (AUD-12). */
    @Provides
    @Singleton
    fun provideSpeech(@ApplicationContext context: Context): KoreanSpeechPort = Media3SpeechAdapter(context)

    @Provides
    fun providePlayKorean(catalog: CatalogPort, speech: KoreanSpeechPort, ids: IdGenerator) = PlayKorean(catalog, speech, ids)

    @Provides
    fun provideStopKorean(speech: KoreanSpeechPort) = StopKorean(speech)

    @Provides
    fun provideChangeVoice(preferences: PreferencesCoordinator, speech: KoreanSpeechPort) = ChangeVoice(preferences, speech)

    /** The app language lives in the platform, not in the learning database (design 8.2). */
    @Provides
    @Singleton
    fun provideAppLanguage(@ApplicationContext context: Context): AppLanguagePort = AppCompatLanguageAdapter(context)

    @Provides
    @Singleton
    fun provideAppCoordinator(learning: LearningStore, preferences: PreferencesStore) = AppCoordinator(learning, preferences)
}
