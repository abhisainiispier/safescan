package com.safescan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.safescan.scanner.detection.SignatureUpdateConfig
import com.safescan.scanner.detection.SignatureUpdateState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.core.database.repository.ScanHistoryEntry
import com.safescan.core.database.repository.ScanHistoryRepository
import com.safescan.scanner.permissions.AppPermissionAudit
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

data class DashboardScanState(
    val running: Boolean = false,
    val title: String = "Ready to scan",
    val completed: Int = 0,
    val total: Int = 0,
    val detections: Int = 0,
    val errors: Int = 0,
    val latestItem: String? = null,
    val message: String? = null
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
    onFileScan: () -> Unit,
    onPermissionAudit: () -> Unit,
    onFindingAction: (ScanFindingEntity) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME.name) }
    val activeTab = AppTab.valueOf(selectedTab)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val history by historyRepository.observeHistory().collectAsStateWithLifecycle(initialValue = emptyList())
    var pendingFinding by remember { mutableStateOf<ScanFindingEntity?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("SafeScan", fontWeight = FontWeight.Bold) }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { selectedTab = tab.name },
                        icon = { Text(tab.symbol) },
                        label = { Text(tab.title) }
                    )
                }
            }
        }
    ) { innerPadding ->
        when (activeTab) {
            AppTab.HOME -> HomeScreen(
                contentPadding = innerPadding,
                scanState = scanState,
                permissionAudits = permissionAudits,
                onQuickScan = onQuickScan,
                onFileScan = onFileScan,
                onPermissionAudit = onPermissionAudit
            )
            AppTab.HISTORY -> HistoryScreen(history, innerPadding) { pendingFinding = it }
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
    onFileScan: () -> Unit,
    onPermissionAudit: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Your device security", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Privacy-first checks run locally on your device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(scanState.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    if (scanState.running) {
                        LinearProgressIndicator(progress = { scanState.progress }, modifier = Modifier.fillMaxWidth())
                        Text("${scanState.completed} / ${scanState.total} items checked")
                        scanState.latestItem?.let { Text("Checking: $it", style = MaterialTheme.typography.bodySmall) }
                    } else if (scanState.message != null) {
                        Text(scanState.message, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text("Choose a scan to begin.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Confirmed detections: ${scanState.detections}  •  Items needing review: ${scanState.errors}")
                    Button(onClick = onQuickScan, enabled = !scanState.running, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)) {
                        Text("Quick scan installed apps")
                    }
                    OutlinedButton(onClick = onFileScan, enabled = !scanState.running, modifier = Modifier.fillMaxWidth()) {
                        Text("Scan a folder or files")
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Permission audit", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = onPermissionAudit, modifier = Modifier.fillMaxWidth()) {
                    Text("Audit visible installed apps")
                }
                if (permissionAudits.isEmpty()) {
                    Text("No permission audit has been run yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(
                        "Reviewed ${permissionAudits.size} visible apps • High-risk flags: ${permissionAudits.sumOf { it.highRiskCount }} • Medium-risk flags: ${permissionAudits.sumOf { it.mediumRiskCount }}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    permissionAudits.filter { it.findings.isNotEmpty() }.take(12).forEach { audit ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(audit.appName, fontWeight = FontWeight.SemiBold)
                                audit.findings.forEach { finding ->
                                    Text(
                                        "${finding.risk}: ${finding.title} (${if (finding.granted) "granted" else "not granted"})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                    Text("Permission flags are review indicators, not evidence that an app is malicious.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(history: List<ScanHistoryEntry>, contentPadding: PaddingValues, onFindingAction: (ScanFindingEntity) -> Unit) {
    if (history.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(contentPadding).padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Scan history", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("No scans have been recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("Scan history", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        items(history, key = { it.session.scanId }) { entry ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(entry.session.scanType.replace('_', ' '), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(formatTimestamp(entry.session.startedAtEpochMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Status: ${entry.session.status}")
                    Text("Items scanned: ${entry.session.scannedItemCount}  •  Detections: ${entry.session.detectionCount}")
                    entry.findings.forEach { finding ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("• ${finding.displayName} — ${finding.riskLevel}: ${finding.reason}", style = MaterialTheme.typography.bodySmall)
                            if (finding.riskLevel == "MALICIOUS" && finding.actionTaken == null) {
                                OutlinedButton(onClick = { onFindingAction(finding) }) {
                                    Text(if (finding.packageName != null) "Review uninstall" else "Review file deletion")
                                }
                            } else if (finding.actionTaken != null) {
                                Text("Action: ${finding.actionTaken}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatTimestamp(epochMillis: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMillis))

@Composable
private fun PlaceholderScreen(title: String, message: String, contentPadding: PaddingValues) {
    Column(Modifier.fillMaxSize().padding(contentPadding).padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Malware signatures", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(if (configured) "Signed feed configuration detected." else "Signature updates are not configured yet.")
                    Text("Automatic schedule: every 24 hours when configured and network is available.")
                    Text("Last accepted feed version: ${state.lastVersion}")
                    Text(
                        if (state.lastSuccessfulAt > 0L) "Last successful update: ${formatTimestamp(state.lastSuccessfulAt)}"
                        else "No successful signature update recorded."
                    )
                    Text(
                        "Feed source: ${SignatureUpdateConfig.SOURCE_ID}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "A missing signature match does not prove an app or file is safe.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item {
            Text(
                "Updates are accepted only when the detached signature is valid, the signed feed is not expired, and its version is newer than the last accepted version.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
