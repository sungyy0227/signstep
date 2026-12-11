package com.koreansignswipe.ui.navigation

import com.koreansignswipe.ui.guidance.FeatureGuidesHost

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.koreansignswipe.ui.mission.MissionScreen
import com.koreansignswipe.ui.interpret.InterpretScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.ui.catalog.BrowseScreen
import com.koreansignswipe.ui.catalog.DetailScreen
import com.koreansignswipe.ui.catalog.RecordsScreen
import com.koreansignswipe.ui.interpret.SignDetailScreen
import com.koreansignswipe.ui.home.HomeScreen
import com.koreansignswipe.ui.learning.LearningScreen
import com.koreansignswipe.ui.onboarding.OnboardingScreen
import com.koreansignswipe.ui.quiz.QuizScreen
import com.koreansignswipe.ui.settings.SettingsScreen
import com.koreansignswipe.ui.speech.ListenViewModel
import com.koreansignswipe.ui.speech.LocalListen
import com.koreansignswipe.ui.streak.StreakScreen
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** Root screen: reads the saved state once per process, then shows the current route. Every Listen button shares [listen]. */
@Composable
fun AppScreen(app: AppCoordinator, listen: ListenViewModel = hiltViewModel()) {
    val route by app.route.collectAsStateWithLifecycle()
    // The two camera screens survive process death: the camera app may push this one out of memory.
    var cameraScreen by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(app) {
        if (app.route.value == Route.Loading) {
            app.resolve()
            if (app.route.value == Route.Home) when (cameraScreen) {
                "missions" -> app.openMissions()
                "interpret" -> app.openInterpret()
            }
        }
    }
    LaunchedEffect(route) {
        if (route != Route.Loading) cameraScreen = when (route) { Route.Missions -> "missions"; Route.Interpret -> "interpret"; else -> "" }
    }
    CompositionLocalProvider(LocalListen provides listen) {
        Routes(app, route)
        FeatureGuidesHost()
    }
}

@Composable
private fun Routes(app: AppCoordinator, route: Route) {
    Box(
        Modifier.fillMaxSize().background(SignSwipeTheme.colors.bg).testTag("screen-background")
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(Modifier.widthIn(max = SignSwipeSizes.maxContentWidth).fillMaxSize()) {
            when (val current = route) {
                Route.Loading -> Unit
                is Route.Onboarding -> OnboardingScreen(current.replay)
                Route.Home -> HomeScreen()
                is Route.Browse -> BrowseScreen(current.categoryId)
                Route.Records -> RecordsScreen(onTab = app::openTab)
                Route.Streak -> StreakScreen()
                Route.Quiz -> QuizScreen()
                Route.Missions -> MissionScreen(onHome = app::goHome)
                Route.Interpret -> InterpretScreen(onHome = app::goHome)
                is Route.Detail -> DetailScreen(current.cardId)
                is Route.SignDetail -> SignDetailScreen(current.requestId, onBack = app::backFromDetail)
                is Route.Learning -> LearningScreen()
                Route.Settings -> SettingsScreen()
            }
        }
    }
}
