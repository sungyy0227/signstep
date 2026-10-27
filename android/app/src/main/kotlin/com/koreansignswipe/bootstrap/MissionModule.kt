package com.koreansignswipe.bootstrap

import android.content.Context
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
    @Provides
    @Singleton
    fun catalog(@ApplicationContext context: Context): MissionCatalogPort =
        MissionCatalogAdapter { path ->
            context.assets.open(path).bufferedReader().use { it.readText() }
        }

    @Provides
    @Singleton
    fun judge(): MissionJudgePort = HttpMissionJudgeAdapter(WorkerHttpTransport())

    @Provides
    @Singleton
    fun attempts(db: SignSwipeDatabase): MissionAttemptStore = RoomMissionAttemptStore(db)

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
    ): MissionAccessPort = EncryptedMissionAccess(context, store)

    @Provides
    @Singleton
    fun privacy(access: MissionAccessPort, photos: MissionPhotoPort): MissionPrivacyPort =
        object : MissionPrivacyPort {
            override suspend fun clear() {
                access.clear()
                photos.clearAll()
            }
        }
}
