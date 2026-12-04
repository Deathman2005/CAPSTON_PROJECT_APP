package com.smsshield.app.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.smsshield.app.ui.theme.*
import com.smsshield.app.ui.viewmodel.HomeViewModel
import com.smsshield.app.ui.viewmodel.ProtectionState
import com.smsshield.app.util.PermissionUtils
import com.smsshield.domain.model.AnalysisSource
import com.smsshield.domain.model.BackendConnectionState
import com.smsshield.domain.model.ScanItem
import com.smsshield.domain.model.SecurityClassification
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToScanner: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToHistory: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    LifecycleResumeEffect(Unit) {
        viewModel.updatePermissionStatus(PermissionUtils.isNotificationListenerEnabled(context))
        viewModel.checkBackendHealth()
        onPauseOrDispose { }
    }

    val badgeStyle = when (uiState.protectionState) {
        ProtectionState.FULL_PROTECTION -> Triple("FULL PROTECTION", ShieldSafe, ShieldSafe.copy(alpha = 0.15f))
        ProtectionState.OFFLINE_PROTECTION -> Triple("OFFLINE PROTECTION", ShieldCyan, ShieldCyan.copy(alpha = 0.15f))
        ProtectionState.RECONNECTING -> Triple("RECONNECTING", ShieldWarning, ShieldWarning.copy(alpha = 0.15f))
        ProtectionState.SERVER_WAKING_UP -> Triple("SERVER WAKING UP", ShieldWarning, ShieldWarning.copy(alpha = 0.15f))
        ProtectionState.PROTECTION_DISABLED -> Triple("PROTECTION DISABLED", ShieldDanger, ShieldDanger.copy(alpha = 0.15f))
    }

    Scaffold(
        containerColor = ShieldDarkBg,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateToScanner,
                containerColor = ShieldCyan,
                contentColor = Color.Black,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Scan New SMS")
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(16.dp))

                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "SMS SHIELD",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = badgeStyle.third,
                                shape = RoundedCornerShape(4.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, badgeStyle.second)
                            ) {
                                Text(
                                    text = badgeStyle.first,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeStyle.second
                                )
                            }
                        }
                        Text(
                            text = "Continuous Threat Monitor & Hybrid ML Shield",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }

                    IconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier
                            .background(ShieldCardBg, RoundedCornerShape(10.dp))
                            .border(1.dp, ShieldBorder, RoundedCornerShape(10.dp))
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.LightGray)
                    }
                }
            }

            // Real-Time Monitoring & Recovery Banner
            item {
                val bannerBg: Color
                val bannerBorder: Color
                val bannerIcon: ImageVector
                val bannerTitle: String
                val bannerDesc: String
                val bannerActionText: String

                when (uiState.protectionState) {
                    ProtectionState.FULL_PROTECTION -> {
                        bannerBg = ShieldSafe.copy(alpha = 0.12f)
                        bannerBorder = ShieldSafe.copy(alpha = 0.55f)
                        bannerIcon = Icons.Default.VerifiedUser
                        bannerTitle = "FULL PROTECTION"
                        bannerDesc = "Notification monitoring operational and Cloud AI + XAI backend ready."
                        bannerActionText = if (uiState.isCheckingHealth) "CHECKING..." else "CHECK NOW"
                    }
                    ProtectionState.OFFLINE_PROTECTION -> {
                        bannerBg = ShieldCyan.copy(alpha = 0.12f)
                        bannerBorder = ShieldCyan.copy(alpha = 0.55f)
                        bannerIcon = Icons.Default.Shield
                        bannerTitle = "OFFLINE PROTECTION"
                        bannerDesc = when (uiState.connectionState) {
                            BackendConnectionState.CONFIGURATION_ERROR ->
                                "Cloud backend URL/config needs review. Offline heuristic protection is active."
                            BackendConnectionState.OFFLINE ->
                                "Device offline. Local heuristic protection is active and will auto-reconnect when internet returns."
                            else ->
                                "Cloud AI temporarily unavailable. Offline protection is active. Automatically reconnecting when ready."
                        }
                        bannerActionText = if (uiState.isCheckingHealth) "CHECKING..." else "CHECK NOW"
                    }
                    ProtectionState.RECONNECTING -> {
                        bannerBg = ShieldWarning.copy(alpha = 0.12f)
                        bannerBorder = ShieldWarning.copy(alpha = 0.55f)
                        bannerIcon = Icons.Default.Sync
                        bannerTitle = "RECONNECTING"
                        bannerDesc = if (uiState.connectionState == BackendConnectionState.RATE_LIMITED) {
                            "Cloud rate limit reached. Offline protection is active; backing off automatically."
                        } else {
                            "Cloud AI temporarily unavailable. Offline protection is active. Automatically reconnecting... (Attempt #${uiState.retryAttempt.coerceAtLeast(1)})"
                        }
                        bannerActionText = if (uiState.isCheckingHealth) "CHECKING..." else "CHECK NOW"
                    }
                    ProtectionState.SERVER_WAKING_UP -> {
                        bannerBg = ShieldWarning.copy(alpha = 0.12f)
                        bannerBorder = ShieldWarning.copy(alpha = 0.55f)
                        bannerIcon = Icons.Default.CloudQueue
                        bannerTitle = "SERVER WAKING UP"
                        bannerDesc = "Cloud AI server is waking up from idle sleep. Offline protection is active; connecting automatically..."
                        bannerActionText = if (uiState.isCheckingHealth) "WAKING..." else "CHECK NOW"
                    }
                    ProtectionState.PROTECTION_DISABLED -> {
                        bannerBg = ShieldDanger.copy(alpha = 0.12f)
                        bannerBorder = ShieldDanger.copy(alpha = 0.55f)
                        bannerIcon = if (!uiState.isListenerPermissionGranted) Icons.Default.Warning else Icons.Default.PauseCircleFilled
                        bannerTitle = "PROTECTION DISABLED"
                        bannerDesc = if (!uiState.isListenerPermissionGranted) {
                            "Notification access is missing or revoked. Background protection may be interrupted until granted."
                        } else {
                            "Automatic notification monitoring is turned off. Enable Real-Time Guard in Settings."
                        }
                        bannerActionText = if (!uiState.isListenerPermissionGranted) "GRANT" else "SETTINGS"
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Protection status: $bannerTitle. $bannerDesc" },
                    colors = CardDefaults.cardColors(containerColor = bannerBg),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, bannerBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = bannerIcon,
                                contentDescription = null,
                                tint = bannerBorder,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = bannerTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color.White
                                )
                                Text(
                                    text = bannerDesc,
                                    fontSize = 11.sp,
                                    color = Color.LightGray,
                                    lineHeight = 15.sp
                                )
                            }
                        }

                        TextButton(
                            onClick = {
                                when (uiState.protectionState) {
                                    ProtectionState.PROTECTION_DISABLED -> {
                                        if (!uiState.isListenerPermissionGranted) {
                                            try {
                                                context.startActivity(PermissionUtils.createNotificationListenerSettingsIntent())
                                            } catch (_: Exception) {
                                                onNavigateToSettings()
                                            }
                                        } else {
                                            onNavigateToSettings()
                                        }
                                    }
                                    ProtectionState.FULL_PROTECTION,
                                    ProtectionState.OFFLINE_PROTECTION,
                                    ProtectionState.RECONNECTING,
                                    ProtectionState.SERVER_WAKING_UP -> {
                                        viewModel.checkBackendHealth()
                                    }
                                }
                            }
                        ) {
                            Text(
                                text = bannerActionText,
                                color = ShieldCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Live Subsystem Telemetry Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "LIVE PROTECTION DIAGNOSTICS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ShieldCyan
                        )

                        TelemetryRow(
                            label = "Notification Listener",
                            value = when {
                                !uiState.isListenerPermissionGranted -> "Access Required"
                                uiState.isListenerServiceBound -> "Bound & Listening"
                                else -> "Permitted (Standby)"
                            },
                            valueColor = if (uiState.isListenerPermissionGranted) ShieldSafe else ShieldDanger
                        )
                        TelemetryRow(
                            label = "Cloud AI Backend",
                            value = when (uiState.connectionState) {
                                BackendConnectionState.CONNECTED -> "Connected (Ready)"
                                BackendConnectionState.SERVER_WAKING_UP -> "Waking Up"
                                BackendConnectionState.CONNECTING -> "Connecting..."
                                BackendConnectionState.RECONNECTING -> "Reconnecting"
                                BackendConnectionState.RATE_LIMITED -> "Rate Limited"
                                BackendConnectionState.OFFLINE -> "Device Offline"
                                BackendConnectionState.CONFIGURATION_ERROR -> "Configuration Error"
                                BackendConnectionState.SERVER_UNAVAILABLE -> "Temporarily Unavailable"
                            },
                            valueColor = when (uiState.connectionState) {
                                BackendConnectionState.CONNECTED -> ShieldSafe
                                BackendConnectionState.CONNECTING,
                                BackendConnectionState.RECONNECTING,
                                BackendConnectionState.SERVER_WAKING_UP,
                                BackendConnectionState.RATE_LIMITED -> ShieldWarning
                                else -> ShieldDanger
                            }
                        )
                        TelemetryRow(
                            label = "Offline Detection",
                            value = if (uiState.offlineFallbackEnabled) "Active (Local Heuristics)" else "Disabled",
                            valueColor = if (uiState.offlineFallbackEnabled) ShieldCyan else Color.Gray
                        )
                        TelemetryRow(
                            label = "Auto-Reconnection",
                            value = if (!uiState.autoReconnectEnabled) {
                                "Paused by User"
                            } else if (uiState.nextRetryAtMs != null && uiState.connectionState != BackendConnectionState.CONNECTED) {
                                val sec = ((uiState.nextRetryAtMs!! - System.currentTimeMillis()) / 1000L).coerceAtLeast(1L)
                                "Active (Retry in ~${sec}s)"
                            } else {
                                "Active"
                            },
                            valueColor = if (uiState.autoReconnectEnabled) ShieldSafe else Color.Gray
                        )
                        TelemetryRow(
                            label = "Last Cloud Connection",
                            value = formatTimestamp(uiState.lastConnectedAtMs),
                            valueColor = Color.LightGray
                        )
                        TelemetryRow(
                            label = "Last Message Scan",
                            value = formatTimestamp(uiState.lastScanAtMs),
                            valueColor = Color.LightGray
                        )
                    }
                }
            }

            // Stats Metrics Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile(
                            modifier = Modifier.weight(1f),
                            title = "Total Scans",
                            value = uiState.totalScans.toString(),
                            icon = Icons.Default.Search,
                            color = ShieldCyan
                        )
                        StatTile(
                            modifier = Modifier.weight(1f),
                            title = "Legitimate",
                            value = uiState.safeCount.toString(),
                            icon = Icons.Default.CheckCircle,
                            color = ShieldSafe
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile(
                            modifier = Modifier.weight(1f),
                            title = "Suspicious",
                            value = uiState.suspiciousCount.toString(),
                            icon = Icons.Default.Warning,
                            color = ShieldWarning
                        )
                        StatTile(
                            modifier = Modifier.weight(1f),
                            title = "Malicious Threats",
                            value = uiState.maliciousCount.toString(),
                            icon = Icons.Default.Dangerous,
                            color = ShieldDanger
                        )
                    }
                }
            }

            // Recent Scan History Section Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Recent Scan Activity",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "${uiState.recentScans.size} recent (${uiState.totalScans} total)",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }

                    TextButton(
                        onClick = onNavigateToHistory,
                        modifier = Modifier.semantics { contentDescription = "View all scan history, ${uiState.totalScans} items recorded" }
                    ) {
                        Text(
                            text = "VIEW ALL",
                            color = ShieldCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Recent Scans List or Empty State
            if (uiState.recentScans.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Inbox,
                                contentDescription = null,
                                tint = Color.Gray,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No scan records yet",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                            Text(
                                text = "Incoming notifications from enabled SMS/UPI apps and manual scans appear here automatically.",
                                fontSize = 12.sp,
                                color = Color.Gray,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            } else {
                items(uiState.recentScans, key = { it.id }) { scan ->
                    RecentScanCard(scan = scan)
                }
            }

            item {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 11.sp, color = Color.Gray)
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatTimestamp(timestampMs: Long?): String {
    if (timestampMs == null || timestampMs <= 0L) return "None yet"
    val formatter = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault())
    return formatter.format(Date(timestampMs))
}

@Composable
private fun StatTile(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    icon: ImageVector,
    color: Color
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, fontSize = 12.sp, color = Color.Gray)
                Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@Composable
private fun RecentScanCard(scan: ScanItem) {
    val (statusColor, statusBg, symbol) = when (scan.classification) {
        SecurityClassification.SAFE -> Triple(ShieldSafe, ShieldSafe.copy(alpha = 0.15f), "[✓]")
        SecurityClassification.SUSPICIOUS -> Triple(ShieldWarning, ShieldWarning.copy(alpha = 0.15f), "[!]")
        SecurityClassification.MALICIOUS -> Triple(ShieldDanger, ShieldDanger.copy(alpha = 0.15f), "[!]")
        SecurityClassification.UNKNOWN -> Triple(ShieldUnknown, ShieldUnknown.copy(alpha = 0.15f), "[?]")
    }

    val (sourceLabel, sourceColor) = when (scan.analysisSource) {
        AnalysisSource.CLOUD_AI -> "CLOUD AI" to ShieldSafe
        AnalysisSource.CLOUD_PENDING -> "CLOUD PENDING" to ShieldWarning
        AnalysisSource.LOCAL_OFFLINE -> "OFFLINE LOCAL" to ShieldCyan
    }

    val dateFormatter = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }
    val formattedDate = remember(scan.timestamp) { dateFormatter.format(Date(scan.timestamp)) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Scan verdict: ${scan.classification.name}, source: $sourceLabel, recorded at $formattedDate" },
        colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
        shape = RoundedCornerShape(10.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = statusBg,
                        shape = RoundedCornerShape(4.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, statusColor)
                    ) {
                        Text(
                            text = "$symbol ${scan.classification.name}",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = sourceColor.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = sourceLabel,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = sourceColor
                        )
                    }
                }

                Text(
                    text = formattedDate,
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (scan.detectionReasons.isNotEmpty()) {
                Text(
                    text = scan.detectionReasons.first(),
                    fontSize = 12.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
            } else {
                Text(
                    text = scan.recommendation,
                    fontSize = 12.sp,
                    color = Color.LightGray
                )
            }

            if (scan.extractedUrls.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Link: ${scan.extractedUrls.first()}",
                    fontSize = 11.sp,
                    color = ShieldCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
