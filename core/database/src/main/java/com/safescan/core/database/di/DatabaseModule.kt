package com.safescan.core.database.di

import android.content.Context
import androidx.room.Room
import com.safescan.core.database.SafeScanDatabase
import com.safescan.core.database.dao.ClassifiedSignatureDao
import com.safescan.core.database.dao.FileFingerprintDao
import com.safescan.core.database.dao.MalwareSignatureDao
import com.safescan.core.database.dao.ScanFindingDao
import com.safescan.core.database.dao.ScanSessionDao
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
    fun provideSafeScanDatabase(
        @ApplicationContext context: Context
    ): SafeScanDatabase =
        Room.databaseBuilder(
            context,
            SafeScanDatabase::class.java,
            SafeScanDatabase.DATABASE_NAME
        ).addMigrations(SafeScanDatabase.MIGRATION_1_2).build()

    @Provides
    fun provideScanSessionDao(database: SafeScanDatabase): ScanSessionDao =
        database.scanSessionDao()

    @Provides
    fun provideScanFindingDao(database: SafeScanDatabase): ScanFindingDao =
        database.scanFindingDao()

    @Provides
    fun provideMalwareSignatureDao(database: SafeScanDatabase): MalwareSignatureDao =
        database.malwareSignatureDao()

    @Provides
    fun provideClassifiedSignatureDao(database: SafeScanDatabase): ClassifiedSignatureDao =
        database.classifiedSignatureDao()

    @Provides
    fun provideFileFingerprintDao(database: SafeScanDatabase): FileFingerprintDao =
        database.fileFingerprintDao()
}
