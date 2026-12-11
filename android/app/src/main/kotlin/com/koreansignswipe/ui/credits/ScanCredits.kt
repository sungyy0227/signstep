package com.koreansignswipe.ui.credits
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ScanCreditState(val balance:CreditBalance?=null,val details:Boolean=false,val exhausted:Boolean=false,val watching:Boolean=false,val seconds:Int=0,val rewarded:Boolean=false,val busy:Boolean=false,val offline:Boolean=false,val failed:Boolean=false,val stale:Boolean=false)
class ScanCredits(private val credits:CreditsPort,private val ads:AdRewardPort,private val access:MissionAccessPort,private val clock:EpochClock,private val scope:CoroutineScope) {
 private val mutable=MutableStateFlow(ScanCreditState());val state=mutable.asStateFlow()
 private var adJob:Job?=null
 private var resume=false
 private var generation=0
 private var refreshSerial=0
 suspend fun refresh():CreditBalance? {
  val mine=generation;val serial=++refreshSerial
  val token=access.read();if(token.isBlank())return null
  val result=credits.balance(token)
  if(mine!=generation || serial!=refreshSerial || token!=access.read())return null
  return when(result) {
   is CreditsResult.Success -> {mutable.update{it.copy(balance=result.balance,offline=false,failed=false)};result.balance}
   is CreditsResult.Error -> {mutable.update{it.copy(offline=result.code==MissionError.OFFLINE || result.code==MissionError.TIMEOUT,failed=true)};null}
  }
 }
 /** Both features share one server balance but keep their own view models, so each entry asks again; the chip shows … until then. */
 suspend fun reenter(){mutable.update{it.copy(stale=true)};try{refresh()}finally{mutable.update{it.copy(stale=false)}}}
 suspend fun allow(recovery:Boolean=false):Boolean {
  if(recovery)return true // Same request ID only: server lookup runs before balance/paid work.
  val old=state.value.balance
  val balance=if(old==null || old.total==0 || state.value.failed || clock.nowMs()>=old.resetsAt) refresh() else old
  if(balance==null)return false
  if(balance.total==0){resume=true;mutable.update{it.copy(exhausted=true)};return false}
  mutable.update{it.copy(exhausted=false)}
  return true
 }
 fun received(balance:CreditBalance?){if(balance!=null)mutable.update{it.copy(balance=balance)};resume=true;mutable.update{it.copy(exhausted=true)}}
 fun details(){mutable.update{it.copy(details=true)}}
 fun dismiss(){mutable.update{it.copy(details=false,exhausted=false,rewarded=false)}}
 fun clear(){generation++;refreshSerial++;adJob?.cancel();mutable.value=ScanCreditState();resume=false}
 fun cancelAd(){adJob?.cancel();mutable.update{it.copy(watching=false,busy=false)}}
 fun watch(onResume:()->Unit) {
  if(!state.value.balance.let{it?.demoAdsEnabled==true} || state.value.busy || state.value.watching)return
  // The sheet stays open while busy; with no wait (the server's demo setting) there is no countdown screen at all.
  mutable.update{it.copy(busy=true,failed=false)}
  adJob=scope.launch {
   try {
    val token=access.read()
    when(val started=ads.start(token)) {
     is AdRewardResult.Started -> {
      val wait=started.grant.minWatchSeconds
      if(wait>0){
       mutable.update{it.copy(details=false,exhausted=false,watching=true,seconds=wait,busy=false)}
       repeat(wait){delay(1000);mutable.update{it.copy(seconds=(it.seconds-1).coerceAtLeast(0))}}
       mutable.update{it.copy(busy=true)}
      }
      when(ads.complete(started.grant.grantId,token)) {
       // When a send was waiting for this scan it simply continues; otherwise a short confirmation is shown.
       is AdRewardResult.Completed -> {refresh();val shouldResume=resume;resume=false;mutable.update{it.copy(details=false,exhausted=false,watching=false,busy=false,rewarded=!shouldResume)};if(shouldResume)onResume()}
       else -> mutable.update{it.copy(watching=false,busy=false,failed=true,details=true)}
      }
     }
     else -> mutable.update{it.copy(busy=false,failed=true,details=true)}
    }
   } catch(e:CancellationException){throw e} catch(_:Exception){mutable.update{it.copy(watching=false,busy=false,failed=true,details=true)}}
  }
 }
}
