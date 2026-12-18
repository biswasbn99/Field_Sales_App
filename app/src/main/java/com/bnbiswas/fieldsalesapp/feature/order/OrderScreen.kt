package com.bnbiswas.fieldsalesapp.feature.order

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bnbiswas.fieldsalesapp.core.common.AppResult
import com.bnbiswas.fieldsalesapp.core.common.Constants
import com.bnbiswas.fieldsalesapp.core.common.DispatcherProvider
import com.bnbiswas.fieldsalesapp.core.time.BusinessDate
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.core.ui.components.BigButton
import com.bnbiswas.fieldsalesapp.core.ui.components.EmptyState
import com.bnbiswas.fieldsalesapp.core.ui.theme.WarningAmber
import com.bnbiswas.fieldsalesapp.core.ui.theme.WarningContainerAmber
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.data.local.entity.ProductEntity
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.domain.usecase.EditOrderRequest
import com.bnbiswas.fieldsalesapp.domain.usecase.EditOrderUseCase
import com.bnbiswas.fieldsalesapp.domain.usecase.OrderLineInput
import com.bnbiswas.fieldsalesapp.domain.usecase.PlaceOrderRequest
import com.bnbiswas.fieldsalesapp.domain.usecase.PlaceOrderUseCase
import com.bnbiswas.fieldsalesapp.feature.auth.AuthRepository
import com.bnbiswas.fieldsalesapp.sync.PullSyncer
import com.bnbiswas.fieldsalesapp.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class OrderUiState(
    val isEditMode: Boolean = false,
    val shopName: String = "",
    val searchQuery: String = "",
    val products: List<ProductEntity> = emptyList(),
    val quantities: Map<String, Int> = emptyMap(),
    val note: String = "",
    val totalPaisa: Long = 0L,
    val isCatalogStale: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class OrderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val db: AppDatabase,
    private val authRepository: AuthRepository,
    private val placeOrderUseCase: PlaceOrderUseCase,
    private val editOrderUseCase: EditOrderUseCase,
    private val syncScheduler: SyncScheduler,
    private val clock: TrustedClock,
    private val dispatchers: DispatcherProvider
) : ViewModel() {

    private val editOrderId: String? = savedStateHandle["orderId"]
    private val shopIdArg: String? = savedStateHandle["shopId"]
    private val checkInIdArg: String? = savedStateHandle["checkInId"]

    private val searchFlow = MutableStateFlow("")
    private val quantitiesFlow = MutableStateFlow<Map<String, Int>>(emptyMap())

    private val _uiState = MutableStateFlow(OrderUiState(isEditMode = editOrderId != null))
    val uiState: StateFlow<OrderUiState> = _uiState.asStateFlow()

    private var repId: String = ""
    private var targetShop: ShopEntity? = null
    private var allProducts: List<ProductEntity> = emptyList()

    init {
        viewModelScope.launch {
            repId = authRepository.getCachedSession()?.uid.orEmpty()

            if (editOrderId != null) {
                val existing = db.orderDao().getOrderWithLines(editOrderId)
                if (existing != null) {
                    targetShop = db.shopDao().getById(existing.order.shopId)
                    quantitiesFlow.value = existing.lines.associate { it.productId to it.qty }
                    _uiState.update {
                        it.copy(
                            shopName = existing.order.customerName,
                            note = existing.order.note.orEmpty()
                        )
                    }
                }
            } else if (shopIdArg != null) {
                targetShop = db.shopDao().getById(shopIdArg)
                _uiState.update { it.copy(shopName = targetShop?.name.orEmpty()) }
            }

            combine(
                db.productDao().observeActiveProducts(),
                searchFlow,
                quantitiesFlow,
                db.syncMetaDao().observeValue(PullSyncer.KEY_LAST_DATA_UPDATED)
            ) { products, query, qtyMap, lastUpdatedRaw ->
                allProducts = products
                val filtered = if (query.isBlank()) products else {
                    products.filter {
                        it.name.contains(query, ignoreCase = true) ||
                            it.sku.contains(query, ignoreCase = true)
                    }
                }
                val productById = products.associateBy { it.id }
                val total = qtyMap.entries.sumOf { (pid, qty) ->
                    (productById[pid]?.pricePaisa ?: 0L) * qty.toLong()
                }
                val lastMs = lastUpdatedRaw?.toLongOrNull()
                val stale = lastMs == null || (clock.nowMillis() - lastMs) > Constants.MASTER_DATA_STALE_MS

                _uiState.value.copy(
                    searchQuery = query,
                    products = filtered,
                    quantities = qtyMap,
                    totalPaisa = total,
                    isCatalogStale = stale
                )
            }.collect { updated ->
                _uiState.value = updated
            }
        }
    }

    fun onSearchChanged(q: String) {
        searchFlow.value = q
    }

    fun onNoteChanged(note: String) {
        _uiState.update { it.copy(note = note) }
    }

    fun increment(productId: String) {
        val current = quantitiesFlow.value[productId] ?: 0
        if (current < Constants.MAX_ORDER_QTY) {
            quantitiesFlow.value = quantitiesFlow.value + (productId to (current + 1))
        }
    }

    fun decrement(productId: String) {
        val current = quantitiesFlow.value[productId] ?: 0
        quantitiesFlow.value = if (current <= 1) {
            quantitiesFlow.value - productId
        } else {
            quantitiesFlow.value + (productId to (current - 1))
        }
    }

    fun removeLine(productId: String) {
        quantitiesFlow.value = quantitiesFlow.value - productId
    }

    fun submitOrder(onSaved: () -> Unit) {
        val qtyMap = quantitiesFlow.value
        val productById = allProducts.associateBy { it.id }
        val items = qtyMap.entries.mapNotNull { (pid, qty) ->
            val p = productById[pid] ?: return@mapNotNull null
            OrderLineInput(product = p, qty = qty)
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            val result = withContext(dispatchers.io) {
                if (editOrderId != null) {
                    editOrderUseCase(
                        EditOrderRequest(
                            orderId = editOrderId,
                            items = items,
                            note = _uiState.value.note
                        )
                    )
                } else {
                    val shop = targetShop
                    val checkInId = checkInIdArg
                    if (shop == null || checkInId == null) {
                        return@withContext null
                    }
                    placeOrderUseCase(
                        PlaceOrderRequest(
                            repId = repId,
                            shop = shop,
                            checkInId = checkInId,
                            items = items,
                            note = _uiState.value.note
                        )
                    )
                }
            }

            when (result) {
                null -> _uiState.update { it.copy(isSaving = false, error = "Missing shop or check-in context.") }
                is AppResult.Success -> {
                    syncScheduler.triggerImmediate(expedited = true)
                    _uiState.update { it.copy(isSaving = false) }
                    onSaved()
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isSaving = false, error = result.error.message) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderScreen(
    onBack: () -> Unit,
    onOrderSaved: () -> Unit,
    viewModel: OrderViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (state.isEditMode) "Edit Order (${state.shopName})"
                        else "Take Order (${state.shopName})"
                    )
                },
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
                .imePadding()
                .padding(horizontal = 16.dp)
        ) {
            if (state.isCatalogStale) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = WarningContainerAmber),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = WarningAmber)
                        Text(
                            text = "Catalog is > 24h old. Prices will be verified on sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarningAmber
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchChanged,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Search products by name or SKU...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))

            if (state.products.isEmpty()) {
                EmptyState(
                    message = "No active products found. Pull to sync master data.",
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.products, key = { it.id }) { product ->
                        val qty = state.quantities[product.id] ?: 0
                        ProductPickerRow(
                            product = product,
                            qty = qty,
                            onIncrement = { viewModel.increment(product.id) },
                            onDecrement = { viewModel.decrement(product.id) },
                            onRemove = { viewModel.removeLine(product.id) }
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            OutlinedTextField(
                value = state.note,
                onValueChange = viewModel::onNoteChanged,
                label = { Text("Order Note (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (state.error != null) {
                Text(
                    text = state.error.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Total (${state.quantities.size} items)", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = BusinessDate.formatBdtFromPaisa(state.totalPaisa),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(8.dp))

            BigButton(
                text = if (state.isEditMode) "Save Order Changes" else "Place Order",
                loading = state.isSaving,
                enabled = state.quantities.isNotEmpty(),
                onClick = { viewModel.submitOrder(onOrderSaved) },
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }
    }
}

@Composable
private fun ProductPickerRow(
    product: ProductEntity,
    qty: Int,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onRemove: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(product.name, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${BusinessDate.formatBdtFromPaisa(product.pricePaisa)} / ${product.unit}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (qty == 0) {
                OutlinedButton(onClick = onIncrement) {
                    Text("Add")
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDecrement) {
                        Icon(Icons.Default.Remove, contentDescription = "Decrease")
                    }
                    Text(
                        text = qty.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onIncrement) {
                        Icon(Icons.Default.Add, contentDescription = "Increase")
                    }
                    IconButton(onClick = onRemove) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove")
                    }
                }
            }
        }
    }
}
