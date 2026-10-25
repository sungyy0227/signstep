package com.koreansignswipe.data.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.koreansignswipe.domain.model.AppPreferences
import com.koreansignswipe.domain.model.LearningChange
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.PreferenceWriteResult
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.QuizGrading
import com.koreansignswipe.domain.model.VoiceId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PreferencesStoreTest {
    private val databases = TestDatabases("preferences")

    @After fun tearDown() = databases.closeAll()

    @Test fun defaultsUntilWrittenAndEachWriteKeepsTheOtherColumn() = runBlocking {
        val (_, db) = databases.fresh()
        val store = RoomPreferencesStore(db)
        assertEquals(PreferencesResult.Loaded(AppPreferences.DEFAULT), store.observe().first())
        assertEquals(PreferenceWriteResult.Saved(AppPreferences(false, VoiceId.GEMINI)), store.chooseVoice(VoiceId.GEMINI))
        assertEquals(PreferenceWriteResult.Saved(AppPreferences(true, VoiceId.GEMINI)), store.completeOnboarding())
        assertEquals(PreferenceWriteResult.Saved(AppPreferences(true, VoiceId.TYPECAST)), store.chooseVoice(VoiceId.TYPECAST))
        assertEquals(PreferencesResult.Loaded(AppPreferences(true, VoiceId.TYPECAST)), store.observe().first())
    }

    @Test fun learningResetKeepsPreferences() = runBlocking { // FR-16 storage boundary
        val (_, db) = databases.fresh()
        val preferences = RoomPreferencesStore(db)
        preferences.completeOnboarding()
        preferences.chooseVoice(VoiceId.GEMINI)
        preferences.chooseQuizGrading(QuizGrading.CHECK)
        RoomLearningStore(db).commit(LearningChange("reset", 0L, LearningCommand.ResetLearning, 1L, LearningState.EMPTY))
        assertEquals("Reset keeps the guide, the voice and the quiz grading (MCQ-12)",
            PreferencesResult.Loaded(AppPreferences(true, VoiceId.GEMINI, QuizGrading.CHECK)), preferences.observe().first())
    }

    @Test fun unknownStoredVoiceStartsWithTheDefault() = runBlocking { // AUD-01
        val (_, db) = databases.fresh()
        db.preferencesDao().ensureRow(VoiceId.DEFAULT.value)
        db.preferencesDao().chooseVoice("retired-voice")
        assertEquals(PreferencesResult.Loaded(AppPreferences(false, VoiceId.TYPECAST)),
            RoomPreferencesStore(db).observe().first())
    }
}
