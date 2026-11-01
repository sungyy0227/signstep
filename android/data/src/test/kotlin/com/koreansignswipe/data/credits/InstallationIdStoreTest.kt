package com.koreansignswipe.data.credits

import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class InstallationIdStoreTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun uuidV4SurvivesNewInstancesAndLearningResetFiles() = runBlocking {
        val root = folder.newFolder()
        val first = InstallationIdStore(root).read()
        assertEquals(4, UUID.fromString(first).version())
        assertEquals(2, UUID.fromString(first).variant())
        File(root, "shops").apply { mkdirs() }.deleteRecursively()
        File(root, "mission-access").delete()
        assertEquals(first, InstallationIdStore(root).read())
        assertNotEquals(first, InstallationIdStore(folder.newFolder()).read())
    }

    @Test
    fun concurrentFirstRequestsUseSameIdentity() = runBlocking {
        val root = folder.newFolder()
        val ids = (1..20).map { async(Dispatchers.Default) { InstallationIdStore(root).read() } }.awaitAll()
        assertEquals(1, ids.toSet().size)
    }
}
