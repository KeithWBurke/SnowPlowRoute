package ca.keithburke.snowplowroute.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ca.keithburke.snowplowroute.SnowPlowRouteApp
import ca.keithburke.snowplowroute.domain.AppTab
import ca.keithburke.snowplowroute.ui.cloud.CloudSyncDialog
import ca.keithburke.snowplowroute.ui.cloud.cloudChipLabel
import ca.keithburke.snowplowroute.ui.components.ConfirmDialog
import ca.keithburke.snowplowroute.ui.components.TruckButton
import ca.keithburke.snowplowroute.ui.components.TruckOutlinedButton
import ca.keithburke.snowplowroute.ui.customers.CustomersScreen
import ca.keithburke.snowplowroute.ui.route.DailyRouteScreen
import ca.keithburke.snowplowroute.ui.snowfall.SnowfallScreen
import ca.keithburke.snowplowroute.ui.theme.PrimaryBlue
import ca.keithburke.snowplowroute.ui.theme.SlateBg
import ca.keithburke.snowplowroute.ui.theme.SlateCard
import ca.keithburke.snowplowroute.ui.theme.TextMuted
import ca.keithburke.snowplowroute.ui.theme.TextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnowPlowApp(app: SnowPlowRouteApp) {
    val viewModel: SnowPlowViewModel = viewModel(factory = SnowPlowViewModel.factory(app))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmClearChecks by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf<String?>(null) }
    var showCloudSync by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val json = viewModel.exportBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                }
                viewModel.showMessage("Backup exported.")
            } catch (error: Exception) {
                viewModel.showMessage(error.message ?: "Could not export backup.")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.orEmpty()
                confirmImport = raw
            } catch (error: Exception) {
                viewModel.showMessage(error.message ?: "Could not read backup.")
            }
        }
    }

    LaunchedEffect(state.snackbar) {
        val message = state.snackbar ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeSnackbar()
    }

    Scaffold(
        containerColor = SlateBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "❄️ Snow Plow Route",
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                        )
                    },
                    actions = {
                        TextButton(onClick = { showCloudSync = true }) {
                            Text(
                                text = cloudChipLabel(state.cloudSync),
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = SlateBg,
                        titleContentColor = TextPrimary,
                    ),
                )
                TabRow(
                    selectedTabIndex = state.tab.ordinal,
                    containerColor = SlateCard,
                    contentColor = TextPrimary,
                ) {
                    AppTab.entries.forEach { tab ->
                        Tab(
                            selected = state.tab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            text = {
                                Text(
                                    when (tab) {
                                        AppTab.Customers -> "Customers"
                                        AppTab.DailyRoute -> "Daily Route"
                                        AppTab.Snowfall -> "Snowfall"
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                        )
                    }
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TruckButton(
                        text = "Export Backup",
                        onClick = {
                            exportLauncher.launch("snow-plow-backup-${state.selectedDate}.json")
                        },
                        modifier = Modifier.weight(1f),
                    )
                    TruckOutlinedButton(
                        text = "Import Backup",
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (state.tab == AppTab.DailyRoute) {
                    TruckOutlinedButton(
                        text = "Clear Day Checks",
                        onClick = { confirmClearChecks = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (state.tab) {
                AppTab.Customers -> CustomersScreen(state, viewModel)
                AppTab.DailyRoute -> DailyRouteScreen(state, viewModel, app.photoStorage)
                AppTab.Snowfall -> SnowfallScreen(state, viewModel)
            }
        }
    }

    if (confirmClearChecks) {
        ConfirmDialog(
            title = "Clear day checks?",
            message = "This unchecks every completed stop for ${state.selectedDate}. Plow and salt counts stay the same.",
            confirmLabel = "Clear Checks",
            onConfirm = {
                confirmClearChecks = false
                viewModel.clearDayChecks()
            },
            onDismiss = { confirmClearChecks = false },
        )
    }

    if (showCloudSync) {
        CloudSyncDialog(
            state = state.cloudSync,
            onDismiss = { showCloudSync = false },
            onSignIn = viewModel::signInCloud,
            onSignUp = viewModel::signUpCloud,
            onSyncNow = viewModel::syncCloudNow,
            onSignOut = viewModel::signOutCloud,
        )
    }

    confirmImport?.let { raw ->
        ConfirmDialog(
            title = "Import backup?",
            message = "Importing replaces customers, routes, reports, and photos currently stored in this app.",
            confirmLabel = "Import",
            confirmColor = PrimaryBlue,
            onConfirm = {
                confirmImport = null
                viewModel.importBackupJson(raw)
            },
            onDismiss = { confirmImport = null },
        )
    }
}

fun shareText(context: android.content.Context, subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share report"))
}

fun emailText(context: android.content.Context, subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:")
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        shareText(context, subject, text)
    }
}
