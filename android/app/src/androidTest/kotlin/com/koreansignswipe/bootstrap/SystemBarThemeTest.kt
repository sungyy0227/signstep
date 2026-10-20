package com.koreansignswipe.bootstrap

import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class SystemBarThemeTest {
    @get:Rule val hilt = HiltAndroidRule(this)

    @Test fun fixedLightScreenKeepsDarkSystemIconsInNightMode() {
        hilt.inject()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val previousMode = AppCompatDelegate.getDefaultNightMode()
        // UNSPECIFIED is the initial follow-system policy, but setDefaultNightMode
        // accepts only -1..3. Restore its equivalent public policy, not -100.
        val restoreMode = if (previousMode == AppCompatDelegate.MODE_NIGHT_UNSPECIFIED)
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM else previousMode
        try {
            instrumentation.runOnMainSync {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    assertEquals(Configuration.UI_MODE_NIGHT_YES,
                        activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
                    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                    assertTrue("Dark status icons must remain readable on the fixed light screen",
                        controller.isAppearanceLightStatusBars)
                    assertTrue("Dark navigation icons must remain readable on the fixed light screen",
                        controller.isAppearanceLightNavigationBars)
                }
            }
        } finally {
            instrumentation.runOnMainSync {
                AppCompatDelegate.setDefaultNightMode(restoreMode)
                assertEquals(restoreMode, AppCompatDelegate.getDefaultNightMode())
            }
        }
    }
}
