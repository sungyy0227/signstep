package com.koreansignswipe.data.mission

import com.koreansignswipe.data.storage.RoomLearningStore
import com.koreansignswipe.data.storage.TestDatabases
import com.koreansignswipe.domain.model.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class MissionAccessTest {
    private val databases = TestDatabases("mission-access")

    @After
    fun close() {
        databases.context.getSharedPreferences("mission-access", 0).edit().clear().commit()
        databases.closeAll()
    }

    @Test
    fun encryptedAtRestAndResetInvalidatesAccess() = runBlocking {
        val (_, db) = databases.fresh()
        val port = EncryptedMissionAccess(databases.context, RoomMissionAttemptStore(db))
        port.write("fixture.token.signature")
        assertEquals("fixture.token.signature", port.read())
        assertFalse(
            databases.context
                .getSharedPreferences("mission-access", 0)
                .all
                .values
                .joinToString()
                .contains("fixture.token.signature")
        )
        RoomLearningStore(db)
            .commit(
                LearningChange("reset", 0, LearningCommand.ResetLearning, 123, LearningState.EMPTY)
            )
        assertEquals("", port.read())
        port.write("fixture.new.signature")
        port.clear()
        assertEquals("", port.read())
    }
}
