package com.koreansignswipe.data.mission

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class MissionCatalogAdapterTest {
    private val root = File(System.getProperty("androidProjectRoot"), "data/src/main/assets")

    @Test
    fun fiveMissionsHaveSameIdsAcrossLanguages() = runBlocking {
        val adapter = MissionCatalogAdapter { File(root, it).readText() }
        val en = adapter.read("en")
        val ja = adapter.read("ja")
        assertEquals(5, en.size)
        assertEquals(en.map { it.id }, ja.map { it.id })
        assertNotEquals(en[0].prompt, ja[0].prompt)
        assertTrue(en.all { it.version == "missions-v1" })
    }

    @Test
    fun missingPackFallsBackWholeItemAndVersionMismatchFailsClosed() = runBlocking {
        val adapter = MissionCatalogAdapter {
            if (it.endsWith("ja.json")) "{}" else File(root, it).readText()
        }
        assertEquals(adapter.read("en"), adapter.read("ja"))
        assertTrue(
            MissionCatalogAdapter { File(root, it).readText().replace("missions-v1", "old") }
                .read("en")
                .isEmpty()
        )
    }
}
