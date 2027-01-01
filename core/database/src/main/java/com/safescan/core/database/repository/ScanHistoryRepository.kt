package com.safescan.core.database.repository

import com.safescan.core.database.SafeScanDatabase
import com.safescan.core.database.dao.ScanHistoryTotals
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class ScanHistoryRepository @Inject constructor(
    database: SafeScanDatabase
) {
    private val sessions = database.scanSessionDao()
    private val findings = database.scanFindingDao()

    /**
     * Observes only the newest [limit] sessions for the UI. Older records remain
     * stored and can be exposed later through paginated history.
     */
    fun observeHistory(limit: Int = DEFAULT_HISTORY_LIMIT): Flow<List<ScanHistoryEntry>> {
        require(limit > 0) { "History limit must be greater than zero." }
        return sessions.observeRecentWithFindings(limit).map { entries ->
            entries.map { entry ->
                ScanHistoryEntry(entry.session, entry.findings)
            }
        }
    }

    fun observeHistoryCount(): Flow<Int> = sessions.observeCount()

    /** SQLite calculates these metrics across every persisted scan session. */
    fun observeHistoryTotals(): Flow<ScanHistoryTotals> = sessions.observeHistoryTotals()

    fun observeSession(scanId: String): Flow<ScanHistoryEntry?> =
        sessions.observeWithFindings(scanId).map { entry ->
            entry?.let { ScanHistoryEntry(it.session, it.findings) }
        }

    suspend fun deleteSession(scanId: String) {
        // Room's foreign-key cascade removes the associated findings.
        sessions.deleteById(scanId)
    }

    suspend fun updateFindingAction(findingId: Long, action: String) {
        require(action.isNotBlank()) { "Action must not be blank." }
        findings.updateAction(findingId, action)
    }

    private companion object {
        const val DEFAULT_HISTORY_LIMIT = 100
    }
}
