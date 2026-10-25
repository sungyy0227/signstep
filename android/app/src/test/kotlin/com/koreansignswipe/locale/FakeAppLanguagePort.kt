package com.koreansignswipe.locale

import com.koreansignswipe.platform.locale.AppLanguagePort
import com.koreansignswipe.platform.locale.AppLanguageState
import com.koreansignswipe.platform.locale.LanguageApplyResult
import com.koreansignswipe.platform.locale.LanguageChoice
import com.koreansignswipe.platform.locale.LanguageSelectionPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The platform's app language list in memory, with a device list that a test can change like the system settings. */
class FakeAppLanguagePort(var device: List<String> = listOf("en-US")) : AppLanguagePort {
    private var appLocales = emptyList<String>()
    val choices = mutableListOf<LanguageChoice>()
    private val current = MutableStateFlow(read())
    override val state: StateFlow<AppLanguageState> = current

    override fun choose(choice: LanguageChoice): LanguageApplyResult {
        choices += choice
        val next = LanguageSelectionPolicy.appLocalesFor(choice)
        if (next == appLocales) return LanguageApplyResult.Unchanged(current.value)
        appLocales = next
        current.value = read()
        return LanguageApplyResult.Applied(current.value)
    }

    override fun refresh() {
        current.value = read()
    }

    private fun read() = AppLanguageState(LanguageSelectionPolicy.choiceOf(appLocales), LanguageSelectionPolicy.resolve(appLocales, device))
}
