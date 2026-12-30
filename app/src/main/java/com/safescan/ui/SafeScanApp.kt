package com.safescan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.safescan.scanner.detection.SignatureUpdateConfig
import com.safescan.scanner.detection.SignatureUpdateState
import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.core.database.repository.ScanHistoryEntry
import com.safescan.core.database.repository.ScanHistoryRepository
import com.safescan.scanner.permissions.AppPermissionAudit
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class DashboardScanState(
    val running: Boolean = false,
    val title: String = "Ready to scan",
    val completed: Int = 0,
    val total: Int = 0,
    val detections: Int = 0,
    val errors: Int = 0,
    val hasScanResult: Boolean = false,
    val latestItem: String? = null,
    val message: String? = null,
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
    onPermissionAudit: () -> Unit,
    onCancelPermissionAudit: () -> Unit,
    onFindingAction: (ScanFindingEntity) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME.name) }
    val activeTab = AppTab.valueOf(selectedTab)
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingFinding by remember { mutableStateOf<ScanFindingEntity?>(null) }
    var historyLimit by rememberSaveable { mutableStateOf(100) }
    val history by historyRepository.observeHistory(historyLimit).collectAsStateWithLifecycle(initialValue = emptyList())
    val totalHistoryCount by historyRepository.observeHistoryCount().collectAsStateWithLifecycle(initialValue = 0)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(23.dp))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            Text("SafeScan", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                            Text("DEVICE SECURITY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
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
                        icon = { Icon(icon, contentDescription = tab.title) },
                        label = { Text(tab.title) }
                    )
                }
            }
        }
    ) { innerPadding ->
        when (activeTab) {
            AppTab.HOME -> HomeScreen(innerPadding, scanState, permissionAudits, onQuickScan, onCancelScan, onFolderScan, onIndividualFileScan, onPermissionAudit, onCancelPermissionAudit)
            AppTab.SCAN -> ScanScreen(innerPadding, scanState, onQuickScan, onCancelScan)
            AppTab.HISTORY -> HistoryScreen(history, totalHistoryCount, innerPadding, onLoadOlder = { historyLimit += 100 }) { pendingFinding = it }
            AppTab.SETTINGS -> SignatureSettingsScreen(innerPadding)
        }
    }

    pendingFinding?.let { finding ->
        val isApp = !finding.packageName.isNullOrBlank()
        AlertDialog(
            onDismissRequest = { pendingFinding = null },
            title = { Text(if (isApp) "Request app uninstall?" else "Delete selected file?") },
            text = { Text(if (isApp) "Android will show its system uninstall confirmation. SafeScan cannot silently uninstall apps." else "The selected document provider will be asked to delete this file. This may not be reversible.") },
            confirmButton = {
                TextButton(onClick = { onFindingAction(finding); pendingFinding = null }) {
                    Text(if (isApp) "Continue to uninstall" else "Delete file")
                }
            },
            dismissButton = { TextButton(onClick = { pendingFinding = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HomeScreen(
    contentPadding: PaddingValues,
    scanState: DashboardScanState,
    permissionAudits: List<AppPermissionAudit>,
    onQuickScan: () -> Unit,
    onCancelScan: () -> Unit,
    onFolderScan: () -> Unit,
    onIndividualFileScan: () -> Unit,
    onPermissionAudit: () -> Unit,
    onCancelPermissionAudit: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Your security, at a glance", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Scan apps and files. Review app permissions.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                            Icon(if (scanState.detections == 0) Icons.Default.Shield else Icons.Default.WarningAmber, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(28.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                when {
                                    scanState.running -> "Scan in progress"
                                    !scanState.hasScanResult -> "No scan completed yet"
                                    scanState.detections > 0 || scanState.errors > 0 -> "Review recommended"
                                    else -> "Scan complete"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(scanState.title, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (scanState.running) {
                        LinearProgressIndicator(progress = { scanState.progress }, modifier = Modifier.fillMaxWidth())
                        Text("${scanState.completed} of ${scanState.total} items checked")
                        OutlinedButton(onClick = onCancelScan, modifier = Modifier.fillMaxWidth()) {
                            Text("Cancel scan")
                        }
                        scanState.latestItem?.let { Text("Scanning: $it", style = MaterialTheme.typography.bodySmall) }
                    } else {
                        Text(
                            if (scanState.message != null) scanState.message else "Run a scan to check apps visible to Android or files you select.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricPill("Threats", if (scanState.hasScanResult) scanState.detections.toString() else "—", Icons.Default.WarningAmber)
                        MetricPill("Review", if (scanState.hasScanResult) scanState.errors.toString() else "—", Icons.Default.ManageSearch)
                    }
                    if (!scanState.running) {
                        Button(onClick = onQuickScan, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(18.dp)) {
                            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text("  RUN SMART SCAN", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item {
            Text("Your protection tools", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Tools currently available in SafeScan.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionCard(Modifier.weight(1f), Icons.Default.Apps, "App Scanner", "Scan visible installed apps", onQuickScan, !scanState.running)
                ActionCard(Modifier.weight(1f), Icons.Default.FolderOpen, "Folder Scanner", "Scan a folder you choose", onFolderScan, !scanState.running)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionCard(Modifier.weight(1f), Icons.Default.ManageSearch, "File Scanner", "Choose individual files", onIndividualFileScan, !scanState.running)
                ActionCard(Modifier.weight(1f), Icons.Default.Security, "Permission Advisor", "Review app permissions", onPermissionAudit, !scanState.running && !scanState.auditRunning)
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, tint = MaterialTheme.colorScheme.primary, contentDescription = null)
                        Text(" Permission audit", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text("Review sensitive permissions requested by apps visible to Android. Android may hide some preinstalled or non-launchable apps from this list.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilledTonalButton(onClick = onPermissionAudit, enabled = !scanState.running && !scanState.auditRunning, modifier = Modifier.fillMaxWidth()) {
                        Text(if (scanState.auditRunning) "Audit in progress" else "Audit visible apps")
                    }
                    if (scanState.auditRunning) {
                        LinearProgressIndicator(progress = { if (scanState.auditTotal > 0) (scanState.auditCompleted.toFloat() / scanState.auditTotal).coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth())
                        Text("Reviewed ${scanState.auditCompleted} of ${scanState.auditTotal} apps")
                        OutlinedButton(onClick = onCancelPermissionAudit, modifier = Modifier.fillMaxWidth()) {
                            Text("Cancel permission audit")
                        }
                    }
                    if (permissionAudits.isNotEmpty()) {
                        Text("Reviewed ${permissionAudits.size} apps • High risk: ${permissionAudits.sumOf { it.highRiskCount }} • Medium risk: ${permissionAudits.sumOf { it.mediumRiskCount }}")
                        permissionAudits.sortedWith(compareByDescending<AppPermissionAudit> { it.highRiskCount }.thenByDescending { it.mediumRiskCount }.thenBy { it.appName.lowercase() }).forEach { audit ->
                            var expanded by remember(audit.packageName) { mutableStateOf(false) }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(audit.appName, fontWeight = FontWeight.SemiBold)
                                            Text("${audit.grantedPermissionCount} granted • ${audit.requestedPermissionCount} requested", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        TextButton(onClick = { expanded = !expanded }) {
                                            Text(if (expanded) "Hide" else "Details")
                                        }
                                    }
                                    if (audit.highRiskCount > 0 || audit.mediumRiskCount > 0) {
                                        Text("High: ${audit.highRiskCount} • Medium: ${audit.mediumRiskCount}", style = MaterialTheme.typography.labelMedium)
                                    } else {
                                        Text("No flagged sensitive permissions", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (expanded) {
                                        if (audit.findings.isEmpty()) {
                                            Text("No permissions in the current review list.", style = MaterialTheme.typography.bodySmall)
                                        } else {
                                            audit.findings.forEach { finding ->
                                                Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text("${finding.title} • ${finding.risk.name}", fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
                                                    Text("${if (finding.granted) "Granted" else "Not granted"} • ${finding.permission}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text(finding.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text("No permission audit has been run yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Permission flags are review indicators, not proof that an app is malicious.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ScanScreen(contentPadding: PaddingValues, scanState: DashboardScanState, onQuickScan: () -> Unit, onCancelScan: () -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize().padding(contentPadding), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Text("Smart Scan", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Check installed apps visible to Android against local malware signatures.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(30.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(174.dp)) {
                        CircularProgressIndicator(progress = { if (scanState.running) scanState.progress else if (scanState.hasScanResult) 1f else 0f }, modifier = Modifier.fillMaxSize(), strokeWidth = 9.dp, color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(42.dp))
                            Text(if (scanState.running && scanState.total > 0) "${'(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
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
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(15.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(25.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (enabled) "OPEN  ›" else "UNAVAILABLE", style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HistoryScreen(history: List<ScanHistoryEntry>, totalHistoryCount: Int, contentPadding: PaddingValues, onLoadOlder: () -> Unit, onFindingAction: (ScanFindingEntity) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    val filteredHistory = history.filter { entry ->
        val matchesFilter = when (selectedFilter) {
            "DETECTIONS" -> entry.session.detectionCount > 0
            "CANCELLED" -> entry.session.status.equals("CANCELLED", ignoreCase = true)
            "NEEDS_REVIEW" -> !entry.session.errorMessage.isNullOrBlank() ||
                entry.findings.any { it.riskLevel == "NOT_SCANNED" } ||
                entry.session.status.equals("COMPLETED_WITH_ERRORS", ignoreCase = true)
            else -> true
        }
        val searchText = listOf(
            entry.session.scanType,
            entry.session.status,
            entry.session.errorMessage.orEmpty(),
            entry.findings.joinToString(" ") { it.displayName + " " + it.reason }
        ).joinToString(" ").lowercase()
        matchesFilter && (query.isBlank() || searchText.contains(query.trim().lowercase()))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Security activity", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Your recent scans and items that need attention.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All", "DETECTIONS" to "Detections", "NEEDS_REVIEW" to "Needs review", "CANCELLED" to "Cancelled").forEach { (value, label) ->
                    FilterChip(
                        selected = selectedFilter == value,
                        onClick = { selectedFilter = value },
                        label = { Text(label) }
                    )
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search scans or findings") }
            )
            Text("${filteredHistory.size} matching • Showing ${history.size} of $totalHistoryCount saved scans", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (filteredHistory.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.History, null, modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(if (history.isEmpty()) "No scans yet" else "No matching scans", fontWeight = FontWeight.SemiBold)
                        Text(if (history.isEmpty()) "Your completed scans will appear here." else "Try another filter or search term.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        items(filteredHistory, key = { it.session.scanId }) { entry ->
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.session.scanType.replace('_', ' '), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        val needsAttention = entry.session.detectionCount > 0 ||
                            entry.session.status.equals("CANCELLED", ignoreCase = true) ||
                            entry.session.status.equals("COMPLETED_WITH_ERRORS", ignoreCase = true) ||
                            !entry.session.errorMessage.isNullOrBlank()
                        Icon(
                            if (needsAttention) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                            null,
                            tint = if (needsAttention) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(formatTimestamp(entry.session.startedAtEpochMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Duration: ${formatScanDuration(entry.session.startedAtEpochMillis, entry.session.completedAtEpochMillis)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusTag(entry.session.status)
                        Text("${entry.session.scannedItemCount} checked • ${entry.session.detectionCount} threats", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    entry.session.errorMessage?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    entry.findings.forEach { finding ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(finding.displayName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    StatusTag(finding.riskLevel)
                                }
                                Text(finding.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (finding.riskLevel == "MALICIOUS" && finding.actionTaken == null) {
                                    OutlinedButton(onClick = { onFindingAction(finding) }) {
                                        Text(if (finding.packageName != null) "Review uninstall" else "Review file deletion")
                                    }
                                } else if (finding.actionTaken != null) {
                                    Text("Action: ${finding.actionTaken}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (history.size < totalHistoryCount) {
            item {
                OutlinedButton(onClick = onLoadOlder, modifier = Modifier.fillMaxWidth()) {
                    Text("Load older scans")
                }
            }
        }
    }
}

@Composable
private fun StatusTag(value: String) {
    val normalized = value.uppercase()
    val attention = normalized in setOf("MALICIOUS", "CANCELLED", "COMPLETED_WITH_ERRORS", "NOT_SCANNED", "ERROR")
    val container = if (attention) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (attention) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(shape = RoundedCornerShape(50), color = container) {
        Text(
            normalized.replace('_', ' '),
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
    val configured = SignatureUpdateConfig.FEED_URL.isNotBlank() &&
        SignatureUpdateConfig.SIGNATURE_URL.isNotBlank() &&
        SignatureUpdateConfig.RSA_PUBLIC_KEY_X509_BASE64.isNotBlank()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Protection settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Manage updates and privacy information.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.SystemSecurityUpdate, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp), contentDescription = null)
                        Text("Virus definitions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Feed configuration", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        StatusTag(if (configured) "CONFIGURED" else "NOT CONFIGURED")
                    }
                    Text("Database version: ${state.lastVersion}")
                    Text(if (state.lastSuccessfulAt > 0L) "Last updated: ${formatTimestamp(state.lastSuccessfulAt)}" else "No successful update recorded.")
                    Text(
                        if (configured) "The signed feed settings are present. Update execution is not available from this screen yet." else "Signature updates are unavailable until a trusted feed URL, detached signature URL, and verification public key are configured.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Automatic updates are scheduled every 24 hours only when the signed feed is configured and network access is available.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("What SafeScan checks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("• APK files for installed apps visible to Android")
                    Text("• Files and folders that you explicitly select")
                    Text("• Sensitive permissions requested by visible apps")
                    Text("• File hashes against the locally stored signature database")
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Important protection limits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("SafeScan does not currently provide continuous, real-time file protection.")
                    Text("Android package visibility can hide some installed apps from scans.")
                    Text("A clean scan means no known signature match was found in the items checked. It is not a guarantee that the device or files are malware-free.")
                    Text("Scans and hash matching run on your device. Signature updates require network access when configured.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun formatTimestamp(epochMillis: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMillis))

private fun formatScanDuration(startedAt: Long, completedAt: Long?): String {
    if (completedAt == null) return "In progress"
    val elapsedSeconds = ((completedAt - startedAt).coerceAtLeast(0L)) / 1_000L
    val minutes = elapsedSeconds / 60
    val seconds = elapsedSeconds % 60
    return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
}
}{(scanState.progress * 100).toInt()}%" else if (scanState.hasScanResult) "Done" else "Ready", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(when { scanState.running -> "Scanning device"; !scanState.hasScanResult -> "Ready to scan"; scanState.detections > 0 || scanState.errors > 0 -> "Review recommended"; else -> "Scan completed" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(if (scanState.running) "${'(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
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
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(15.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(25.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (enabled) "OPEN  ›" else "UNAVAILABLE", style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HistoryScreen(history: List<ScanHistoryEntry>, totalHistoryCount: Int, contentPadding: PaddingValues, onLoadOlder: () -> Unit, onFindingAction: (ScanFindingEntity) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    val filteredHistory = history.filter { entry ->
        val matchesFilter = when (selectedFilter) {
            "DETECTIONS" -> entry.session.detectionCount > 0
            "CANCELLED" -> entry.session.status.equals("CANCELLED", ignoreCase = true)
            "NEEDS_REVIEW" -> !entry.session.errorMessage.isNullOrBlank() ||
                entry.findings.any { it.riskLevel == "NOT_SCANNED" } ||
                entry.session.status.equals("COMPLETED_WITH_ERRORS", ignoreCase = true)
            else -> true
        }
        val searchText = listOf(
            entry.session.scanType,
            entry.session.status,
            entry.session.errorMessage.orEmpty(),
            entry.findings.joinToString(" ") { it.displayName + " " + it.reason }
        ).joinToString(" ").lowercase()
        matchesFilter && (query.isBlank() || searchText.contains(query.trim().lowercase()))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Security activity", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Your recent scans and items that need attention.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All", "DETECTIONS" to "Detections", "NEEDS_REVIEW" to "Needs review", "CANCELLED" to "Cancelled").forEach { (value, label) ->
                    FilterChip(
                        selected = selectedFilter == value,
                        onClick = { selectedFilter = value },
                        label = { Text(label) }
                    )
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search scans or findings") }
            )
            Text("${filteredHistory.size} matching • Showing ${history.size} of $totalHistoryCount saved scans", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (filteredHistory.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.History, null, modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(if (history.isEmpty()) "No scans yet" else "No matching scans", fontWeight = FontWeight.SemiBold)
                        Text(if (history.isEmpty()) "Your completed scans will appear here." else "Try another filter or search term.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        items(filteredHistory, key = { it.session.scanId }) { entry ->
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.session.scanType.replace('_', ' '), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        val needsAttention = entry.session.detectionCount > 0 ||
                            entry.session.status.equals("CANCELLED", ignoreCase = true) ||
                            entry.session.status.equals("COMPLETED_WITH_ERRORS", ignoreCase = true) ||
                            !entry.session.errorMessage.isNullOrBlank()
                        Icon(
                            if (needsAttention) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                            null,
                            tint = if (needsAttention) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(formatTimestamp(entry.session.startedAtEpochMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Duration: ${formatScanDuration(entry.session.startedAtEpochMillis, entry.session.completedAtEpochMillis)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusTag(entry.session.status)
                        Text("${entry.session.scannedItemCount} checked • ${entry.session.detectionCount} threats", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    entry.session.errorMessage?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    entry.findings.forEach { finding ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(finding.displayName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    StatusTag(finding.riskLevel)
                                }
                                Text(finding.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (finding.riskLevel == "MALICIOUS" && finding.actionTaken == null) {
                                    OutlinedButton(onClick = { onFindingAction(finding) }) {
                                        Text(if (finding.packageName != null) "Review uninstall" else "Review file deletion")
                                    }
                                } else if (finding.actionTaken != null) {
                                    Text("Action: ${finding.actionTaken}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (history.size < totalHistoryCount) {
            item {
                OutlinedButton(onClick = onLoadOlder, modifier = Modifier.fillMaxWidth()) {
                    Text("Load older scans")
                }
            }
        }
    }
}

@Composable
private fun StatusTag(value: String) {
    val normalized = value.uppercase()
    val attention = normalized in setOf("MALICIOUS", "CANCELLED", "COMPLETED_WITH_ERRORS", "NOT_SCANNED", "ERROR")
    val container = if (attention) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (attention) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(shape = RoundedCornerShape(50), color = container) {
        Text(
            normalized.replace('_', ' '),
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
    val configured = SignatureUpdateConfig.FEED_URL.isNotBlank() &&
        SignatureUpdateConfig.SIGNATURE_URL.isNotBlank() &&
        SignatureUpdateConfig.RSA_PUBLIC_KEY_X509_BASE64.isNotBlank()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Protection settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Manage updates and privacy information.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.SystemSecurityUpdate, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp), contentDescription = null)
                        Text("Virus definitions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Feed configuration", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        StatusTag(if (configured) "CONFIGURED" else "NOT CONFIGURED")
                    }
                    Text("Database version: ${state.lastVersion}")
                    Text(if (state.lastSuccessfulAt > 0L) "Last updated: ${formatTimestamp(state.lastSuccessfulAt)}" else "No successful update recorded.")
                    Text(
                        if (configured) "The signed feed settings are present. Update execution is not available from this screen yet." else "Signature updates are unavailable until a trusted feed URL, detached signature URL, and verification public key are configured.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Automatic updates are scheduled every 24 hours only when the signed feed is configured and network access is available.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("What SafeScan checks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("• APK files for installed apps visible to Android")
                    Text("• Files and folders that you explicitly select")
                    Text("• Sensitive permissions requested by visible apps")
                    Text("• File hashes against the locally stored signature database")
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Important protection limits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("SafeScan does not currently provide continuous, real-time file protection.")
                    Text("Android package visibility can hide some installed apps from scans.")
                    Text("A clean scan means no known signature match was found in the items checked. It is not a guarantee that the device or files are malware-free.")
                    Text("Scans and hash matching run on your device. Signature updates require network access when configured.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun formatTimestamp(epochMillis: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMillis))

private fun formatScanDuration(startedAt: Long, completedAt: Long?): String {
    if (completedAt == null) return "In progress"
    val elapsedSeconds = ((completedAt - startedAt).coerceAtLeast(0L)) / 1_000L
    val minutes = elapsedSeconds / 60
    val seconds = elapsedSeconds % 60
    return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
}
}{scanState.completed} of ${'(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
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
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(15.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(25.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (enabled) "OPEN  ›" else "UNAVAILABLE", style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HistoryScreen(history: List<ScanHistoryEntry>, totalHistoryCount: Int, contentPadding: PaddingValues, onLoadOlder: () -> Unit, onFindingAction: (ScanFindingEntity) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    val filteredHistory = history.filter { entry ->
        val matchesFilter = when (selectedFilter) {
            "DETECTIONS" -> entry.session.detectionCount > 0
            "CANCELLED" -> entry.session.status.equals("CANCELLED", ignoreCase = true)
            "NEEDS_REVIEW" -> !entry.session.errorMessage.isNullOrBlank() ||
                entry.findings.any { it.riskLevel == "NOT_SCANNED" } ||
                entry.session.status.equals("COMPLETED_WITH_ERRORS", ignoreCase = true)
            else -> true
        }
        val searchText = listOf(
            entry.session.scanType,
            entry.session.status,
            entry.session.errorMessage.orEmpty(),
            entry.findings.joinToString(" ") { it.displayName + " " + it.reason }
        ).joinToString(" ").lowercase()
        matchesFilter && (query.isBlank() || searchText.contains(query.trim().lowercase()))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Security activity", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Your recent scans and items that need attention.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All", "DETECTIONS" to "Detections", "NEEDS_REVIEW" to "Needs review", "CANCELLED" to "Cancelled").forEach { (value, label) ->
                    FilterChip(
                        selected = selectedFilter == value,
                        onClick = { selectedFilter = value },
                        label = { Text(label) }
                    )
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search scans or findings") }
            )
            Text("${filteredHistory.size} matching • Showing ${history.size} of $totalHistoryCount saved scans", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (filteredHistory.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.History, null, modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(if (history.isEmpty()) "No scans yet" else "No matching scans", fontWeight = FontWeight.SemiBold)
                        Text(if (history.isEmpty()) "Your completed scans will appear here." else "Try another filter or search term.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        items(filteredHistory, key = { it.session.scanId }) { entry ->
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.session.scanType.replace('_', ' '), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        val needsAttention = entry.session.detectionCount > 0 ||
                            entry.session.status.equals("CANCELLED", ignoreCase = true) ||
                            entry.session.status.equals("COMPLETED_WITH_ERRORS", ignoreCase = true) ||
                            !entry.session.errorMessage.isNullOrBlank()
                        Icon(
                            if (needsAttention) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                            null,
                            tint = if (needsAttention) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(formatTimestamp(entry.session.startedAtEpochMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Duration: ${formatScanDuration(entry.session.startedAtEpochMillis, entry.session.completedAtEpochMillis)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusTag(entry.session.status)
                        Text("${entry.session.scannedItemCount} checked • ${entry.session.detectionCount} threats", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    entry.session.errorMessage?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    entry.findings.forEach { finding ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(finding.displayName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    StatusTag(finding.riskLevel)
                                }
                                Text(finding.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (finding.riskLevel == "MALICIOUS" && finding.actionTaken == null) {
                                    OutlinedButton(onClick = { onFindingAction(finding) }) {
                                        Text(if (finding.packageName != null) "Review uninstall" else "Review file deletion")
                                    }
                                } else if (finding.actionTaken != null) {
                                    Text("Action: ${finding.actionTaken}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (history.size < totalHistoryCount) {
            item {
                OutlinedButton(onClick = onLoadOlder, modifier = Modifier.fillMaxWidth()) {
                    Text("Load older scans")
                }
            }
        }
    }
}

@Composable
private fun StatusTag(value: String) {
    val normalized = value.uppercase()
    val attention = normalized in setOf("MALICIOUS", "CANCELLED", "COMPLETED_WITH_ERRORS", "NOT_SCANNED", "ERROR")
    val container = if (attention) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (attention) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(shape = RoundedCornerShape(50), color = container) {
        Text(
            normalized.replace('_', ' '),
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
    val configured = SignatureUpdateConfig.FEED_URL.isNotBlank() &&
        SignatureUpdateConfig.SIGNATURE_URL.isNotBlank() &&
        SignatureUpdateConfig.RSA_PUBLIC_KEY_X509_BASE64.isNotBlank()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Protection settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Manage updates and privacy information.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.SystemSecurityUpdate, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp), contentDescription = null)
                        Text("Virus definitions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Feed configuration", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        StatusTag(if (configured) "CONFIGURED" else "NOT CONFIGURED")
                    }
                    Text("Database version: ${state.lastVersion}")
                    Text(if (state.lastSuccessfulAt > 0L) "Last updated: ${formatTimestamp(state.lastSuccessfulAt)}" else "No successful update recorded.")
                    Text(
                        if (configured) "The signed feed settings are present. Update execution is not available from this screen yet." else "Signature updates are unavailable until a trusted feed URL, detached signature URL, and verification public key are configured.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Automatic updates are scheduled every 24 hours only when the signed feed is configured and network access is available.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("What SafeScan checks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("• APK files for installed apps visible to Android")
                    Text("• Files and folders that you explicitly select")
                    Text("• Sensitive permissions requested by visible apps")
                    Text("• File hashes against the locally stored signature database")
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Important protection limits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("SafeScan does not currently provide continuous, real-time file protection.")
                    Text("Android package visibility can hide some installed apps from scans.")
                    Text("A clean scan means no known signature match was found in the items checked. It is not a guarantee that the device or files are malware-free.")
                    Text("Scans and hash matching run on your device. Signature updates require network access when configured.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun formatTimestamp(epochMillis: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMillis))

private fun formatScanDuration(startedAt: Long, completedAt: Long?): String {
    if (completedAt == null) return "In progress"
    val elapsedSeconds = ((completedAt - startedAt).coerceAtLeast(0L)) / 1_000L
    val minutes = elapsedSeconds / 60
    val seconds = elapsedSeconds % 60
    return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
}
}{scanState.total} items checked" else scanState.title, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (scanState.running) {
                        scanState.latestItem?.let { Text("Scanning: ${'(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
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
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(15.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(25.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (enabled) "OPEN  ›" else "UNAVAILABLE", style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HistoryScreen(history: List<ScanHistoryEntry>, totalHistoryCount: Int, contentPadding: PaddingValues, onLoadOlder: () -> Unit, onFindingAction: (ScanFindingEntity) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    val filteredHistory = history.filter { entry ->
        val matchesFilter = when (selectedFilter) {
            "DETECTIONS" -> entry.session.detectionCount > 0
            "CANCELLED" -> entry.session.status.equals("CANCELLED", ignoreCase = true)
            "NEEDS_REVIEW" -> !entry.session.errorMessage.isNullOrBlank() ||
                entry.findings.any { it.riskLevel == "NOT_SCANNED" } ||
                entry.session.status.equals("COMPLETED_WITH_ERRORS", ignoreCase = true)
            else -> true
        }
        val searchText = listOf(
            entry.session.scanType,
            entry.session.status,
            entry.session.errorMessage.orEmpty(),
            entry.findings.joinToString(" ") { it.displayName + " " + it.reason }
        ).joinToString(" ").lowercase()
        matchesFilter && (query.isBlank() || searchText.contains(query.trim().lowercase()))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Security activity", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Your recent scans and items that need attention.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All", "DETECTIONS" to "Detections", "NEEDS_REVIEW" to "Needs review", "CANCELLED" to "Cancelled").forEach { (value, label) ->
                    FilterChip(
                        selected = selectedFilter == value,
                        onClick = { selectedFilter = value },
                        label = { Text(label) }
                    )
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search scans or findings") }
            )
            Text("${filteredHistory.size} matching • Showing ${history.size} of $totalHistoryCount saved scans", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (filteredHistory.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.History, null, modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(if (history.isEmpty()) "No scans yet" else "No matching scans", fontWeight = FontWeight.SemiBold)
                        Text(if (history.isEmpty()) "Your completed scans will appear here." else "Try another filter or search term.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        items(filteredHistory, key = { it.session.scanId }) { entry ->
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.session.scanType.replace('_', ' '), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        val needsAttention = entry.session.detectionCount > 0 ||
                            entry.session.status.equals("CANCELLED", ignoreCase = true) ||
                            entry.session.status.equals("COMPLETED_WITH_ERRORS", ignoreCase = true) ||
                            !entry.session.errorMessage.isNullOrBlank()
                        Icon(
                            if (needsAttention) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                            null,
                            tint = if (needsAttention) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(formatTimestamp(entry.session.startedAtEpochMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Duration: ${formatScanDuration(entry.session.startedAtEpochMillis, entry.session.completedAtEpochMillis)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusTag(entry.session.status)
                        Text("${entry.session.scannedItemCount} checked • ${entry.session.detectionCount} threats", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    entry.session.errorMessage?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    entry.findings.forEach { finding ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(finding.displayName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    StatusTag(finding.riskLevel)
                                }
                                Text(finding.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (finding.riskLevel == "MALICIOUS" && finding.actionTaken == null) {
                                    OutlinedButton(onClick = { onFindingAction(finding) }) {
                                        Text(if (finding.packageName != null) "Review uninstall" else "Review file deletion")
                                    }
                                } else if (finding.actionTaken != null) {
                                    Text("Action: ${finding.actionTaken}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (history.size < totalHistoryCount) {
            item {
                OutlinedButton(onClick = onLoadOlder, modifier = Modifier.fillMaxWidth()) {
                    Text("Load older scans")
                }
            }
        }
    }
}

@Composable
private fun StatusTag(value: String) {
    val normalized = value.uppercase()
    val attention = normalized in setOf("MALICIOUS", "CANCELLED", "COMPLETED_WITH_ERRORS", "NOT_SCANNED", "ERROR")
    val container = if (attention) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (attention) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(shape = RoundedCornerShape(50), color = container) {
        Text(
            normalized.replace('_', ' '),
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
    val configured = SignatureUpdateConfig.FEED_URL.isNotBlank() &&
        SignatureUpdateConfig.SIGNATURE_URL.isNotBlank() &&
        SignatureUpdateConfig.RSA_PUBLIC_KEY_X509_BASE64.isNotBlank()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Protection settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Manage updates and privacy information.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.SystemSecurityUpdate, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp), contentDescription = null)
                        Text("Virus definitions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Feed configuration", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        StatusTag(if (configured) "CONFIGURED" else "NOT CONFIGURED")
                    }
                    Text("Database version: ${state.lastVersion}")
                    Text(if (state.lastSuccessfulAt > 0L) "Last updated: ${formatTimestamp(state.lastSuccessfulAt)}" else "No successful update recorded.")
                    Text(
                        if (configured) "The signed feed settings are present. Update execution is not available from this screen yet." else "Signature updates are unavailable until a trusted feed URL, detached signature URL, and verification public key are configured.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Automatic updates are scheduled every 24 hours only when the signed feed is configured and network access is available.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("What SafeScan checks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("• APK files for installed apps visible to Android")
                    Text("• Files and folders that you explicitly select")
                    Text("• Sensitive permissions requested by visible apps")
                    Text("• File hashes against the locally stored signature database")
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Important protection limits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("SafeScan does not currently provide continuous, real-time file protection.")
                    Text("Android package visibility can hide some installed apps from scans.")
                    Text("A clean scan means no known signature match was found in the items checked. It is not a guarantee that the device or files are malware-free.")
                    Text("Scans and hash matching run on your device. Signature updates require network access when configured.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun formatTimestamp(epochMillis: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMillis))

private fun formatScanDuration(startedAt: Long, completedAt: Long?): String {
    if (completedAt == null) return "In progress"
    val elapsedSeconds = ((completedAt - startedAt).coerceAtLeast(0L)) / 1_000L
    val minutes = elapsedSeconds / 60
    val seconds = elapsedSeconds % 60
    return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
}
}it", style = MaterialTheme.typography.bodySmall) }
                        OutlinedButton(onClick = onCancelScan, modifier = Modifier.fillMaxWidth()) { Text("Cancel scan") }
                    } else {
                        Button(onClick = onQuickScan, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp)) { Icon(Icons.Default.Security, contentDescription = null); Text("  RUN SMART SCAN", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
        item { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { MetricPill("Threats", if (scanState.hasScanResult) scanState.detections.toString() else "—", Icons.Default.WarningAmber); MetricPill("Needs review", if (scanState.hasScanResult) scanState.errors.toString() else "—", Icons.Default.ManageSearch) } }
        item { Text("This scan checks apps visible to Android. It does not provide continuous real-time protection.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(15.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(25.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (enabled) "OPEN  ›" else "UNAVAILABLE", style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HistoryScreen(history: List<ScanHistoryEntry>, totalHistoryCount: Int, contentPadding: PaddingValues, onLoadOlder: () -> Unit, onFindingAction: (ScanFindingEntity) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    val filteredHistory = history.filter { entry ->
        val matchesFilter = when (selectedFilter) {
            "DETECTIONS" -> entry.session.detectionCount > 0
            "CANCELLED" -> entry.session.status.equals("CANCELLED", ignoreCase = true)
            "NEEDS_REVIEW" -> !entry.session.errorMessage.isNullOrBlank() ||
                entry.findings.any { it.riskLevel == "NOT_SCANNED" } ||
                entry.session.status.equals("COMPLETED_WITH_ERRORS", ignoreCase = true)
            else -> true
        }
        val searchText = listOf(
            entry.session.scanType,
            entry.session.status,
            entry.session.errorMessage.orEmpty(),
            entry.findings.joinToString(" ") { it.displayName + " " + it.reason }
        ).joinToString(" ").lowercase()
        matchesFilter && (query.isBlank() || searchText.contains(query.trim().lowercase()))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Security activity", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Your recent scans and items that need attention.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All", "DETECTIONS" to "Detections", "NEEDS_REVIEW" to "Needs review", "CANCELLED" to "Cancelled").forEach { (value, label) ->
                    FilterChip(
                        selected = selectedFilter == value,
                        onClick = { selectedFilter = value },
                        label = { Text(label) }
                    )
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search scans or findings") }
            )
            Text("${filteredHistory.size} matching • Showing ${history.size} of $totalHistoryCount saved scans", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (filteredHistory.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.History, null, modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(if (history.isEmpty()) "No scans yet" else "No matching scans", fontWeight = FontWeight.SemiBold)
                        Text(if (history.isEmpty()) "Your completed scans will appear here." else "Try another filter or search term.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        items(filteredHistory, key = { it.session.scanId }) { entry ->
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.session.scanType.replace('_', ' '), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        val needsAttention = entry.session.detectionCount > 0 ||
                            entry.session.status.equals("CANCELLED", ignoreCase = true) ||
                            entry.session.status.equals("COMPLETED_WITH_ERRORS", ignoreCase = true) ||
                            !entry.session.errorMessage.isNullOrBlank()
                        Icon(
                            if (needsAttention) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                            null,
                            tint = if (needsAttention) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(formatTimestamp(entry.session.startedAtEpochMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Duration: ${formatScanDuration(entry.session.startedAtEpochMillis, entry.session.completedAtEpochMillis)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusTag(entry.session.status)
                        Text("${entry.session.scannedItemCount} checked • ${entry.session.detectionCount} threats", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    entry.session.errorMessage?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    entry.findings.forEach { finding ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(finding.displayName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    StatusTag(finding.riskLevel)
                                }
                                Text(finding.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (finding.riskLevel == "MALICIOUS" && finding.actionTaken == null) {
                                    OutlinedButton(onClick = { onFindingAction(finding) }) {
                                        Text(if (finding.packageName != null) "Review uninstall" else "Review file deletion")
                                    }
                                } else if (finding.actionTaken != null) {
                                    Text("Action: ${finding.actionTaken}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (history.size < totalHistoryCount) {
            item {
                OutlinedButton(onClick = onLoadOlder, modifier = Modifier.fillMaxWidth()) {
                    Text("Load older scans")
                }
            }
        }
    }
}

@Composable
private fun StatusTag(value: String) {
    val normalized = value.uppercase()
    val attention = normalized in setOf("MALICIOUS", "CANCELLED", "COMPLETED_WITH_ERRORS", "NOT_SCANNED", "ERROR")
    val container = if (attention) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (attention) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(shape = RoundedCornerShape(50), color = container) {
        Text(
            normalized.replace('_', ' '),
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
    val configured = SignatureUpdateConfig.FEED_URL.isNotBlank() &&
        SignatureUpdateConfig.SIGNATURE_URL.isNotBlank() &&
        SignatureUpdateConfig.RSA_PUBLIC_KEY_X509_BASE64.isNotBlank()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Protection settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Manage updates and privacy information.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.SystemSecurityUpdate, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp), contentDescription = null)
                        Text("Virus definitions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Feed configuration", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        StatusTag(if (configured) "CONFIGURED" else "NOT CONFIGURED")
                    }
                    Text("Database version: ${state.lastVersion}")
                    Text(if (state.lastSuccessfulAt > 0L) "Last updated: ${formatTimestamp(state.lastSuccessfulAt)}" else "No successful update recorded.")
                    Text(
                        if (configured) "The signed feed settings are present. Update execution is not available from this screen yet." else "Signature updates are unavailable until a trusted feed URL, detached signature URL, and verification public key are configured.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Automatic updates are scheduled every 24 hours only when the signed feed is configured and network access is available.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("What SafeScan checks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("• APK files for installed apps visible to Android")
                    Text("• Files and folders that you explicitly select")
                    Text("• Sensitive permissions requested by visible apps")
                    Text("• File hashes against the locally stored signature database")
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Important protection limits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("SafeScan does not currently provide continuous, real-time file protection.")
                    Text("Android package visibility can hide some installed apps from scans.")
                    Text("A clean scan means no known signature match was found in the items checked. It is not a guarantee that the device or files are malware-free.")
                    Text("Scans and hash matching run on your device. Signature updates require network access when configured.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun formatTimestamp(epochMillis: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMillis))

private fun formatScanDuration(startedAt: Long, completedAt: Long?): String {
    if (completedAt == null) return "In progress"
    val elapsedSeconds = ((completedAt - startedAt).coerceAtLeast(0L)) / 1_000L
    val minutes = elapsedSeconds / 60
    val seconds = elapsedSeconds % 60
    return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
}
