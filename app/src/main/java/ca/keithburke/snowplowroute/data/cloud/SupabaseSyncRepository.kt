package ca.keithburke.snowplowroute.data.cloud

import ca.keithburke.snowplowroute.data.auth.AuthPolicy
import ca.keithburke.snowplowroute.data.auth.BiometricAuthManager
import ca.keithburke.snowplowroute.data.db.AppDatabase
import ca.keithburke.snowplowroute.data.weather.WeatherSettingsStore
import ca.keithburke.snowplowroute.domain.ServiceArea
import ca.keithburke.snowplowroute.domain.SnowUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SupabaseSyncRepository(
    private val database: AppDatabase,
    private val weatherSettings: WeatherSettingsStore,
    private val auth: SupabaseAuthClient,
    private val sessionStore: SupabaseSessionStore,
    private val biometricAuth: BiometricAuthManager,
    private val http: SupabaseHttp = SupabaseHttp(),
) {
    private val mutex = Mutex()
    private val state = MutableStateFlow(initialState())
    val syncState: StateFlow<CloudSyncState> = state

    fun refreshState() {
        state.value = initialState()
    }

    suspend fun signIn(email: String, password: String) {
        mutex.withLock {
            state.value = snapshot(CloudSyncStatus.Syncing)
            try {
                auth.signIn(email, password)
                syncLocked()
            } catch (error: Exception) {
                state.value = snapshot(
                    status = CloudSyncStatus.Error,
                    errorMessage = error.message ?: "Could not sign in.",
                )
                throw error
            }
        }
    }

    suspend fun signUp(email: String, password: String) {
        mutex.withLock {
            state.value = snapshot(CloudSyncStatus.Syncing)
            try {
                auth.signUp(email, password)
                syncLocked()
            } catch (error: Exception) {
                state.value = snapshot(
                    status = if (auth.currentSession() == null) CloudSyncStatus.SignedOut else CloudSyncStatus.Error,
                    errorMessage = error.message ?: "Could not create account.",
                )
                throw error
            }
        }
    }

    fun signOut() {
        auth.signOut()
        state.value = snapshot(CloudSyncStatus.SignedOut)
    }

    suspend fun signInWithBiometrics() {
        mutex.withLock {
            state.value = snapshot(CloudSyncStatus.Syncing)
            try {
                auth.restoreBiometricSession()
                syncLocked()
            } catch (error: Exception) {
                state.value = snapshot(
                    status = CloudSyncStatus.Error,
                    errorMessage = error.message ?: "Biometric sign-in failed.",
                )
                throw error
            }
        }
    }

    fun setBiometricSignInEnabled(enabled: Boolean) {
        sessionStore.setBiometricSignInEnabled(enabled)
        state.value = snapshot(state.value.status)
    }

    fun setAppLockEnabled(enabled: Boolean) {
        sessionStore.setAppLockEnabled(enabled)
        state.value = snapshot(state.value.status)
    }

    suspend fun restorePersistedSession() {
        if (auth.currentSession() == null) {
            state.value = snapshot(CloudSyncStatus.SignedOut)
            return
        }
        runCatching {
            auth.validSession()
            syncNow()
        }.onFailure {
            state.value = snapshot(
                status = CloudSyncStatus.Error,
                errorMessage = it.message ?: "Could not restore the saved session.",
            )
        }
    }

    suspend fun syncNow() {
        mutex.withLock { syncLocked() }
    }

    suspend fun syncIfSignedIn() {
        if (auth.currentSession() == null) return
        runCatching { syncNow() }
    }

    private suspend fun syncLocked() {
        val session = auth.validSession()
        state.value = snapshot(CloudSyncStatus.Syncing)
        try {
            pushLocal(session)
            applyPendingDeletes(session)
            pullRemote(session)
            val now = System.currentTimeMillis()
            sessionStore.saveLastSyncedAt(now)
            state.value = snapshot(CloudSyncStatus.Synced)
        } catch (error: Exception) {
            state.value = snapshot(
                status = CloudSyncStatus.Error,
                errorMessage = error.message ?: "Sync failed.",
            )
            throw error
        }
    }

    private suspend fun pushLocal(session: CloudSession) {
        val customers = database.customerDao().getAll()
        val stops = database.dailyRouteStopDao().getAll()
        val reports = database.dayReportDao().getAll()
        val customerById = customers.associateBy { it.id }
        val updatedAt = SupabasePayloads.nowIso()

        upsert(
            session,
            "/rest/v1/customers",
            SupabasePayloads.customersJson(
                session.userId,
                customers.mapIndexed { index, customer ->
                    LocalCustomerSnapshot(
                        id = customer.id,
                        name = customer.name,
                        address = customer.address,
                        phone = customer.phone,
                        plowCost = customer.plowCost,
                        saltCost = customer.saltCost,
                        notes = customer.notes,
                        sortOrder = index,
                    )
                },
                updatedAt,
            ),
        )
        upsert(
            session,
            "/rest/v1/daily_route_entries",
            SupabasePayloads.routeEntriesJson(
                session.userId,
                stops.map { stop ->
                    val customer = customerById[stop.customerId]
                    LocalRouteSnapshot(
                        date = stop.date,
                        customerId = stop.customerId,
                        sortOrder = stop.sortOrder,
                        completed = stop.completed,
                        plowCount = stop.plowCount,
                        saltCount = stop.saltCount,
                        photoPath = stop.photoPath,
                        customerName = customer?.name.orEmpty(),
                        plowCost = customer?.plowCost ?: 0.0,
                        saltCost = customer?.saltCost ?: 0.0,
                        notes = customer?.notes.orEmpty(),
                    )
                },
                updatedAt,
            ),
        )
        upsert(
            session,
            "/rest/v1/day_reports",
            SupabasePayloads.dayReportsJson(
                session.userId,
                reports.map { report ->
                    val dayStops = stops.filter { it.date == report.date && it.completed }
                    LocalReportSnapshot(
                        date = report.date,
                        reportText = report.reportText,
                        totalAmount = report.totalAmount,
                        createdAt = report.createdAt,
                        totalPlows = dayStops.sumOf { it.plowCount },
                        totalSalts = dayStops.sumOf { it.saltCount },
                    )
                },
            ),
        )
        upsert(
            session,
            "/rest/v1/user_preferences",
            SupabasePayloads.preferencesJson(
                userId = session.userId,
                selectedCity = weatherSettings.serviceArea(),
                preferredUnit = weatherSettings.unit().name,
                updatedAt = updatedAt,
            ),
        )
    }

    private fun applyPendingDeletes(session: CloudSession) {
        sessionStore.pendingCustomerDeletes().forEach { id ->
            http.request(
                method = "DELETE",
                path = "/rest/v1/customers?id=eq.${encode(id)}",
                accessToken = session.accessToken,
            )
        }
        sessionStore.pendingRouteDeletes().forEach { id ->
            http.request(
                method = "DELETE",
                path = "/rest/v1/daily_route_entries?id=eq.${encode(id)}",
                accessToken = session.accessToken,
            )
        }
        sessionStore.clearPendingDeletes()
    }

    private suspend fun pullRemote(session: CloudSession) {
        val customers = SupabasePayloads.parseCustomers(
            get(session, "/rest/v1/customers?select=*"),
        )
        val stops = SupabasePayloads.parseRouteEntries(
            get(session, "/rest/v1/daily_route_entries?select=*"),
        )
        val reports = SupabasePayloads.parseDayReports(
            get(session, "/rest/v1/day_reports?select=*"),
        )
        val prefs = SupabasePayloads.parsePreferences(
            get(session, "/rest/v1/user_preferences?select=*"),
        )

        val mergedCustomers = SyncMerge.mergeCustomers(database.customerDao().getAll(), customers)
        database.customerDao().upsertAll(mergedCustomers)

        val knownCustomerIds = mergedCustomers.map { it.id }.toSet()
        val mergedStops = SyncMerge.mergeStops(database.dailyRouteStopDao().getAll(), stops)
            .filter { it.customerId in knownCustomerIds }
        database.dailyRouteStopDao().upsertAll(mergedStops)

        val mergedReports = SyncMerge.mergeReports(database.dayReportDao().getAll(), reports)
        database.dayReportDao().upsertAll(mergedReports)

        prefs?.let { remote ->
            if (remote.selectedCity.isNotBlank()) {
                weatherSettings.saveServiceArea(ServiceArea.normalize(remote.selectedCity))
            }
            if (remote.preferredUnit.equals(SnowUnit.INCH.name, ignoreCase = true)) {
                weatherSettings.saveUnit(SnowUnit.INCH)
            } else if (remote.preferredUnit.equals(SnowUnit.CM.name, ignoreCase = true)) {
                weatherSettings.saveUnit(SnowUnit.CM)
            }
        }
    }

    private fun upsert(session: CloudSession, path: String, body: String) {
        if (body == "[]" || body.isBlank()) return
        http.request(
            method = "POST",
            path = path,
            body = body,
            accessToken = session.accessToken,
            extraHeaders = mapOf(
                "Prefer" to "resolution=merge-duplicates,return=minimal",
            ),
        )
    }

    private fun get(session: CloudSession, path: String): String =
        http.request(method = "GET", path = path, accessToken = session.accessToken)

    private fun encode(value: String): String = java.net.URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun initialState(): CloudSyncState {
        val session = auth.currentSession()
        return snapshot(if (session == null) CloudSyncStatus.SignedOut else CloudSyncStatus.Synced)
    }

    private fun snapshot(
        status: CloudSyncStatus,
        errorMessage: String? = null,
    ): CloudSyncState {
        val session = auth.currentSession()
        val signedIn = AuthPolicy.isSignedIn(session)
        val biometricsAvailable = biometricAuth.canAuthenticate()
        return CloudSyncState(
            status = if (!signedIn && status != CloudSyncStatus.Syncing && status != CloudSyncStatus.Error) {
                CloudSyncStatus.SignedOut
            } else {
                status
            },
            email = session?.email,
            lastEmail = AuthPolicy.rememberedEmail(sessionStore.lastEmail(), session?.email),
            lastSyncedAtEpochMs = sessionStore.lastSyncedAt(),
            errorMessage = errorMessage,
            biometricAvailable = AuthPolicy.canOfferBiometricControls(biometricsAvailable),
            biometricSignInEnabled = sessionStore.biometricSignInEnabled(),
            appLockEnabled = sessionStore.appLockEnabled(),
            canBiometricSignIn = AuthPolicy.canBiometricSignIn(
                biometricsAvailable = biometricsAvailable,
                biometricSignInEnabled = sessionStore.biometricSignInEnabled(),
                hasBiometricVault = sessionStore.biometricVault() != null,
                signedIn = signedIn,
            ),
        )
    }
}
