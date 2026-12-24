package com.safescan.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "scan_findings",
    foreignKeys = [
        ForeignKey(
            entity = ScanSessionEntity::class,
            parentColumns = ["scanId"],
            childColumns = ["scanId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["scanId"]),
        Index(value = ["sha256"]),
        Index(value = ["packageName"])
    ]
)
data class ScanFindingEntity(
    @PrimaryKey(autoGenerate = true)
    val findingId: Long = 0,
    val scanId: String,
    val itemType: String,
    val displayName: String,
    val packageName: String? = null,
    val documentUri: String? = null,
    val sha256: String? = null,
    val riskLevel: String,
    val reason: String,
    val detectedAtEpochMillis: Long,
    val actionTaken: String? = null
)
