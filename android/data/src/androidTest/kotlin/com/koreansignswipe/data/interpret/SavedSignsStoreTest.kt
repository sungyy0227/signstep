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

/**
 * FR-54~58, IN-14: Saved Signs survive a restart with their words as written, are kept once per request, and leave
 * nothing behind when deleted. The v4→v5 upgrade drops the old ID-only shops and keeps learning.
 */
class SavedSignsStoreTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SignSwipeDatabase::class.java)

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "saved-signs.db"
    private val dir = File(context.filesDir, "saved-signs-test")
    private val legacy = File(context.filesDir, "saved-shops-legacy-test")
    private val opened = mutableListOf<SignSwipeDatabase>()

    private fun open(into: File = dir): RoomSavedSigns {
        val db = SignSwipeDatabase.open(context, name).also { opened += it }
        return RoomSavedSigns(db, into, legacy)
    }

    private fun sign(id: String, status: SignReadStatus = SignReadStatus.READ, language: String = "ja") =
        if (status == SignReadStatus.READ)
            SignInterpretation(id, status, "본죽", "お粥の専門店「本粥」です。",
                listOf(SignTerm("본죽", "チェーン店の名前です。", true), SignTerm("죽", "お粥。", false)), "", language, "sign-meaning-v1", "gpt-6.1-terra")
        else SignInterpretation(id, status, "", "", emptyList(), "", language, "sign-meaning-v1", "gpt-6.1-terra")

    private val photo = byteArrayOf(-1, -40, 1, 2, 3, -1, -39)

    @After
    fun tearDown() {
        opened.forEach { it.close() }
        context.deleteDatabase(name)
        dir.setWritable(true)
        dir.deleteRecursively()
        legacy.deleteRecursively()
    }

    @Test
    fun aSavedSignAndItsPhotoSurviveAReopenNewestFirstInTheirOwnLanguage() = runBlocking {
        context.deleteDatabase(name)
        val signs = open()
        assertTrue(signs.save(sign("11111111-1111-4111-8111-111111111111"), photo, 1_000))
        assertTrue(signs.save(sign("22222222-2222-4222-8222-222222222222", language = "zh-TW"), photo, 2_000))
        opened.removeAt(0).close()
        val reopened = open()
        val saved = reopened.observe().first()
        assertEquals(listOf("22222222-2222-4222-8222-222222222222", "11111111-1111-4111-8111-111111111111"), saved.map { it.interpretation.requestId })
        assertEquals(sign("11111111-1111-4111-8111-111111111111"), saved[1].interpretation)
        assertEquals("zh-TW", saved[0].interpretation.language)
        assertEquals(1_000L, saved[1].savedAtMs)
        assertArrayEquals(photo, reopened.photo("11111111-1111-4111-8111-111111111111"))
    }

    @Test
    fun theSameRequestIsKeptOnceAndOnlyReadSignsAreKept() = runBlocking {
        context.deleteDatabase(name)
        val signs = open()
        val id = "33333333-3333-4333-8333-333333333333"
        assertTrue(signs.save(sign(id), photo, 1_000))
        assertTrue("saving again is not an error", signs.save(sign(id), byteArrayOf(9), 5_000))
        assertFalse(signs.save(sign("44444444-4444-4444-8444-444444444444", SignReadStatus.UNREADABLE), photo, 1_000))
        assertFalse(signs.save(sign("45454545-4545-4545-8545-454545454545", SignReadStatus.NO_KOREAN), photo, 1_000))
        assertFalse("a request ID is never a path", signs.save(sign("../../escape"), photo, 1_000))
        assertFalse("no photo, no record", signs.save(sign("46464646-4646-4646-8646-464646464646"), ByteArray(0), 1_000))
        val saved = signs.observe().first()
        assertEquals(1, saved.size)
        assertEquals(1_000L, saved.single().savedAtMs)
        assertArrayEquals("the first photo stays", photo, signs.photo(id))
        assertEquals(listOf("$id.jpg"), dir.list()?.toList())
    }

    @Test
    fun deleteRemovesOnlyThatRowAndItsPhoto() = runBlocking {
        context.deleteDatabase(name)
        val signs = open()
        val a = "55555555-5555-4555-8555-555555555555"
        val b = "66666666-6666-4666-8666-666666666666"
        signs.save(sign(a), photo, 1_000)
        signs.save(sign(b), photo, 2_000)
        signs.delete(a)
        assertEquals(listOf(b), signs.observe().first().map { it.interpretation.requestId })
        assertNull(signs.photo(a))
        assertArrayEquals(photo, signs.photo(b))
        assertEquals(listOf("$b.jpg"), dir.list()?.toList())
    }

    @Test
    fun aMissingPhotoLeavesTheRecordReadable() = runBlocking {
        context.deleteDatabase(name)
        val signs = open()
        val id = "77777777-7777-4777-8777-777777777777"
        signs.save(sign(id), photo, 1_000)
        File(dir, "$id.jpg").delete()
        assertNull(signs.photo(id))
        assertEquals(sign(id), signs.observe().first().single().interpretation)
    }

    @Test
    fun aStorageFailureSavesNothingAndReportsIt() = runBlocking {
        context.deleteDatabase(name)
        val blocked = File(context.filesDir, "saved-signs-blocked-test").apply { deleteRecursively(); writeText("not a folder") }
        try {
            val signs = open(File(blocked, "signs"))
            assertFalse(signs.save(sign("88888888-8888-4888-8888-888888888888"), photo, 1_000))
            assertTrue(signs.observe().first().isEmpty())
        } finally {
            blocked.delete()
        }
    }

    @Test
    fun versionFourUpgradeDropsOldShopsAndKeepsLearningAndMissions() = runBlocking {
        context.deleteDatabase(name)
        helper.createDatabase(name, 4).apply {
            execSQL("INSERT INTO mission_epoch(id,generation) VALUES(1,4)")
            execSQL("INSERT INTO learning_state(singletonId,revision,schemaVersion,payloadJson) VALUES(1,9,1,'{}')")
            execSQL("INSERT INTO shop_interpretations VALUES('shop','IDENTIFIED','CAFE','CAFE_GENERAL','GENERAL','shop-taxonomy-v1','fixture',42)")
            close()
        }
        legacy.mkdirs()
        File(legacy, "shop.jpg").writeBytes(photo)
        helper.runMigrationsAndValidate(name, 5, true, SignSwipeDatabase.MIGRATION_4_5).apply {
            query("SELECT revision FROM learning_state").use { assertTrue(it.moveToFirst()); assertEquals(9L, it.getLong(0)) }
            query("SELECT name FROM sqlite_master WHERE name='shop_interpretations'").use { assertFalse(it.moveToFirst()) }
            close()
        }
        val signs = open()
        assertTrue(signs.observe().first().isEmpty())
        assertEquals("earlier data is kept", 4L, opened.single().missionDao().generation())
        assertFalse("old shop photos are removed", legacy.exists())
    }
}
