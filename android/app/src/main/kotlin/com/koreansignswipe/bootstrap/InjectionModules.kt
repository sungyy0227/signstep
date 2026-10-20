package com.koreansignswipe.bootstrap

import com.koreansignswipe.domain.port.EpochClock
import com.koreansignswipe.data.time.SystemClockAdapter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ClockModule {
    @Provides
    @Singleton
    fun provideEpochClock(): EpochClock = SystemClockAdapter()
}
