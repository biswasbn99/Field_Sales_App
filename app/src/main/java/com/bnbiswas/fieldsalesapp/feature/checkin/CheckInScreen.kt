package com.bnbiswas.fieldsalesapp.feature.checkin

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.bnbiswas.fieldsalesapp.core.common.AppResult
import com.bnbiswas.fieldsalesapp.core.common.Constants
import com.bnbiswas.fieldsalesapp.core.common.DispatcherProvider
import com.bnbiswas.fieldsalesapp.core.image.ImageCompressor
import com.bnbiswas.fieldsalesapp.core.location.DistanceCalculator
import com.bnbiswas.fieldsalesapp.core.location.LocationProvider
import com.bnbiswas.fieldsalesapp.core.location.LocationSnapshot
import com.bnbiswas.fieldsalesapp.core.time.TrustedClock
import com.bnbiswas.fieldsalesapp.core.ui.components.BigButton
import com.bnbiswas.fieldsalesapp.core.ui.components.ErrorState
import com.bnbiswas.fieldsalesapp.core.ui.components.PermissionDeniedState
import com.bnbiswas.fieldsalesapp.data.local.entity.ShopEntity
import com.bnbiswas.fieldsalesapp.domain.model.CheckInOutcome
import com.bnbiswas.fieldsalesapp.domain.usecase.PerformCheckInRequest
import com.bnbiswas.fieldsalesapp.domain.usecase.PerformCheckInUseCase
import com.bnbiswas.fieldsalesapp.feature.auth.AuthRepository
import com.bnbiswas.fieldsalesapp.feature.shops.ShopRepository
import com.bnbiswas.fieldsalesapp.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

data class CheckInUiState(
    val shop: ShopEntity? = null,
    val checkInId: String = UUID.randomUUID().toString(),
    val location: LocationSnapshot? = null,
    val distanceMeters: Double? = null,
    val isFetchingLocation: Boolean = false,
    val locationError: String? = null,
    val photoPath: String? = null,
    val photoSizeBytes: Long = 0L,
    val outOfRangeReason: String = "",
    val outcome: CheckInOutcome = CheckInOutcome.ORDER_TAKEN,
    val noOrderReason: String = "",
    val note: String = "",
    val isSaving: Boolean = false,
    val error: String? = null,
    val showDuplicateConfirm: Boolean = false
)

