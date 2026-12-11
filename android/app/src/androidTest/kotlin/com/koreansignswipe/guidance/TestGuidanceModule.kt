package com.koreansignswipe.guidance

import com.koreansignswipe.bootstrap.GuidanceModule
import com.koreansignswipe.domain.model.FeatureGuide
import com.koreansignswipe.domain.port.FeatureGuideStore
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Singleton

/** Other flow tests already cover their own feature; dedicated guide tests opt back into unseen guides. */
class TestGuideStore : FeatureGuideStore {
    val seen: MutableSet<FeatureGuide> = ConcurrentHashMap.newKeySet<FeatureGuide>().apply { addAll(FeatureGuide.entries) }
    override suspend fun hasSeen(guide: FeatureGuide) = guide in seen
    override suspend fun markSeen(guide: FeatureGuide): Boolean { seen += guide; return true }
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [GuidanceModule::class])
object TestGuidanceModule {
    @Provides @Singleton fun provideTestStore() = TestGuideStore()
    @Provides fun provideGuideStore(store: TestGuideStore): FeatureGuideStore = store
}
