package com.smsshield.app.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.smsshield.app.data.preferences.UserPreferencesRepository
import com.smsshield.app.data.remote.ApiClient
import com.smsshield.app.ui.theme.*
import com.smsshield.app.ui.viewmodel.SettingsViewModel
import com.smsshield.app.util.PermissionUtils
import com.smsshield.domain.registry.SupportedSmsApps
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit
) {
    val preferences by viewModel.userPreferences.collectAsState()
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showRetentionDialog by remember { mutableStateOf(false) }
    var backendUrlInput by remember { mutableStateOf(preferences.backendUrl) }

    var isTestingConnection by remember { mutableStateOf(false) }
    var connectionResult by remember { mutableStateOf<String?>(null) }
    var isConnectionSuccess by remember { mutableStateOf<Boolean?>(null) }

    var isSystemAccessGranted by remember { mutableStateOf(PermissionUtils.isNotificationListenerEnabled(context)) }
    var arePostNotificationsGranted by remember { mutableStateOf(PermissionUtils.arePostNotificationsGranted(context)) }
    var isBatteryUnrestricted by remember { mutableStateOf(PermissionUtils.isIgnoringBatteryOptimizations(context)) }
    var isBackgroundRestricted by remember { mutableStateOf(PermissionUtils.isBackgroundRestricted(context)) }

    LifecycleResumeEffect(Unit) {
        isSystemAccessGranted = PermissionUtils.isNotificationListenerEnabled(context)
        arePostNotificationsGranted = PermissionUtils.arePostNotificationsGranted(context)
        isBatteryUnrestricted = PermissionUtils.isIgnoringBatteryOptimizations(context)
        isBackgroundRestricted = PermissionUtils.isBackgroundRestricted(context)
        onPauseOrDispose { }
    }

    LaunchedEffect(preferences.backendUrl) {
        backendUrlInput = preferences.backendUrl
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ShieldDarkBg)
            .padding(horizontal = 16.dp)
            .verticalScroll(scrollState)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier.semantics { contentDescription = "Navigate back to previous screen" }
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Settings & Continuous Protection",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Continuous Protection Section
        Text("CONTINUOUS PROTECTION", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ShieldCyan)
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingToggleRow(
                    title = "Automatic Message Monitoring",
                    subtitle = "Analyze incoming notifications automatically in the background from enabled apps.",
                    checked = preferences.isMonitoringEnabled,
                    onCheckedChange = { viewModel.toggleMonitoring(it) }
                )

                HorizontalDivider(color = ShieldBorder)

                SettingToggleRow(
                    title = "Automatic Backend Reconnection",
                    subtitle = "Use network callbacks & bounded exponential backoff to recover Cloud AI automatically.",
                    checked = preferences.autoReconnectEnabled,
                    onCheckedChange = { viewModel.toggleAutoReconnect(it) }
                )

                HorizontalDivider(color = ShieldBorder)

                SettingToggleRow(
                    title = "Offline Heuristic Protection",
                    subtitle = "Activate local 13-pattern fraud detection immediately whenever cloud backend is unreachable.",
                    checked = preferences.offlineFallbackEnabled,
                    onCheckedChange = { viewModel.toggleOfflineFallback(it) }
                )

                HorizontalDivider(color = ShieldBorder)

                SettingToggleRow(
                    title = "SMS Application Monitoring",
                    subtitle = "Inspect incoming SMS notifications from Google, Samsung, Xiaomi, OnePlus, Oppo, Vivo & AOSP Messages.",
                    checked = preferences.smsMonitoringEnabled,
                    onCheckedChange = { viewModel.toggleSmsMonitoring(it) }
                )

                HorizontalDivider(color = ShieldBorder)

                SettingToggleRow(
                    title = "UPI & Banking App Guard",
                    subtitle = "Monitor push alerts from Google Pay, PhonePe, Paytm, BHIM, CRED, and supported banking apps.",
                    checked = preferences.isPaymentAppMonitoringEnabled,
                    onCheckedChange = { viewModel.togglePaymentAppMonitoring(it) }
                )

                HorizontalDivider(color = ShieldBorder)

                SettingToggleRow(
                    title = "Real-Time Security Alerts",
                    subtitle = "Raise high-priority security alerts when suspicious or malicious notifications are detected.",
                    checked = preferences.securityAlertsEnabled,
                    onCheckedChange = { viewModel.toggleSecurityAlerts(it) }
                )

                HorizontalDivider(color = ShieldBorder)

                SettingToggleRow(
                    title = "Deferred Cloud Analysis (Opt-In)",
                    subtitle = "Temporarily queue OTP-redacted AES-256 encrypted scans (max 24h, max 25 items) for cloud verification upon recovery.",
                    checked = preferences.deferredCloudAnalysisEnabled,
                    onCheckedChange = { viewModel.toggleDeferredCloudAnalysis(it) }
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Background Protection & Battery Diagnostics
        Text("BACKGROUND PROTECTION STATUS & BATTERY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ShieldCyan)
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Notification Access
                DiagnosticActionRow(
                    title = "Notification Listener Access",
                    statusText = if (isSystemAccessGranted) "Granted & Active" else "Revoked — Monitoring Interrupted",
                    isHealthy = isSystemAccessGranted,
                    actionLabel = "Manage",
                    onAction = {
                        try {
                            context.startActivity(PermissionUtils.createNotificationListenerSettingsIntent())
                        } catch (_: Exception) {
                            Toast.makeText(context, "Could not open Notification Access settings", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                HorizontalDivider(color = ShieldBorder)

                // Alert Delivery Permission
                DiagnosticActionRow(
                    title = "Alert Notification Delivery",
                    statusText = if (arePostNotificationsGranted) "Allowed" else "Blocked in Android Settings",
                    isHealthy = arePostNotificationsGranted,
                    actionLabel = "Fix",
                    onAction = { PermissionUtils.openAppDetailsSettings(context) }
                )

                HorizontalDivider(color = ShieldBorder)

                // Battery Optimization
                DiagnosticActionRow(
                    title = "Battery Optimization",
                    statusText = if (isBatteryUnrestricted) "Unrestricted (Exempt)" else "Optimized (May Delay Recovery)",
                    isHealthy = isBatteryUnrestricted,
                    actionLabel = "Exempt",
                    onAction = { PermissionUtils.requestIgnoreBatteryOptimizations(context) }
                )

                HorizontalDivider(color = ShieldBorder)

                // Background Activity Restriction
                DiagnosticActionRow(
                    title = "Background Activity Allowance",
                    statusText = if (!isBackgroundRestricted) "Unrestricted" else "Restricted by OS",
                    isHealthy = !isBackgroundRestricted,
                    actionLabel = "App Info",
                    onAction = { PermissionUtils.openAppDetailsSettings(context) }
                )

                HorizontalDivider(color = ShieldBorder)

                Text(
                    text = PermissionUtils.getManufacturerGuidance(),
                    fontSize = 11.sp,
                    color = Color.LightGray,
                    lineHeight = 16.sp
                )

                if (PermissionUtils.isXiaomiDevice()) {
                    OutlinedButton(
                        onClick = {
                            if (!PermissionUtils.openXiaomiAutostart(context)) {
                                PermissionUtils.openAppDetailsSettings(context)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ShieldCyan)
                    ) {
                        Text("Open Xiaomi / HyperOS Autostart Settings", color = ShieldCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Approved SMS Apps Section
        Text("SUPPORTED SMS SOURCES", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ShieldCyan)
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Only notifications exposed through these verified SMS packages (and enabled payment apps) are inspected:",
                    fontSize = 11.sp,
                    color = Color.LightGray
                )

                SupportedSmsApps.getAllSupported().forEach { appInfo ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ShieldSafe, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(appInfo.displayName, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White)
                            Text(appInfo.packageName, fontSize = 10.sp, color = Color.Gray)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Backend URL Configuration
        Text("AI BACKEND CONNECTION", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ShieldCyan)
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Production Cloud Service Endpoint",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Text(
                    text = "Default Production Cloud: ${UserPreferencesRepository.DEFAULT_BACKEND_URL}",
                    fontSize = 11.sp,
                    color = Color.Gray
                )

                OutlinedTextField(
                    value = backendUrlInput,
                    onValueChange = { backendUrlInput = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Backend API URL endpoint" },
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ShieldCyan,
                        unfocusedBorderColor = ShieldBorder,
                        focusedContainerColor = ShieldDarkBg,
                        unfocusedContainerColor = ShieldDarkBg,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    singleLine = true
                )

                if (connectionResult != null) {
                    val isSuccess = isConnectionSuccess == true
                    Surface(
                        color = if (isSuccess) ShieldSafe.copy(alpha = 0.15f) else ShieldDanger.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isSuccess) ShieldSafe else ShieldDanger)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Error,
                                contentDescription = null,
                                tint = if (isSuccess) ShieldSafe else ShieldDanger,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = connectionResult!!,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isSuccess) ShieldSafe else ShieldDanger
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            backendUrlInput = UserPreferencesRepository.DEFAULT_BACKEND_URL
                            viewModel.resetBackendUrlToDefault()
                            Toast.makeText(context, "Reset to production cloud URL", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("Reset Cloud", color = Color.LightGray, fontSize = 11.sp)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isTestingConnection = true
                                    connectionResult = null
                                    try {
                                        val api = ApiClient.getApi(backendUrlInput)
                                        val resp = api.probeHealth()
                                        val body = resp.body()
                                        if (resp.isSuccessful && body != null && (body["status"] == "healthy" || body.containsKey("app_name"))) {
                                            isConnectionSuccess = true
                                            connectionResult = "Connected: Backend Service Healthy (HTTP ${resp.code()})"
                                        } else {
                                            isConnectionSuccess = false
                                            connectionResult = "HTTP ${resp.code()}: Server responded but not ready"
                                        }
                                    } catch (e: Exception) {
                                        isConnectionSuccess = false
                                        connectionResult = "Failed: ${e.message ?: "Connection failed"}"
                                    } finally {
                                        isTestingConnection = false
                                    }
                                }
                            },
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .semantics { contentDescription = "Test connection to AI backend" },
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, ShieldCyan)
                        ) {
                            if (isTestingConnection) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), color = ShieldCyan, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text("Test", color = ShieldCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        Button(
                            onClick = {
                                viewModel.updateBackendUrl(backendUrlInput)
                                Toast.makeText(context, "Backend URL updated & re-probing", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ShieldCyan),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.semantics { contentDescription = "Save Backend URL" }
                        ) {
                            Text("Save", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Privacy & Data Storage Section
        Text("PRIVACY & RETENTION", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ShieldCyan)
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showRetentionDialog = true }
                        .padding(vertical = 4.dp)
                        .semantics { contentDescription = "Local data retention: ${preferences.dataRetentionDays} days. Tap to change." },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Local Data Retention", fontSize = 13.sp, color = Color.White)
                        Text("Tap to change automatic audit purge interval", fontSize = 10.sp, color = Color.Gray)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${preferences.dataRetentionDays} Days", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ShieldCyan)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = ShieldCyan, modifier = Modifier.size(18.dp))
                    }
                }

                HorizontalDivider(color = ShieldBorder)

                OutlinedButton(
                    onClick = { showPrivacyDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
                ) {
                    Icon(Icons.Default.PrivacyTip, contentDescription = null, tint = ShieldCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Read Full Privacy Policy", color = Color.White, fontSize = 12.sp)
                }

                Button(
                    onClick = { showDeleteDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = ShieldDanger.copy(alpha = 0.2f)),
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ShieldDanger)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = ShieldDanger, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Delete All Scan History", color = ShieldDanger, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // App Version
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("SMS Shield for Android v1.2.0", fontSize = 11.sp, color = Color.Gray)
            Text("Continuous Background Protection & Cloud Recovery", fontSize = 10.sp, color = Color.DarkGray)
        }

        Spacer(modifier = Modifier.height(36.dp))
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete All Scan History?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("This will permanently remove all local scan audit records and any queued items. Raw messages are never retained.", color = Color.LightGray, fontSize = 13.sp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAllHistory {
                            Toast.makeText(context, "Scan history purged", Toast.LENGTH_SHORT).show()
                        }
                        showDeleteDialog = false
                    }
                ) {
                    Text("DELETE ALL", color = ShieldDanger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            containerColor = ShieldCardBg,
            shape = RoundedCornerShape(12.dp)
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("SMS Shield Privacy Policy", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("1. Zero Raw SMS Storage: We do not store raw message text in history or cloud databases. Only cryptographic SHA-256 hashes, risk scores, and detection indicators are retained.", fontSize = 12.sp, color = Color.LightGray)
                    Text("2. No Inbox Permissions: SMS Shield never requests READ_SMS, RECEIVE_SMS, or contacts permissions.", fontSize = 12.sp, color = Color.LightGray)
                    Text("3. Notification Boundary: Monitoring only inspects notifications explicitly exposed by Android from user-authorized SMS and payment apps.", fontSize = 12.sp, color = Color.LightGray)
                    Text("4. Secret Scrubbing & Optional Deferred Queue: OTPs/PINs are scrubbed locally before cloud inspection. If Deferred Analysis is enabled, payloads are AES-256-GCM Keystore encrypted and expire after 24 hours.", fontSize = 12.sp, color = Color.LightGray)
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Close", color = ShieldCyan, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = ShieldCardBg,
            shape = RoundedCornerShape(12.dp)
        )
    }

    if (showRetentionDialog) {
        val retentionOptions = listOf(7, 15, 30, 90, 365)
        AlertDialog(
            onDismissRequest = { showRetentionDialog = false },
            title = { Text("Select Retention Period", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Local scan history older than this threshold will be purged automatically.",
                        fontSize = 12.sp,
                        color = Color.LightGray,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    retentionOptions.forEach { days ->
                        val isSelected = preferences.dataRetentionDays == days
                        Surface(
                            onClick = {
                                viewModel.updateDataRetention(days)
                                showRetentionDialog = false
                                Toast.makeText(context, "Data retention updated to $days days", Toast.LENGTH_SHORT).show()
                            },
                            color = if (isSelected) ShieldCyan.copy(alpha = 0.15f) else ShieldDarkBg,
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) ShieldCyan else ShieldBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (days == 365) "365 Days (1 Year)" else "$days Days",
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) ShieldCyan else Color.White
                                )
                                if (isSelected) {
                                    Icon(Icons.Default.Check, contentDescription = "Selected", tint = ShieldCyan, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRetentionDialog = false }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            containerColor = ShieldCardBg,
            shape = RoundedCornerShape(12.dp)
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(text = subtitle, fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(top = 2.dp))
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = ShieldCyan,
                uncheckedThumbColor = Color.Gray,
                uncheckedTrackColor = ShieldBorder
            )
        )
    }
}

@Composable
private fun DiagnosticActionRow(
    title: String,
    statusText: String,
    isHealthy: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White)
            Text(
                text = statusText,
                fontSize = 10.sp,
                color = if (isHealthy) ShieldSafe else ShieldWarning
            )
        }
        if (isHealthy) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ShieldSafe, modifier = Modifier.size(18.dp))
        } else {
            TextButton(onClick = onAction) {
                Text(actionLabel, color = ShieldCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
