package com.koreansignswipe.bootstrap

import android.content.Context
import com.koreansignswipe.data.interpret.*
import com.koreansignswipe.data.credits.*
import com.koreansignswipe.data.mission.*
import com.koreansignswipe.data.storage.SignSwipeDatabase
import com.koreansignswipe.domain.port.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object MissionModule {
    @Provides @Singleton fun installation(@ApplicationContext context:Context)=InstallationIdStore(context.filesDir)
    @Provides @Singleton fun creditTransport(id:InstallationIdStore)=WorkerCreditsHttpTransport(installationId={id.read()})
    @Provides @Singleton fun credits(transport:WorkerCreditsHttpTransport):CreditsPort=HttpCreditsAdapter(transport)
    @Provides @Singleton fun ads(transport:WorkerCreditsHttpTransport):AdRewardPort=DemoAdRewardAdapter(transport)

    @Provides
    @Singleton
    fun catalog(@ApplicationContext context: Context): MissionCatalogPort =
        MissionCatalogAdapter { path ->
            context.assets.open(path).bufferedReader().use { it.readText() }
        }

    @Provides
    @Singleton
    fun judge(id:InstallationIdStore): MissionJudgePort = HttpMissionJudgeAdapter(WorkerHttpTransport(installationId={id.read()}))

    /** The sign interpreter shares the Worker, its access token and photo rules, on its own path. */
    @Provides
    @Singleton
    fun interpreter(id:InstallationIdStore): SignInterpreterPort =
        HttpSignInterpreterAdapter(
            WorkerHttpTransport({
                java.net.URL("https://korean-sign-study.vanilla-flappy-bird.workers.dev/v1/signs/interpret")
                    .openConnection() as java.net.HttpURLConnection
            },installationId={id.read()})
        )

    @Provides
    @Singleton
    fun attempts(db: SignSwipeDatabase): MissionAttemptStore = RoomMissionAttemptStore(db)

    @Provides
    @Singleton
    fun missionDeck(db: SignSwipeDatabase): MissionDeckStore = RoomMissionDeckStore(db)

    @Provides
    @Singleton
    fun activities(db: SignSwipeDatabase): StudyActivityPort = StudyActivityAdapter(db)

    @Provides
    @Singleton
    fun photos(@ApplicationContext context: Context): MissionPhotoPort = PhotoNormalizer(context)

    @Provides
    @Singleton
    fun access(
        @ApplicationContext context: Context,
        store: MissionAttemptStore,
    ): MissionAccessPort =
        BundledMissionAccess(com.koreansignswipe.BuildConfig.DEMO_ACCESS_TOKEN, EncryptedMissionAccess(context, store))

    /**
     * FR-54 Saved Signs: app-private files (not the cache), so the system does not clear them. The old saved-shops
     * folder is removed on first use (user decision 2026-11-01).
     */
    @Provides
    @Singleton
    fun signs(@ApplicationContext context: Context, db: SignSwipeDatabase): SavedSignsPort =
        RoomSavedSigns(db, java.io.File(context.filesDir, "signs"), legacy = java.io.File(context.filesDir, "shops"))

    /**
     * Reset removes what the camera features keep for learning: the access token, temporary photos and the mission
     * deck. Saved Signs stay (FR-58, user decision 2026-11-01); they are deleted one at a time.
     */
    @Provides
    @Singleton
    fun privacy(access: MissionAccessPort, photos: MissionPhotoPort, deck: MissionDeckStore): MissionPrivacyPort =
        object : MissionPrivacyPort {
            override suspend fun clear() {
                access.clear()
                photos.clearAll()
                deck.clear()
            }
        }
}
