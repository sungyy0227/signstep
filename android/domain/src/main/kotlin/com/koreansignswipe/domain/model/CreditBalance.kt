package com.koreansignswipe.domain.model

/** Server-owned shared AI allowance. Both times are epoch milliseconds; reset is KST midnight. */
data class CreditBalance(
    val dailyFreeRemaining: Int,
    val dailyFreeLimit: Int,
    val rewardCredits: Int,
    val resetsAt: Long,
    val adsMode: String,
    val checkedAt: Long,
) {
    init {
        require(dailyFreeLimit > 0 && dailyFreeRemaining in 0..dailyFreeLimit)
        require(rewardCredits >= 0 && rewardCredits.toLong() + dailyFreeRemaining <= Int.MAX_VALUE)
        require(resetsAt > 0 && checkedAt >= 0)
    }

    val total: Int get() = dailyFreeRemaining + rewardCredits
    val demoAdsEnabled: Boolean get() = adsMode == "demo"
}

sealed interface CreditsResult {
    data class Success(val balance: CreditBalance) : CreditsResult
    data class Error(val code: MissionError, val retryable: Boolean = false) : CreditsResult
}

data class DemoAdGrant(val grantId: String, val minWatchSeconds: Int, val demo: Boolean = true)

sealed interface AdRewardResult {
    data class Started(val grant: DemoAdGrant) : AdRewardResult
    data class Completed(val grantId: String, val reward: Int, val demo: Boolean = true) : AdRewardResult
    data class Error(val code: MissionError, val retryable: Boolean = false) : AdRewardResult
}
