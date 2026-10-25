package com.koreansignswipe.bootstrap

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.koreansignswipe.platform.lifecycle.AppInterruptionAdapter
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.AppScreen
import com.koreansignswipe.ui.theme.SignSwipeTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var app: AppCoordinator
    @Inject lateinit var interruptions: AppInterruptionAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(interruptions)
        // The prototype uses a fixed light palette even when the device is dark.
        val lightBars = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK)
        enableEdgeToEdge(statusBarStyle = lightBars, navigationBarStyle = lightBars)
        setContent { SignSwipeTheme { AppScreen(app) } }
    }
}
