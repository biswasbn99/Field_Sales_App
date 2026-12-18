package com.bnbiswas.fieldsalesapp.feature.manager

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.bnbiswas.fieldsalesapp.core.location.DistanceCalculator
import com.bnbiswas.fieldsalesapp.core.time.BusinessDate
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.core.ui.components.EmptyState
import com.bnbiswas.fieldsalesapp.core.ui.components.ErrorState
import com.bnbiswas.fieldsalesapp.data.remote.dto.CheckInDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderDto
import com.bnbiswas.fieldsalesapp.domain.model.UserRole
import com.bnbiswas.fieldsalesapp.feature.auth.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class ManagerHomeUiState(
    val visitDate: String = "",
    val authorized: Boolean = true,
    val summaries: List<RepDailySummary> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ManagerHomeViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val managerRepository: ManagerRepository,
    clock: TrustedClock
) : ViewModel() {

    private val dateFlow = MutableStateFlow(BusinessDate.toVisitDate(clock.nowMillis()))
    private val _uiState = MutableStateFlow(ManagerHomeUiState(visitDate = dateFlow.value))
    val uiState: StateFlow<ManagerHomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val role = authRepository.getCachedSession()?.role
            if (role != UserRole.MANAGER) {
                _uiState.update { it.copy(authorized = false) }
                return@launch
            }
            dateFlow.flatMapLatest { date ->
                managerRepository.observeRepSummaries(date)
                    .catch { emit(emptyList()) }
            }.collect { list ->
                _uiState.update { it.copy(visitDate = dateFlow.value, summaries = list) }
            }
        }
    }

    fun shiftDate(days: Long) {
        val current = LocalDate.parse(dateFlow.value)
        dateFlow.value = current.plusDays(days).toString()
        _uiState.update { it.copy(visitDate = dateFlow.value) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManagerHomeScreen(
    onOpenSettings: () -> Unit,
    onOpenRep: (String, String, String) -> Unit,
    onUnauthorized: () -> Unit,
    viewModel: ManagerHomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Manager Dashboard") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        if (!state.authorized) {
            ErrorState(
                message = "Access restricted to manager accounts.",
                onRetry = onUnauthorized,
                modifier = Modifier.padding(padding)
            )
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.shiftDate(-1) }) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous day")
                }
                Text(
                    text = "Date: ${state.visitDate} (Asia/Dhaka)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = { viewModel.shiftDate(1) }) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next day")
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Info, contentDescription = null)
                    Text(
                        text = "Visits appear after the rep's phone syncs.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (state.summaries.isEmpty()) {
                EmptyState("No rep activity synced for ${state.visitDate}.")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.summaries, key = { it.repId }) { rep ->
                        Card(
                            onClick = { onOpenRep(rep.repId, rep.repName, state.visitDate) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(rep.repName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Visits: ${rep.visitsCount} • Orders: ${rep.ordersCount} • Total: ${BusinessDate.formatBdtFromPaisa(rep.totalPaisa)}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "Flags: ${rep.flagCount} • Last sync: ${rep.lastSyncMs?.let { BusinessDate.formatTime(it) } ?: "—"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (rep.flagCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (rep.lastLat != null && rep.lastLng != null) {
                                    val locCtx = LocalContext.current
                                    OutlinedButton(
                                        onClick = {
                                            val uri = Uri.parse(
                                                "geo:${rep.lastLat},${rep.lastLng}?q=${rep.lastLat},${rep.lastLng}(${Uri.encode(rep.repName)})"
                                            )
                                            locCtx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                        }
                                    ) {
                                        Icon(Icons.Default.Map, contentDescription = null)
                                        Spacer(Modifier.padding(4.dp))
                                        Text(
                                            "Last Location (${rep.lastLocationAt?.let { BusinessDate.formatTime(it) } ?: "Online"})"
                                        )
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

@HiltViewModel
class RepDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    managerRepository: ManagerRepository
) : ViewModel() {
    val repId: String = checkNotNull(savedStateHandle["repId"])
    val repName: String = java.net.URLDecoder.decode(checkNotNull(savedStateHandle["repName"]), "UTF-8")
    val visitDate: String = checkNotNull(savedStateHandle["visitDate"])

    private val _checkIns = MutableStateFlow<List<CheckInDto>>(emptyList())
    val checkIns: StateFlow<List<CheckInDto>> = _checkIns.asStateFlow()

    private val _orders = MutableStateFlow<List<OrderDto>>(emptyList())
    val orders: StateFlow<List<OrderDto>> = _orders.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching {
                managerRepository.observeCheckInsForRep(visitDate, repId).collect { _checkIns.value = it }
            }
        }
        viewModelScope.launch {
            runCatching {
                managerRepository.observeOrdersForRep(visitDate, repId).collect { _orders.value = it }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepDetailScreen(
    onBack: () -> Unit,
    onOpenVisit: (String) -> Unit,
    onOpenOrder: (String) -> Unit,
    viewModel: RepDetailViewModel = hiltViewModel()
) {
    val checkIns by viewModel.checkIns.collectAsStateWithLifecycle()
    val orders by viewModel.orders.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${viewModel.repName} (${viewModel.visitDate})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Visits (${checkIns.size})") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Orders (${orders.size})") })
            }
            if (tab == 0) {
                if (checkIns.isEmpty()) EmptyState("No visits synced.")
                else LazyColumn(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(checkIns, key = { it.id }) { ci ->
                        Card(onClick = { onOpenVisit(ci.id) }, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(ci.shopName, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${BusinessDate.formatTime(ci.clientTime)} • ${DistanceCalculator.formatDistance(ci.distanceFromShopM)} • ${ci.outcome}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (ci.flags.isNotEmpty()) {
                                    Text(
                                        "Flags: ${ci.flags.joinToString(", ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                if (orders.isEmpty()) EmptyState("No orders synced.")
                else LazyColumn(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(orders, key = { it.id }) { o ->
                        Card(onClick = { onOpenOrder(o.id) }, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(o.shopName, fontWeight = FontWeight.SemiBold)
                                    AssistChip(onClick = {}, label = { Text(o.status) })
                                }
                                Text(
                                    "Total: ${BusinessDate.formatBdtFromPaisa(o.totalPaisa)} • ${o.lines.size} items",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (o.flags.isNotEmpty()) {
                                    Text(
                                        "Flags: ${o.flags.joinToString(", ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@HiltViewModel
class VisitDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val managerRepository: ManagerRepository
) : ViewModel() {
    private val checkInId: String = checkNotNull(savedStateHandle["checkInId"])
    var checkIn by mutableStateOf<CheckInDto?>(null)
        private set
    var photoBytes by mutableStateOf<ByteArray?>(null)
        private set

    init {
        viewModelScope.launch {
            val loaded = runCatching { managerRepository.getCheckInById(checkInId) }.getOrNull()
            checkIn = loaded
            if (loaded != null && loaded.photoUrl?.startsWith("firestore://") == true) {
                photoBytes = runCatching { managerRepository.loadPhotoBytes(loaded.photoPath) }.getOrNull()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisitDetailScreen(
    onBack: () -> Unit,
    viewModel: VisitDetailViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val ci = viewModel.checkIn

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(ci?.shopName ?: "Visit Detail") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (ci == null) {
            EmptyState("Loading visit...", modifier = Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (viewModel.photoBytes != null) {
                val bmp = remember(viewModel.photoBytes) {
                    BitmapFactory.decodeByteArray(viewModel.photoBytes, 0, viewModel.photoBytes!!.size)
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Visit proof photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(260.dp)
                    )
                }
            } else if (!ci.photoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ci.photoUrl,
                    contentDescription = "Visit proof photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(260.dp)
                )
            }

            Text("Time: ${BusinessDate.formatDateTime(ci.clientTime)}")
            Text("Distance from shop: ${DistanceCalculator.formatDistance(ci.distanceFromShopM)}")
            Text("Coordinates: ${ci.lat}, ${ci.lng} (±${ci.accuracyM.toInt()}m, ${ci.locationSource})")
            Text("Outcome: ${ci.outcome}")
            ci.outOfRangeReason?.let { Text("Out-of-range reason: $it") }
            ci.noOrderReason?.let { Text("No-order reason: $it") }
            ci.note?.let { Text("Note: $it") }
            if (ci.flags.isNotEmpty()) {
                Text("Flags: ${ci.flags.joinToString(", ")}", color = MaterialTheme.colorScheme.error)
            }

            OutlinedButton(
                onClick = {
                    val uri = Uri.parse("geo:${ci.lat},${ci.lng}?q=${ci.lat},${ci.lng}(${Uri.encode(ci.shopName)})")
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Map, contentDescription = null)
                Spacer(Modifier.padding(4.dp))
                Text("Open in Maps")
            }
        }
    }
}

@HiltViewModel
class OrderDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val managerRepository: ManagerRepository
) : ViewModel() {
    private val orderId: String = checkNotNull(savedStateHandle["orderId"])
    var order by mutableStateOf<OrderDto?>(null)
        private set
    var isActing by mutableStateOf(false)
        private set

    init {
        refresh()
    }

    private fun refresh() {
        viewModelScope.launch {
            order = runCatching { managerRepository.getOrderById(orderId) }.getOrNull()
        }
    }

    fun cancelOrder(reason: String) {
        viewModelScope.launch {
            isActing = true
            runCatching { managerRepository.cancelOrder(orderId, reason) }
            refresh()
            isActing = false
        }
    }

    fun markReviewed() {
        viewModelScope.launch {
            isActing = true
            runCatching { managerRepository.markOrderReviewed(orderId) }
            refresh()
            isActing = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderDetailScreen(
    onBack: () -> Unit,
    viewModel: OrderDetailViewModel = hiltViewModel()
) {
    val o = viewModel.order
    var showCancelDialog by remember { mutableStateOf(false) }
    var cancelReason by remember { mutableStateOf("") }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Cancel Order") },
            text = {
                OutlinedTextField(
                    value = cancelReason,
                    onValueChange = { cancelReason = it },
                    label = { Text("Cancellation reason") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.cancelOrder(cancelReason.ifBlank { "Cancelled by manager" })
                        showCancelDialog = false
                    }
                ) { Text("Confirm Cancel") }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) { Text("Back") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(o?.shopName ?: "Order Detail") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (o == null) {
            EmptyState("Loading order...", modifier = Modifier.padding(padding))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Status: ${o.status} (v${o.serverVer})", fontWeight = FontWeight.Bold)
            Text("Total: ${BusinessDate.formatBdtFromPaisa(o.totalPaisa)}", style = MaterialTheme.typography.titleLarge)
            if (o.lat != 0.0 || o.lng != 0.0) {
                val orderCtx = LocalContext.current
                Text("Order GPS: ${o.lat}, ${o.lng}", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    onClick = {
                        val uri = Uri.parse("geo:${o.lat},${o.lng}?q=${o.lat},${o.lng}(${Uri.encode(o.shopName)})")
                        orderCtx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Map, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text("Open Order Location in Maps")
                }
            }
            if (o.flags.isNotEmpty()) {
                Text("Flags: ${o.flags.joinToString(", ")}", color = MaterialTheme.colorScheme.error)
            }
            if (o.reviewed) {
                AssistChip(onClick = {}, label = { Text("Reviewed") })
            }
            o.cancelledReason?.let { Text("Cancel reason: $it", color = MaterialTheme.colorScheme.error) }

            Text("Order Lines", fontWeight = FontWeight.SemiBold)
            o.lines.forEach { line ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("${line.name} × ${line.qty}", fontWeight = FontWeight.SemiBold)
                        Text("Quoted: ${BusinessDate.formatBdtFromPaisa(line.unitPricePaisa)}")
                        line.currentPricePaisaAtSync?.let { cur ->
                            Text(
                                "Current server price at sync: ${BusinessDate.formatBdtFromPaisa(cur)}",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (o.flags.isNotEmpty() && !o.reviewed) {
                OutlinedButton(
                    onClick = viewModel::markReviewed,
                    enabled = !viewModel.isActing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Mark Reviewed")
                }
            }
            if (o.status == "PLACED") {
                Button(
                    onClick = { showCancelDialog = true },
                    enabled = !viewModel.isActing,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cancel Order")
                }
            }
        }
    }
}
