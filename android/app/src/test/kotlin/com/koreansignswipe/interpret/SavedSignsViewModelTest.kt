package com.koreansignswipe.interpret

import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.*
import com.koreansignswipe.fixtures.FakePreferencesStore
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.home.MainDispatcherRule
import com.koreansignswipe.locale.FakeAppLanguagePort
import com.koreansignswipe.platform.locale.LanguageChoice
import com.koreansignswipe.ui.interpret.SavedSignsViewModel
import com.koreansignswipe.ui.navigation.AppCoordinator
import com.koreansignswipe.ui.navigation.Route
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** FR-55/56, IN-15: Saved Signs are read from this device only; nothing here can reach the interpreter or credits. */
class SavedSignsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val signs = InterpretViewModelTest.Signs()
    private val learning = InMemoryLearningStore()
    private val app = AppCoordinator(learning, FakePreferencesStore()).also { it.goHome() }
    private val languages = FakeAppLanguagePort()

    private fun keep(id: String, at: Long, language: String = "ja") = kotlinx.coroutines.runBlocking {
        val i = (InterpretViewModelTest.success(id, language = language) as InterpretResult.Success).interpretation
        signs.save(i, byteArrayOf(7), at)
    }

    @Test
    fun theViewModelHasNoInterpreterOrScanCreditsToCall() {
        val parameters = SavedSignsViewModel::class.java.constructors.single().parameterTypes.toList()
        for (forbidden in listOf(SignInterpreterPort::class.java, CreditsPort::class.java, AdRewardPort::class.java, MissionAccessPort::class.java))
            assertFalse("$forbidden", forbidden in parameters)
    }

    @Test
    fun savedSignsAreListedAsWrittenAndTheAppLanguageIsOnlyALabel() {
        keep("a", 1_000)
        keep("b", 2_000, language = "zh-CN")
        val vm = SavedSignsViewModel(signs, languages, app)
        languages.choose(LanguageChoice.Explicit("en"))
        val state = vm.uiState.value
        assertFalse(state.loading)
        assertEquals(listOf("ja:Bonjuk, a porridge restaurant", "zh-CN:Bonjuk, a porridge restaurant"), state.signs.map { it.interpretation.meaning })
        assertEquals("en", state.appLanguage)
    }

    @Test
    fun openingAndDeletingTouchOnlyThatSign() = kotlinx.coroutines.runBlocking {
        keep("a", 1_000)
        keep("b", 2_000)
        val before = learning.read()
        val vm = SavedSignsViewModel(signs, languages, app)
        vm.open("a")
        assertEquals(Route.SignDetail("a"), app.route.value)
        assertArrayEquals(byteArrayOf(7), vm.photo("a"))
        vm.delete("a")
        assertEquals(listOf("b"), signs.saved.keys.toList())
        assertEquals("learning is untouched", before, learning.read())
    }
}
