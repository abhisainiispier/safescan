package com.safescan.scanner.scan.di

import com.safescan.scanner.hash.ApkHashing
import com.safescan.scanner.hash.Sha256Hasher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ScanModule {
    @Provides
    @Singleton
    fun provideSha256Hasher(): Sha256Hasher = Sha256Hasher()

    @Provides
    @Singleton
    fun provideApkHashing(hasher: Sha256Hasher): ApkHashing = ApkHashing(hasher)
}
