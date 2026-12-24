package com.safescan.core.database.repository

import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.core.database.entity.ScanSessionEntity

data class ScanHistoryEntry(
    val session: ScanSessionEntity,
    val findings: List<ScanFindingEntity>
)
