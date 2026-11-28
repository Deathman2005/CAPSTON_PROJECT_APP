package com.smsshield.app.ui.screens.history

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smsshield.app.ui.theme.*
import com.smsshield.app.ui.viewmodel.ClassificationFilter
import com.smsshield.app.ui.viewmodel.HistoryUiState
import com.smsshield.app.ui.viewmodel.HistoryViewModel
import com.smsshield.domain.model.ScanItem
import com.smsshield.domain.model.SecurityClassification
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var itemToDelete by remember { mutableStateOf<ScanItem?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = ShieldDarkBg,
        topBar = {
            HistoryTopBar(
                totalCount = uiState.totalCount,
                onNavigateBack = onNavigateBack,
                onClearAll = { showClearAllDialog = true }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Search Bar
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Search scan history by keyword, sender, URL or reasons" },
                placeholder = { Text("Search by message, URL, reason...", fontSize = 13.sp, color = Color.Gray) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = ShieldCyan, modifier = Modifier.size(20.dp))
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search query", tint = Color.LightGray)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ShieldCyan,
                    unfocusedBorderColor = ShieldBorder,
                    focusedContainerColor = ShieldCardBg,
                    unfocusedContainerColor = ShieldCardBg,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Filter Chips
            FilterChipsRow(
                uiState = uiState,
                onSelectFilter = { viewModel.setFilter(it) }
            )

            Spacer(modifier = Modifier.height(12.dp))

            // List of Scans or Empty State
            if (uiState.filteredScans.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (uiState.searchQuery.isNotEmpty()) Icons.Default.SearchOff else Icons.Default.Inbox,
                            contentDescription = null,
                            tint = Color.Gray,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (uiState.searchQuery.isNotEmpty()) {
                                "No scans match \"${uiState.searchQuery}\""
                            } else if (uiState.selectedFilter != ClassificationFilter.ALL) {
                                "No ${uiState.selectedFilter.name.lowercase()} scans found"
                            } else {
                                "No scan records yet"
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (uiState.searchQuery.isNotEmpty()) {
                                "Try searching for a different keyword or URL"
                            } else {
                                "Scanned messages, links, and QR codes will appear here"
                            },
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                        if (uiState.searchQuery.isNotEmpty() || uiState.selectedFilter != ClassificationFilter.ALL) {
                            Spacer(modifier = Modifier.height(16.dp))
                            TextButton(
                                onClick = {
                                    viewModel.setSearchQuery("")
                                    viewModel.setFilter(ClassificationFilter.ALL)
                                }
                            ) {
                                Text("Reset Filters", color = ShieldCyan, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text(
                            text = "Showing ${uiState.filteredScans.size} of ${uiState.totalCount} records",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }

                    items(uiState.filteredScans, key = { it.id }) { scan ->
                        HistoryScanItemCard(
                            scan = scan,
                            onDelete = { itemToDelete = scan }
                        )
                    }

                    item {
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }
            }
        }
    }

    // Delete Single Item Confirmation Dialog
    itemToDelete?.let { scan ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("Delete Scan Record?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "This will remove this ${scan.classification.name} scan audit record permanently from local storage.",
                    color = Color.LightGray,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteScan(scan.id)
                        itemToDelete = null
                        Toast.makeText(context, "Scan record deleted", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("DELETE", color = ShieldDanger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            containerColor = ShieldCardBg,
            shape = RoundedCornerShape(12.dp)
        )
    }

    // Clear All Confirmation Dialog
    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Clear Entire Scan History?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "This will permanently remove all ${uiState.totalCount} scan records from local database.",
                    color = Color.LightGray,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAllHistory()
                        showClearAllDialog = false
                        Toast.makeText(context, "All history cleared", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("CLEAR ALL", color = ShieldDanger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            containerColor = ShieldCardBg,
            shape = RoundedCornerShape(12.dp)
        )
    }
}

@Composable
private fun HistoryTopBar(
    totalCount: Int,
    onNavigateBack: () -> Unit,
    onClearAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier.semantics { contentDescription = "Navigate back to previous screen" }
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = "Scan History",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "$totalCount total items audited",
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }
        }

        if (totalCount > 0) {
            IconButton(
                onClick = onClearAll,
                modifier = Modifier.semantics { contentDescription = "Clear all scan history" }
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = ShieldDanger)
            }
        }
    }
}

@Composable
private fun FilterChipsRow(
    uiState: HistoryUiState,
    onSelectFilter: (ClassificationFilter) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        item {
            FilterChipItem(
                label = "All (${uiState.totalCount})",
                selected = uiState.selectedFilter == ClassificationFilter.ALL,
                accentColor = ShieldCyan,
                onClick = { onSelectFilter(ClassificationFilter.ALL) }
            )
        }
        item {
            FilterChipItem(
                label = "Malicious (${uiState.maliciousCount})",
                selected = uiState.selectedFilter == ClassificationFilter.MALICIOUS,
                accentColor = ShieldDanger,
                onClick = { onSelectFilter(ClassificationFilter.MALICIOUS) }
            )
        }
        item {
            FilterChipItem(
                label = "Suspicious (${uiState.suspiciousCount})",
                selected = uiState.selectedFilter == ClassificationFilter.SUSPICIOUS,
                accentColor = ShieldWarning,
                onClick = { onSelectFilter(ClassificationFilter.SUSPICIOUS) }
            )
        }
        item {
            FilterChipItem(
                label = "Safe (${uiState.safeCount})",
                selected = uiState.selectedFilter == ClassificationFilter.SAFE,
                accentColor = ShieldSafe,
                onClick = { onSelectFilter(ClassificationFilter.SAFE) }
            )
        }
    }
}

@Composable
private fun FilterChipItem(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) accentColor.copy(alpha = 0.2f) else ShieldCardBg,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, if (selected) accentColor else ShieldBorder),
        modifier = Modifier.semantics { contentDescription = "Filter by $label, currently ${if (selected) "selected" else "not selected"}" }
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) accentColor else Color.LightGray
        )
    }
}

