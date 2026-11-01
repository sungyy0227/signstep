package com.koreansignswipe.domain.mission
import com.koreansignswipe.domain.model.MissionDeck
import com.koreansignswipe.domain.policy.MissionDeckPolicy
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test
class MissionDeckPolicyTest {
 private val ids=listOf("a","b","c","d","e")
 @Test fun everyRoundIsUniqueAndBoundariesNeverRepeat(){
  val p=MissionDeckPolicy(Random(42));var d:MissionDeck?=null;var last:String?=null
  repeat(20){ val round=mutableListOf<String>();repeat(ids.size){d=p.draw(d,ids,"v1",0);val current=requireNotNull(d!!.currentMissionId);assertNotEquals(last,current);round+=current;last=current};assertEquals(ids.toSet(),round.toSet()) }
 }
 @Test fun pickingDoesNotReorderAndNextDrawSkipsThePick(){
  val p=MissionDeckPolicy(Random(2));val d=p.draw(null,ids,"v1",0);val pick=d.order[d.cursor]
  val chosen=p.pick(d,ids,"v1",pick,1);assertEquals(d.order,chosen.order);assertEquals(d.cursor,chosen.cursor)
  assertNotEquals(pick,p.draw(chosen,ids,"v1",2).currentMissionId)
 }
 @Test fun addedRemovedAndDeletedCurrentAreReconciled(){
  val p=MissionDeckPolicy(Random(1));val d=p.draw(null,ids,"v1",0);val remaining=ids.filterNot{it==d.currentMissionId}+"new"
  val next=p.restore(d,remaining,"v2",1);assertFalse(next.order.contains(d.currentMissionId));assertTrue(next.order.contains("new"));assertTrue(remaining.contains(next.currentMissionId))
  assertEquals(next,p.restore(next,remaining,"v2",1))
 }
 @Test fun emptyAndSingleCatalogTerminate(){val p=MissionDeckPolicy(Random(0));assertNull(p.draw(null,emptyList(),"v",0).currentMissionId);var d=p.draw(null,listOf("a"),"v",0);repeat(10){d=p.draw(d,listOf("a"),"v",1);assertEquals("a",d.currentMissionId)}}
}
