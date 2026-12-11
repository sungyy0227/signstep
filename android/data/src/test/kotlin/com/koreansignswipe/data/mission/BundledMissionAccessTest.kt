package com.koreansignswipe.data.mission

import com.koreansignswipe.domain.port.MissionAccessPort
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The presenter's own build carries its access token, so nobody types it in during the demo. */
class BundledMissionAccessTest {
    private class Saved : MissionAccessPort {
        var token = ""
        var cleared = 0

        override suspend fun read() = token

        override suspend fun write(token: String) {
            this.token = token
        }

        override suspend fun clear() {
            cleared++
            token = ""
        }
    }

    @Test
    fun bundledTokenIsUsedAndSurvivesReset() = runBlocking {
        val saved = Saved()
        val access = BundledMissionAccess("a.b.c", saved)
        assertTrue(access.bundled)
        assertEquals("a.b.c", access.read())
        access.write("x.y.z")
        assertEquals("a.b.c", access.read())
        access.clear()
        assertEquals(1, saved.cleared)
        assertEquals("a.b.c", access.read())
    }

    @Test
    fun blankBuildTokenLeavesTheSavedTokenInCharge() = runBlocking {
        val saved = Saved()
        val access = BundledMissionAccess(" ", saved)
        assertFalse(access.bundled)
        assertEquals("", access.read())
        access.write("x.y.z")
        assertEquals("x.y.z", access.read())
        access.clear()
        assertEquals("", access.read())
    }
}
