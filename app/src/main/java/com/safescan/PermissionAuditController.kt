package com.safescan

import com.safescan.scanner.permissions.AppPermissionAudit
import com.safescan.scanner.permissions.PermissionAuditEngine
import com.safescan.scanner.scan.InstalledAppSource
import dagger.hilt.android.scopes.SingletonScoped
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PermissionAuditStatus { IDLE, PREPARING, REVIEWING, COMPLETED, CANCELLED, FAILED }

data class PermissionAuditSnapshot(
    val running: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val audits: List<AppPermissionAudit> = emptyList(),
    val status: PermissionAuditStatus = PermissionAuditStatus.IDLE,
    val error: String? = null
)

/**
 * Owns the permission audit for the lifetime of the application process rather
 * than an Activity. Activity recreation can therefore reconnect to the current
 * progress and results without cancelling or restarting the audit.
 */
@Singleton
class PermissionAuditController @Inject constructor(
    private val installedAppSource: InstalledAppSource,
    private val permissionAuditEngine: PermissionAuditEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(PermissionAuditSnapshot())
    val state: StateFlow<PermissionAuditSnapshot> = mutableState.asStateFlow()
    private var auditJob: Job? = null

    @Synchronized
    fun start() {
        if (auditJob?.isActive == true) return
        mutableState.value = PermissionAuditSnapshot(
            running = true,
            status = PermissionAuditStatus.PREPARING
        )
        auditJob = scope.launch {
            val runningJob = currentCoroutineContext()[Job]
            val completedAudits = mutableListOf<AppPermissionAudit>()
            try {
                val apps = installedAppSource.getInstalledApps()
                mutableState.value = mutableState.value.copy(
                    total = apps.size,
                    status = PermissionAuditStatus.REVIEWING
                )
                val context = currentCoroutineContext()
                for ((index, app) in apps.withIndex()) {
                    context.ensureActive()
                    try {
                        completedAudits += permissionAuditEngine.audit(app.packageName, app.displayName)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // A package may disappear or reject inspection during the audit.
                    } finally {
                        mutableState.value = mutableState.value.copy(completed = index + 1)
                    }
                }
                mutableState.value = mutableState.value.copy(
                    running = false,
                    audits = completedAudits.toList(),
                    status = PermissionAuditStatus.COMPLETED
                )
            } catch (cancelled: CancellationException) {
                mutableState.value = mutableState.value.copy(
                    running = false,
                    audits = completedAudits.toList(),
                    status = PermissionAuditStatus.CANCELLED
                )
                throw cancelled
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(
                    running = false,
                    audits = completedAudits.toList(),
                    status = PermissionAuditStatus.FAILED,
                    error = error.message
                )
            } finally {
                synchronized(this@PermissionAuditController) {
                    if (auditJob === runningJob) auditJob = null
                }
            }
        }
    }

    fun cancel() {
        auditJob?.cancel()
    }

    suspend fun stopAndJoin() {
        val job = synchronized(this) { auditJob } ?: return
        job.cancelAndJoin()
        synchronized(this) {
            if (auditJob === job) auditJob = null
        }
    }
}