@HiltViewModel
class CheckInViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val shopRepository: ShopRepository,
    private val authRepository: AuthRepository,
    private val locationProvider: LocationProvider,
    private val imageCompressor: ImageCompressor,
    private val performCheckInUseCase: PerformCheckInUseCase,
    private val syncScheduler: SyncScheduler,
    private val clock: TrustedClock,
    private val dispatchers: DispatcherProvider
) : ViewModel() {

    private val shopId: String = checkNotNull(savedStateHandle["shopId"])
    private val _uiState = MutableStateFlow(CheckInUiState())
    val uiState: StateFlow<CheckInUiState> = _uiState.asStateFlow()

    private var rawCameraFile: File? = null
    private var repId: String = ""

    init {
        viewModelScope.launch {
            repId = authRepository.getCachedSession()?.uid.orEmpty()
            val shop = shopRepository.getShopById(shopId)
            val isDup = performCheckInUseCase.hasRecentCheckIn(shopId)
            _uiState.update { it.copy(shop = shop, showDuplicateConfirm = isDup) }
            fetchLocation()
        }
    }

    fun dismissDuplicateDialog() {
        _uiState.update { it.copy(showDuplicateConfirm = false) }
    }

    fun fetchLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingLocation = true, locationError = null) }
            val loc = withContext(dispatchers.io) { locationProvider.getCheckInLocation() }
            val shop = _uiState.value.shop
            val dist = if (loc != null && shop != null) {
                DistanceCalculator.distanceMeters(loc.lat, loc.lng, shop.lat, shop.lng)
            } else null
            _uiState.update {
                it.copy(
                    location = loc,
                    distanceMeters = dist,
                    isFetchingLocation = false,
                    locationError = if (loc == null) "Could not get GPS fix. Turn on Location and retry." else null
                )
            }
        }
    }

    fun createCameraUri(): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "raw_${_uiState.value.checkInId}.jpg")
        rawCameraFile = file
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun onPhotoCaptured(success: Boolean) {
        if (!success) return
        val source = rawCameraFile ?: return
        val state = _uiState.value
        val shopName = state.shop?.name ?: "Shop"
        val lat = state.location?.lat ?: 0.0
        val lng = state.location?.lng ?: 0.0

        viewModelScope.launch {
            runCatching {
                withContext(dispatchers.io) {
                    imageCompressor.processAndSaveCheckInPhoto(
                        sourceFile = source,
                        checkInId = state.checkInId,
                        shopName = shopName,
                        timestampMs = clock.nowMillis(),
                        lat = lat,
                        lng = lng
                    )
                }
            }.onSuccess { processed ->
                source.delete()
                _uiState.update {
                    it.copy(photoPath = processed.filePath, photoSizeBytes = processed.sizeBytes, error = null)
                }
            }.onFailure { e ->
                _uiState.update { it.copy(error = e.message ?: "Failed to process photo") }
            }
        }
    }

    fun onOutOfRangeReasonSelected(reason: String) {
        _uiState.update { it.copy(outOfRangeReason = reason, error = null) }
    }

    fun onOutcomeSelected(outcome: CheckInOutcome) {
        _uiState.update { it.copy(outcome = outcome, error = null) }
    }

    fun onNoOrderReasonSelected(reason: String) {
        _uiState.update { it.copy(noOrderReason = reason, error = null) }
    }

    fun onNoteChanged(note: String) {
        _uiState.update { it.copy(note = note, error = null) }
    }

    fun submitCheckIn(onSaved: (CheckInOutcome, String, String) -> Unit) {
        val s = _uiState.value
        val shop = s.shop ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            val result = withContext(dispatchers.io) {
                performCheckInUseCase(
                    PerformCheckInRequest(
                        checkInId = s.checkInId,
                        repId = repId,
                        shop = shop,
                        location = s.location,
                        photoLocalPath = s.photoPath.orEmpty(),
                        photoSizeBytes = s.photoSizeBytes,
                        outOfRangeReason = s.outOfRangeReason,
                        outcome = s.outcome,
                        noOrderReason = s.noOrderReason,
                        note = s.note
                    )
                )
            }
            when (result) {
                is AppResult.Success -> {
                    syncScheduler.triggerImmediate(expedited = true)
                    _uiState.update { it.copy(isSaving = false) }
                    onSaved(s.outcome, shop.id, result.data.id)
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isSaving = false, error = result.error.message) }
                }
            }
        }
    }
}

private val OUT_OF_RANGE_REASONS = listOf(
    "Shop moved",
    "GPS inaccurate",
    "Shop closed, visited nearby",
    "Other"
)

