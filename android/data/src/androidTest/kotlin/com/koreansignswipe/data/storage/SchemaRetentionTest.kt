package com.koreansignswipe.data.storage

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.koreansignswipe.domain.model.AppPreferences
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.PreferencesResult
import com.koreansignswipe.domain.model.QuizGrading
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.domain.model.VoiceId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * DB-13/14 for the only schema there is (v1). An app update with the same schema keeps learning, the
 * pending answer and preferences; a file Room cannot verify is reported and kept, never rebuilt empty.
 */
@RunWith(AndroidJUnit4::class)
class SchemaRetentionTest {
    private val databases = TestDatabases("schema")

    @After fun tearDown() = databases.closeAll()

    private val classify = Scenario.classify("classify", 1L, Scenario.started, Scenario.g01, LearningStatus.REVIEW)

    @Test fun sameSchemaUpdateKeepsEverything() = runBlocking { // DB-13
        val (name, db) = databases.fresh()
        RoomLearningStore(db).commit(Scenario.start)
        RoomLearningStore(db).commit(classify)
        RoomPreferencesStore(db).apply { completeOnboarding(); chooseVoice(VoiceId.GEMINI); chooseQuizGrading(QuizGrading.CHECK) }
        db.close()

        val updated = databases.reopen(name) // a new build opening the installed file
        val learning = (RoomLearningStore(updated).read() as ReadLearningResult.Loaded).learning
        assertEquals(VersionedLearning(2L, classify.nextState), learning)
        assertEquals("the pending answer comes back too", Scenario.g01, learning.state.pendingAnswer)
        assertEquals(PreferencesResult.Loaded(AppPreferences(true, VoiceId.GEMINI, QuizGrading.CHECK)), RoomPreferencesStore(updated).observe().first())
    }

    @Test fun unverifiableSchemaIsReportedAndKept() = runBlocking { // DB-14: no path, no destructive fallback
        val (name, db) = databases.fresh()
        RoomLearningStore(db).commit(Scenario.start)
        RoomPreferencesStore(db).chooseVoice(VoiceId.GEMINI)
        db.close()
        val path = databases.file(name).path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("UPDATE room_master_table SET identity_hash = 'not-this-build'")
        }

        val reopened = databases.reopen(name)
        assertEquals(ReadLearningResult.Unavailable(StoreFailure.UNSUPPORTED_SCHEMA), RoomLearningStore(reopened).read())
        assertTrue("preferences are not replaced by defaults", RoomPreferencesStore(reopened).observe().first() is PreferencesResult.Unavailable)
        reopened.close()
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY).use { raw ->
            raw.rawQuery("SELECT revision FROM learning_state", null).use { assertTrue(it.moveToFirst()); assertEquals(1L, it.getLong(0)) }
            raw.rawQuery("SELECT selectedVoiceId FROM app_preferences", null).use { assertTrue(it.moveToFirst()); assertEquals("gemini", it.getString(0)) }
        }
    }
}
