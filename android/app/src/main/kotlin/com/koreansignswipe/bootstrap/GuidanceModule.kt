package com.koreansignswipe.bootstrap

import android.content.Context
import com.koreansignswipe.data.storage.SharedPreferencesFeatureGuideStore
import com.koreansignswipe.domain.port.FeatureGuideStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object GuidanceModule {
    @Provides @Singleton
    fun provideGuideStore(@ApplicationContext context: Context): FeatureGuideStore = SharedPreferencesFeatureGuideStore(context)
}
