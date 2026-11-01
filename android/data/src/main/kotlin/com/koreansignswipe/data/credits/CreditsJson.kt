package com.koreansignswipe.data.credits

import com.koreansignswipe.domain.model.CreditBalance
import com.koreansignswipe.domain.model.MissionError
import java.time.Instant
import org.json.JSONObject

internal fun JSONObject.exactInt(name: String): Int {
    val value = get(name)
    require(value is Number)
    val number = value.toDouble()
    require(number.isFinite() && number >= Int.MIN_VALUE && number <= Int.MAX_VALUE && number % 1.0 == 0.0)
    return number.toInt()
}

internal fun JSONObject.creditBalance(now: Long): CreditBalance = CreditBalance(
    exactInt("dailyFreeRemaining"),
    exactInt("dailyFreeLimit"),
    exactInt("rewardCredits"),
    Instant.parse(getString("resetsAt")).toEpochMilli(),
    getString("adsMode"),
    now,
)

internal fun creditError(code: String): MissionError = when (code) {
    "ACCESS_REQUIRED" -> MissionError.ACCESS_REQUIRED
    "ACCESS_EXPIRED" -> MissionError.ACCESS_EXPIRED
    "INSTALLATION_REQUIRED" -> MissionError.INSTALLATION_REQUIRED
    "CREDITS_EXHAUSTED" -> MissionError.CREDITS_EXHAUSTED
    "AD_NOT_FINISHED" -> MissionError.AD_NOT_FINISHED
    "AD_NOT_FOUND", "NOT_FOUND" -> MissionError.ADS_UNAVAILABLE
    "RATE_LIMITED" -> MissionError.RATE_LIMITED
    "SERVICE_UNAVAILABLE" -> MissionError.SERVICE_UNAVAILABLE
    else -> MissionError.INVALID_RESPONSE
}
