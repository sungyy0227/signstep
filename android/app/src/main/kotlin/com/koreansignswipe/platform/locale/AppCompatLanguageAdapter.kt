package com.koreansignswipe.platform.locale

import android.app.LocaleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.LocaleManagerCompat
import androidx.core.os.LocaleListCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Per-app language through AppCompat (design 8.2): `setApplicationLocales` keeps the choice in the platform
 * (Android 13+) or in AppCompat's own store (`autoStoreLocales`, before 13) and recreates the activity. The
 * device list comes from the system, not from the app's possibly overridden configuration. Holds no Activity.
 */
class AppCompatLanguageAdapter(private val context: Context) : AppLanguagePort {
    private val current = MutableStateFlow(read())
    override val state: StateFlow<AppLanguageState> = current.asStateFlow()

    override fun choose(choice: LanguageChoice): LanguageApplyResult {
        val wanted = LanguageSelectionPolicy.appLocalesFor(choice)
        if (wanted == appLocales()) return LanguageApplyResult.Unchanged(current.value)
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(wanted.joinToString(",")))
        current.value = read()
        return LanguageApplyResult.Applied(current.value)
    }

    override fun refresh() {
        current.value = read()
    }

    private fun read(): AppLanguageState {
        val app = appLocales()
        return AppLanguageState(LanguageSelectionPolicy.choiceOf(app), LanguageSelectionPolicy.resolve(app, systemLocales()))
    }

    private fun appLocales(): List<String> = AppCompatDelegate.getApplicationLocales().tags()

    private fun systemLocales(): List<String> = LocaleManagerCompat.getSystemLocales(context).tags()

    private fun LocaleListCompat.tags(): List<String> = (0 until size()).mapNotNull { get(it)?.toLanguageTag() }

    companion object {
        /**
         * LOC-05 on Android 13+: AppCompat's one-time sync copies its own pre-13 store to the platform when it reads
         * the platform list as empty, but on the first launch it reads it before any activity context exists and so
         * clears a language chosen in the OS settings before the app was ever opened. With a platform choice there
         * is nothing to migrate, so mark the sync done the way AppCompat itself does. Call from Application.onCreate.
         */
        fun keepOsLanguageOnFirstLaunch(context: Context) {
            if (Build.VERSION.SDK_INT < 33) return
            val platform = context.getSystemService(LocaleManager::class.java)?.applicationLocales ?: return
            if (platform.isEmpty) return
            val holder = ComponentName(context, "androidx.appcompat.app.AppLocalesMetadataHolderService")
            val packages = context.packageManager
            if (packages.getComponentEnabledSetting(holder) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return
            packages.setComponentEnabledSetting(holder, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
