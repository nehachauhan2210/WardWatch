package com.ward.watch.ui.points

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ward.watch.R
import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.data.local.entity.WardEntity
import com.ward.watch.ui.components.WardWatchScreen
import com.ward.watch.ui.theme.*
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun CollectionPointsScreen(
    viewModel: CollectionPointsViewModel,
    onItemClick: (String) -> Unit,
    onNavigateToMap: () -> Unit,
    onNavigateToMarkDumpZone: () -> Unit,
    onLogout: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(uiState.syncMessage) {
        uiState.syncMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            viewModel.clearSyncMessage()
        }
    }

    var showLogoutDialog by remember { mutableStateOf(false) }
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(stringResource(R.string.log_out_title)) },
            text = {
                Text(
                    if (uiState.pendingSyncCount > 0) {
                        stringResource(R.string.log_out_pending_message, uiState.pendingSyncCount)
                    } else {
                        stringResource(R.string.log_out_cleared_message)
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    showLogoutDialog = false
                    onLogout()
                }) { Text(stringResource(R.string.log_out)) }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    CollectionPointsScreenContent(
        uiState = uiState,
        onSearchQueryChange = { viewModel.setSearchQuery(it) },
        onWardSelected = { viewModel.setSelectedWard(it) },
        onStatusSelected = { viewModel.setSelectedStatus(it) },
        onSyncClick = { viewModel.syncNow() },
        onItemClick = onItemClick,
        onNavigateToMap = onNavigateToMap,
        onNavigateToMarkDumpZone = onNavigateToMarkDumpZone,
        onLogout = { showLogoutDialog = true }
    )

    // Conflict Resolution Dialog
    uiState.conflict?.let { conflict ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.sync_conflict_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.sync_conflict_desc, conflict.local.name))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(stringResource(R.string.sync_conflict_local, conflict.local.status, conflict.local.lastInspectionDate), fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.sync_conflict_server, conflict.server.status, conflict.server.lastInspectionDate), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(stringResource(R.string.sync_conflict_prompt))
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.resolveConflict(keepLocal = true) }) {
                    Text(stringResource(R.string.keep_mine))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.resolveConflict(keepLocal = false) }) {
                    Text(stringResource(R.string.take_servers))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionPointsScreenContent(
    uiState: CollectionPointsUiState,
    onSearchQueryChange: (String) -> Unit,
    onWardSelected: (String?) -> Unit,
    onStatusSelected: (String?) -> Unit,
    onSyncClick: () -> Unit,
    onItemClick: (String) -> Unit,
    onNavigateToMap: () -> Unit,
    onNavigateToMarkDumpZone: () -> Unit,
    onLogout: () -> Unit
) {
    WardWatchScreen(
        title = stringResource(R.string.collection_points),
        actions = {
            Box {
                IconButton(onClick = onSyncClick, enabled = !uiState.isSyncing) {
                    if (uiState.isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.CloudSync, contentDescription = stringResource(R.string.sync_now))
                    }
                }
                if (uiState.pendingSyncCount > 0) {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-4).dp, y = 4.dp)
                    ) {
                        Text("${uiState.pendingSyncCount}")
                    }
                }
            }
            IconButton(onClick = onLogout) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = stringResource(R.string.log_out))
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(
                    selected = true,
                    onClick = {},
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_list)) }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onNavigateToMap,
                    icon = { Icon(Icons.Default.Map, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_map)) }
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateToMarkDumpZone,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.mark_dump_zone))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Search Bar
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text(stringResource(R.string.search_points)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search_points)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Status Filter Chips
            val statuses = listOf(
                null to stringResource(R.string.filter_all),
                "Clean" to stringResource(R.string.filter_clean),
                "Overflowing" to stringResource(R.string.filter_overflowing),
                "Damaged" to stringResource(R.string.filter_damaged)
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(statuses) { (statusVal, label) ->
                    FilterChip(
                        selected = uiState.selectedStatus == statusVal,
                        onClick = { onStatusSelected(statusVal) },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Ward Filter Chips
            val wardItems = listOf<Pair<String?, String>>(null to stringResource(R.string.all_wards)) + uiState.wards.map { it.id to it.name.substringBefore(":") }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(wardItems) { (wardId, label) ->
                    FilterChip(
                        selected = uiState.selectedWard == wardId,
                        onClick = { onWardSelected(wardId) },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Points List
            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (uiState.points.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.no_points_found), color = Color.Gray)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.points, key = { it.id }) { point ->
                        CollectionPointCard(
                            point = point,
                            onClick = { onItemClick(point.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CollectionPointCard(
    point: CollectionPointEntity,
    onClick: () -> Unit
) {
    val statusColor = statusColor(point.status)

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = point.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${point.type} · ${point.wardName.substringBefore(":")}",
                    fontSize = 12.sp,
                    color = Color.DarkGray
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = inspectionLabel(point),
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                    if (point.hasUnsyncedChanges) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.pending_sync),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PendingSyncColor
                        )
                    }
                }
            }
            // Status dot, with the status name for screen readers and colour-blind users.
            Column(horizontalAlignment = Alignment.End) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(statusColor, CircleShape)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = point.status, fontSize = 11.sp, color = statusColor)
            }
        }
    }
}

private fun inspectionLabel(point: CollectionPointEntity): String {
    val stored = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val date = try {
        stored.parse(point.lastInspectionDate)
    } catch (_: ParseException) {
        null
    } ?: return "Not inspected yet"
    val shown = SimpleDateFormat("d MMM, h:mm a", Locale.US).format(date)
    return if (point.status == "Damaged") "Damaged since $shown" else "Inspected $shown"
}

@Preview(showBackground = true)
@Composable
fun CollectionPointsScreenPreview() {
    val sampleWards = listOf(
        WardEntity("ward_1", "Ward 1: Maninagar, Ahmedabad", "[]"),
        WardEntity("ward_2", "Ward 2: Navrangpura, Ahmedabad", "[]")
    )
    val samplePoints = listOf(
        CollectionPointEntity("cp_1", "Maninagar Community bin 1", "Community bin", "ward_1", "Ward 1: Maninagar, Ahmedabad", "Clean", 23.003, 72.607, "2026-12-18 10:30", false),
        CollectionPointEntity("cp_2", "Maninagar Dump site 1", "Dump site", "ward_1", "Ward 1: Maninagar, Ahmedabad", "Overflowing", 23.005, 72.610, "2026-12-18 11:00", true),
        CollectionPointEntity("cp_3", "Navrangpura Transfer station 1", "Transfer station", "ward_2", "Ward 2: Navrangpura, Ahmedabad", "Damaged", 23.035, 72.558, "2026-12-18 09:15", false)
    )
    WardWatchTheme {
        CollectionPointsScreenContent(
            uiState = CollectionPointsUiState(points = samplePoints, wards = sampleWards),
            onSearchQueryChange = {},
            onWardSelected = {},
            onStatusSelected = {},
            onSyncClick = {},
            onItemClick = {},
            onNavigateToMap = {},
            onNavigateToMarkDumpZone = {},
            onLogout = {}
        )
    }
}
