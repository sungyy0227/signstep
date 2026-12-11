package com.koreansignswipe.data.storage

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import com.koreansignswipe.domain.model.FeatureGuide
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FeatureGuideStoreTest {
    @Test fun aNewAdapterKeepsAcknowledgementsSeparateForEveryGuide() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = "guide-test-${UUID.randomUUID()}"
        try {
            val first = SharedPreferencesFeatureGuideStore(context, fileName = file)
            FeatureGuide.entries.forEach { assertFalse(first.hasSeen(it)) }
            assertTrue(first.markSeen(FeatureGuide.QUIZ))
            val restarted = SharedPreferencesFeatureGuideStore(context, fileName = file)
            assertTrue(restarted.hasSeen(FeatureGuide.QUIZ))
            FeatureGuide.entries.filter { it != FeatureGuide.QUIZ }.forEach { assertFalse(restarted.hasSeen(it)) }
            FeatureGuide.entries.forEach { assertTrue(restarted.markSeen(it)) }
            FeatureGuide.entries.forEach { assertTrue(SharedPreferencesFeatureGuideStore(context, fileName = file).hasSeen(it)) }
        } finally { context.deleteSharedPreferences(file) }
    }
}
