package com.koreansignswipe.data.mission

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.koreansignswipe.data.storage.*
import com.koreansignswipe.domain.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MissionMigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            SignSwipeDatabase::class.java,
        )

    @Test
    fun versionOneUpgradesWithoutLosingLearningOrPreferences() = runBlocking {
        val name = "mission-migration.db"
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(name)
        val original = LearningState.EMPTY.copy(studyDays = mapOf(LocalDateKey("2026-10-26") to 5))
        helper.createDatabase(name, 1).apply {
            execSQL(
                "INSERT INTO learning_state(singletonId,revision,schemaVersion,payloadJson) VALUES(1,7,?,?)",
                arrayOf(
                    LearningStateCodec.PAYLOAD_SCHEMA_VERSION,
                    LearningStateCodec.encode(original),
                ),
            )
            execSQL(
                "INSERT INTO app_preferences(singletonId,onboardingComplete,selectedVoiceId,preferencesRevision,quizGrading) VALUES(1,1,?,3,'CHECK')",
                arrayOf(VoiceId.DEFAULT.value),
            )
            close()
        }
        helper.runMigrationsAndValidate(name, 2, true, SignSwipeDatabase.MIGRATION_1_2).close()
        val db = SignSwipeDatabase.open(context, name)
        try {
            val read = (RoomLearningStore(db).read() as ReadLearningResult.Loaded).learning
            assertEquals(7L, read.revision)
            assertEquals(original, read.state)
            val preferences =
                (RoomPreferencesStore(db).observe().first() as PreferencesResult.Loaded).preferences
            assertTrue(preferences.onboardingComplete)
            assertEquals(QuizGrading.CHECK, preferences.quizGrading)
            assertTrue(db.missionDao().all().isEmpty())
            assertEquals(0L, db.missionDao().generation())
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
