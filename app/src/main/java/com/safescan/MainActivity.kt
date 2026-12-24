package com.safescan

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Surface
import androidx.lifecycle.lifecycleScope
import com.safescan.core.database.repository.ScanHistoryRepository
import com.safescan.scanner.permissions.AppPermissionAudit
import com.safescan.scanner.permissions.PermissionAuditEngine
import com.safescan.scanner.scan.InstalledAppSource
import com.safescan.scanner.scan.SafDocumentTreeWalker
import com.safescan.scanner.scan.ScanCoordinator
import com.safescan.scanner.scan.ScanProgress
import com.safescan.ui.DashboardScanState
import com.safescan.ui.SafeScanApp
import com.safescan.ui.theme.SafeScanTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var historyRepository: ScanHistoryRepository
    @Inject lateinit var installedAppSource: InstalledAppSource
    @Inject lateinit var scanCoordinator: ScanCoordinator
    @Inject lateinit var documentTreeWalker: SafDocumentTreeWalker
    @Inject lateinit var permissionAuditEngine: PermissionAuditEngine

    private val mutableScanState = MutableStateFlow(DashboardScanState())
    private val mutableAudits = MutableStateFlow<List<AppPermissionAudit>>(emptyList())
    private val scanState = mutableScanState.asStateFlow()
    private val audits = mutableAudits.asStateFlow()

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) startFolderScan(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val currentScan = androidx.lifecycle.compose.collectAsStateWithLifecycle(scanState).value
            val currentAudits = androidx.lifecycle.compose.collectAsStateWithLifecycle(audits).value
            SafeScanTheme {
                Surface {
                    SafeScanApp(
                        historyRepository = historyRepository,
                        scanState = currentScan,
                        permissionAudits = currentAudits,
                        onQuickScan = ::startQuickScan,
                        onFileScan = { folderPicker.launch(null) },
                        onPermissionAudit = ::startPermissionAudit
                    )
                }
            }
        }
    }

    private fun startQuickScan() {
        if (mutableScanState.value.running) return
        lifecycleScope.launch {
            mutableScanState.value = DashboardScanState(running = true, title = "Quick scan starting")
            try {
                val apps = withContext(Dispatchers.IO) { installedAppSource.getInstalledApps() }
                scanCoordinator.quickScan(apps).collect(::onScanProgress)
            } catch (error: Exception) {
                mutableScanState.value = DashboardScanState(title = "Scan could not start", message = error.message ?: "Unexpected scan error")
            }
        }
    }

    private fun startFolderScan(treeUri: Uri) {
        if (mutableScanState.value.running) return
        lifecycleScope.launch {
            mutableScanState.value = DashboardScanState(running = true, title = "Preparing folder scan")
            try {
                contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val documents = withContext(Dispatchers.IO) {
                    documentTreeWalker.listFiles(contentResolver, treeUri)
                }
                scanCoordinator.fileScan(contentResolver, documents).collect(::onScanProgress)
            } catch (error: Exception) {
                mutableScanState.value = DashboardScanState(title = "File scan could not start", message = error.message ?: "Unexpected scan error")
            }
        }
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
                message = "Checked ${progress.scanned} items. ${progress.detections} confirmed matches; ${progress.errors} item(s) could not be fully scanned."
            )
        }
    }

    private fun startPermissionAudit() {
        lifecycleScope.launch {
            try {
                mutableAudits.value = withContext(Dispatchers.IO) {
                    installedAppSource.getInstalledApps().mapNotNull { app ->
                        runCatching { permissionAuditEngine.audit(app.packageName, app.displayName) }.getOrNull()
                    }
                }
            } catch (error: Exception) {
                mutableScanState.value = mutableScanState.value.copy(
                    message = "Permission audit failed: ${error.message ?: "unknown error"}"
                )
            }
        }
    }
}
