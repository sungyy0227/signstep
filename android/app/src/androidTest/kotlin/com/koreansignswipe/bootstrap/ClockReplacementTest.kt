package com.koreansignswipe.bootstrap

import com.koreansignswipe.domain.port.EpochClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
@UninstallModules(ClockModule::class)
class ClockReplacementTest {
    @get:Rule val hilt = HiltAndroidRule(this)
    @Inject lateinit var clock: EpochClock

    @Module
    @InstallIn(SingletonComponent::class)
    object TestClockModule {
        @Provides fun provideClock(): EpochClock = EpochClock { 42L }
    }

    @Test fun replacesExternalClockWithoutChangingDomain() {
        hilt.inject()
        assertEquals(42L, clock.nowMs())
    }
}
