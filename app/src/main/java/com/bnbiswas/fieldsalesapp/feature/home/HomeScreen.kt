package com.bnbiswas.fieldsalesapp.feature.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.bnbiswas.fieldsalesapp.data.remote.RemoteDataSource
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bnbiswas.fieldsalesapp.core.common.Constants
import com.bnbiswas.fieldsalesapp.core.network.ConnectivityObserver
import com.bnbiswas.fieldsalesapp.core.time.BusinessDate
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.core.ui.components.BigButton
import com.bnbiswas.fieldsalesapp.core.ui.components.GlobalSyncStatus
import com.bnbiswas.fieldsalesapp.core.ui.components.SyncBadge
import com.bnbiswas.fieldsalesapp.core.ui.components.SyncBadgeState
import com.bnbiswas.fieldsalesapp.core.ui.theme.WarningAmber
import com.bnbiswas.fieldsalesapp.core.ui.theme.WarningContainerAmber
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.feature.auth.AuthRepository
import com.bnbiswas.fieldsalesapp.feature.shops.ShopRepository
import com.bnbiswas.fieldsalesapp.sync.PullSyncer
import com.bnbiswas.fieldsalesapp.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val repName: String = "",
    val todayVisits: Int = 0,
    val todayOrders: Int = 0,
    val todayTotalPaisa: Long = 0L,
    val lastUpdatedLabel: String = "Never",
    val isDataStale: Boolean = false,
    val unseenAlertsCount: Int = 0,
    val syncBadge: SyncBadgeState = SyncBadgeState(),
    val isSyncing: Boolean = false,
    val syncError: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val authRepository: AuthRepository,
    private val shopRepository: ShopRepository,
    private val remote: RemoteDataSource,
    private val connectivityObserver: ConnectivityObserver,
    private val syncScheduler: SyncScheduler,
    private val clock: TrustedClock
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var repId: String = ""

    init {
        viewModelScope.launch {
            val session = authRepository.getCachedSession() ?: return@launch
            repId = session.uid
            val today = BusinessDate.toVisitDate(clock.nowMillis())

            combine(
                db.checkInDao().observeByDate(repId, today),
                db.orderDao().observeOrdersWithLinesByDate(repId, today),
                db.syncMetaDao().observeValue(PullSyncer.KEY_LAST_DATA_UPDATED),
                db.alertDao().observeUnseenAlerts(),
                combine(
                    connectivityObserver.isConnected,
                    db.syncQueueDao().observeUnsyncedCount(),
                    db.syncQueueDao().observeFailedCount()
                ) { online, unsynced, failed -> Triple(online, unsynced, failed) }
            ) { checkIns, orders, lastUpdatedRaw, alerts, syncTriple ->
                val (online, unsynced, failed) = syncTriple
                val lastUpdatedMs = lastUpdatedRaw?.toLongOrNull()
                val stale = lastUpdatedMs == null || (clock.nowMillis() - lastUpdatedMs) > Constants.MASTER_DATA_STALE_MS
                val badge = when {
                    !online -> SyncBadgeState(GlobalSyncStatus.OFFLINE, unsynced)
                    failed > 0 -> SyncBadgeState(GlobalSyncStatus.FAILED, failed)
                    unsynced > 0 -> {
                        syncScheduler.triggerImmediate(expedited = false)
                        SyncBadgeState(GlobalSyncStatus.PENDING, unsynced)
                    }
                    else -> SyncBadgeState(GlobalSyncStatus.ALL_SYNCED, 0)
                }
                HomeUiState(
                    repName = session.name,
                    todayVisits = checkIns.size,
                    todayOrders = orders.size,
                    todayTotalPaisa = orders.sumOf { it.order.totalPaisa },
                    lastUpdatedLabel = lastUpdatedMs?.let { BusinessDate.formatDateTime(it) } ?: "Never",
                    isDataStale = stale,
                    unseenAlertsCount = alerts.size,
                    syncBadge = badge,
                    isSyncing = _uiState.value.isSyncing,
                    syncError = _uiState.value.syncError
                )
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun pullNow() {
        if (repId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncError = null) }
            runCatching { shopRepository.pullMasterData(repId) }
                .onFailure { e ->
                    _uiState.update { it.copy(syncError = e.message ?: "Sync failed") }
                }
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    @SuppressLint("MissingPermission")
    fun reportOnlineLocationIfPermitted() {
        if (repId.isBlank() || !connectivityObserver.isCurrentlyConnected()) return
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED && coarse != PackageManager.PERMISSION_GRANTED) return

        runCatching {
            val client = LocationServices.getFusedLocationProviderClient(context)
            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                .addOnSuccessListener { loc ->
                    val targetLoc = loc
                    if (targetLoc != null) {
                        viewModelScope.launch {
                            runCatching {
                                remote.updateRepLocation(repId, targetLoc.latitude, targetLoc.longitude, clock.nowMillis())
                            }
                        }
                    } else {
                        client.lastLocation.addOnSuccessListener { last ->
                            if (last != null) {
                                viewModelScope.launch {
                                    runCatching {
                                        remote.updateRepLocation(repId, last.latitude, last.longitude, clock.nowMillis())
                                    }
                                }
                            }
                        }
                    }
                }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenShops: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSyncStatus: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            viewModel.reportOnlineLocationIfPermitted()
        }
    }

    LaunchedEffect(Unit) {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted) {
            locationPermLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else {
            viewModel.reportOnlineLocationIfPermitted()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Field Sales") },
                actions = {
                    SyncBadge(state = state.syncBadge, onClick = onOpenSyncStatus)
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (state.repName.isNotBlank()) "Hello, ${state.repName}" else "Welcome",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Data last updated: ${state.lastUpdatedLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (state.isDataStale) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = WarningContainerAmber),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = WarningAmber)
                        Text(
                            text = "Catalog is older than 24h or not pulled yet. Tap Sync to update.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarningAmber
                        )
                    }
                }
            }

            if (state.unseenAlertsCount > 0) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenSyncStatus
                ) {
                    Text(
                        text = "${state.unseenAlertsCount} new sync alert(s). Tap to view.",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (state.syncError != null) {
                Text(
                    text = state.syncError.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SummaryMetric("Today's Visits", state.todayVisits.toString())
                    SummaryMetric("Orders", state.todayOrders.toString())
                    SummaryMetric("Total", BusinessDate.formatBdtFromPaisa(state.todayTotalPaisa))
                }
            }

            BigButton(
                text = "View Assigned Shops",
                onClick = onOpenShops
            )

            OutlinedButton(
                onClick = onOpenHistory,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                Icon(Icons.Default.History, contentDescription = null)
                Spacer(Modifier.padding(4.dp))
                Text("Today's Visits & Orders")
            }

            OutlinedButton(
                onClick = onOpenSyncStatus,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                Icon(Icons.Default.Sync, contentDescription = null)
                Spacer(Modifier.padding(4.dp))
                Text("Sync Queue & Status")
            }

            OutlinedButton(
                onClick = viewModel::pullNow,
                enabled = !state.isSyncing,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.padding(4.dp))
                Text(if (state.isSyncing) "Updating Master Data..." else "Pull Shops & Products")
            }
        }
    }
}

@Composable
private fun SummaryMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
