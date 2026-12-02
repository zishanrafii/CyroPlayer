package com.rafi.cyroplayer.di

import android.content.Context
import androidx.room.Room
import com.rafi.cyroplayer.data.local.AppDatabase
import com.rafi.cyroplayer.data.local.MIGRATION_5_6
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "media_player.db")
            // Never silently erase playlists, favorites, bookmarks, or privacy settings.
            // Add explicit Room migrations whenever the schema version changes.
            .addMigrations(MIGRATION_5_6)
            .build()

    @Provides
    fun provideContext(@ApplicationContext context: Context): Context = context
}
