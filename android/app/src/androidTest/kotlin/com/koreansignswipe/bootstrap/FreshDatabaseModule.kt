package com.koreansignswipe.bootstrap

import android.content.Context
import com.koreansignswipe.data.storage.SignSwipeDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.util.UUID
import javax.inject.Singleton

/**
 * Every instrumented test starts from an empty real Room file (first install), independent of what
 * the installed app saved before. Only the file name differs from production.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DatabaseModule::class])
object FreshDatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SignSwipeDatabase {
        context.databaseList().filter { it.startsWith(PREFIX) }.forEach(context::deleteDatabase)
        return SignSwipeDatabase.open(context, "$PREFIX${UUID.randomUUID()}.db")
    }

    private const val PREFIX = "instrumented-"
}
