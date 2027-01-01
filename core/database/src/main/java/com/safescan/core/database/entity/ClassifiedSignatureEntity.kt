package com.safescan.core.database.entity

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "classified_signatures",
    primaryKeys = ["sha256", "classification"],
    indices = [Index(value = ["classification", "sha256"])]
)
data class ClassifiedSignatureEntity(
    val sha256: String,
    val classification: String,
    val sourceLabel: String,
    val source: String,
    val generatedAtEpochMillis: Long
)
