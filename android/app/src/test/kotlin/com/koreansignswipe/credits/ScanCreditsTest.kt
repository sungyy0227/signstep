package com.koreansignswipe.credits
import com.koreansignswipe.fixtures.*
import com.koreansignswipe.domain.port.*
import com.koreansignswipe.ui.credits.ScanCredits
import kotlinx.coroutines.test.*
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Test
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScanCreditsTest {
 private val access=object:MissionAccessPort {override suspend fun read()="fixture";override suspend fun write(token:String){};override suspend fun clear(){}}
 @Test fun zeroBlocksAnalysisAndCompletedAdRefreshesBalanceAndResumes()=runTest {
  val c=FakeCredits(0);val a=FakeAds(c);val scan=ScanCredits(c,a,access,{0},this);var resumed=0
  assertFalse(scan.allow());assertTrue(scan.state.value.exhausted)
  scan.watch{resumed++};runCurrent();assertEquals(5,scan.state.value.seconds)
  advanceTimeBy(5000);runCurrent();assertEquals(1,a.completions);assertEquals(1,resumed);assertEquals(1,scan.state.value.balance!!.total);assertTrue(scan.allow())
 }
 @Test fun earlyCloseAndProductionModeNeverGrantReward()=runTest {
  val c=FakeCredits(0);val a=FakeAds(c);val scan=ScanCredits(c,a,access,{0},this)
  scan.refresh();scan.watch{};runCurrent();advanceTimeBy(2000);scan.cancelAd();advanceUntilIdle();assertEquals(0,a.completions)
  c.mode="off";scan.refresh();scan.watch{};advanceUntilIdle();assertEquals(0,a.completions);assertFalse(scan.state.value.watching)
 }

 @Test fun cachedZeroRechecksServerEvenWhenDeviceClockIsBehind()=runTest {
  val c=FakeCredits(0);val scan=ScanCredits(c,FakeAds(c),access,{0},this)
  assertFalse(scan.allow());c.rewards=1
  assertTrue(scan.allow());assertEquals(1,scan.state.value.balance!!.total)
 }
 @Test fun tokenReplacementDiscardsEarlierBalanceResponse()=runTest {
  val old=kotlinx.coroutines.CompletableDeferred<com.koreansignswipe.domain.model.CreditsResult>()
  var token="old"
  val tokens=object:MissionAccessPort {override suspend fun read()=token;override suspend fun write(value:String){token=value};override suspend fun clear(){token=""}}
  val c=CreditsPort { if(it=="old")old.await() else com.koreansignswipe.domain.model.CreditsResult.Success(com.koreansignswipe.domain.model.CreditBalance(3,3,0,Long.MAX_VALUE,"off",0)) }
  val scan=ScanCredits(c,FakeAds(FakeCredits()),tokens,{0},this)
  val first=launch {scan.refresh()};runCurrent();token="new";scan.clear();scan.refresh()
  old.complete(com.koreansignswipe.domain.model.CreditsResult.Success(com.koreansignswipe.domain.model.CreditBalance(0,3,0,Long.MAX_VALUE,"demo",0)));first.join()
  assertEquals(3,scan.state.value.balance!!.total);assertFalse(scan.state.value.balance!!.demoAdsEnabled)
 }
}
