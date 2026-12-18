package com.bnbiswas.fieldsalesapp.feature.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bnbiswas.fieldsalesapp.BuildConfig
import com.bnbiswas.fieldsalesapp.core.common.AppResult
import com.bnbiswas.fieldsalesapp.core.time.BusinessDate
import com.bnbiswas.fieldsalesapp.data.local.AppDatabase
import com.bnbiswas.fieldsalesapp.feature.auth.AuthRepository
import com.bnbiswas.fieldsalesapp.sync.CoreSyncDispatcher
import com.bnbiswas.fieldsalesapp.sync.PullSyncer
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject

data class SettingsUiState(
    val userName: String = "",
    val roleLabel: String = "",
    val lastSyncLabel: String = "Never",
    val unsyncedCount: Int = 0,
    val error: String? = null,
    val info: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val authRepository: AuthRepository,
    private val dispatcher: CoreSyncDispatcher
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val session = authRepository.getCachedSession()
            combine(
                db.syncMetaDao().observeValue(PullSyncer.KEY_LAST_SUCCESSFUL_SYNC),
                db.syncQueueDao().observeUnsyncedCount()
            ) { lastSyncRaw, unsynced ->
                SettingsUiState(
                    userName = session?.name.orEmpty(),
                    roleLabel = session?.role?.raw.orEmpty(),
                    lastSyncLabel = lastSyncRaw?.toLongOrNull()?.let { BusinessDate.formatDateTime(it) } ?: "Never",
                    unsyncedCount = unsynced,
                    error = _uiState.value.error,
                    info = _uiState.value.info
                )
            }.collect { _uiState.value = it }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(error = null, info = "Syncing...") }
            dispatcher.run()
            _uiState.update { it.copy(info = "Sync finished") }
        }
    }

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            when (val res = authRepository.logout()) {
                is AppResult.Success -> onLoggedOut()
                is AppResult.Error -> _uiState.update { it.copy(error = res.error.message) }
            }
        }
    }

    fun exportLogs(onShareFile: (File) -> Unit) {
        viewModelScope.launch {
            val logs = db.syncLogDao().getRecentLogs()
            val queue = db.syncQueueDao().getRecentQueueItems()

            // No tokens, no emails, no photo bytes
            val root = JSONObject().apply {
                put("appVersion", BuildConfig.VERSION_NAME)
                put("exportedAt", System.currentTimeMillis())
                put("queueCount", queue.size)
                put("queueSummary", JSONArray().apply {
                    queue.forEach { q ->
                        put(JSONObject().apply {
                            put("seq", q.seq)
                            put("type", q.type.name)
                            put("state", q.state.name)
                            put("attempts", q.attempts)
                            put("err", q.err ?: "")
                        })
                    }
                })
                put("recentLogs", JSONArray().apply {
                    logs.forEach { l ->
                        put(JSONObject().apply {
                            put("event", l.event)
                            put("status", l.status)
                            put("msg", l.msg ?: "")
                            put("createdAt", l.createdAt)
                        })
                    }
                })
            }

            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "sync_logs_${System.currentTimeMillis()}.json")
            file.writeText(root.toString(2))
            onShareFile(file)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLoggedOut: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var versionTaps by remember { mutableIntStateOf(0) }
    val debugMode = versionTaps >= 3
    var showLogoutConfirm by remember { mutableStateOf(false) }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Confirm Logout") },
            text = { Text("Log out of ${state.userName}?") },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutConfirm = false
                    viewModel.logout(onLoggedOut)
                }) { Text("Logout") }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Account: ${state.userName} (${state.roleLabel})", fontWeight = FontWeight.SemiBold)
                    Text("Last sync: ${state.lastSyncLabel}", style = MaterialTheme.typography.bodySmall)
                    Text("Pending items: ${state.unsyncedCount}", style = MaterialTheme.typography.bodySmall)
                }
            }

            OutlinedButton(
                onClick = viewModel::syncNow,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.padding(4.dp))
                Text("Sync Now")
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { versionTaps++ }
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("App Version: ${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.SemiBold)
                    if (debugMode) {
                        Text(
                            "Debug mode on",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            if (debugMode) {
                OutlinedButton(
                    onClick = {
                        viewModel.exportLogs { file ->
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Export Sync Logs"))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text("Export Sync Logs (JSON)")
                }
            }

            if (state.info != null) {
                Text(state.info.orEmpty(), style = MaterialTheme.typography.bodySmall)
            }
            if (state.error != null) {
                Text(
                    state.error.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { showLogoutConfirm = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Icon(Icons.Default.Logout, contentDescription = null)
                Spacer(Modifier.padding(4.dp))
                Text("Logout")
            }
        }
    }
}