private val NO_ORDER_REASONS = listOf(
    "Shop closed",
    "Has enough stock",
    "Owner unavailable",
    "Price / credit issue"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckInScreen(
    onBack: () -> Unit,
    onCheckInComplete: (CheckInOutcome, String, String) -> Unit,
    viewModel: CheckInViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var hasPermissions by remember {
        mutableStateOf(hasRequiredPermissions(context))
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasPermissions = results.values.all { it }
        if (hasPermissions) viewModel.fetchLocation()
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        viewModel.onPhotoCaptured(success)
    }

    LaunchedEffect(Unit) {
        if (!hasPermissions) {
            permLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.CAMERA)
            )
        }
    }

    if (state.showDuplicateConfirm) {
        AlertDialog(
            onDismissRequest = onBack,
            title = { Text("Recent check-in found") },
            text = { Text("You checked in at this shop within the last 30 minutes. Continue with another check-in?") },
            confirmButton = {
                TextButton(onClick = viewModel::dismissDuplicateDialog) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = onBack) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.shop?.name ?: "Shop Check-In") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (!hasPermissions) {
            PermissionDeniedState(
                message = "Location and Camera permissions are required to prove your shop visit.",
                onOpenSettings = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(intent)
                },
                onRetryPermission = {
                    permLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.CAMERA)
                    )
                },
                modifier = Modifier.padding(padding)
            )
            return@Scaffold
        }

        if (state.shop == null) {
            ErrorState(message = "Shop not found locally.", onRetry = onBack, modifier = Modifier.padding(padding))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // GPS Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("GPS Verification", fontWeight = FontWeight.SemiBold)
                    }
                    when {
                        state.isFetchingLocation -> Text("Acquiring high-accuracy GPS fix...")
                        state.location != null -> {
                            val distText = state.distanceMeters?.let { DistanceCalculator.formatDistance(it) } ?: "?"
                            Text("Distance from shop: $distText (accuracy ±${state.location!!.accuracyM.toInt()}m)")
                            if ((state.distanceMeters ?: 0.0) <= Constants.GEOFENCE_VERIFIED_RADIUS_M) {
                                AssistChip(onClick = {}, label = { Text("In range (≤ 100 m)") })
                            } else {
                                AssistChip(onClick = {}, label = { Text("Out of range — reason required") })
                            }
                        }
                        else -> Text(
                            state.locationError ?: "No location",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    OutlinedButton(onClick = viewModel::fetchLocation) {
                        Text("Refresh GPS")
                    }
                }
            }

            if ((state.distanceMeters ?: 0.0) > Constants.GEOFENCE_VERIFIED_RADIUS_M) {
                Text("Why are you checking in away from the shop?", fontWeight = FontWeight.SemiBold)
                OUT_OF_RANGE_REASONS.forEach { reason ->
                    FilterChip(
                        selected = state.outOfRangeReason == reason,
                        onClick = { viewModel.onOutOfRangeReasonSelected(reason) },
                        label = { Text(reason) }
                    )
                }
            }

            // Live Photo Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Live Photo Proof", fontWeight = FontWeight.SemiBold)
                    if (state.photoPath != null) {
                        AsyncImage(
                            model = File(state.photoPath!!),
                            contentDescription = "Captured shop photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                        )
                        Text(
                            "Compressed: ${state.photoSizeBytes / 1024} KB (≤ 300 KB)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    OutlinedButton(
                        onClick = { cameraLauncher.launch(viewModel.createCameraUri()) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null)
                        Spacer(Modifier.padding(4.dp))
                        Text(if (state.photoPath == null) "Take Live Photo" else "Retake Photo")
                    }
                }
            }

            // Outcome
            Text("Visit Outcome", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.outcome == CheckInOutcome.ORDER_TAKEN,
                    onClick = { viewModel.onOutcomeSelected(CheckInOutcome.ORDER_TAKEN) },
                    label = { Text("Take Order") }
                )
                FilterChip(
                    selected = state.outcome == CheckInOutcome.NO_ORDER,
                    onClick = { viewModel.onOutcomeSelected(CheckInOutcome.NO_ORDER) },
                    label = { Text("No Order") }
                )
            }

            if (state.outcome == CheckInOutcome.NO_ORDER) {
                NO_ORDER_REASONS.forEach { reason ->
                    FilterChip(
                        selected = state.noOrderReason == reason,
                        onClick = { viewModel.onNoOrderReasonSelected(reason) },
                        label = { Text(reason) }
                    )
                }
            }

            OutlinedTextField(
                value = state.note,
                onValueChange = viewModel::onNoteChanged,
                label = {
                    Text(
                        if ((state.distanceMeters ?: 0.0) > Constants.FAR_AWAY_THRESHOLD_M) {
                            "Note (Required > 2 km)"
                        } else {
                            "Note (Optional)"
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (state.error != null) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(
                        text = state.error.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            BigButton(
                text = if (state.outcome == CheckInOutcome.ORDER_TAKEN) "Save Check-In & Take Order" else "Save Check-In",
                loading = state.isSaving,
                onClick = { viewModel.submitCheckIn(onCheckInComplete) }
            )
        }
    }
}

private fun hasRequiredPermissions(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val cam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    return fine && cam
}
