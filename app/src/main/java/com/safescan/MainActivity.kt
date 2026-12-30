package com.safescan

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Surface
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.safescan.core.database.repository.ScanHistoryRepository
import com.safescan.scanner.permissions.AppPermissionAudit
import com.safescan.scanner.permissions.PermissionAuditEngine
import com.safescan.scanner.scan.InstalledAppSource
import com.safescan.scanner.scan.SafDocumentTreeWalker
import com.safescan.scanner.scan.ScanCoordinator
import com.safescan.scanner.scan.ThreatActionHandler
import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.scanner.scan.ScanProgress
import com.safescan.ui.DashboardScanState
import com.safescan.ui.SafeScanApp
import com.safescan.ui.theme.SafeScanTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var historyRepository: ScanHistoryRepository
    @Inject lateinit var installedAppSource: InstalledAppSource
    @Inject lateinit var scanCoordinator: ScanCoordinator
    @Inject lateinit var threatActionHandler: ThreatActionHandler
    @Inject lateinit var documentTreeWalker: SafDocumentTreeWalker
    @Inject lateinit var permissionAuditEngine: PermissionAuditEngine

    private val mutableScanState = MutableStateFlow(DashboardScanState())
    private val mutableAudits = MutableStateFlow<List<AppPermissionAudit>>(emptyList())
    private val scanState = mutableScanState.asStateFlow()
    private val audits = mutableAudits.asStateFlow()
    private var activeScanJob: Job? = null
    private var permissionAuditJob: Job? = null

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) startFolderScan(uri)
    }

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) startSelectedFileScan(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val currentScan = scanState.collectAsStateWithLifecycle().value
            val currentAudits = audits.collectAsStateWithLifecycle().value
            SafeScanTheme {
                Surface {
                    SafeScanApp(
                        historyRepository = historyRepository,
                        scanState = currentScan,
                        permissionAudits = currentAudits,
                        onQuickScan = ::startQuickScan,
                        onCancelScan = ::cancelScan,
                        onFolderScan = { folderPicker.launch(null) },
                        onIndividualFileScan = { filePicker.launch(arrayOf("*/*")) },
                        onPermissionAudit = ::startPermissionAudit,
                        onCancelPermissionAudit = ::cancelPermissionAudit,
                        onFindingAction = ::performFindingAction
                    )
                }
            }
        }
    }

    private fun startQuickScan() {
        if (mutableScanState.value.running) return
        activeScanJob = lifecycleScope.launch {
            mutableScanState.value = DashboardScanState(running = true, title = "Quick scan starting")
            try {
                stopPermissionAudit()
                val apps = withContext(Dispatchers.IO) { installedAppSource.getInstalledApps() }
                if (apps.isEmpty()) {
                    mutableScanState.value = DashboardScanState(
                        title = "No visible apps found",
                        message = "Android did not return any launchable apps to scan. You can still scan selected files or folders."
                    )
                    return@launch
                }
                scanCoordinator.quickScan(apps).collect(::onScanProgress)
            } catch (cancelled: CancellationException) {
                onScanCancelled()
                throw cancelled
            } catch (error: Exception) {
                mutableScanState.value = DashboardScanState(title = "Scan could not start", message = error.message ?: "Unexpected scan error")
            } finally {
                activeScanJob = null
            }
        }
    }

    private fun startFolderScan(treeUri: Uri) {
        if (mutableScanState.value.running) return
        activeScanJob = lifecycleScope.launch {
            mutableScanState.value = DashboardScanState(running = true, title = "Preparing folder scan")
            try {
                stopPermissionAudit()
                runCatching {
                    contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val documents = withContext(Dispatchers.IO) {
                    documentTreeWalker.listFiles(contentResolver, treeUri)
                }
                if (documents.isEmpty()) {
                    mutableScanState.value = DashboardScanState(
                        title = "No files found",
                        message = "The selected folder contains no readable child documents within the scan limits."
                    )
                    return@launch
                }
                scanCoordinator.fileScan(contentResolver, documents).collect(::onScanProgress)
            } catch (cancelled: CancellationException) {
                onScanCancelled()
                throw cancelled
            } catch (error: Exception) {
                mutableScanState.value = DashboardScanState(title = "File scan could not start", message = error.message ?: "Unexpected scan error")
            } finally {
                activeScanJob = null
            }
        }
    }

    private fun startSelectedFileScan(uris: List<Uri>) {
        if (mutableScanState.value.running) return
        activeScanJob = lifecycleScope.launch {
            mutableScanState.value = DashboardScanState(running = true, title = "Preparing file scan")
            try {
                stopPermissionAudit()
                val documents = withContext(Dispatchers.IO) {
                    uris.map { uri ->
                        runCatching {
                            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val name = runCatching {
                            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                                ?.use { cursor ->
                                    if (cursor.moveToFirst()) cursor.getString(0) else null
                                }
                        }.getOrNull()?.takeIf { it.isNotBlank() }
                            ?: uri.lastPathSegment?.takeIf { it.isNotBlank() }
                            ?: "Selected file"
                        com.safescan.scanner.scan.SelectedDocument(uri, name)
                    }
                }
                if (documents.isEmpty()) {
                    mutableScanState.value = DashboardScanState(
                        title = "No files selected",
                        message = "Select at least one file to start a scan."
                    )
                    return@launch
                }
                scanCoordinator.fileScan(contentResolver, documents).collect(::onScanProgress)
            } catch (cancelled: CancellationException) {
                onScanCancelled()
                throw cancelled
            } catch (error: Exception) {
                mutableScanState.value = DashboardScanState(
                    title = "File scan could not start",
                    message = error.message ?: "Unexpected scan error"
                )
            } finally {
                activeScanJob = null
            }
        }
    }

    private fun onScanCancelled() {
        mutableScanState.value = mutableScanState.value.copy(
            running = false,
            title = "Scan cancelled",
            message = "The scan was stopped. Any results already saved remain in scan history; cancellation during preparation may occur before a history record is created."
        )
    }

    private fun cancelScan() {
        val job = activeScanJob ?: return
        mutableScanState.value = mutableScanState.value.copy(
            title = "Stopping scan",
            message = "Finishing the cancellation and saving scan history."
        )
        job.cancel()
    }

    private fun onScanProgress(progress: ScanProgress) {
        when (progress) {
            is ScanProgress.Started -> mutableScanState.value = DashboardScanState(
                running = true,
                title = "Scan in progress",
                total = progress.totalItems
            )
            is ScanProgress.ItemCompleted -> mutableScanState.value = mutableScanState.value.copy(
                completed = progress.completed,
                total = progress.total,
                latestItem = progress.name
            )
            is ScanProgress.Finished -> mutableScanState.value = DashboardScanState(
                title = if (progress.detections > 0) "Scan completed — detections found" else "Scan completed",
                completed = progress.scanned,
                total = progress.scanned,
                detections = progress.detections,
                errors = progress.errors,
                hasScanResult = true,
                message = "Checked ${progress.scanned} items. ${progress.detections} confirmed matches; ${progress.errors} item(s) could not be fully scanned."
            )
        }
    }

    private fun performFindingAction(finding: ScanFindingEntity) {
        lifecycleScope.launch {
            try {
                val packageName = finding.packageName
                if (!packageName.isNullOrBlank()) {
                    threatActionHandler.requestUninstall(packageName)
                    historyRepository.updateFindingAction(finding.findingId, "UNINSTALL_REQUESTED")
                } else {
                    val rawUri = finding.documentUri ?: throw IllegalArgumentException("No document URI is available.")
                    val deleted = withContext(Dispatchers.IO) {
                        threatActionHandler.deleteSelectedDocument(Uri.parse(rawUri))
                    }
                    historyRepository.updateFindingAction(finding.findingId, if (deleted) "FILE_DELETED" else "DELETE_NOT_COMPLETED")
                    mutableScanState.value = mutableScanState.value.copy(
                        message = if (deleted) "The document provider accepted the file deletion." else "The document provider did not delete the file."
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableScanState.value = mutableScanState.value.copy(message = "Action could not be completed: " + (error.message ?: "unknown error"))
            }
        }
    }

    private suspend fun stopPermissionAudit() {
        permissionAuditJob?.cancelAndJoin()
        permissionAuditJob = null
    }

    private fun cancelPermissionAudit() {
        permissionAuditJob?.cancel()
    }

    private fun startPermissionAudit() {
        if (mutableScanState.value.running) {
            mutableScanState.value = mutableScanState.value.copy(
                message = "Wait for the current scan to finish before starting a permission audit."
            )
            return
        }
        if (permissionAuditJob?.isCompleted == false) return
        permissionAuditJob = lifecycleScope.launch {
            val runningJob = currentCoroutineContext()[Job]
            mutableScanState.value = mutableScanState.value.copy(
                auditRunning = true,
                auditCompleted = 0,
                auditTotal = 0,
                message = "Preparing permission audit."
            )
            val completedAudits = mutableListOf<AppPermissionAudit>()
            try {
                mutableAudits.value = emptyList()
                withContext(Dispatchers.IO) {
                    val apps = installedAppSource.getInstalledApps()
                    mutableScanState.value = mutableScanState.value.copy(
                        auditTotal = apps.size,
                        message = if (apps.isEmpty()) "No visible apps were available for permission review." else "Reviewing app permissions."
                    )
                    val coroutineContext = currentCoroutineContext()
                    for ((index, app) in apps.withIndex()) {
                        coroutineContext.ensureActive()
                        try {
                            completedAudits += permissionAuditEngine.audit(app.packageName, app.displayName)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // One package disappearing or rejecting inspection must not abort the full audit.
                        } finally {
                            mutableScanState.value = mutableScanState.value.copy(auditCompleted = index + 1)
                        }
                    }
                }
                mutableAudits.value = completedAudits.toList()
                mutableScanState.value = mutableScanState.value.copy(
                    auditRunning = false,
                    message = "Permission audit completed. Reviewed ${mutableScanState.value.auditCompleted} of ${mutableScanState.value.auditTotal} visible apps."
                )
            } catch (cancelled: CancellationException) {
                mutableAudits.value = completedAudits.toList()
                mutableScanState.value = mutableScanState.value.copy(
                    auditRunning = false,
                    message = "Permission audit cancelled. Partial results are shown for ${completedAudits.size} apps reviewed."
                )
                throw cancelled
            } catch (error: Exception) {
                mutableScanState.value = mutableScanState.value.copy(
                    auditRunning = false,
                    message = "Permission audit failed: ${error.message ?: "unknown error"}"
                )
            } finally {
                if (permissionAuditJob === runningJob) {
                    permissionAuditJob = null
                }
            }
        }
    }
}
