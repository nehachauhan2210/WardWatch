package com.ward.watch.di

import android.content.Context
import androidx.room.Room
import com.ward.watch.data.auth.UserPreferences
import com.ward.watch.data.local.WardWatchDao
import com.ward.watch.data.local.WardWatchDatabase
import com.ward.watch.data.sync.FakeWardServer
import com.ward.watch.data.sync.WardServer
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
    fun provideUserPreferences(@ApplicationContext context: Context): UserPreferences {
        return UserPreferences(context)
    }

    @Provides
    @Singleton
    fun provideWardWatchDatabase(@ApplicationContext context: Context): WardWatchDatabase {
        return Room.databaseBuilder(
            context.applicationContext,
            WardWatchDatabase::class.java,
            "ward_watch_database"
        )
            .fallbackToDestructiveMigration(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideWardWatchDao(database: WardWatchDatabase): WardWatchDao {
        return database.wardWatchDao()
    }

    /** Swap this line for a real API client when there is a real backend. */
    @Provides
    @Singleton
    fun provideWardServer(fakeServer: FakeWardServer): WardServer = fakeServer
}
