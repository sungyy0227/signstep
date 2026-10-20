package com.koreansignswipe.fixtures

import com.koreansignswipe.domain.port.LearningStore

/** The fake side of QLT-03; data's LearningStoreContractTest runs the same suite on Room. */
class InMemoryLearningStoreContractTest : LearningStoreContract() {
    override fun newStore(): LearningStore = InMemoryLearningStore()
}
