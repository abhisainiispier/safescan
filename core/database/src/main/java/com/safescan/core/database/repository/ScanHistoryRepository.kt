package com.safescan.core.database.repository

import com.safescan.core.database.SafeScanDatabase
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

@Singleton
class ScanHistoryRepository @Inject constructor(
    database: SafeScanDatabase
) {
    private val sessions = database.scanSessionDao()
    private val findings = database.scanFindingDao()

    fun observeHistory(): Flow<List<ScanHistoryEntry>> =
        combine(sessions.observeAll(), findings.observeAll()) { scanSessions, allFindings ->
            scanSessions.map { session ->
                ScanHistoryEntry(
                    session = session,
                    findings = allFindings.filter { it.scanId == session.scanId }
                )
            }
        }

    fun observeSession(scanId: String): Flow<ScanHistoryEntry?> =
        combine(sessions.observeAll(), findings.observeForScan(scanId)) { scanSessions, scanFindings ->
            scanSessions.firstOrNull { it.scanId == scanId }?.let {
                ScanHistoryEntry(it, scanFindings)
            }
        }

    suspend fun deleteSession(scanId: String) {
        // Room's foreign-key cascade removes the associated findings.
        sessions.deleteById(scanId)
    }

    suspend fun updateFindingAction(findingId: Long, action: String) {
        require(action.isNotBlank()) { "Action must not be blank." }
        findings.updateAction(findingId, action)
    }
}
