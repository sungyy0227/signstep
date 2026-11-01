package com.koreansignswipe.credits
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.*
import com.koreansignswipe.ui.credits.*
import com.koreansignswipe.ui.theme.SignSwipeTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
class ScanCreditFlowTest {
 @get:Rule val compose=createComposeRule()
 @Test fun exhaustedDemoRewardCanResumeWithTheSamePhoto() {
  var rewards=0;var resumed=0
  val access=object:MissionAccessPort{override suspend fun read()="fixture";override suspend fun write(token:String){};override suspend fun clear(){}}
  val credits=CreditsPort { CreditsResult.Success(CreditBalance(0,3,rewards,Long.MAX_VALUE,"demo",0)) }
  val ads=object:AdRewardPort{override suspend fun start(token:String)=AdRewardResult.Started(DemoAdGrant("fake",5));override suspend fun complete(grantId:String,token:String):AdRewardResult{rewards++;return AdRewardResult.Completed(grantId,1)}}
  compose.setContent {val scope=rememberCoroutineScope();val scan=remember{ScanCredits(credits,ads,access,{0},scope)}
   LaunchedEffect(Unit){scan.allow()}
   SignSwipeTheme {ScanCreditDialogs(scan){resumed++}}
  }
  compose.onNodeWithText("No scans remaining").assertExists()
  compose.onNodeWithTag("scan-watch").performClick()
  compose.onNodeWithText("Demo advertisement").assertExists()
  compose.waitUntil(12000){resumed==1}
  compose.onNodeWithText("+1 scan received").assertExists();assertEquals(1,rewards);assertEquals(1,resumed)
 }
}
