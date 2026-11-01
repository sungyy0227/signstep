package com.koreansignswipe.data.mission
import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.koreansignswipe.data.storage.SignSwipeDatabase
import com.koreansignswipe.domain.model.MissionDeck
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
class MissionDeckStoreTest {
 @get:Rule val helper=MigrationTestHelper(InstrumentationRegistry.getInstrumentation(),SignSwipeDatabase::class.java)
 @Test fun reopenKeepsDeckAndClearRemovesOnlyDeck()=runBlocking {
  val context=ApplicationProvider.getApplicationContext<Context>();val name="deck-reopen.db";context.deleteDatabase(name)
  val expected=MissionDeck("missions-v1",listOf("a","b"),1,"a","draw",123)
  var db=SignSwipeDatabase.open(context,name)
  RoomMissionDeckStore(db).write(expected);db.close();db=SignSwipeDatabase.open(context,name)
  try{assertEquals(expected,RoomMissionDeckStore(db).read());RoomMissionDeckStore(db).clear();assertNull(RoomMissionDeckStore(db).read())}finally{db.close();context.deleteDatabase(name)}
 }
 @Test fun migrationThreeToFourPreservesExistingRows()=runBlocking {
  val context=ApplicationProvider.getApplicationContext<Context>();val name="deck-migration.db";context.deleteDatabase(name)
  helper.createDatabase(name,3).apply {
   execSQL("INSERT INTO mission_epoch(id,generation) VALUES(1,7)")
   execSQL("INSERT INTO shop_interpretations VALUES('shop','IDENTIFIED','CAFE','CAFE_GENERAL','GENERAL','shop-taxonomy-v1','fixture',42)")
   close()
  }
  helper.runMigrationsAndValidate(name,4,true,SignSwipeDatabase.MIGRATION_3_4).apply {
   query("SELECT generation FROM mission_epoch").use { assertTrue(it.moveToFirst());assertEquals(7L,it.getLong(0)) }
   query("SELECT COUNT(*) FROM shop_interpretations").use { assertTrue(it.moveToFirst());assertEquals(1,it.getInt(0)) }
   query("SELECT COUNT(*) FROM mission_deck").use { assertTrue(it.moveToFirst());assertEquals(0,it.getInt(0)) }
   close()
  };context.deleteDatabase(name); Unit
 }
}
