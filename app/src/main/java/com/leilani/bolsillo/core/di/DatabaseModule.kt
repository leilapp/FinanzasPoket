package com.leilani.bolsillo.core.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.leilani.bolsillo.core.database.BolsilloDatabase
import com.leilani.bolsillo.core.database.CategorySeed
import com.leilani.bolsillo.core.time.AppClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context, clock: AppClock): BolsilloDatabase =
        Room.databaseBuilder(context, BolsilloDatabase::class.java, BolsilloDatabase.NAME)
            .addMigrations(*BolsilloDatabase.MIGRATIONS)
            .addCallback(object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    CategorySeed.insert(db, clock.millis())
                }
            })
            .build()

    @Provides
    fun provideCategoryDao(db: BolsilloDatabase) = db.categoryDao()

    @Provides
    fun provideMovementDao(db: BolsilloDatabase) = db.movementDao()

    @Provides
    fun provideLoanDao(db: BolsilloDatabase) = db.loanDao()

    @Provides
    @Singleton
    fun provideClock(): AppClock = AppClock()
}
