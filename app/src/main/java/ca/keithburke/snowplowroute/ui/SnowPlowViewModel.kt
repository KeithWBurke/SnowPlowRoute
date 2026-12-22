package ca.keithburke.snowplowroute.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ca.keithburke.snowplowroute.SnowPlowRouteApp
import ca.keithburke.snowplowroute.data.SnowPlowRepository
import ca.keithburke.snowplowroute.data.cloud.CloudSyncState
import ca.keithburke.snowplowroute.data.cloud.SupabaseSessionStore
import ca.keithburke.snowplowroute.data.cloud.SupabaseSyncRepository
import ca.keithburke.snowplowroute.data.photo.PhotoStorage
import ca.keithburke.snowplowroute.data.weather.CityForecastRepository
import ca.keithburke.snowplowroute.data.weather.GeoMetSnowfallRepository
import ca.keithburke.snowplowroute.data.weather.WeatherSettingsStore
import ca.keithburke.snowplowroute.domain.AppTab
import ca.keithburke.snowplowroute.domain.CityForecast
import ca.keithburke.snowplowroute.domain.Customer
import ca.keithburke.snowplowroute.domain.CustomerFormState
import ca.keithburke.snowplowroute.domain.DateFormats
import ca.keithburke.snowplowroute.domain.DayReport
import ca.keithburke.snowplowroute.domain.RouteCalculator
import ca.keithburke.snowplowroute.domain.RouteStopUi
import ca.keithburke.snowplowroute.domain.ServiceArea
import ca.keithburke.snowplowroute.domain.SnowUnit
import ca.keithburke.snowplowroute.domain.SnowfallComparison
import ca.keithburke.snowplowroute.domain.SnowfallMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SnowPlowUiState(
    val tab: AppTab = AppTab.Customers,
    val customers: List<Customer> = emptyList(),
    val form: CustomerFormState = CustomerFormState(),
    val editingCustomerId: String? = null,
    val selectedDate: String = DateFormats.today(),
    val routeStops: List<RouteStopUi> = emptyList(),
    val dayTotal: Double = 0.0,
    val savedReport: DayReport? = null,
    val snackbar: String? = null,
    val snowfallDate: String = DateFormats.today(),
    val snowfallComparison: SnowfallComparison? = null,
    val snowfallLoading: Boolean = false,
    val snowfallError: String? = null,
    val snowUnit: SnowUnit = SnowUnit.CM,
    val serviceArea: String = ServiceArea.DEFAULT_LABEL,
    val serviceAreaDraft: String = ServiceArea.DEFAULT_LABEL,
    val snowfallBadge: String = "Snowfall",
    val cloudSync: CloudSyncState = CloudSyncState(),
    val cityForecast: CityForecast? = null,
    val forecastLoading: Boolean = false,
    val forecastError: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SnowPlowViewModel(
    private val repository: SnowPlowRepository,
    private val photoStorage: PhotoStorage,
    private val snowfallRepository: GeoMetSnowfallRepository,
    private val forecastRepository: CityForecastRepository,
    private val weatherSettings: WeatherSettingsStore,
    private val syncRepository: SupabaseSyncRepository,
    private val sessionStore: SupabaseSessionStore,
) : ViewModel() {

    private val tab = MutableStateFlow(AppTab.Customers)
    private val form = MutableStateFlow(CustomerFormState())
    private val editingId = MutableStateFlow<String?>(null)
    private val selectedDate = MutableStateFlow(DateFormats.today())
    private val snackbar = MutableStateFlow<String?>(null)
    private val snowfallDate = MutableStateFlow(DateFormats.today())
    private val snowfallComparison = MutableStateFlow<SnowfallComparison?>(null)
    private val snowfallLoading = MutableStateFlow(false)
    private val snowfallError = MutableStateFlow<String?>(null)
    private val snowUnit = MutableStateFlow(weatherSettings.unit())
    private val serviceArea = MutableStateFlow(weatherSettings.serviceArea())
    private val serviceAreaDraft = MutableStateFlow(weatherSettings.serviceArea())
    private val snowfallBadge = MutableStateFlow("Snowfall")
    private val cityForecast = MutableStateFlow<CityForecast?>(null)
    private val forecastLoading = MutableStateFlow(false)
    private val forecastError = MutableStateFlow<String?>(null)

    private val customers = repository.observeCustomers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val routeStops = selectedDate.flatMapLatest { repository.observeRoute(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val savedReport = selectedDate.flatMapLatest { repository.observeReport(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val uiState: StateFlow<SnowPlowUiState> = combine(
        combine(tab, customers, form, editingId, selectedDate) { t, c, f, e, d ->
            Quint(t, c, f, e, d)
        },
        combine(routeStops, savedReport, snackbar, snowfallDate, snowfallComparison) { r, s, n, sd, cmp ->
            Quint(r, s, n, sd, cmp)
        },
        combine(snowfallLoading, snowfallError, snowUnit, serviceArea, serviceAreaDraft) { loading, err, unit, area, draft ->
            Quint(loading, err, unit, area, draft)
        },
        snowfallBadge,
        syncRepository.syncState,
    ) { first, second, third, badge, cloud ->
        SnowPlowUiState(
            tab = first.a,
            customers = first.b,
            form = first.c,
            editingCustomerId = first.d,
            selectedDate = first.e,
            routeStops = second.a,
            dayTotal = RouteCalculator.dayTotal(second.a),
            savedReport = second.b,
            snackbar = second.c,
            snowfallDate = second.d,
            snowfallComparison = second.e,
            snowfallLoading = third.a,
            snowfallError = third.b,
            snowUnit = third.c,
            serviceArea = third.d,
            serviceAreaDraft = third.e,
            snowfallBadge = badge,
            cloudSync = cloud,
        )
    }.combine(combine(cityForecast, forecastLoading, forecastError) { forecast, loading, error ->
        Triple(forecast, loading, error)
    }) { state, forecast ->
        state.copy(
            cityForecast = forecast.first,
            forecastLoading = forecast.second,
            forecastError = forecast.third,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SnowPlowUiState())

    init {
        viewModelScope.launch {
            combine(selectedDate, snowUnit, serviceArea) { date, unit, area -> Triple(date, unit, area) }
                .collect { (date, unit, _) -> refreshBadge(date, unit) }
        }
        viewModelScope.launch {
            syncRepository.restorePersistedSession()
            refreshPrefsFromStore()
        }
    }

    fun onAppResume() {
        viewModelScope.launch {
            syncRepository.restorePersistedSession()
            refreshPrefsFromStore()
        }
    }

    fun selectTab(next: AppTab) {
        tab.value = next
        if (next == AppTab.Snowfall) {
            loadSnowfall()
        }
        if (next == AppTab.Forecast) {
            loadForecast()
        }
    }

    fun updateForm(transform: (CustomerFormState) -> CustomerFormState) {
        form.value = transform(form.value)
    }

    fun startEdit(customer: Customer) {
        editingId.value = customer.id
        form.value = CustomerFormState(
            name = customer.name,
            address = customer.address,
            phone = customer.phone,
            plowCost = customer.plowCost.takeIf { it != 0.0 }?.toString().orEmpty(),
            saltCost = customer.saltCost.takeIf { it != 0.0 }?.toString().orEmpty(),
            notes = customer.notes,
        )
        tab.value = AppTab.Customers
    }

    fun cancelEdit() {
        editingId.value = null
        form.value = CustomerFormState()
    }

    fun saveCustomer() {
        val current = form.value
        if (current.name.isBlank()) {
            snackbar.value = "Customer name is required."
            return
        }
        viewModelScope.launch {
            val plow = current.plowCost.toDoubleOrNull() ?: 0.0
            val salt = current.saltCost.toDoubleOrNull() ?: 0.0
            val editing = editingId.value
            if (editing == null) {
                repository.createCustomer(current.name, current.address, current.phone, plow, salt, current.notes)
                snackbar.value = "Customer added."
            } else {
                repository.saveCustomer(
                    Customer(editing, current.name.trim(), current.address.trim(), current.phone.trim(), plow, salt, current.notes.trim()),
                )
                snackbar.value = "Customer updated."
            }
            cancelEdit()
            requestCloudSync()
        }
    }

    fun deleteCustomer(id: String) {
        viewModelScope.launch {
            repository.deleteCustomer(id)
            sessionStore.markCustomerDeleted(id)
            if (editingId.value == id) cancelEdit()
            snackbar.value = "Customer deleted."
            requestCloudSync()
        }
    }

    fun shiftDate(days: Long) {
        selectedDate.value = DateFormats.shiftDays(selectedDate.value, days)
    }

    fun setDate(date: String) {
        selectedDate.value = date
    }

    fun loadCustomers(ids: List<String>) {
        viewModelScope.launch {
            repository.loadCustomersOntoRoute(selectedDate.value, ids)
            snackbar.value = if (ids.isEmpty()) "No customers selected." else "Route updated."
            requestCloudSync()
        }
    }

    fun toggleCompleted(stop: RouteStopUi) {
        viewModelScope.launch {
            repository.updateStop(stop.stop.copy(completed = !stop.stop.completed))
            requestCloudSync()
        }
    }

    fun setPlowCount(stop: RouteStopUi, count: Int) {
        viewModelScope.launch {
            repository.updateStop(stop.stop.copy(plowCount = count))
            requestCloudSync()
        }
    }

    fun setSaltCount(stop: RouteStopUi, count: Int) {
        viewModelScope.launch {
            repository.updateStop(stop.stop.copy(saltCount = count))
            requestCloudSync()
        }
    }

    fun moveStop(stop: RouteStopUi, direction: Int) {
        viewModelScope.launch {
            repository.moveStop(stop.stop.date, stop.stop.customerId, direction)
            requestCloudSync()
        }
    }

    fun removeStop(stop: RouteStopUi) {
        viewModelScope.launch {
            repository.removeStop(stop.stop.date, stop.stop.customerId)
            sessionStore.markRouteDeleted(stop.stop.date, stop.stop.customerId)
            snackbar.value = "Removed from today's route."
            requestCloudSync()
        }
    }

    fun savePhotoFromUri(customerId: String, uri: Uri, routeDate: String = selectedDate.value) {
        viewModelScope.launch {
            try {
                val path = withContext(Dispatchers.IO) {
                    photoStorage.saveCompressedJpeg(uri, routeDate, customerId)
                }
                repository.attachPhoto(routeDate, customerId, path)
                snackbar.value = "Photo saved."
            } catch (error: Exception) {
                snackbar.value = error.message ?: "Could not save photo."
            }
        }
    }

    fun savePhotoFromFile(customerId: String, file: File, routeDate: String = selectedDate.value) {
        viewModelScope.launch {
            try {
                val path = withContext(Dispatchers.IO) {
                    photoStorage.saveCompressedJpeg(file, routeDate, customerId)
                }
                repository.attachPhoto(routeDate, customerId, path)
                snackbar.value = "Photo saved."
            } catch (error: Exception) {
                snackbar.value = error.message ?: "Could not save photo."
            } finally {
                file.delete()
            }
        }
    }

    fun completeDay(onSaved: (DayReport) -> Unit) {
        viewModelScope.launch {
            val report = repository.completeDay(selectedDate.value)
            onSaved(report)
            requestCloudSync()
        }
    }

    fun deletePhotosForSelectedDay() {
        viewModelScope.launch {
            repository.deletePhotosForDay(selectedDate.value)
            snackbar.value = "Photos deleted for ${selectedDate.value}."
        }
    }

    fun clearDayChecks() {
        viewModelScope.launch {
            repository.clearDayChecks(selectedDate.value)
            snackbar.value = "Day checks cleared."
            requestCloudSync()
        }
    }

    fun consumeSnackbar() {
        snackbar.value = null
    }

    fun showMessage(message: String) {
        snackbar.value = message
    }

    fun openSnowfall(date: String = selectedDate.value) {
        snowfallDate.value = date
        tab.value = AppTab.Snowfall
        loadSnowfall()
    }

    fun setSnowfallDate(date: String) {
        snowfallDate.value = date
        loadSnowfall()
    }

    fun shiftSnowfallDate(days: Long) {
        setSnowfallDate(DateFormats.shiftDays(snowfallDate.value, days))
    }

    fun setSnowUnit(unit: SnowUnit) {
        snowUnit.value = unit
        weatherSettings.saveUnit(unit)
        viewModelScope.launch {
            refreshBadge(selectedDate.value, unit)
            requestCloudSync()
        }
    }

    fun updateServiceAreaDraft(value: String) {
        serviceAreaDraft.value = value
    }

    fun selectServiceArea(city: String) {
        val next = ServiceArea.normalize(city)
        val unchanged = next == serviceArea.value
        weatherSettings.saveServiceArea(next)
        serviceArea.value = next
        serviceAreaDraft.value = next
        if (unchanged && snowfallComparison.value != null) return
        snowfallComparison.value = null
        snowfallError.value = null
        loadSnowfall(forceRefresh = true)
        loadForecast(forceRefresh = true)
        requestCloudSync()
    }

    fun saveServiceArea() {
        selectServiceArea(serviceAreaDraft.value)
    }

    fun loadSnowfall(forceRefresh: Boolean = false) {
        val location = ServiceArea.normalize(serviceArea.value)
        viewModelScope.launch {
            snowfallLoading.value = true
            snowfallError.value = null
            try {
                val comparison = withContext(Dispatchers.IO) {
                    snowfallRepository.loadComparison(location, snowfallDate.value, forceRefresh)
                }
                snowfallComparison.value = comparison
                refreshBadge(selectedDate.value, snowUnit.value)
            } catch (error: Exception) {
                snowfallError.value = error.message ?: "Could not load snowfall."
                snowfallComparison.value = null
            } finally {
                snowfallLoading.value = false
            }
        }
    }

    fun loadForecast(forceRefresh: Boolean = false) {
        if (!forceRefresh && cityForecast.value != null && forecastError.value == null) return
        val location = ServiceArea.normalize(serviceArea.value)
        viewModelScope.launch {
            forecastLoading.value = true
            forecastError.value = null
            try {
                cityForecast.value = withContext(Dispatchers.IO) {
                    forecastRepository.load(location)
                }
            } catch (error: Exception) {
                forecastError.value = error.message ?: "Could not load the city forecast."
                cityForecast.value = null
            } finally {
                forecastLoading.value = false
            }
        }
    }

    fun signInCloud(email: String, password: String) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { syncRepository.signIn(email, password) }
                refreshPrefsFromStore()
                snackbar.value = "Signed in and synced."
            } catch (error: Exception) {
                snackbar.value = error.message ?: "Could not sign in."
            }
        }
    }

    fun signUpCloud(email: String, password: String) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { syncRepository.signUp(email, password) }
                refreshPrefsFromStore()
                snackbar.value = "Account ready and synced."
            } catch (error: Exception) {
                snackbar.value = error.message ?: "Could not create account."
            }
        }
    }

    fun syncCloudNow() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { syncRepository.syncNow() }
                refreshPrefsFromStore()
                snackbar.value = "Cloud sync complete."
            } catch (error: Exception) {
                snackbar.value = error.message ?: "Cloud sync failed."
            }
        }
    }

    fun signOutCloud() {
        syncRepository.signOut()
        snackbar.value = "Signed out. Local data stays on this device."
    }

    fun signInCloudWithBiometrics() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { syncRepository.signInWithBiometrics() }
                refreshPrefsFromStore()
                snackbar.value = "Signed in with biometrics."
            } catch (error: Exception) {
                snackbar.value = error.message ?: "Biometric sign-in failed."
            }
        }
    }

    fun setBiometricSignInEnabled(enabled: Boolean) {
        syncRepository.setBiometricSignInEnabled(enabled)
    }

    fun setAppLockEnabled(enabled: Boolean) {
        syncRepository.setAppLockEnabled(enabled)
    }

    private fun requestCloudSync() {
        viewModelScope.launch(Dispatchers.IO) {
            syncRepository.syncIfSignedIn()
            withContext(Dispatchers.Main) { refreshPrefsFromStore() }
        }
    }

    private fun refreshPrefsFromStore() {
        snowUnit.value = weatherSettings.unit()
        serviceArea.value = weatherSettings.serviceArea()
        if (serviceAreaDraft.value.isBlank() || serviceAreaDraft.value == ServiceArea.DEFAULT_LABEL) {
            serviceAreaDraft.value = weatherSettings.serviceArea()
        }
    }

    private suspend fun refreshBadge(date: String, unit: SnowUnit) {
        val cached = withContext(Dispatchers.IO) {
            snowfallRepository.peekCachedDaily(serviceArea.value, date)
        }
        snowfallBadge.value = if (cached == null) {
            "Snowfall"
        } else {
            "❄ ${SnowfallMath.formatAmount(cached, unit)}"
        }
    }

    companion object {
        fun factory(app: SnowPlowRouteApp): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SnowPlowViewModel(
                        repository = app.repository,
                        photoStorage = app.photoStorage,
                        snowfallRepository = app.snowfallRepository,
                        forecastRepository = app.forecastRepository,
                        weatherSettings = app.weatherSettings,
                        syncRepository = app.syncRepository,
                        sessionStore = app.sessionStore,
                    ) as T
                }
            }
    }
}

private data class Quint<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
