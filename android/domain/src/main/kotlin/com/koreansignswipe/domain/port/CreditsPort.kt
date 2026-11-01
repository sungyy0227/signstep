package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.AdRewardResult
import com.koreansignswipe.domain.model.CreditsResult

fun interface CreditsPort {
    suspend fun balance(token: String): CreditsResult
}

interface AdRewardPort {
    suspend fun start(token: String): AdRewardResult
    suspend fun complete(grantId: String, token: String): AdRewardResult
}
