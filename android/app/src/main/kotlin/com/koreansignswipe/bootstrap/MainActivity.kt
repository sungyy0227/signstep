package com.koreansignswipe.bootstrap

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.koreansignswipe.domain.port.MissionPhotoPort
import kotlinx.coroutines.launch
import com.koreansignswipe.platform.lifecycle.AppInterruptionAdapter
import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.AppScreen
import com.koreansignswipe.ui.theme.SignSwipeTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var app: AppCoordinator
    @Inject lateinit var interruptions: AppInterruptionAdapter
    @Inject lateinit var languages: AppLanguagePort
    @Inject lateinit var missionPhotos: MissionPhotoPort

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(interruptions)
        lifecycleScope.launch { missionPhotos.prune() }
        // A language change, in the app or in the system settings, recreates this activity: read it again.
        languages.refresh()
        // The prototype uses a fixed light palette even when the device is dark.
        val lightBars = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK)
        enableEdgeToEdge(statusBarStyle = lightBars, navigationBarStyle = lightBars)
        setContent { SignSwipeTheme { AppScreen(app) } }
    }
}
