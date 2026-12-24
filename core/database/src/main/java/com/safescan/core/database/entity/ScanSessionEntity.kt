package com.safescan.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scan_sessions")
data class ScanSessionEntity(
    @PrimaryKey
    val scanId: String,
    val scanType: String,
    val startedAtEpochMillis: Long,
    val completedAtEpochMillis: Long? = null,
    val status: String,
    val scannedItemCount: Int = 0,
    val detectionCount: Int = 0,
    val errorMessage: String? = null
)
