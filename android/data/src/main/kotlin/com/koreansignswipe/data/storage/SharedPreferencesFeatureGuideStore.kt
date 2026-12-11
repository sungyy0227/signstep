package com.koreansignswipe.data.storage

import android.content.Context
import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.domain.port.FeatureGuideStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SharedPreferencesFeatureGuideStore(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val fileName: String = "feature-guides",
) : FeatureGuideStore {
    override suspend fun hasSeen(guide: FeatureGuide): Boolean = withContext(dispatcher) {
        context.getSharedPreferences(fileName, Context.MODE_PRIVATE).getBoolean(guide.key, false)
    }

    override suspend fun markSeen(guide: FeatureGuide): Boolean = withContext(dispatcher) {
        context.getSharedPreferences(fileName, Context.MODE_PRIVATE).edit().putBoolean(guide.key, true).commit()
    }
}
