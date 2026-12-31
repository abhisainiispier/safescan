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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.safescan.core.database.repository.ScanHistoryRepository
import com.safescan.scanner.permissions.AppPermissionAudit
import com.safescan.scanner.permissions.PermissionAuditEngine
import com.safescan.scanner.scan.InstalledAppSource
import com.safescan.scanner.scan.SafDocumentTreeWalker
import com.safescan.scanner.scan.SavedDocumentSelectionPolicy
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

    private val folderPreferences by lazy { getSharedPreferences("safescan_file_access", MODE_PRIVATE) }

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) showFileScanMessage("Folder selection cancelled. Your current screen has been kept.")
        else startFolderScan(uri)
    }

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) showFileScanMessage("No files selected. Choose a file to retry.")
        else startSelectedFileScan(uris)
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
            showFileScanMessage("A scan is already running. Cancel it before starting another scan.")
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
                showFileScanMessage("Folder access expired. Please grant access again.")
                folderPicker.launch(null)
            }
        }
    }

    private fun requestFileScan() {
        if (mutableScanState.value.running) {
            showFileScanMessage("A scan is already running. Cancel it before starting another scan.")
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
                    "One or more saved files are no longer accessible. Select the files again so every chosen file can be scanned."
                )
                filePicker.launch(arrayOf("*/*"))
            }
        }
    }

    private fun startQuickScan() {
        if (mutableScanState.value.running) return
        activeScanJob = lifecycleScope.launch {
            mutableScanState.value = DashboardScanState(running = true, title = getString(R.string.quick_scan_in_progress))
            try {
                stopPermissionAudit()
                val apps = withContext(Dispatchers.IO) { installedAppSource.getInstalledApps() }
                if (apps.isEmpty()) {
                    mutableScanState.value = DashboardScanState(
                        title = getString(R.string.no_visible_apps_found),
                        message = "Android did not return any launchable apps to scan. You can still scan selected files or folders."
                    )
                    return@launch
                }
                scanCoordinator.quickScan(apps).collect(::onScanProgress)
            } catch (cancelled: CancellationException) {
                onScanCancelled()
                throw cancelled
            } catch (error: Exception) {
                mutableScanState.value = DashboardScanState(title = getString(R.string.scan_could_not_start), message = error.message ?: getString(R.string.unexpected_scan_error))
            } finally {
                activeScanJob = null
            }
        }
    }

    private fun startFolderScan(treeUri: Uri) {
        if (mutableScanState.value.running) return
        activeScanJob = lifecycleScope.launch {
            mutableScanState.value = DashboardScanState(running = true, title = getString(R.string.folder_scan_in_progress))
            try {
                stopPermissionAudit()
                try {
                    contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    folderPreferences.edit().putString("last_folder_uri", treeUri.toString()).apply()
                } catch (_: SecurityException) {
                    // A provider may grant temporary access without allowing persistence.
                    // Continue this scan using the current activity-result grant.
                    folderPreferences.edit().remove("last_folder_uri").apply()
                } catch (_: IllegalArgumentException) {
                    // Some document providers do not support persistable tree grants.
                    // The current picker grant can still be used for this scan.
                    folderPreferences.edit().remove("last_folder_uri").apply()
                }
                val documents = withContext(Dispatchers.IO) {
                    documentTreeWalker.listFiles(contentResolver, treeUri)
                }
                if (documents.isEmpty()) {
                    val message = "No readable files were found. Choose another folder or select files individually."
                    mutableScanState.value = DashboardScanState(title = getString(R.string.no_files_found), message = message)
                    showFileScanMessage(message)
                    return@launch
                }
                scanCoordinator.fileScan(contentResolver, documents).collect(::onScanProgress)
            } catch (cancelled: CancellationException) {
                onScanCancelled()
                throw cancelled
            } catch (error: Exception) {
                val message = "Folder scan failed: " + (error.message ?: "unexpected error") + ". Check access and retry."
                mutableScanState.value = DashboardScanState(title = getString(R.string.file_scan_could_not_start), message = message)
                showFileScanMessage(message)
            } finally {
                activeScanJob = null
            }
        }
    }

    private fun startSelectedFileScan(uris: List<Uri>) {
        if (mutableScanState.value.running) return
        activeScanJob = lifecycleScope.launch {
            mutableScanState.value = DashboardScanState(running = true, title = getString(R.string.selected_file_scan_in_progress))
            try {
                stopPermissionAudit()
                val persistedUris = mutableSetOf<String>()
                val documents = withContext(Dispatchers.IO) {
                    uris.map { uri ->
                        try {
                            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            persistedUris += uri.toString()
                        } catch (_: SecurityException) {
                            // Temporary provider grants remain usable for this scan only.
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
                            ?: "Selected file"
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
                    val message = "No files were selected. Choose at least one file to retry."
                    mutableScanState.value = DashboardScanState(title = getString(R.string.no_files_selected), message = message)
                    showFileScanMessage(message)
                    return@launch
                }
                scanCoordinator.fileScan(contentResolver, documents).collect(::onScanProgress)
            } catch (cancelled: CancellationException) {
                onScanCancelled()
                throw cancelled
            } catch (error: Exception) {
                val message = "File scan failed: " + (error.message ?: "unexpected error") + ". Choose the file again to retry."
                mutableScanState.value = DashboardScanState(title = "File scan could not start", message = message)
                showFileScanMessage(message)
            } finally {
                activeScanJob = null
            }
        }
    }

    private fun onScanCancelled() {
        mutableScanState.value = mutableScanState.value.copy(
            running = false,
            title = getString(R.string.scan_cancelled),
            message = "The scan was stopped. Any results already saved remain in scan history; cancellation during preparation may occur before a history record is created."
        )
    }

    private fun cancelScan() {
        val job = activeScanJob ?: return
        mutableScanState.value = mutableScanState.value.copy(
            title = getString(R.string.stopping_scan),
            message = "Finishing the cancellation and saving scan history."
        )
        job.cancel()
    }

    private fun onScanProgress(progress: ScanProgress) {
        when (progress) {
            is ScanProgress.Started -> mutableScanState.value = mutableScanState.value.copy(
                running = true,
                completed = 0,
                total = progress.totalItems,
                latestItem = null
            )
            is ScanProgress.ItemCompleted -> mutableScanState.value = mutableScanState.value.copy(
                completed = progress.completed,
                total = progress.total,
                latestItem = progress.name
            )
            is ScanProgress.Finished -> mutableScanState.value = DashboardScanState(
                title = if (progress.detections > 0) context.getString(R.string.scan_completed_detections) else context.getString(R.string.scan_completed),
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
                        message = if (apps.isEmpty()) context.getString(R.string.no_visible_apps_permission_audit) else context.getString(R.string.reviewing_app_permissions)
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
