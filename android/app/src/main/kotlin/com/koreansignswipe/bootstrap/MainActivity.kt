package com.koreansignswipe.bootstrap

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.koreansignswipe.ui.onboarding.IntroScreen
import com.koreansignswipe.ui.theme.SignSwipeTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SignSwipeTheme { IntroScreen() } }
    }
}
