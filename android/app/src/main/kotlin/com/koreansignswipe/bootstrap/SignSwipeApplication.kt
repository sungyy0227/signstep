package com.koreansignswipe.bootstrap

import android.app.Application
import com.koreansignswipe.platform.locale.AppCompatLanguageAdapter
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SignSwipeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppCompatLanguageAdapter.keepOsLanguageOnFirstLaunch(this)
    }
}
