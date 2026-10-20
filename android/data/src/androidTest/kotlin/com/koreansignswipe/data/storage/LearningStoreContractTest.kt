package com.koreansignswipe.data.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.fixtures.LearningStoreContract
import org.junit.runner.RunWith

/** QLT-03: the same suite InMemoryLearningStoreContractTest runs, here on a real Room file database. */
@RunWith(AndroidJUnit4::class)
class LearningStoreContractTest : LearningStoreContract() {
    private val databases = TestDatabases("contract")

    override fun newStore(): LearningStore = RoomLearningStore(databases.fresh().second)

    override fun closeStores() = databases.closeAll()
}
