package com.bnbiswas.fieldsalesapp.feature.history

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.bnbiswas.fieldsalesapp.core.location.DistanceCalculator
import com.bnbiswas.fieldsalesapp.core.time.BusinessDate
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.core.ui.components.EmptyState
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.data.local.dao.OrderWithLines
import com.bnbiswas.fieldsalesapp.data.local.entity.CheckInEntity
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.feature.auth.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class HistoryUiState(
    val checkIns: List<CheckInEntity> = emptyList(),
    val orders: List<OrderWithLines> = emptyList()
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val db: AppDatabase,
    private val authRepository: AuthRepository,
    private val clock: TrustedClock
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val repId = authRepository.getCachedSession()?.uid ?: return@launch
            val today = BusinessDate.toVisitDate(clock.nowMillis())
            combine(
                db.checkInDao().observeByDate(repId, today),
                db.orderDao().observeOrdersWithLinesByDate(repId, today)
            ) { checkIns, orders ->
                HistoryUiState(checkIns = checkIns, orders = orders)
            }.collect { _uiState.value = it }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onEditOrder: (String) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedVisit by remember { mutableStateOf<CheckInEntity?>(null) }
    var selectedOrder by remember { mutableStateOf<OrderWithLines?>(null) }

    selectedVisit?.let { ci ->
        VisitDetailsDialog(ci = ci, onDismiss = { selectedVisit = null })
    }

    selectedOrder?.let { ow ->
        OrderDetailsDialog(
            ow = ow,
            onDismiss = { selectedOrder = null },
            onEdit = {
                selectedOrder = null
                onEditOrder(ow.order.id)
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Today's History") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Visits (${state.checkIns.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Orders (${state.orders.size})") }
                )
            }

            if (selectedTab == 0) {
                if (state.checkIns.isEmpty()) {
                    EmptyState("No check-ins recorded today.")
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.checkIns, key = { it.id }) { ci ->
                            CheckInHistoryCard(ci = ci, onClick = { selectedVisit = ci })
                        }
                    }
                }
            } else {
                if (state.orders.isEmpty()) {
                    EmptyState("No orders placed today.")
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.orders, key = { it.order.id }) { ow ->
                            OrderHistoryCard(
                                ow = ow,
                                onClick = { selectedOrder = ow },
                                onEdit = { onEditOrder(ow.order.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckInHistoryCard(ci: CheckInEntity, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(ci.shopName, fontWeight = FontWeight.SemiBold)
                AssistChip(onClick = onClick, label = { Text(ci.syncStatus.name) })
            }
            Text(
                text = "${BusinessDate.formatTime(ci.clientTime)} • ${DistanceCalculator.formatDistance(ci.distanceFromShopM)} • ${ci.outcome.name}",
                style = MaterialTheme.typography.bodySmall
            )
            if (ci.flags.isNotEmpty()) {
                Text(
                    text = "Flags: ${ci.flags.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Text(
                text = "Tap to view full visit details",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun OrderHistoryCard(ow: OrderWithLines, onClick: () -> Unit, onEdit: () -> Unit) {
    val order = ow.order
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(order.customerName, fontWeight = FontWeight.SemiBold)
                AssistChip(onClick = onClick, label = { Text(order.syncStatus.name) })
            }
            Text(
                text = "${ow.lines.size} item(s) • Total: ${BusinessDate.formatBdtFromPaisa(order.totalPaisa)} • ${order.status.name}",
                style = MaterialTheme.typography.bodyMedium
            )
            if (order.flags.isNotEmpty()) {
                Text(
                    text = "Flags: ${order.flags.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tap to view order details",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (order.status == OrderStatus.PLACED) {
                    OutlinedButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Spacer(Modifier.padding(4.dp))
                        Text("Edit Order")
                    }
                }
            }
        }
    }
}

@Composable
private fun VisitDetailsDialog(ci: CheckInEntity, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(ci.shopName, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val photoModel = when {
                    ci.photoLocalPath.startsWith("http") -> ci.photoLocalPath
                    ci.photoLocalPath.isNotBlank() && File(ci.photoLocalPath).exists() -> File(ci.photoLocalPath)
                    else -> null
                }
                if (photoModel != null) {
                    AsyncImage(
                        model = photoModel,
                        contentDescription = "Check-in photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    )
                }
                Text("Time: ${BusinessDate.formatDateTime(ci.clientTime)}")
                Text("Outcome: ${ci.outcome.name}")
                Text("Distance: ${DistanceCalculator.formatDistance(ci.distanceFromShopM)}")
                Text("GPS: ${ci.lat}, ${ci.lng} (±${ci.accuracyM.toInt()}m, ${ci.locationSource.name})")
                Text("Sync Status: ${ci.syncStatus.name}")
                ci.outOfRangeReason?.let { Text("Out-of-range reason: $it") }
                ci.noOrderReason?.let { Text("No-order reason: $it") }
                ci.note?.let { Text("Note: $it") }
                if (ci.flags.isNotEmpty()) {
                    Text("Flags: ${ci.flags.joinToString(", ")}", color = MaterialTheme.colorScheme.secondary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun OrderDetailsDialog(
    ow: OrderWithLines,
    onDismiss: () -> Unit,
    onEdit: () -> Unit
) {
    val order = ow.order
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Order — ${order.customerName}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Time: ${BusinessDate.formatDateTime(order.clientTime)}")
                Text("Status: ${order.status.name} • Sync: ${order.syncStatus.name}")
                if (order.lat != 0.0 || order.lng != 0.0) {
                    Text("GPS: ${order.lat}, ${order.lng}", style = MaterialTheme.typography.bodySmall)
                }
                order.note?.let { Text("Note: $it") }
                order.cancelledReason?.let {
                    Text("Cancelled reason: $it", color = MaterialTheme.colorScheme.error)
                }
                if (order.flags.isNotEmpty()) {
                    Text("Flags: ${order.flags.joinToString(", ")}", color = MaterialTheme.colorScheme.error)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("Items (${ow.lines.size}):", fontWeight = FontWeight.SemiBold)
                ow.lines.forEach { line ->
                    val lineTotal = line.unitPricePaisa * line.qty.toLong()
                    Text(
                        "• ${line.productName} × ${line.qty} @ ${BusinessDate.formatBdtFromPaisa(line.unitPricePaisa)} = ${BusinessDate.formatBdtFromPaisa(lineTotal)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    line.currentPricePaisaAtSync?.let { cur ->
                        Text(
                            "  (Server price at sync: ${BusinessDate.formatBdtFromPaisa(cur)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    "Total: ${BusinessDate.formatBdtFromPaisa(order.totalPaisa)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            if (order.status == OrderStatus.PLACED) {
                TextButton(onClick = onEdit) { Text("Edit Order") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
