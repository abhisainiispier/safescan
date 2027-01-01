package com.safescan.scanner.detection.di

import android.content.Context
import com.safescan.core.database.dao.ClassifiedSignatureDao
import com.safescan.core.database.dao.MalwareSignatureDao
import com.safescan.scanner.detection.ClassifiedSignatureFeedParser
import com.safescan.scanner.detection.KnownBenign
import com.safescan.scanner.detection.SignatureFeedParser
import com.safescan.scanner.detection.SignatureFreshnessPolicy
import com.safescan.scanner.detection.SignatureLookup
import com.safescan.scanner.detection.SignatureUpdateConfig
import com.safescan.scanner.detection.SignatureUpdateState
import com.safescan.scanner.detection.SignedFeedVerifier
import com.safescan.scanner.detection.ThreatMatch
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DetectionModule {
    @Provides
    @Singleton
    fun provideSignatureLookup(
        dao: MalwareSignatureDao,
        classifiedDao: ClassifiedSignatureDao,
        @ApplicationContext context: Context
    ): SignatureLookup =
        object : SignatureLookup {
            override suspend fun hasUsableDefinitions(): Boolean {
                val state = SignatureUpdateState(context)
                val legacyFreshness = SignatureFreshnessPolicy.evaluate(
                    state.lastGeneratedAt,
                    System.currentTimeMillis()
                )
                val legacyReady = dao.countForSource(SignatureUpdateConfig.SOURCE_ID) > 0 &&
                    legacyFreshness in setOf(
                        SignatureFreshnessPolicy.Freshness.FRESH,
                        SignatureFreshnessPolicy.Freshness.AGING
                    )
                val classifiedFreshness = SignatureFreshnessPolicy.evaluate(
                    classifiedDao.latestGeneratedAt() ?: 0L,
                    System.currentTimeMillis()
                )
                val classifiedReady = classifiedDao.countAll() > 0 &&
                    classifiedFreshness in setOf(
                        SignatureFreshnessPolicy.Freshness.FRESH,
                        SignatureFreshnessPolicy.Freshness.AGING
                    )
                return legacyReady || classifiedReady
            }

            override suspend fun find(sha256: String): ThreatMatch? =
                dao.findByHash(sha256)?.let {
                    ThreatMatch(it.sha256, it.threatName, it.source, it.confidence)
                } ?: classifiedDao.find(sha256, "MALICIOUS")?.let {
                    ThreatMatch(it.sha256, it.sourceLabel, it.source, "dataset_label")
                }

            override suspend fun findBenign(sha256: String): KnownBenign? =
                classifiedDao.find(sha256, "BENIGN")?.let {
                    KnownBenign(it.sha256, it.sourceLabel, it.source)
                }
        }

    @Provides
    @Singleton
    fun provideSignatureFeedParser(): SignatureFeedParser = SignatureFeedParser()

    @Provides
    @Singleton
    fun provideClassifiedSignatureFeedParser(): ClassifiedSignatureFeedParser = ClassifiedSignatureFeedParser()

    @Provides
    @Singleton
    fun provideSignedFeedVerifier(): SignedFeedVerifier = SignedFeedVerifier()
}
