package com.safescan.scanner.detection.di

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import com.safescan.core.database.dao.MalwareSignatureDao\nimport com.safescan.core.database.dao.ClassifiedSignatureDao
import com.safescan.scanner.detection.SignatureFeedParser
import com.safescan.scanner.detection.SignatureLookup
import com.safescan.scanner.detection.SignatureUpdateState
import com.safescan.scanner.detection.SignatureFreshnessPolicy
import com.safescan.scanner.detection.SignatureUpdateConfig
import com.safescan.scanner.detection.SignedFeedVerifier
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
    fun provideSignatureLookup(
        dao: MalwareSignatureDao,
        @ApplicationContext context: Context
    ): SignatureLookup =
        object : SignatureLookup {
            override suspend fun hasUsableDefinitions(): Boolean {
                val state = SignatureUpdateState(context)
                val freshness = SignatureFreshnessPolicy.evaluate(
                    state.lastGeneratedAt,
                    System.currentTimeMillis()
                )
                return dao.countForSource(SignatureUpdateConfig.SOURCE_ID) > 0 &&
                    freshness in setOf(
                        SignatureFreshnessPolicy.Freshness.FRESH,
                        SignatureFreshnessPolicy.Freshness.AGING
                    )
            }

            override suspend fun find(sha256: String): ThreatMatch? =
                dao.findByHash(sha256)?.let {
                    ThreatMatch(it.sha256, it.threatName, it.source, it.confidence)
                }
        }

    @Provides
    @Singleton
    fun provideSignatureFeedParser(): SignatureFeedParser = SignatureFeedParser()\n\n    @Provides\n    @Singleton\n    fun provideClassifiedSignatureFeedParser(): com.safescan.scanner.detection.ClassifiedSignatureFeedParser =\n        com.safescan.scanner.detection.ClassifiedSignatureFeedParser()

    @Provides
    @Singleton
    fun provideSignedFeedVerifier(): SignedFeedVerifier = SignedFeedVerifier()
}
