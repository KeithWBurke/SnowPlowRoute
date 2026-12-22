package ca.keithburke.snowplowroute.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ca.keithburke.snowplowroute.SnowPlowRouteApp
import ca.keithburke.snowplowroute.data.auth.AuthPolicy
import ca.keithburke.snowplowroute.domain.AppTab
import ca.keithburke.snowplowroute.ui.cloud.CloudSyncDialog
import ca.keithburke.snowplowroute.ui.cloud.cloudChipLabel
import ca.keithburke.snowplowroute.ui.components.ConfirmDialog
import ca.keithburke.snowplowroute.ui.components.TruckButton
import ca.keithburke.snowplowroute.ui.components.TruckOutlinedButton
import ca.keithburke.snowplowroute.ui.customers.CustomersScreen
import ca.keithburke.snowplowroute.ui.forecast.ForecastScreen
import ca.keithburke.snowplowroute.ui.route.DailyRouteScreen
import ca.keithburke.snowplowroute.ui.snowfall.SnowfallScreen
import ca.keithburke.snowplowroute.ui.theme.SlateBg
import ca.keithburke.snowplowroute.ui.theme.SlateCard
import ca.keithburke.snowplowroute.ui.theme.TextMuted
import ca.keithburke.snowplowroute.ui.theme.TextPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnowPlowApp(app: SnowPlowRouteApp, activity: FragmentActivity) {
    val viewModel: SnowPlowViewModel = viewModel(factory = SnowPlowViewModel.factory(app))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    var confirmClearChecks by remember { mutableStateOf(false) }
    var showCloudSync by remember { mutableStateOf(false) }
    var appLocked by remember { mutableStateOf(false) }
    val signedIn = !state.cloudSync.email.isNullOrBlank() && state.cloudSync.status != ca.keithburke.snowplowroute.data.cloud.CloudSyncStatus.SignedOut
    val shouldLock = AuthPolicy.shouldLockApp(
        lockEnabled = state.cloudSync.appLockEnabled,
        signedIn = signedIn,
        biometricsAvailable = state.cloudSync.biometricAvailable,
    )

    fun promptUnlock() {
        app.biometricAuth.authenticate(
            activity = activity,
            title = "Unlock Snow Plow Route",
            subtitle = "Use fingerprint, face, or screen lock",
            onSuccess = { appLocked = false },
            onError = { viewModel.showMessage(it) },
        )
    }

    fun promptBiometricSignIn() {
        app.biometricAuth.authenticate(
            activity = activity,
            title = "Sign in with Biometrics",
            subtitle = "Unlock your saved Snow Plow Route account",
            onSuccess = { viewModel.signInCloudWithBiometrics() },
            onError = { viewModel.showMessage(it) },
        )
    }

    DisposableEffect(lifecycleOwner, shouldLock) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (shouldLock) appLocked = true
                }
                Lifecycle.Event.ON_START -> {
                    viewModel.onAppResume()
                    if (shouldLock && appLocked) promptUnlock()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
                            modifier = Modifier.padding(horizontal = 2.dp),
                            text = {
                                Text(
                                    when (tab) {
                                        AppTab.Customers -> "Customers"
                                        AppTab.DailyRoute -> "Daily Route"
                                        AppTab.Snowfall -> "Snowfall"
                                        AppTab.Forecast -> "Forecast"
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip,
                                )
                            },
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (state.tab == AppTab.DailyRoute) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                ) {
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
                AppTab.Forecast -> ForecastScreen(state, viewModel)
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
            onBiometricSignIn = { promptBiometricSignIn() },
            onSyncNow = viewModel::syncCloudNow,
            onSignOut = viewModel::signOutCloud,
            onBiometricSignInEnabled = viewModel::setBiometricSignInEnabled,
            onAppLockEnabled = viewModel::setAppLockEnabled,
        )
    }

    if (shouldLock && appLocked) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SlateBg),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Snow Plow Route is locked", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                TruckButton(text = "Unlock", onClick = { promptUnlock() })
            }
        }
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
