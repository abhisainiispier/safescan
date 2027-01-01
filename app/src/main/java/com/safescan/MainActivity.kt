package com.safescan

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Surface
import androidx.lifecycle.lifecycleScope
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.safescan.core.database.repository.ScanHistoryRepository
import com.safescan.scanner.permissions.AppPermissionAudit
import com.safescan.scanner.permissions.PermissionAuditEngine
import com.safescan.scanner.scan.InstalledAppSource
import com.safescan.scanner.scan.SafDocumentTreeWalker
import com.safescan.scanner.scan.SavedDocumentSelectionPolicy
import com.safescan.scanner.scan.ScanRequestStore
import com.safescan.scanner.scan.ThreatActionHandler
import com.safescan.scanner.scan.UserInitiatedScanWorker
import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.ui.FindingResolutionPolicy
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
    @Inject lateinit var threatActionHandler: ThreatActionHandler
    @Inject lateinit var documentTreeWalker: SafDocumentTreeWalker
    @Inject lateinit var permissionAuditEngine: PermissionAuditEngine

    private val mutableScanState = MutableStateFlow(DashboardScanState())
    private val mutableAudits = MutableStateFlow<List<AppPermissionAudit>>(emptyList())
    private val scanState = mutableScanState.asStateFlow()
    private val audits = mutableAudits.asStateFlow()
    private var permissionAuditJob: Job? = null
    private var folderListingJob: Job? = null
    @Volatile private var activeScanRequestId: String? = null

    private val folderPreferences by lazy { getSharedPreferences("safescan_file_access", MODE_PRIVATE) }
    private val pendingUninstallPreferences by lazy { getSharedPreferences("safescan_pending_uninstall", MODE_PRIVATE) }

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) showFileScanMessage(getString(R.string.folder_selection_cancelled))
        else startFolderScan(uri)
    }

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) showFileScanMessage(getString(R.string.no_files_selected_retry))
        else startSelectedFileScan(uris)
    }

    override fun onResume() {
        super.onResume()
        verifyPendingUninstall()
    }

    private fun verifyPendingUninstall() {
        val packageName = pendingUninstallPreferences.getString("package_name", null) ?: return
        val findingId = pendingUninstallPreferences.getLong("finding_id", -1L)
        lifecycleScope.launch {
            val removed = withContext(Dispatchers.IO) {
                runCatching { installedAppSource.getInstalledApp(packageName) == null }.getOrDefault(false)
            }
            if (FindingResolutionPolicy.shouldResolveAppUninstall(removed, findingId)) {
                historyRepository.updateFindingAction(findingId, "APP_UNINSTALLED")
                pendingUninstallPreferences.edit().clear().apply()
                mutableScanState.value = mutableScanState.value.copy(message = getString(R.string.app_uninstall_confirmed))
            } else if (!removed) {
                mutableScanState.value = mutableScanState.value.copy(message = getString(R.string.app_uninstall_not_confirmed))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        observeUserScanWork()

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
                        onFolderScan = ::requestFolderScan,
                        onIndividualFileScan = ::requestFileScan,
                        onPermissionAudit = ::startPermissionAudit,
                        onCancelPermissionAudit = ::cancelPermissionAudit,
                        onFindingAction = ::performFindingAction
                    )
                }
            }
        }
    }

    private fun showFileScanMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        mutableScanState.value = mutableScanState.value.copy(message = message)
    }

    private fun requestFolderScan() {
        if (mutableScanState.value.running) {
            showFileScanMessage(getString(R.string.scan_already_running))
            return
        }
        val saved = folderPreferences.getString("last_folder_uri", null)?.let(Uri::parse)
        if (saved == null) {
            folderPicker.launch(null)
            return
        }
        lifecycleScope.launch {
            val hasGrant = contentResolver.persistedUriPermissions.any {
                it.uri == saved && it.isReadPermission
            }
            if (hasGrant) startFolderScan(saved)
            else {
                folderPreferences.edit().remove("last_folder_uri").apply()
                showFileScanMessage(getString(R.string.folder_access_expired))
                folderPicker.launch(null)
            }
        }
    }

    private fun requestFileScan() {
        if (mutableScanState.value.running) {
            showFileScanMessage(getString(R.string.scan_already_running))
            return
        }
        val saved = folderPreferences.getStringSet("last_file_uris", emptySet()).orEmpty()
        val uris = saved.map { Uri.parse(it) }
        if (uris.isEmpty()) {
            filePicker.launch(arrayOf("*/*"))
            return
        }
        lifecycleScope.launch {
            val persisted = contentResolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri.toString() }.toSet()
            val reusable = withContext(Dispatchers.IO) {
                uris.filter { uri ->
                    uri.toString() in persisted && runCatching {
                        contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
                    }.getOrDefault(false)
                }
            }
            // Reuse the saved selection only when every previously selected URI is
            // still readable. Scanning a partial subset would silently skip revoked files.
            if (SavedDocumentSelectionPolicy.canReuse(saved, reusable.map { it.toString() }.toSet())) {
                startSelectedFileScan(reusable)
            } else {
                folderPreferences.edit().remove("last_file_uris").apply()
                showFileScanMessage(
                    getString(R.string.saved_files_inaccessible)
                )
                filePicker.launch(arrayOf("*/*"))
            }
        }
    }

    private fun startQuickScan() {
        if (mutableScanState.value.running) return
        lifecycleScope.launch {
            stopPermissionAudit()
            mutableScanState.value = DashboardScanState(running = true, title = getString(R.string.quick_scan_in_progress))
            enqueueUserScan(UserInitiatedScanWorker.KIND_QUICK)
        }
    }

    private suspend fun enqueueUserScan(
        kind: String,
        documents: List<com.safescan.scanner.scan.SelectedDocument> = emptyList(),
        warnings: List<String> = emptyList()
    ) {
        val requestId = withContext(Dispatchers.IO) {
            ScanRequestStore(applicationContext).save(
                kind = kind,
                documents = documents,
                warnings = warnings
            )
        }
        activeScanRequestId = requestId
        val input = Data.Builder()
            .putString(UserInitiatedScanWorker.KEY_KIND, kind)
            .putString(UserInitiatedScanWorker.KEY_REQUEST_ID, requestId)
            .build()
        val request = OneTimeWorkRequestBuilder<UserInitiatedScanWorker>()
            .setInputData(input)
            .addTag(UserInitiatedScanWorker.TAG)
            .addTag("$SCAN_REQUEST_TAG_PREFIX$requestId")
            .build()
        WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            UserInitiatedScanWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private companion object {
        const val SCAN_REQUEST_TAG_PREFIX = "safescan-user-request:"
    }

    private fun observeUserScanWork() {
        lifecycleScope.launch {
            WorkManager.getInstance(applicationContext)
                .getWorkInfosForUniqueWorkFlow(UserInitiatedScanWorker.UNIQUE_WORK_NAME)
                .collect { workInfos ->
                    val work = workInfos.firstOrNull { !it.state.isFinished } ?: workInfos.firstOrNull() ?: return@collect
                    if (!work.state.isFinished) {
                        activeScanRequestId = work.tags.firstOrNull { it.startsWith(SCAN_REQUEST_TAG_PREFIX) }
                            ?.removePrefix(SCAN_REQUEST_TAG_PREFIX)
                    }
                    when (work.state) {
                        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> {
                            mutableScanState.value = mutableScanState.value.copy(running = true, title = getString(R.string.scan_queued))
                        }
                        WorkInfo.State.RUNNING -> {
                            val progress = work.progress
                            mutableScanState.value = mutableScanState.value.copy(
                                running = true,
                                completed = progress.getInt(UserInitiatedScanWorker.KEY_COMPLETED, 0),
                                total = progress.getInt(UserInitiatedScanWorker.KEY_TOTAL, 0),
                                latestItem = progress.getString(UserInitiatedScanWorker.KEY_CURRENT),
                                detections = progress.getInt(UserInitiatedScanWorker.KEY_DETECTIONS, 0),
                                errors = progress.getInt(UserInitiatedScanWorker.KEY_ERRORS, 0),
                                title = getString(R.string.scan_in_progress_label)
                            )
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            activeScanRequestId = null
                            val output = work.outputData
                            val scanned = output.getInt(UserInitiatedScanWorker.KEY_SCANNED, 0)
                            val detections = output.getInt(UserInitiatedScanWorker.KEY_DETECTIONS, 0)
                            val errors = output.getInt(UserInitiatedScanWorker.KEY_ERRORS, 0)
                            val warnings = output.getStringArray(UserInitiatedScanWorker.KEY_WARNINGS)?.toList().orEmpty()
                            val isIncomplete = errors > 0 || warnings.isNotEmpty()
                            val resultMessage = buildList {
                                add(getString(R.string.scan_result_counts, scanned, detections, errors))
                                addAll(warnings)
                            }.joinToString("\n")
                            mutableScanState.value = DashboardScanState(
                                title = when {
                                    detections > 0 -> getString(R.string.scan_completed_detections)
                                    isIncomplete -> getString(R.string.scan_needs_review)
                                    else -> getString(R.string.scan_completed)
                                },
                                completed = scanned,
                                total = scanned,
                                detections = detections,
                                errors = errors,
                                warnings = warnings,
                                hasScanResult = true,
                                message = resultMessage
                            )
                        }
                        WorkInfo.State.FAILED -> {
                            activeScanRequestId = null
                            val message = work.outputData.getString(UserInitiatedScanWorker.KEY_ERROR)
                                ?: getString(R.string.unexpected_scan_error)
                            mutableScanState.value = DashboardScanState(
                                title = getString(R.string.scan_could_not_start),
                                message = message,
                                definitionsUnavailable = work.outputData.getString(UserInitiatedScanWorker.KEY_ERROR_CODE) ==
                                    UserInitiatedScanWorker.ERROR_CODE_DEFINITIONS_UNAVAILABLE
                            )
                        }
                        WorkInfo.State.CANCELLED -> {
                            activeScanRequestId = null
                            mutableScanState.value = mutableScanState.value.copy(
                                running = false,
                                title = getString(R.string.scan_cancelled),
                                message = getString(R.string.scan_stopped_history_saved)
                            )
                        }
                    }
                }
        }
    }

    private fun startFolderScan(treeUri: Uri) {
        if (mutableScanState.value.running) return
        folderListingJob = lifecycleScope.launch {
            mutableScanState.value = DashboardScanState(running = true, title = getString(R.string.folder_scan_in_progress))
            try {
                stopPermissionAudit()
                try {
                    contentResolver.takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                    folderPreferences.edit().putString("last_folder_uri", treeUri.toString()).apply()
                } catch (_: SecurityException) {
                    // Fall back to durable read-only access when write access is not granted.
                    runCatching {
                        contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        folderPreferences.edit().putString("last_folder_uri", treeUri.toString()).apply()
                    }.onFailure { folderPreferences.edit().remove("last_folder_uri").apply() }
                } catch (_: IllegalArgumentException) {
                    // The provider did not grant a persistable permission.
                    folderPreferences.edit().remove("last_folder_uri").apply()
                }
                val traversal = withContext(Dispatchers.IO) {
                    documentTreeWalker.listFiles(contentResolver, treeUri)
                }
                val documents = traversal.documents
                val warnings = traversal.warnings()
                if (documents.isEmpty()) {
                    val message = (listOf(getString(R.string.no_readable_files)) + warnings).joinToString(" ")
                    mutableScanState.value = DashboardScanState(title = getString(R.string.no_files_found), message = message)
                    showFileScanMessage(message)
                    return@launch
                }
                enqueueUserScan(UserInitiatedScanWorker.KIND_FILES, documents, warnings)
            } catch (cancelled: CancellationException) {
                mutableScanState.value = DashboardScanState(
                    title = getString(R.string.scan_cancelled),
                    message = getString(R.string.folder_listing_cancelled)
                )
                throw cancelled
            } catch (error: Exception) {
                val message = getString(R.string.folder_scan_failed, error.message ?: getString(R.string.unexpected_scan_error))
                mutableScanState.value = DashboardScanState(title = getString(R.string.file_scan_could_not_start), message = message)
                showFileScanMessage(message)
            } finally {
                folderListingJob = null
            }
        }
    }

    private fun startSelectedFileScan(uris: List<Uri>) {
        if (mutableScanState.value.running) return
        lifecycleScope.launch {
            mutableScanState.value = DashboardScanState(running = true, title = getString(R.string.selected_file_scan_in_progress))
            try {
                stopPermissionAudit()
                val persistedUris = mutableSetOf<String>()
                val documents = withContext(Dispatchers.IO) {
                    uris.map { uri ->
                        try {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            )
                            persistedUris += uri.toString()
                        } catch (_: SecurityException) {
                            // Retain durable read access when the provider did not grant write access.
                            runCatching {
                                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                persistedUris += uri.toString()
                            }
                        } catch (_: IllegalArgumentException) {
                            // Some providers do not support persisting this document grant.
                        }
                        val name = runCatching {
                            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                                ?.use { cursor ->
                                    if (cursor.moveToFirst()) cursor.getString(0) else null
                                }
                        }.getOrNull()?.takeIf { it.isNotBlank() }
                            ?: uri.lastPathSegment?.takeIf { it.isNotBlank() }
                            ?: getString(R.string.selected_file)
                        com.safescan.scanner.scan.SelectedDocument(uri, name)
                    }
                }
                // Persist a multi-file selection only when every selected URI has
                // a durable grant. Saving only the durable subset would cause later
                // scans to omit files that had temporary grants in this session.
                if (SavedDocumentSelectionPolicy.canReuse(uris.map { it.toString() }.toSet(), persistedUris)) {
                    folderPreferences.edit().putStringSet("last_file_uris", persistedUris).apply()
                } else {
                    folderPreferences.edit().remove("last_file_uris").apply()
                }
                if (documents.isEmpty()) {
                    val message = getString(R.string.choose_at_least_one_file)
                    mutableScanState.value = DashboardScanState(title = getString(R.string.no_files_selected), message = message)
                    showFileScanMessage(message)
                    return@launch
                }
                enqueueUserScan(UserInitiatedScanWorker.KIND_FILES, documents)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val message = getString(R.string.file_scan_failed, error.message ?: getString(R.string.unexpected_scan_error))
                mutableScanState.value = DashboardScanState(title = getString(R.string.file_scan_could_not_start), message = message)
                showFileScanMessage(message)
            }
        }
    }

    private fun cancelScan() {
        val listingJob = folderListingJob
        if (listingJob?.isActive == true) {
            mutableScanState.value = DashboardScanState(
                title = getString(R.string.stopping_scan),
                message = getString(R.string.cancelling_folder_listing)
            )
            listingJob.cancel()
            return
        }
        mutableScanState.value = mutableScanState.value.copy(
            title = getString(R.string.stopping_scan),
            message = getString(R.string.saving_scan_history)
        )
        activeScanRequestId?.let { requestId ->
            // User cancellation is terminal; platform-initiated stops never call this path.
            ScanRequestStore(applicationContext).delete(requestId)
            activeScanRequestId = null
        }
        WorkManager.getInstance(applicationContext).cancelUniqueWork(UserInitiatedScanWorker.UNIQUE_WORK_NAME)
    }

    private fun performFindingAction(finding: ScanFindingEntity) {
        lifecycleScope.launch {
            try {
                val packageName = finding.packageName
                if (!packageName.isNullOrBlank()) {
                    threatActionHandler.requestUninstall(packageName)
                    pendingUninstallPreferences.edit()
                        .putString("package_name", packageName)
                        .putLong("finding_id", finding.findingId)
                        .apply()
                    mutableScanState.value = mutableScanState.value.copy(message = getString(R.string.app_uninstall_pending))
                } else {
                    val rawUri = finding.documentUri ?: throw IllegalArgumentException("No document URI is available.")
                    val deleted = withContext(Dispatchers.IO) {
                        threatActionHandler.deleteSelectedDocument(Uri.parse(rawUri))
                    }
                    if (deleted) {
                        historyRepository.updateFindingAction(finding.findingId, "FILE_DELETED")
                        mutableScanState.value = mutableScanState.value.copy(message = getString(R.string.file_deletion_accepted))
                    } else {
                        // Keep the finding unresolved so its action remains available.
                        mutableScanState.value = mutableScanState.value.copy(message = getString(R.string.file_deletion_not_completed))
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableScanState.value = mutableScanState.value.copy(message = getString(R.string.action_not_completed, error.message ?: getString(R.string.unexpected_scan_error)))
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
                message = getString(R.string.wait_for_scan_before_audit)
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
                message = getString(R.string.preparing_permission_audit)
            )
            val completedAudits = mutableListOf<AppPermissionAudit>()
            try {
                mutableAudits.value = emptyList()
                withContext(Dispatchers.IO) {
                    val apps = installedAppSource.getInstalledApps()
                    mutableScanState.value = mutableScanState.value.copy(
                        auditTotal = apps.size,
                        message = if (apps.isEmpty()) getString(R.string.no_visible_apps_permission_audit) else getString(R.string.reviewing_app_permissions)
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
                    message = getString(R.string.permission_audit_completed, mutableScanState.value.auditCompleted, mutableScanState.value.auditTotal)
                )
            } catch (cancelled: CancellationException) {
                mutableAudits.value = completedAudits.toList()
                mutableScanState.value = mutableScanState.value.copy(
                    auditRunning = false,
                    message = getString(R.string.permission_audit_cancelled, completedAudits.size)
                )
                throw cancelled
            } catch (error: Exception) {
                mutableScanState.value = mutableScanState.value.copy(
                    auditRunning = false,
                    message = getString(R.string.permission_audit_failed, error.message ?: getString(R.string.unexpected_scan_error))
                )
            } finally {
                if (permissionAuditJob === runningJob) {
                    permissionAuditJob = null
                }
            }
        }
    }
}
