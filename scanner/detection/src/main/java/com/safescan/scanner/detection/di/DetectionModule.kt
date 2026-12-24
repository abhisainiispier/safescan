package com.safescan.scanner.detection.di

import com.safescan.core.database.dao.MalwareSignatureDao
import com.safescan.scanner.detection.SignatureLookup
import com.safescan.scanner.detection.ThreatMatch
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DetectionModule {
    @Provides
    @Singleton
    fun provideSignatureLookup(dao: MalwareSignatureDao): SignatureLookup =
        object : SignatureLookup {
            override suspend fun find(sha256: String): ThreatMatch? =
                dao.findByHash(sha256)?.let {
                    ThreatMatch(it.sha256, it.threatName, it.source, it.confidence)
                }
        }
}
