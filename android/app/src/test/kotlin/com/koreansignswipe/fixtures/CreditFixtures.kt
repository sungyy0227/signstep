package com.koreansignswipe.fixtures
import com.koreansignswipe.domain.model.*
import com.koreansignswipe.domain.port.*
class FakeCredits(var remaining:Int=3,var rewards:Int=0,var mode:String="demo"):CreditsPort {
 var gate:kotlinx.coroutines.CompletableDeferred<Unit>?=null
 override suspend fun balance(token:String):CreditsResult {gate?.await();return CreditsResult.Success(CreditBalance(remaining,3,rewards,Long.MAX_VALUE,mode,0))}
}
class FakeAds(private val credits:FakeCredits):AdRewardPort {
 var completions=0
 override suspend fun start(token:String)=AdRewardResult.Started(DemoAdGrant("fixture-grant",5))
 override suspend fun complete(grantId:String,token:String):AdRewardResult {completions++;credits.rewards++;return AdRewardResult.Completed(grantId,1)}
}
