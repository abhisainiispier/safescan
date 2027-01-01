package com.safescan.ui

import com.safescan.R

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemSecurityUpdate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.safescan.scanner.detection.SignatureUpdateConfig
import com.safescan.scanner.detection.SignatureUpdateState
import com.safescan.scanner.detection.SignatureUpdateScheduler
import com.safescan.scanner.detection.SignatureFreshnessPolicy
import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.core.database.repository.ScanHistoryEntry
import com.safescan.core.database.repository.ScanHistoryRepository
import com.safescan.scanner.permissions.AppPermissionAudit
import com.safescan.scanner.scan.InstalledAppScanWorker
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class ScanSelectionPreview(
    val title: String,
    val itemNames: List<String>,
    val totalCount: Int,
    val warnings: List<String> = emptyList()
)

data class DashboardScanState(
    val running: Boolean = false,
    val title: String = "Ready to scan",
    val completed: Int = 0,
    val total: Int = 0,
    val detections: Int = 0,
    val errors: Int = 0,
    val warnings: List<String> = emptyList(),
    val hasScanResult: Boolean = false,
    val latestItem: String? = null,
    val message: String? = null,
    val definitionsUnavailable: Boolean = false,
    val auditRunning: Boolean = false,
    val auditCompleted: Int = 0,
    val auditTotal: Int = 0
) {
    val progress: Float get() = if (total <= 0) 0f else (completed.toFloat() / total).coerceIn(0f, 1f)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafeScanApp(
    historyRepository: ScanHistoryRepository,
    scanState: DashboardScanState,
    permissionAudits: List<AppPermissionAudit>,
    onQuickScan: () -> Unit,
    onCancelScan: () -> Unit,
    onFolderScan: () -> Unit,
    onIndividualFileScan: () -> Unit,
    selectionPreview: ScanSelectionPreview?,
    onConfirmSelection: () -> Unit,
    onDismissSelection: () -> Unit,
    onPermissionAudit: () -> Unit,
    onCancelPermissionAudit: () -> Unit,
    onFindingAction: (ScanFindingEntity) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME.name) }
    val activeTab = AppTab.valueOf(selectedTab)
    BackHandler(enabled = activeTab != AppTab.HOME) { selectedTab = AppTab.HOME.name }
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(scanState.message) {
        scanState.message?.takeIf { it.isNotBlank() }?.let { snackbarHostState.showSnackbar(it) }
    }
    var pendingFinding by remember { mutableStateOf<ScanFindingEntity?>(null) }
    var pendingDeleteScanId by remember { mutableStateOf<String?>(null) }
    val uiScope = rememberCoroutineScope()
    var historyLimit by rememberSaveable { mutableStateOf(100) }
    val history by historyRepository.observeHistory(historyLimit).collectAsStateWithLifecycle(initialValue = emptyList())
    val historyTotals by historyRepository.observeHistoryTotals().collectAsStateWithLifecycle(
        initialValue = com.safescan.core.database.dao.ScanHistoryTotals(0, 0, 0)
    )
    val totalHistoryCount = historyTotals.scanCount
    val context = LocalContext.current
    val automaticScanWork by remember(context) {
        WorkManager.getInstance(context).getWorkInfosByTagFlow(InstalledAppScanWorker.TAG)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(23.dp))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.device_security_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                modifier = Modifier.height(68.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
            ) {
                AppTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        AppTab.HOME -> Icons.Default.Home
                        AppTab.SCAN -> Icons.Default.Security
                        AppTab.HISTORY -> Icons.Default.History
                        AppTab.SETTINGS -> Icons.Default.Settings
                    }
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { selectedTab = tab.name },
                        icon = { Icon(icon, contentDescription = stringResource(tab.titleRes), modifier = Modifier.size(21.dp)) },
                        label = { Text(stringResource(tab.titleRes), style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        alwaysShowLabel = true
                    )
                }
            }
        }
    ) { innerPadding ->
        when (activeTab) {
            AppTab.HOME -> HomeScreen(innerPadding, scanState, automaticScanWork, permissionAudits, onQuickScan, onCancelScan, onFolderScan = { selectedTab = AppTab.SCAN.name; onFolderScan() }, onIndividualFileScan = { selectedTab = AppTab.SCAN.name; onIndividualFileScan() }, onPermissionAudit, onCancelPermissionAudit, onOpenSettings = { selectedTab = AppTab.SETTINGS.name }, onOpenHistory = { selectedTab = AppTab.HISTORY.name })
            AppTab.SCAN -> SmartScanScreen(innerPadding, scanState, onQuickScan, onCancelScan, onUpdateNow = { SignatureUpdateScheduler.updateNow(context); selectedTab = AppTab.SETTINGS.name })
            AppTab.HISTORY -> HistoryScreen(history, historyTotals.itemsChecked, historyTotals.threats, totalHistoryCount, innerPadding, onLoadOlder = { historyLimit += 100 }, onDeleteSession = { pendingDeleteScanId = it }) { pendingFinding = it }
            AppTab.SETTINGS -> SignatureSettingsScreen(innerPadding)
        }
    }

    selectionPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = onDismissSelection,
            title = { Text(preview.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.selection_preview_count, preview.totalCount))
                    preview.itemNames.take(6).forEach { name ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (preview.totalCount > preview.itemNames.size) {
                        Text(stringResource(R.string.selection_preview_more, preview.totalCount - preview.itemNames.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    preview.warnings.forEach { warning ->
                        Text(warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(onClick = onConfirmSelection) { Text(stringResource(R.string.start_scan)) }
            },
            dismissButton = {
                TextButton(onClick = onDismissSelection) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    pendingDeleteScanId?.let { scanId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteScanId = null },
            title = { Text(stringResource(R.string.delete_scan_record_title)) },
            text = { Text(stringResource(R.string.delete_scan_record_message)) },
            confirmButton = {
                TextButton(onClick = {
                    uiScope.launch { historyRepository.deleteSession(scanId) }
                    pendingDeleteScanId = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteScanId = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    pendingFinding?.let { finding ->
        val isApp = !finding.packageName.isNullOrBlank()
        AlertDialog(
            onDismissRequest = { pendingFinding = null },
            title = { Text(stringResource(if (isApp) R.string.request_app_uninstall else R.string.delete_selected_file)) },
            text = { Text(stringResource(if (isApp) R.string.android_uninstall_confirmation else R.string.provider_delete_confirmation)) },
            confirmButton = {
                TextButton(onClick = { onFindingAction(finding); pendingFinding = null }) {
                    Text(stringResource(if (isApp) R.string.continue_to_uninstall else R.string.delete_file))
                }
            },
            dismissButton = { TextButton(onClick = { pendingFinding = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun SmartScanScreen(
    contentPadding: PaddingValues,
    scanState: DashboardScanState,
    onQuickScan: () -> Unit,
    onCancelScan: () -> Unit,
    onUpdateNow: () -> Unit
) {
    val targetProgress = if (scanState.running) scanState.progress else if (scanState.hasScanResult) 1f else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 420),
        label = "scan-progress"
    )
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(stringResource(R.string.quick_scan), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            if (scanState.running) scanState.title else stringResource(R.string.scan_installed_apps),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.82f),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.size(190.dp), contentAlignment = Alignment.Center) {
                    if (scanState.running && scanState.total <= 0) {
                        CircularProgressIndicator(
                            modifier = Modifier.fillMaxSize(),
                            strokeWidth = 9.dp,
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    } else {
                        CircularProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.fillMaxSize(),
                            strokeWidth = 9.dp,
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = when {
                                scanState.running || !scanState.hasScanResult -> Icons.Default.Security
                                scanState.detections > 0 -> Icons.Default.WarningAmber
                                scanState.errors > 0 -> Icons.Default.ManageSearch
                                else -> Icons.Default.CheckCircle
                            },
                            contentDescription = null,
                            tint = if (scanState.detections > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp)
                        )
                        Text(
                            if (scanState.running) "${(animatedProgress * 100).toInt()}%" else if (scanState.hasScanResult) stringResource(R.string.complete) else stringResource(R.string.ready),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    if (scanState.running) stringResource(R.string.scan_in_progress_label).uppercase() else if (scanState.hasScanResult) stringResource(R.string.latest_scan_status).uppercase() else stringResource(R.string.device_scan).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            when {
                scanState.running -> scanState.title
                !scanState.hasScanResult -> scanState.title
                scanState.detections > 0 -> stringResource(R.string.threats_found)
                scanState.errors > 0 -> stringResource(R.string.scan_needs_review)
                else -> stringResource(R.string.scan_complete)
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            if (scanState.running) stringResource(R.string.items_checked_progress, scanState.completed, scanState.total) else scanState.message ?: stringResource(R.string.run_quick_scan_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (scanState.latestItem != null && scanState.running) {
            Text(stringResource(R.string.currently_checking, scanState.latestItem ?: ""), style = MaterialTheme.typography.bodySmall)
        }
        if (!scanState.running && scanState.hasScanResult && scanState.warnings.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f))
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(stringResource(R.string.scan_limitations_title), fontWeight = FontWeight.Bold)
                    scanState.warnings.forEach { warning ->
                        Text("• $warning", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricPill(stringResource(R.string.threats), if (scanState.hasScanResult) scanState.detections.toString() else "—", Icons.Default.WarningAmber)
            MetricPill(stringResource(R.string.review), if (scanState.hasScanResult) scanState.errors.toString() else "—", Icons.Default.ManageSearch)
        }
        if (!scanState.running && scanState.definitionsUnavailable) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.scan_blocked_definitions_title), fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.scan_blocked_definitions_message), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onUpdateNow, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Text(stringResource(R.string.update_now))
                    }
                }
            }
        }
        if (scanState.running) {
            OutlinedButton(onClick = onCancelScan, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.cancel_scan))
            }
        } else {
            Button(onClick = onQuickScan, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(18.dp)) {
                Icon(Icons.Default.Security, contentDescription = null)
                Text(stringResource(R.string.run_quick_scan), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun HomeScreen(
    contentPadding: PaddingValues,
    scanState: DashboardScanState,
    automaticScanWork: List<WorkInfo>,
    permissionAudits: List<AppPermissionAudit>,
    onQuickScan: () -> Unit,
    onCancelScan: () -> Unit,
    onFolderScan: () -> Unit,
    onIndividualFileScan: () -> Unit,
    onPermissionAudit: () -> Unit,
    onCancelPermissionAudit: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit
) {
    var showPermissionDetails by rememberSaveable { mutableStateOf(false) }
    var permissionFilter by rememberSaveable { mutableStateOf("ALL") }
    var showAllFlaggedApps by rememberSaveable { mutableStateOf(false) }
    var expandedPermissionFindings by rememberSaveable { mutableStateOf(emptySet<String>()) }
    val dashboardProgress by animateFloatAsState(
        targetValue = scanState.progress,
        animationSpec = tween(durationMillis = 420),
        label = "dashboard-scan-progress"
    )
    LazyColumn(modifier = Modifier.fillMaxSize().padding(contentPadding), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text(stringResource(R.string.device_security), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        item {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))) {
                Column(Modifier.fillMaxWidth().animateContentSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                            Icon(if (scanState.detections > 0 || scanState.errors > 0) Icons.Default.WarningAmber else Icons.Default.Shield, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(26.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(when {
                                scanState.running -> scanState.title
                                !scanState.hasScanResult -> scanState.title
                                scanState.detections > 0 -> stringResource(R.string.threats_detected)
                                scanState.errors > 0 -> stringResource(R.string.scan_needs_review)
                                else -> stringResource(R.string.no_known_signature_matches)
                            }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                when {
                                    scanState.running -> scanState.title
                                    !scanState.hasScanResult -> stringResource(R.string.run_quick_scan_hint)
                                    scanState.detections > 0 -> stringResource(R.string.known_threats_detected, scanState.detections)
                                    scanState.errors > 0 -> stringResource(R.string.items_not_fully_checked, scanState.errors)
                                    else -> stringResource(R.string.no_known_matches_safety_note)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (scanState.running) {
                        if (scanState.total > 0) {
                            LinearProgressIndicator(progress = { dashboardProgress }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.progress_checked, scanState.completed, scanState.total), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = onCancelScan) { Text(stringResource(R.string.cancel)) }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricPill(stringResource(R.string.threats), if (scanState.hasScanResult) scanState.detections.toString() else "—", Icons.Default.WarningAmber)
                            MetricPill(stringResource(R.string.review), if (scanState.hasScanResult) scanState.errors.toString() else "—", Icons.Default.ManageSearch)
                        }
                        Button(onClick = onQuickScan, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(16.dp)) {
                            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(19.dp))
                            Text("  " + stringResource(R.string.run_quick_scan), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        if (automaticScanWork.any { !it.state.isFinished }) {
            item {
                val activeAutomaticScans = automaticScanWork.filter { !it.state.isFinished }
                val current = activeAutomaticScans.first()
                val completed = current.progress.getInt(InstalledAppScanWorker.KEY_PROGRESS_COMPLETED, 0)
                val total = current.progress.getInt(InstalledAppScanWorker.KEY_PROGRESS_TOTAL, 0)
                val currentItem = current.progress.getString(InstalledAppScanWorker.KEY_PROGRESS_CURRENT_ITEM)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.82f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.automatic_app_protection), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            StatusTag(stringResource(if (current.state == WorkInfo.State.RUNNING) R.string.scanning_status else R.string.queued_status))
                        }
                        Text(
                            if (activeAutomaticScans.size == 1) stringResource(R.string.checking_one_new_app)
                            else stringResource(R.string.checking_multiple_new_apps, activeAutomaticScans.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (current.state == WorkInfo.State.RUNNING && total > 0) {
                            LinearProgressIndicator(
                                progress = { (completed.toFloat() / total).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(stringResource(R.string.completed_of_total, completed, total), style = MaterialTheme.typography.labelSmall)
                        }
                        if (!currentItem.isNullOrBlank()) {
                            Text(stringResource(R.string.currently_checking, currentItem ?: ""), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        val latestAutomaticResult = automaticScanWork.firstOrNull {
            it.state.isFinished &&
                !it.outputData.getString(InstalledAppScanWorker.KEY_RESULT_STATUS).isNullOrBlank()
        }
        if (automaticScanWork.none { !it.state.isFinished } && latestAutomaticResult != null) {
            item {
                val resultStatus = latestAutomaticResult.outputData
                    .getString(InstalledAppScanWorker.KEY_RESULT_STATUS).orEmpty()
                val resultPackage = latestAutomaticResult.outputData
                    .getString(InstalledAppScanWorker.KEY_RESULT_PACKAGE_NAME).orEmpty()
                val resultErrors = latestAutomaticResult.outputData
                    .getInt(InstalledAppScanWorker.KEY_PROGRESS_ERRORS, 0)
                val completed = resultStatus == "COMPLETED"
                val skipped = resultStatus == "SKIPPED_NOT_INSTALLED"
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.82f)
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (completed) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = if (completed) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                stringResource(R.string.automatic_app_check),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusTag(
                                when {
                                    completed -> stringResource(R.string.completed_status)
                                    skipped -> stringResource(R.string.skipped_status)
                                    else -> stringResource(R.string.review_status)
                                }
                            )
                        }
                        Text(
                            when {
                                completed -> stringResource(R.string.installed_app_checked)
                                skipped -> stringResource(R.string.app_no_longer_installed)
                                else -> stringResource(R.string.app_check_errors, resultErrors)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (resultPackage.isNotBlank()) {
                            Text(resultPackage, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.protection_tools), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenSettings, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text(stringResource(R.string.database)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionCard(Modifier.weight(1f), Icons.Default.FolderOpen, stringResource(R.string.file_scanner_title), stringResource(R.string.files_and_folders), onFolderScan, !scanState.running)
                ActionCard(Modifier.weight(1f), Icons.Default.ManageSearch, stringResource(R.string.select_files), stringResource(R.string.choose_files_to_scan), onIndividualFileScan, !scanState.running)
            }
        }
        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f)), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f))) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.permission_audit), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = onPermissionAudit, enabled = !scanState.running && !scanState.auditRunning) { Text(stringResource(if (scanState.auditRunning) R.string.running else R.string.run_audit)) }
                    }
                    if (scanState.auditRunning) {
                        LinearProgressIndicator(progress = { if (scanState.auditTotal > 0) (scanState.auditCompleted.toFloat() / scanState.auditTotal).coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.audit_progress, scanState.auditCompleted, scanState.auditTotal), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = onCancelPermissionAudit) { Text(stringResource(R.string.cancel)) }
                        }
                    } else if (permissionAudits.isNotEmpty()) {
                        val highRisk = permissionAudits.sumOf { it.highRiskCount }
                        val mediumRisk = permissionAudits.sumOf { it.mediumRiskCount }
                        val appsWithFindings = permissionAudits.filter { it.findings.isNotEmpty() }
                            .sortedWith(compareByDescending<AppPermissionAudit> { it.highRiskCount }.thenByDescending { it.mediumRiskCount }.thenBy { it.appName.lowercase() })
                        Text(stringResource(R.string.permission_audit_summary, permissionAudits.size, highRisk, mediumRisk), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { showPermissionDetails = !showPermissionDetails }, modifier = Modifier.align(Alignment.Start)) {
                            Text(if (showPermissionDetails) stringResource(R.string.hide_permission_details) else stringResource(R.string.review_flagged_apps, appsWithFindings.size))
                        }
                        if (showPermissionDetails) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = permissionFilter == "ALL", onClick = { permissionFilter = "ALL" }, label = { Text(stringResource(R.string.all_filter)) })
                                FilterChip(selected = permissionFilter == "GRANTED", onClick = { permissionFilter = "GRANTED" }, label = { Text(stringResource(R.string.granted_filter)) })
                                FilterChip(selected = permissionFilter == "HIGH", onClick = { permissionFilter = "HIGH" }, label = { Text(stringResource(R.string.high_risk)) })
                                FilterChip(selected = permissionFilter == "MEDIUM", onClick = { permissionFilter = "MEDIUM" }, label = { Text(stringResource(R.string.medium_risk)) })
                            }
                            val visibleAudits = appsWithFindings.mapNotNull { audit ->
                                val filtered = audit.findings.filter { finding ->
                                    when (permissionFilter) {
                                        "GRANTED" -> finding.granted
                                        "HIGH" -> finding.risk.name == "HIGH"
                                        "MEDIUM" -> finding.risk.name == "MEDIUM"
                                        else -> true
                                    }
                                }
                                if (filtered.isEmpty()) null else audit.copy(findings = filtered)
                            }
                            if (visibleAudits.isEmpty()) {
                                Text(stringResource(R.string.no_flagged_permissions_match), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                visibleAudits.take(if (showAllFlaggedApps) visibleAudits.size else 12).forEach { audit ->
                                    Column(
                                        modifier = Modifier.fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(audit.appName, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                            Text(stringResource(R.string.risk_counts, audit.highRiskCount, audit.mediumRiskCount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        val sortedFindings = audit.findings.sortedBy { if (it.risk.name == "HIGH") 0 else 1 }
                                        val findingsExpanded = audit.packageName in expandedPermissionFindings
                                        sortedFindings.take(if (findingsExpanded) sortedFindings.size else 8).forEach { finding ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.Top,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    if (finding.risk.name == "HIGH") Icons.Default.WarningAmber else Icons.Default.ManageSearch,
                                                    contentDescription = null,
                                                    tint = if (finding.risk.name == "HIGH") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                    Text(finding.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                                    Text(
                                                        stringResource(R.string.permission_granted_risk, stringResource(if (finding.granted) R.string.granted_filter else R.string.not_granted), finding.risk.name.lowercase()),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(finding.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                        if (sortedFindings.size > 8) {
                                            TextButton(
                                                onClick = {
                                                    expandedPermissionFindings = if (findingsExpanded) {
                                                        expandedPermissionFindings - audit.packageName
                                                    } else {
                                                        expandedPermissionFindings + audit.packageName
                                                    }
                                                },
                                                modifier = Modifier.align(Alignment.Start)
                                            ) {
                                                Text(
                                                    if (findingsExpanded) stringResource(R.string.show_fewer_permissions)
                                                    else stringResource(R.string.show_all_permissions, sortedFindings.size)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (visibleAudits.size > 12) {
                                    TextButton(onClick = { showAllFlaggedApps = !showAllFlaggedApps }, modifier = Modifier.align(Alignment.Start)) {
                                        Text(if (showAllFlaggedApps) stringResource(R.string.show_fewer_apps) else stringResource(R.string.show_all_flagged_apps, visibleAudits.size))
                                    }
                                }
                            }
                        }
                    } else {
                        Text(stringResource(R.string.permission_audit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { ActionCard(Modifier.fillMaxWidth(), Icons.Default.History, stringResource(R.string.scan_history_title), stringResource(R.string.view_previous_scan_results), onOpenHistory, true) }
    }
}

@Composable
private fun MetricPill(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(icon, null, modifier = Modifier.size(17.dp))
            Column {
                Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun ActionCard(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    enabled: Boolean
) {
    Card(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.82f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f))
    ) {
        Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun HistoryScreen(history: List<ScanHistoryEntry>, checkedTotal: Int, detectionTotal: Int, totalHistoryCount: Int, contentPadding: PaddingValues, onLoadOlder: () -> Unit, onDeleteSession: (String) -> Unit, onFindingAction: (ScanFindingEntity) -> Unit) {
    val clipboardManager = LocalClipboardManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    var selectedSort by rememberSaveable { mutableStateOf("NEWEST") }
    var expandedScanId by rememberSaveable { mutableStateOf<String?>(null) }
    val filteredHistory = history.filter { entry ->
        val matchesFilter = ScanHistoryFilterPolicy.matches(
            selectedFilter,
            detectionCount = entry.session.detectionCount,
            status = entry.session.status,
            hasError = !entry.session.errorMessage.isNullOrBlank(),
            findingRiskLevels = entry.findings.map { it.riskLevel }
        )
        val matchesSearch = ScanHistorySearchPolicy.matches(
            query = query,
            scanType = entry.session.scanType,
            status = entry.session.status,
            errorMessage = entry.session.errorMessage,
            findings = entry.findings.map { finding ->
                ScanHistorySearchPolicy.FindingSearchFields(
                    displayName = finding.displayName,
                    packageName = finding.packageName,
                    reason = finding.reason,
                    sha256 = finding.sha256
                )
            }
        )
        matchesFilter && matchesSearch
    }
    val sortedHistory = ScanHistorySortPolicy.sort(
        items = filteredHistory,
        mode = selectedSort,
        startedAt = { it.session.startedAtEpochMillis },
        threats = { it.session.detectionCount },
        needsReview = { entry ->
            !entry.session.errorMessage.isNullOrBlank() ||
                entry.findings.any { it.riskLevel.equals("NOT_SCANNED", ignoreCase = true) } ||
                entry.session.status.uppercase() in setOf("COMPLETED_WITH_ERRORS", "CANCELLED", "FAILED", "ERROR")
        }
    )
     val reviewTotal = history.count { entry ->
        !entry.session.errorMessage.isNullOrBlank() ||
            entry.findings.any { it.riskLevel == "NOT_SCANNED" } ||
            entry.session.status.uppercase() in setOf("COMPLETED_WITH_ERRORS", "CANCELLED", "FAILED", "ERROR")
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.security_activity), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.recent_scans_and_detections), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                singleLine = true,
                placeholder = {
                    Text(
                        stringResource(R.string.history_search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1
                    )
                },
                leadingIcon = { Icon(Icons.Default.ManageSearch, contentDescription = null, modifier = Modifier.size(21.dp)) },
                trailingIcon = {
                    IconButton(
                        onClick = { selectedSort = if (selectedSort == "NEWEST") "OLDEST" else "NEWEST" },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            Icons.Default.Sort,
                            contentDescription = stringResource(if (selectedSort == "NEWEST") R.string.oldest_filter else R.string.newest_filter),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                shape = RoundedCornerShape(18.dp)
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple("ALL", Icons.Default.History, stringResource(R.string.all_filter)),
                    Triple("DETECTIONS", Icons.Default.WarningAmber, stringResource(R.string.threats)),
                    Triple("NEEDS_REVIEW", Icons.Default.ManageSearch, stringResource(R.string.needs_review)),
                    Triple("CANCELLED", Icons.Default.Cancel, stringResource(R.string.cancelled_filter)),
                    Triple("NO_KNOWN_MATCH", Icons.Default.CheckCircle, stringResource(R.string.no_known_match_filter)),
                    Triple("NOT_SCANNED", Icons.Default.ManageSearch, stringResource(R.string.not_scanned_filter))
                ).forEach { (value, icon, label) ->
                    FilterChip(
                        selected = selectedFilter == value,
                        onClick = { selectedFilter = value },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(label)
                            }
                        }
                    )
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.84f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.recent_activity_summary, checkedTotal, detectionTotal), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        }
                        val latestCompletedClean = history.maxByOrNull { it.session.startedAtEpochMillis }
                            ?.let { it.session.status.equals("COMPLETED", true) && it.session.detectionCount == 0 &&
                                it.findings.none { finding -> finding.riskLevel.equals("NOT_SCANNED", true) } } == true
                        if (latestCompletedClean && reviewTotal == 0) {
                            StatusTag(stringResource(R.string.history_no_known_threats).uppercase())
                        }
                    }
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HistoryMetric(stringResource(R.string.history_total_scans), totalHistoryCount.toString(), Modifier.weight(1f))
                        HistoryMetric(stringResource(R.string.history_checked), checkedTotal.toString(), Modifier.weight(1f))
                        HistoryMetric(stringResource(R.string.history_detections), detectionTotal.toString(), Modifier.weight(1f))
                    }
                    Text(
                        stringResource(R.string.history_summary, history.size, checkedTotal),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (reviewTotal > 0) {
                        Text(
                            stringResource(R.string.scans_need_review, reviewTotal),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    } else if (history.isNotEmpty() && detectionTotal == 0) {
                        Text(
                            stringResource(R.string.no_known_matches_recorded),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.matching_scans, sortedHistory.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                if (query.isNotBlank() || selectedFilter != "ALL" || selectedSort != "NEWEST") {
                    TextButton(onClick = { query = ""; selectedFilter = "ALL"; selectedSort = "NEWEST" }) { Text(stringResource(R.string.clear_filters)) }
                }
            }
        }
        if (sortedHistory.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(Modifier.size(58.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(31.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Text(stringResource(if (history.isEmpty()) R.string.no_scans_yet else R.string.no_matching_scans), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            if (history.isEmpty()) stringResource(R.string.completed_scans_hint) else stringResource(R.string.different_filter_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        items(sortedHistory, key = { it.session.scanId }) { entry ->
            val normalizedStatus = entry.session.status.uppercase()
            val needsAttention = entry.session.detectionCount > 0 ||
                normalizedStatus in setOf("CANCELLED", "COMPLETED_WITH_ERRORS", "NOT_SCANNED", "ERROR", "FAILED") ||
                !entry.session.errorMessage.isNullOrBlank()
            val scanCompleted = normalizedStatus == "COMPLETED"
            Card(
                modifier = Modifier.fillMaxWidth().clickable {
                    expandedScanId = if (expandedScanId == entry.session.scanId) null else entry.session.scanId
                },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, (if (needsAttention) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary).copy(alpha = 0.55f))
            ) {
                val isExpanded = expandedScanId == entry.session.scanId
                val chevronRotation by animateFloatAsState(
                    targetValue = if (isExpanded) 90f else 0f,
                    animationSpec = tween(durationMillis = 220),
                    label = "history-chevron"
                )
                Column(
                    Modifier.fillMaxWidth()
                        .animateContentSize()
                        .background(Brush.linearGradient(
                            if (needsAttention) listOf(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.62f), MaterialTheme.colorScheme.surface)
                            else listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f))
                        ))
                        .padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        Box(
                            Modifier.size(52.dp).clip(RoundedCornerShape(16.dp))
                                .background(
                                    (if (needsAttention) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                                        .copy(alpha = 0.13f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val scanIcon = when (entry.session.scanType.uppercase()) {
                                "QUICK", "APP" -> Icons.Default.Apps
                                "FILE", "FOLDER" -> Icons.Default.FolderOpen
                                else -> Icons.Default.History
                            }
                            Icon(
                                if (needsAttention) Icons.Default.WarningAmber else scanIcon,
                                contentDescription = null,
                                tint = if (needsAttention) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(29.dp)
                            )
                            if (scanCompleted && !needsAttention) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = stringResource(R.string.complete),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.BottomEnd).size(19.dp)
                                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                                )
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                when (entry.session.scanType.uppercase()) {
                                    "QUICK" -> stringResource(R.string.quick_scan_type)
                                    "APP" -> stringResource(R.string.app_scan_type)
                                    "FILE" -> stringResource(R.string.file_scan_type)
                                    "FOLDER" -> stringResource(R.string.folder_scan_type)
                                    else -> entry.session.scanType.replace('_', ' ').lowercase()
                                        .replaceFirstChar { it.uppercase() }
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(stringResource(R.string.history_time_and_duration, formatTimestamp(entry.session.startedAtEpochMillis), formatScanDuration(entry.session.startedAtEpochMillis, entry.session.completedAtEpochMillis)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stringResource(R.string.scan_items_and_threats, entry.session.scannedItemCount, entry.session.detectionCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            StatusTag(entry.session.status)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = stringResource(if (isExpanded) R.string.hide_details else R.string.view_details_accessibility), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.rotate(chevronRotation))
                    }
                    if (isExpanded) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onDeleteSession(entry.session.scanId) }) {
                                Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(stringResource(R.string.delete_scan_record))
                            }
                        }
                        entry.session.errorMessage?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        val findingSummary = ScanHistoryVerdictSummary.from(
                            entry.findings.map { it.riskLevel }
                        )
                        if (entry.findings.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                HistoryMetric(stringResource(R.string.threats), findingSummary.confirmedThreats.toString(), Modifier.weight(1f))
                                HistoryMetric(stringResource(R.string.no_known_match_metric), findingSummary.noKnownMatch.toString(), Modifier.weight(1f))
                                HistoryMetric(stringResource(R.string.not_scanned_metric), findingSummary.notScanned.toString(), Modifier.weight(1f))
                            }
                        } else {
                            Text(
                                stringResource(R.string.no_item_findings_saved),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        entry.findings.forEach { finding ->
                            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(finding.displayName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                        StatusTag(finding.riskLevel)
                                    }
                                    Text(
                                        when (finding.riskLevel.uppercase()) {
                                            "MALICIOUS" -> stringResource(R.string.confirmed_signature_match)
                                            "KNOWN_BENIGN" -> "Dataset-labelled benign match — not a safety guarantee"
                                            "NOT_SCANNED" -> stringResource(R.string.not_fully_checked_verdict)
                                            else -> finding.itemType.replace('_', ' ')
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (finding.riskLevel == "MALICIOUS") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(finding.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (finding.riskLevel.equals("NOT_SCANNED", ignoreCase = true)) {
                                        Text(
                                            stringResource(R.string.suggested_next_step, ScanFindingGuidance.forReason(finding.reason)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                    finding.sha256?.takeIf { it.isNotBlank() }?.let { hash ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                "SHA-256: $hash",
                                                modifier = Modifier.weight(1f),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            IconButton(
                                                onClick = { clipboardManager.setText(AnnotatedString(hash)) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.copy_sha256), modifier = Modifier.size(17.dp))
                                            }
                                        }
                                    }
                                    if (finding.riskLevel == "MALICIOUS" && finding.actionTaken !in setOf("APP_UNINSTALLED", "FILE_DELETED")) {
                                        OutlinedButton(onClick = { onFindingAction(finding) }) {
                                            Text(stringResource(if (finding.packageName != null) R.string.review_uninstall else R.string.review_file_deletion))
                                        }
                                    } else if (finding.actionTaken != null) {
                                        Text(stringResource(R.string.action_taken, finding.actionTaken ?: ""), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (history.size < totalHistoryCount) {
            item { OutlinedButton(onClick = onLoadOlder, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.load_older_scans)) } }
        }
    }
}

@Composable
private fun HistoryMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StatusTag(value: String) {
    val normalized = value.uppercase()
    val attention = normalized in setOf("MALICIOUS", "CANCELLED", "COMPLETED_WITH_ERRORS", "NOT_SCANNED", "ERROR", "FAILED", "UNAVAILABLE", "RUNNING")
    val container = if (attention) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (attention) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    val displayValue = when (normalized) {
        "CONFIGURED" -> stringResource(R.string.configured_status)
        "UNAVAILABLE" -> stringResource(R.string.unavailable_status)
        else -> normalized.replace('_', ' ')
    }
    Surface(shape = RoundedCornerShape(50), color = container) {
        Text(
            displayValue,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            color = content,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SignatureSettingsScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val state = remember(context) { SignatureUpdateState(context) }
    val updateWork by remember(context) {
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow("safescan-signature-update-now")
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val classifiedUpdateWork by remember(context) {
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow("safescan-classified-signature-update-now")
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeClassifiedUpdate = classifiedUpdateWork.firstOrNull { !it.state.isFinished }
    val latestClassifiedUpdate = classifiedUpdateWork.firstOrNull()

    val activeUpdate = updateWork.firstOrNull { !it.state.isFinished }
    val latestUpdate = updateWork.firstOrNull()
    var showManualUpdateResult by remember { mutableStateOf(false) }
    var previousManualUpdateId by remember { mutableStateOf<String?>(null) }
    val isNewManualResult = latestUpdate?.id?.toString() != previousManualUpdateId
    LaunchedEffect(showManualUpdateResult, activeUpdate?.state, latestUpdate?.id) {
        if (showManualUpdateResult && isNewManualResult && activeUpdate == null && latestUpdate?.state?.isFinished == true) {
            delay(10_000)
            showManualUpdateResult = false
        }
    }
    val resultStatus = latestUpdate?.outputData?.getString("signature_update_status")
    val resultVersion = latestUpdate?.outputData?.getLong("signature_update_version", 0L) ?: 0L
    val resultMessage = latestUpdate?.outputData?.getString("signature_update_message")
    val progressMessage = activeUpdate?.progress?.getString("signature_update_phase")
    val updateStatus = when {
        activeUpdate?.state == WorkInfo.State.ENQUEUED && activeUpdate.runAttemptCount > 0 ->
            stringResource(R.string.update_network_retry, activeUpdate.runAttemptCount)
        activeUpdate?.state == WorkInfo.State.ENQUEUED -> stringResource(R.string.update_queued_waiting_network)
        activeUpdate?.state == WorkInfo.State.RUNNING && activeUpdate.runAttemptCount > 0 ->
            stringResource(R.string.update_retrying, activeUpdate.runAttemptCount)
        activeUpdate?.state == WorkInfo.State.RUNNING -> stringResource(R.string.checking_signed_definitions)
        showManualUpdateResult && isNewManualResult && latestUpdate?.state == WorkInfo.State.SUCCEEDED && resultStatus == "UPDATED" ->
            stringResource(R.string.definitions_updated, resultVersion)
        showManualUpdateResult && isNewManualResult && latestUpdate?.state == WorkInfo.State.SUCCEEDED && resultStatus == "UP_TO_DATE" ->
            stringResource(R.string.already_up_to_date)
        showManualUpdateResult && isNewManualResult && latestUpdate?.state == WorkInfo.State.SUCCEEDED -> stringResource(R.string.update_check_completed)
        showManualUpdateResult && isNewManualResult && (latestUpdate?.state == WorkInfo.State.FAILED || resultStatus == "FAILED") ->
            resultMessage ?: stringResource(R.string.update_failed_validation)
        showManualUpdateResult && isNewManualResult && latestUpdate?.state == WorkInfo.State.CANCELLED -> stringResource(R.string.update_check_cancelled)
        else -> null
    }
    val configured = SignatureUpdateConfig.FEED_URL.isNotBlank() &&
        SignatureUpdateConfig.SIGNATURE_URL.isNotBlank() &&
        SignatureUpdateConfig.RSA_PUBLIC_KEY_X509_BASE64.isNotBlank()
    LazyColumn(modifier = Modifier.fillMaxSize().padding(contentPadding), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.protection_settings), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.manage_definitions_settings), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.82f)), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f))) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.SystemSecurityUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
                        Spacer(Modifier.size(10.dp))
                        Text(stringResource(R.string.virus_definitions), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        StatusTag(if (configured) "CONFIGURED" else "UNAVAILABLE")
                    }
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    val freshness = SignatureFreshnessPolicy.evaluate(
                        generatedAtEpochMillis = state.lastGeneratedAt,
                        nowEpochMillis = System.currentTimeMillis()
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(stringResource(R.string.database_version, state.lastVersion), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (state.lastSuccessfulAt > 0L) stringResource(R.string.last_installed, formatTimestamp(state.lastSuccessfulAt)) else stringResource(R.string.no_successful_update),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            when (freshness) {
                                SignatureFreshnessPolicy.Freshness.UNKNOWN -> stringResource(R.string.definition_age_unknown)
                                SignatureFreshnessPolicy.Freshness.FRESH -> stringResource(R.string.definition_feed_recent)
                                SignatureFreshnessPolicy.Freshness.AGING -> stringResource(R.string.definition_feed_aging)
                                SignatureFreshnessPolicy.Freshness.STALE -> stringResource(R.string.definition_feed_stale)
                                SignatureFreshnessPolicy.Freshness.INVALID -> stringResource(R.string.definition_timestamp_invalid)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = when (freshness) {
                                SignatureFreshnessPolicy.Freshness.FRESH -> MaterialTheme.colorScheme.primary
                                SignatureFreshnessPolicy.Freshness.AGING -> MaterialTheme.colorScheme.tertiary
                                SignatureFreshnessPolicy.Freshness.STALE,
                                SignatureFreshnessPolicy.Freshness.INVALID -> MaterialTheme.colorScheme.error
                                SignatureFreshnessPolicy.Freshness.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        if (state.lastGeneratedAt > 0L) {
                            Text(
                                stringResource(R.string.signed_feed_generated, formatTimestamp(state.lastGeneratedAt)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(stringResource(if (configured) R.string.automatic_updates_daily else R.string.signed_feed_not_configured), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (activeClassifiedUpdate != null || latestClassifiedUpdate != null) {
                        val classifiedMessage = when {
                            activeClassifiedUpdate?.state == WorkInfo.State.ENQUEUED -> "Classified definitions update queued"
                            activeClassifiedUpdate?.state == WorkInfo.State.RUNNING ->
                                activeClassifiedUpdate.progress.getString("classified_update_phase") ?: "Updating malicious and benign definitions"
                            latestClassifiedUpdate?.state == WorkInfo.State.SUCCEEDED -> {
                                val maliciousCount = latestClassifiedUpdate.outputData.getInt("classified_malicious_count", 0)
                                val benignCount = latestClassifiedUpdate.outputData.getInt("classified_benign_count", 0)
                                "Research labels installed: $maliciousCount malicious, $benignCount benign"
                            }
                            latestClassifiedUpdate?.state == WorkInfo.State.FAILED ->
                                latestClassifiedUpdate.outputData.getString("classified_update_message") ?: "Classified definitions update failed"
                            else -> null
                        }
                        classifiedMessage?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    updateStatus?.let { status ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (activeUpdate?.state == WorkInfo.State.RUNNING) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    if (latestUpdate?.state == WorkInfo.State.SUCCEEDED) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = if (latestUpdate?.state == WorkInfo.State.SUCCEEDED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Text(
                if (activeUpdate?.state == WorkInfo.State.RUNNING && !progressMessage.isNullOrBlank()) {
                    "$status — $progressMessage"
                } else status,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
                        }
                    }
                    Button(
                        onClick = {
                            previousManualUpdateId = latestUpdate?.id?.toString()
                            showManualUpdateResult = true
                            SignatureUpdateScheduler.updateNow(context)
                        },
                        enabled = configured && activeUpdate == null && activeClassifiedUpdate == null,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            when {\n                                activeUpdate?.state == WorkInfo.State.ENQUEUED || activeClassifiedUpdate?.state == WorkInfo.State.ENQUEUED -> stringResource(R.string.update_queued)\n                                activeUpdate?.state == WorkInfo.State.RUNNING || activeClassifiedUpdate?.state == WorkInfo.State.RUNNING -> stringResource(R.string.updating)\n                                else -> stringResource(R.string.update_now)\n                            }\n                            /* old-state mapping removed */\n                            when (activeUpdate?.state) {
                                WorkInfo.State.ENQUEUED -> stringResource(R.string.update_queued)
                                WorkInfo.State.RUNNING -> stringResource(R.string.updating)
                                else -> stringResource(R.string.update_now)
                            }*/,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        if (configured) stringResource(R.string.signed_update_description)
                        else stringResource(R.string.manual_updates_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.84f)), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(stringResource(R.string.what_safescan_checks), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingsFeature(Icons.Default.Apps, stringResource(R.string.installed_apks), Modifier.weight(1f))
                        SettingsFeature(Icons.Default.FolderOpen, stringResource(R.string.selected_files), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingsFeature(Icons.Default.Security, stringResource(R.string.app_permissions), Modifier.weight(1f))
                        SettingsFeature(Icons.Default.SystemSecurityUpdate, stringResource(R.string.signature_hashes), Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.84f)), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.size(10.dp))
                        Text(stringResource(R.string.protection_info), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(stringResource(R.string.package_change_scanning_available), fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.package_change_scanning_description), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(stringResource(R.string.local_scans_network_updates), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
@Composable
private fun SettingsFeature(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

private fun formatTimestamp(epochMillis: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMillis))

@Composable
private fun formatScanDuration(startedAt: Long, completedAt: Long?): String {
    if (completedAt == null) return stringResource(R.string.scan_in_progress_duration)
    val elapsedSeconds = ((completedAt - startedAt).coerceAtLeast(0L)) / 1_000L
    val minutes = elapsedSeconds / 60
    val seconds = elapsedSeconds % 60
    return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
}