@Composable
private fun HistoryScanItemCard(
    scan: ScanItem,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    val (statusColor, statusBg, symbol) = when (scan.classification) {
        SecurityClassification.SAFE -> Triple(ShieldSafe, ShieldSafe.copy(alpha = 0.15f), "[✓]")
        SecurityClassification.SUSPICIOUS -> Triple(ShieldWarning, ShieldWarning.copy(alpha = 0.15f), "[!]")
        SecurityClassification.MALICIOUS -> Triple(ShieldDanger, ShieldDanger.copy(alpha = 0.15f), "[!]")
        SecurityClassification.UNKNOWN -> Triple(ShieldUnknown, ShieldUnknown.copy(alpha = 0.15f), "[?]")
    }

    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }
    val formattedDate = remember(scan.timestamp) { dateFormatter.format(Date(scan.timestamp)) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .semantics {
                val scorePct = ((scan.riskScore ?: 0.0) * 100).toInt()
                contentDescription = "${scan.classification.name} scan recorded on $formattedDate. Risk score $scorePct percent."
            },
        colors = CardDefaults.cardColors(containerColor = ShieldCardBg),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ShieldBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row: Badge, Date, Delete Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = statusBg,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, statusColor)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "$symbol ${scan.classification.name}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        color = Color(0x206B7280),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = scan.sourceCategory.replace("_", " ").uppercase(),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.LightGray
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formattedDate,
                        fontSize = 11.sp,
                        color = Color.Gray
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(28.dp)
                            .semantics { contentDescription = "Delete this scan item" }
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = Color.Gray,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Message or Preview snippet
            val displayText = scan.scannedText ?: if (scan.detectionReasons.isNotEmpty()) scan.detectionReasons.first() else scan.recommendation
            Text(
                text = displayText,
                fontSize = 13.sp,
                color = Color.White,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp
            )

            // Extracted URL snippet if present
            if (scan.extractedUrls.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Link, contentDescription = null, tint = ShieldCyan, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = scan.extractedUrls.first(),
                        fontSize = 11.sp,
                        color = ShieldCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Expanded Details Section
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    HorizontalDivider(color = ShieldBorder, modifier = Modifier.padding(vertical = 8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Risk Score:", fontSize = 11.sp, color = Color.Gray)
                        val scoreText = scan.riskScore?.let { "${(it * 100).toInt()}%" } ?: "N/A"
                        Text(scoreText, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = statusColor)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Model Confidence:", fontSize = 11.sp, color = Color.Gray)
                        Text("${(scan.confidence * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White)
                    }

                    if (scan.detectionReasons.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Detection Reasons:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.LightGray)
                        scan.detectionReasons.forEach { reason ->
                            Text("• $reason", fontSize = 11.sp, color = Color.LightGray, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
                        }
                    }

                    if (scan.recommendation.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Advice:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ShieldCyan)
                        Text(scan.recommendation, fontSize = 11.sp, color = Color.LightGray)
                    }
                }
            }
        }
    }
}
