package com.koreansignswipe.platform.locale

import android.content.Context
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
}
