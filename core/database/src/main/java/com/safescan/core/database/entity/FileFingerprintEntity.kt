package com.safescan.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "file_fingerprints",
    indices = [Index(value = ["sha256"])]
)
data class FileFingerprintEntity(
    @PrimaryKey
    val documentUri: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedEpochMillis: Long?,
    val sha256: String,
    val lastScannedAtEpochMillis: Long,
    val lastKnownRiskLevel: String
)
