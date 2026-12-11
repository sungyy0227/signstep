package com.koreansignswipe.guidance

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.domain.port.FeatureGuideStore
import com.koreansignswipe.ui.guidance.FeatureGuidesHost
import com.koreansignswipe.ui.guidance.FeatureGuidesViewModel
import com.koreansignswipe.ui.theme.SignSwipeTheme
import java.util.Locale
import org.junit.Rule
import org.junit.Test

class FeatureGuideLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun allSevenGuidesCanBeDismissedInJapaneseAtTwoHundredPercent() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = Configuration(base.resources.configuration).apply {
            setLocale(Locale.JAPANESE)
            screenWidthDp = 320
        }
        val context = base.createConfigurationContext(configuration)
        val vm = FeatureGuidesViewModel(object : FeatureGuideStore {
            override suspend fun hasSeen(guide: FeatureGuide) = false
            override suspend fun markSeen(guide: FeatureGuide) = true
        })
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides configuration,
                LocalDensity provides Density(base.resources.displayMetrics.density, 2f)) {
                SignSwipeTheme { Box(Modifier.width(320.dp)) { FeatureGuidesHost(vm) } }
            }
        }
        FeatureGuide.entries.forEach { guide ->
            compose.runOnIdle { vm.replay(guide) }
            compose.onAllNodesWithTag("guide-step").assertCountEquals(3)
            compose.onNodeWithTag("guide-step-last").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("guide-done").assertIsDisplayed().performClick()
        }
    }
}
