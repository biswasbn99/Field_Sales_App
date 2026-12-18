package com.bnbiswas.fieldsalesapp.feature.shops

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.bnbiswas.fieldsalesapp.core.location.DistanceCalculator
import com.bnbiswas.fieldsalesapp.core.time.BusinessDate
import com.bnbiswas.fieldsalesapp.core.ui.components.EmptyState
import com.bnbiswas.fieldsalesapp.feature.auth.AuthRepository
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ShopFilterChip(val label: String) {
    ALL("All"),
    NOT_VISITED("Not Visited"),
    VISITED("Visited"),
    ORDER_TAKEN("Order Taken")
}

data class ShopsUiState(
    val query: String = "",
    val filter: ShopFilterChip = ShopFilterChip.ALL,
    val items: List<ShopListItem> = emptyList(),
    val isRefreshing: Boolean = false,
    val error: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ShopsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val authRepository: AuthRepository,
    private val shopRepository: ShopRepository
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val filterFlow = MutableStateFlow(ShopFilterChip.ALL)
    private val locationFlow = MutableStateFlow<Pair<Double, Double>?>(null)
    private val repIdFlow = MutableStateFlow<String?>(null)

    private val _uiState = MutableStateFlow(ShopsUiState())
    val uiState: StateFlow<ShopsUiState> = _uiState.asStateFlow()

    init {
        fetchLastKnownLocation()
        viewModelScope.launch {
            repIdFlow.value = authRepository.getCachedSession()?.uid
        }
        viewModelScope.launch {
            repIdFlow.flatMapLatest { repId ->
                if (repId == null) flowOf(emptyList())
                else shopRepository.observeShopsWithStatus(repId, locationFlow)
            }.combine(queryFlow) { items, q ->
                if (q.isBlank()) items
                else items.filter { it.shop.name.contains(q, ignoreCase = true) || it.shop.address.contains(q, ignoreCase = true) }
            }.combine(filterFlow) { items, filter ->
                when (filter) {
                    ShopFilterChip.ALL -> items
                    ShopFilterChip.NOT_VISITED -> items.filter { !it.isVisited }
                    ShopFilterChip.VISITED -> items.filter { it.isVisited }
                    ShopFilterChip.ORDER_TAKEN -> items.filter { it.status == ShopVisitStatus.ORDER_TAKEN }
                }
            }.collect { filtered ->
                _uiState.update {
                    it.copy(
                        query = queryFlow.value,
                        filter = filterFlow.value,
                        items = filtered
                    )
                }
            }
        }
    }

    fun onQueryChanged(q: String) {
        queryFlow.value = q
        _uiState.update { it.copy(query = q) }
    }

    fun onFilterSelected(chip: ShopFilterChip) {
        filterFlow.value = chip
        _uiState.update { it.copy(filter = chip) }
    }

    fun refresh() {
        val repId = repIdFlow.value ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, error = null) }
            runCatching { shopRepository.pullMasterData(repId) }
                .onFailure { e -> _uiState.update { it.copy(error = e.message ?: "Sync failed") } }
            _uiState.update { it.copy(isRefreshing = false) }
        }
    }

    @SuppressLint("MissingPermission")
    fun fetchLastKnownLocation() {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED && coarse != PackageManager.PERMISSION_GRANTED) return

        runCatching {
            val client = LocationServices.getFusedLocationProviderClient(context)
            client.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    locationFlow.value = loc.latitude to loc.longitude
                } else {
                    client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                        .addOnSuccessListener { fresh ->
                            if (fresh != null) {
                                locationFlow.value = fresh.latitude to fresh.longitude
                            }
                        }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopListScreen(
    onBack: () -> Unit,
    onShopClick: (String) -> Unit,
    viewModel: ShopsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            viewModel.fetchLastKnownLocation()
        }
    }

    LaunchedEffect(Unit) {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED) {
            permLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else {
            viewModel.fetchLastKnownLocation()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Assigned Shops") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = !state.isRefreshing) {
                        Icon(Icons.Default.Refresh, contentDescription = "Pull to sync")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChanged,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Search shops...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ShopFilterChip.entries) { chip ->
                    FilterChip(
                        selected = state.filter == chip,
                        onClick = { viewModel.onFilterSelected(chip) },
                        label = { Text(chip.label) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            if (state.error != null) {
                Text(
                    text = state.error.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            if (state.items.isEmpty()) {
                EmptyState(
                    message = "No shops assigned. Pull to sync.",
                    actionLabel = if (state.isRefreshing) "Syncing..." else "Sync Now",
                    onAction = viewModel::refresh
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.items, key = { it.shop.id }) { item ->
                        ShopRowCard(item = item, onClick = { onShopClick(item.shop.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopRowCard(
    item: ShopListItem,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.shop.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (item.shop.address.isNotBlank()) {
                    Text(
                        text = item.shop.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                item.distanceMeters?.let { d ->
                    Text(
                        text = "${DistanceCalculator.formatDistance(d)} away",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                item.lastVisitedAt?.let { visitedMs ->
                    Text(
                        text = "Visited: ${BusinessDate.formatDateTime(visitedMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            AssistChip(
                onClick = onClick,
                label = {
                    Text(
                        when (item.status) {
                            ShopVisitStatus.NOT_VISITED -> "Not visited"
                            ShopVisitStatus.VISITED -> "Visited"
                            ShopVisitStatus.ORDER_TAKEN -> "Order taken"
                        }
                    )
                },
                leadingIcon = {
                    when (item.status) {
                        ShopVisitStatus.ORDER_TAKEN -> Icon(Icons.Default.ShoppingBag, contentDescription = null)
                        ShopVisitStatus.VISITED -> Icon(Icons.Default.CheckCircle, contentDescription = null)
                        ShopVisitStatus.NOT_VISITED -> Unit
                    }
                }
            )
        }
    }
}
