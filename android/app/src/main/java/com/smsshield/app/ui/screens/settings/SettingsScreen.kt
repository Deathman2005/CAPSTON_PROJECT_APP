package com.smsshield.app.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.smsshield.app.data.remote.ApiClient
import com.smsshield.app.service.SMSNotificationListener
import com.smsshield.app.util.PermissionUtils
import com.smsshield.app.ui.theme.*
import com.smsshield.app.ui.viewmodel.SettingsViewModel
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
                text = "Settings & Privacy",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Monitoring Toggle Section
        Text("NOTIFICATION MONITORING", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ShieldCyan)
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Real-Time Notification Guard",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = "Analyze SMS notifications automatically as they arrive from approved apps.",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    Switch(
                        checked = preferences.isMonitoringEnabled,
                        onCheckedChange = { viewModel.toggleMonitoring(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = ShieldCyan,
                            uncheckedThumbColor = Color.Gray,
                            uncheckedTrackColor = ShieldBorder
                        )
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = ShieldBorder)

                var isSystemAccessGranted by remember { mutableStateOf(PermissionUtils.isNotificationListenerEnabled(context)) }
                LifecycleResumeEffect(Unit) {
                    isSystemAccessGranted = PermissionUtils.isNotificationListenerEnabled(context)
                    onPauseOrDispose { }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Android System Access",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Text(
                            text = if (isSystemAccessGranted) "Granted & Active" else "Not granted in Android Settings",
                            fontSize = 11.sp,
                            color = if (isSystemAccessGranted) ShieldSafe else ShieldWarning
                        )
                    }

                    if (!isSystemAccessGranted) {
                        TextButton(
                            onClick = {
                                try {
                                    context.startActivity(PermissionUtils.createNotificationListenerSettingsIntent())
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Could not open Settings", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Text("Grant Access", color = ShieldCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ShieldSafe, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "UPI Payment App Guard",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = "Monitor push notifications from Google Pay, PhonePe, and Paytm to alert on deceptive collect requests.",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    Switch(
                        checked = preferences.isPaymentAppMonitoringEnabled,
                        onCheckedChange = { viewModel.togglePaymentAppMonitoring(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = ShieldCyan,
                            uncheckedThumbColor = Color.Gray,
                            uncheckedTrackColor = ShieldBorder
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Device Optimization & Background Reliability (Crucial for Xiaomi / HyperOS / MIUI)
        Text("DEVICE RELIABILITY & AUTO-TRIGGER", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ShieldCyan)
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, ShieldBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.BatteryChargingFull,
                        contentDescription = null,
                        tint = ShieldCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (PermissionUtils.isXiaomiDevice()) "Xiaomi / HyperOS / MIUI Guard" else "Background Protection Guard",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }

                Text(
                    text = "Aggressive OEM battery managers frequently terminate background notification listeners. To ensure 24/7 real-time fraud detection, verify these two settings:",
                    fontSize = 11.sp,
                    color = Color.LightGray,
                    lineHeight = 16.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("1. Autostart Permission", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White)
                        Text("Allows SMS Shield to restart after reboot", fontSize = 10.sp, color = Color.Gray)
                    }
                    TextButton(
                        onClick = {
                            val opened = PermissionUtils.openXiaomiAutostart(context)
                            if (!opened) {
                                PermissionUtils.requestIgnoreBatteryOptimizations(context)
                            }
                        }
                    ) {
                        Text("Configure", color = ShieldCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = ShieldBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("2. Battery Saver: No Restrictions", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White)
                        Text("Prevents OS from killing the real-time guard", fontSize = 10.sp, color = Color.Gray)
                    }
                    TextButton(
                        onClick = {
                            PermissionUtils.requestIgnoreBatteryOptimizations(context)
                        }
                    ) {
                        Text("Exempt", color = ShieldCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "SMS Shield strictly monitors notifications only from these verified packages:",
                    fontSize = 11.sp,
                    color = Color.LightGray
                )

                SMSNotificationListener.SUPPORTED_SMS_PACKAGES.forEach { pkg ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ShieldSafe, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            val name = when {
                                pkg.contains("google") -> "Google Messages"
                                pkg.contains("samsung") -> "Samsung Messages"
                                else -> "Xiaomi / System Messages"
                            }
                            Text(name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White)
                            Text(pkg, fontSize = 10.sp, color = Color.Gray)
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
                    text = "Backend Service Endpoint",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Text(
                    text = "For Android Emulator use http://10.0.2.2:8000. For physical phones use your local LAN IP.",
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

                // Connection test result banner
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
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isTestingConnection = true
                                connectionResult = null
                                try {
                                    val api = ApiClient.getApi(backendUrlInput)
                                    val health = api.getHealth()
                                    if (health.isNotEmpty() && (health["status"] == "healthy" || health.containsKey("app_name") || health.containsKey("version"))) {
                                        isConnectionSuccess = true
                                        connectionResult = "Connected: Backend Service Healthy"
                                    } else {
                                        isConnectionSuccess = false
                                        connectionResult = "Connected: Response incomplete"
                                    }
                                } catch (e: Exception) {
                                    isConnectionSuccess = false
                                    connectionResult = "Failed: ${e.message ?: "Connection refused"}"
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
                        Text("Test Connection", color = ShieldCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            viewModel.updateBackendUrl(backendUrlInput)
                            Toast.makeText(context, "Backend URL updated", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ShieldCyan),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.semantics { contentDescription = "Save Backend URL" }
                    ) {
                        Text("Save URL", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
            Text("SMS Shield for Android v0.1.0", fontSize = 11.sp, color = Color.Gray)
            Text("Phase 1 Android Application Foundation", fontSize = 10.sp, color = Color.DarkGray)
        }

        Spacer(modifier = Modifier.height(36.dp))
    }

    // Delete Confirmation Dialog
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete All Scan History?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("This will permanently remove all local scan audit records. Raw messages are never retained.", color = Color.LightGray, fontSize = 13.sp) },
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

    // Privacy Policy Dialog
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
                    Text("1. Zero Raw SMS Storage: We do not store or transmit raw message content. Only risk classifications and URL reputation metadata are logged.", fontSize = 12.sp, color = Color.LightGray)
                    Text("2. No Inbox Permissions: SMS Shield never requests READ_SMS or RECEIVE_SMS permissions.", fontSize = 12.sp, color = Color.LightGray)
                    Text("3. Opt-in Notification Access: Monitoring is off by default and inspects only supported SMS applications (Google Messages & Samsung Messages).", fontSize = 12.sp, color = Color.LightGray)
                    Text("4. Local Processing: OTPs, PINs, and credentials are scrubbed locally before analysis.", fontSize = 12.sp, color = Color.LightGray)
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

    // Data Retention Selection Dialog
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

