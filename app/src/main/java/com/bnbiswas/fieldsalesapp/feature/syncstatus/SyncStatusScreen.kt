package com.bnbiswas.fieldsalesapp.feature.syncstatus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bnbiswas.fieldsalesapp.core.network.ConnectivityObserver
import com.bnbiswas.fieldsalesapp.core.time.BusinessDate
import com.bnbiswas.fieldsalesapp.core.ui.components.BigButton
import com.bnbiswas.fieldsalesapp.core.ui.components.EmptyState
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.data.local.entity.AlertEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.SyncQueueEntity
import com.bnbiswas.fieldsalesapp.domain.model.QueueState
import com.bnbiswas.fieldsalesapp.sync.CoreSyncDispatcher
import com.bnbiswas.fieldsalesapp.sync.PullSyncer
import com.bnbiswas.fieldsalesapp.sync.SyncRunState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SyncStatusUiState(
    val isOnline: Boolean = true,
    val runState: SyncRunState = SyncRunState.Idle,
    val lastSyncLabel: String = "Never",
    val queueItems: List<SyncQueueEntity> = emptyList(),
    val alerts: List<AlertEntity> = emptyList()
)

@HiltViewModel
class SyncStatusViewModel @Inject constructor(
    private val db: AppDatabase,
    private val dispatcher: CoreSyncDispatcher,
    connectivityObserver: ConnectivityObserver
) : ViewModel() {

    private val _uiState = MutableStateFlow(SyncStatusUiState())
    val uiState: StateFlow<SyncStatusUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                connectivityObserver.isConnected,
                dispatcher.runState,
                db.syncMetaDao().observeValue(PullSyncer.KEY_LAST_SUCCESSFUL_SYNC),
                db.syncQueueDao().observeActiveQueue(),
                db.alertDao().observeAlerts()
            ) { online, runState, lastSyncRaw, queue, alerts ->
                val lastLabel = lastSyncRaw?.toLongOrNull()?.let { BusinessDate.formatDateTime(it) } ?: "Never"
                SyncStatusUiState(
                    isOnline = online,
                    runState = runState,
                    lastSyncLabel = lastLabel,
                    queueItems = queue,
                    alerts = alerts
                )
            }.collect { _uiState.value = it }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            dispatcher.run()
        }
    }

    fun retryItem(seq: Long) {
        viewModelScope.launch {
            db.syncQueueDao().retryFailedItem(seq)
            dispatcher.run()
        }
    }

    fun markAlertsSeen() {
        viewModelScope.launch {
            db.alertDao().markAllSeen()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncStatusScreen(
    onBack: () -> Unit,
    viewModel: SyncStatusViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sync Status") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::syncNow) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sync now")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (state.isOnline) "Network: Online" else "Network: Offline (Airplane Mode)",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("Last successful sync: ${state.lastSyncLabel}", style = MaterialTheme.typography.bodySmall)
                    if (state.runState is SyncRunState.LoginRequired) {
                        Text(
                            "Session expired — please re-login. Pending data is safe.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else if (state.runState is SyncRunState.Error) {
                        Text(
                            (state.runState as SyncRunState.Error).message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            BigButton(
                text = if (state.runState is SyncRunState.Running) "Syncing..." else "Sync Now",
                loading = state.runState is SyncRunState.Running,
                enabled = state.isOnline,
                onClick = viewModel::syncNow
            )

            if (state.alerts.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Alerts (${state.alerts.size})", fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = viewModel::markAlertsSeen) {
                        Icon(Icons.Default.DoneAll, contentDescription = null)
                        Spacer(Modifier.padding(2.dp))
                        Text("Mark all read")
                    }
                }
                state.alerts.take(5).forEach { alert ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (alert.seen) MaterialTheme.colorScheme.surfaceVariant
                            else MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = alert.message,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            Text("Outbox Queue (${state.queueItems.size})", fontWeight = FontWeight.SemiBold)
            if (state.queueItems.isEmpty()) {
                EmptyState("All items are synced!", modifier = Modifier.weight(1f))
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.queueItems, key = { it.seq }) { item ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${item.type.name} (#${item.seq})", fontWeight = FontWeight.SemiBold)
                                    AssistChip(onClick = {}, label = { Text(item.state.name) })
                                }
                                if (!item.err.isNullOrBlank()) {
                                    Text(
                                        text = item.err.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                if (item.state == QueueState.FAILED) {
                                    OutlinedButton(onClick = { viewModel.retryItem(item.seq) }) {
                                        Text("Retry")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
