package com.koreansignswipe.data.interpret

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.koreansignswipe.data.storage.SignSwipeDatabase
import com.koreansignswipe.domain.model.*
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** FR-42: saved shops survive a restart, are kept once per request, and leave nothing behind when deleted. */
class ShopHistoryStoreTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SignSwipeDatabase::class.java)

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "shop-history.db"
    private val dir = File(context.filesDir, "shop-history-test")
    private val opened = mutableListOf<SignSwipeDatabase>()

    private fun open(): RoomShopHistory {
        val db = SignSwipeDatabase.open(context, name).also { opened += it }
        return RoomShopHistory(db, dir)
    }

    private fun shop(id: String, status: InterpretStatus = InterpretStatus.IDENTIFIED) =
        ShopInterpretation(id, status, "RESTAURANT", "KOREAN_PORRIDGE", DescriptionLevel.SPECIFIC, "shop-taxonomy-v1", "gpt-6.1-terra")

    private val photo = byteArrayOf(-1, -40, 1, 2, 3, -1, -39)

    @After
    fun tearDown() {
        opened.forEach { it.close() }
        context.deleteDatabase(name)
        dir.deleteRecursively()
    }

    @Test
    fun aSavedShopAndItsPhotoSurviveAReopenNewestFirst() = runBlocking {
        context.deleteDatabase(name)
        val history = open()
        assertTrue(history.save(shop("11111111-1111-4111-8111-111111111111"), photo, 1_000))
        assertTrue(history.save(shop("22222222-2222-4222-8222-222222222222"), photo, 2_000))
        opened.removeAt(0).close()
        val reopened = open()
        val saved = reopened.observe().first()
        assertEquals(listOf("22222222-2222-4222-8222-222222222222", "11111111-1111-4111-8111-111111111111"), saved.map { it.interpretation.requestId })
        assertEquals(shop("11111111-1111-4111-8111-111111111111"), saved[1].interpretation)
        assertEquals(1_000L, saved[1].savedAtMs)
        assertArrayEquals(photo, reopened.photo("11111111-1111-4111-8111-111111111111"))
    }

    @Test
    fun theSameRequestIsKeptOnceAndOnlyIdentifiedResultsAreKept() = runBlocking {
        context.deleteDatabase(name)
        val history = open()
        val id = "33333333-3333-4333-8333-333333333333"
        assertTrue(history.save(shop(id), photo, 1_000))
        assertTrue("saving again is not an error", history.save(shop(id), byteArrayOf(9), 5_000))
        assertFalse(history.save(shop("44444444-4444-4444-8444-444444444444", InterpretStatus.UNSUPPORTED), photo, 1_000))
        assertFalse("a request ID is never a path", history.save(shop("../../escape"), photo, 1_000))
        val saved = history.observe().first()
        assertEquals(1, saved.size)
        assertEquals(1_000L, saved.single().savedAtMs)
        assertArrayEquals("the first photo stays", photo, history.photo(id))
    }

    @Test
    fun deleteAndClearRemoveRowsAndPhotos() = runBlocking {
        context.deleteDatabase(name)
        val history = open()
        val a = "55555555-5555-4555-8555-555555555555"
        val b = "66666666-6666-4666-8666-666666666666"
        history.save(shop(a), photo, 1_000)
        history.save(shop(b), photo, 2_000)
        history.delete(a)
        assertEquals(listOf(b), history.observe().first().map { it.interpretation.requestId })
        assertNull(history.photo(a))
        history.clear()
        assertTrue(history.observe().first().isEmpty())
        assertNull(history.photo(b))
        assertTrue("no photo is left on disk", dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun versionTwoUpgradesWithAnEmptyShopList() = runBlocking {
        context.deleteDatabase(name)
        helper.createDatabase(name, 2).apply {
            execSQL("INSERT INTO mission_epoch(id,generation) VALUES(1,4)")
            close()
        }
        helper.runMigrationsAndValidate(name, 3, true, SignSwipeDatabase.MIGRATION_2_3).close()
        val history = open()
        assertTrue(history.observe().first().isEmpty())
        assertEquals("earlier data is kept", 4L, opened.single().missionDao().generation())
    }
}
