package ca.keithburke.snowplowroute.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ca.keithburke.snowplowroute.SnowPlowRouteApp
import ca.keithburke.snowplowroute.data.SnowPlowRepository
import ca.keithburke.snowplowroute.data.backup.BackupCodec
import ca.keithburke.snowplowroute.data.photo.PhotoStorage
import ca.keithburke.snowplowroute.data.weather.GeoMetSnowfallRepository
import ca.keithburke.snowplowroute.data.weather.WeatherSettingsStore
import ca.keithburke.snowplowroute.domain.AppTab
import ca.keithburke.snowplowroute.domain.Customer
import ca.keithburke.snowplowroute.domain.CustomerFormState
import ca.keithburke.snowplowroute.domain.DateFormats
import ca.keithburke.snowplowroute.domain.DayReport
import ca.keithburke.snowplowroute.domain.RouteCalculator
import ca.keithburke.snowplowroute.domain.RouteStopUi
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
    val snowfallCustomerId: String? = null,
    val snowfallDate: String = DateFormats.today(),
    val snowfallComparison: SnowfallComparison? = null,
    val snowfallLoading: Boolean = false,
    val snowfallError: String? = null,
    val snowUnit: SnowUnit = SnowUnit.CM,
    val locationOverrideDraft: String = "",
    val snowfallBadges: Map<String, String> = emptyMap(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class SnowPlowViewModel(
    private val repository: SnowPlowRepository,
    private val photoStorage: PhotoStorage,
    private val snowfallRepository: GeoMetSnowfallRepository,
    private val weatherSettings: WeatherSettingsStore,
) : ViewModel() {

    private val tab = MutableStateFlow(AppTab.Customers)
    private val form = MutableStateFlow(CustomerFormState())
    private val editingId = MutableStateFlow<String?>(null)
    private val selectedDate = MutableStateFlow(DateFormats.today())
    private val snackbar = MutableStateFlow<String?>(null)
    private val snowfallCustomerId = MutableStateFlow<String?>(null)
    private val snowfallDate = MutableStateFlow(DateFormats.today())
    private val snowfallComparison = MutableStateFlow<SnowfallComparison?>(null)
    private val snowfallLoading = MutableStateFlow(false)
    private val snowfallError = MutableStateFlow<String?>(null)
    private val snowUnit = MutableStateFlow(weatherSettings.unit())
    private val locationOverrideDraft = MutableStateFlow("")
    private val snowfallBadges = MutableStateFlow<Map<String, String>>(emptyMap())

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
        combine(routeStops, savedReport, snackbar, snowfallCustomerId, snowfallDate) { r, s, n, cid, sd ->
            Quint(r, s, n, cid, sd)
        },
        combine(snowfallComparison, snowfallLoading, snowfallError, snowUnit, locationOverrideDraft) { cmp, loading, err, unit, override ->
            Quint(cmp, loading, err, unit, override)
        },
        snowfallBadges,
    ) { first, second, third, badges ->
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
            snowfallCustomerId = second.d,
            snowfallDate = second.e,
            snowfallComparison = third.a,
            snowfallLoading = third.b,
            snowfallError = third.c,
            snowUnit = third.d,
            locationOverrideDraft = third.e,
            snowfallBadges = badges,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SnowPlowUiState())

    init {
        viewModelScope.launch {
            combine(customers, selectedDate, snowUnit) { list, date, unit -> Triple(list, date, unit) }
                .collect { (list, date, unit) -> refreshBadges(list, date, unit) }
        }
        viewModelScope.launch {
            customers.collect { list ->
                if (snowfallCustomerId.value == null && list.isNotEmpty()) {
                    selectSnowfallCustomer(list.first().id)
                }
            }
        }
    }

    fun selectTab(next: AppTab) {
        tab.value = next
        if (next == AppTab.Snowfall) {
            loadSnowfall()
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
        }
    }

    fun deleteCustomer(id: String) {
        viewModelScope.launch {
            repository.deleteCustomer(id)
            if (editingId.value == id) cancelEdit()
            if (snowfallCustomerId.value == id) snowfallCustomerId.value = null
            snackbar.value = "Customer deleted."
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
        }
    }

    fun toggleCompleted(stop: RouteStopUi) {
        viewModelScope.launch {
            repository.updateStop(stop.stop.copy(completed = !stop.stop.completed))
        }
    }

    fun setPlowCount(stop: RouteStopUi, count: Int) {
        viewModelScope.launch { repository.updateStop(stop.stop.copy(plowCount = count)) }
    }

    fun setSaltCount(stop: RouteStopUi, count: Int) {
        viewModelScope.launch { repository.updateStop(stop.stop.copy(saltCount = count)) }
    }

    fun moveStop(stop: RouteStopUi, direction: Int) {
        viewModelScope.launch { repository.moveStop(stop.stop.date, stop.stop.customerId, direction) }
    }

    fun removeStop(stop: RouteStopUi) {
        viewModelScope.launch {
            repository.removeStop(stop.stop.date, stop.stop.customerId)
            snackbar.value = "Removed from today's route."
        }
    }

    fun savePhotoFromUri(customerId: String, uri: Uri) {
        viewModelScope.launch {
            try {
                val path = withContext(Dispatchers.IO) {
                    photoStorage.saveCompressedJpeg(uri, selectedDate.value, customerId)
                }
                repository.attachPhoto(selectedDate.value, customerId, path)
                snackbar.value = "Photo saved."
            } catch (error: Exception) {
                snackbar.value = error.message ?: "Could not save photo."
            }
        }
    }

    fun savePhotoFromFile(customerId: String, file: File) {
        viewModelScope.launch {
            try {
                val path = withContext(Dispatchers.IO) {
                    photoStorage.saveCompressedJpeg(file, selectedDate.value, customerId)
                }
                repository.attachPhoto(selectedDate.value, customerId, path)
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
        }
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        repository.exportBackupJson()
    }

    fun importBackupJson(raw: String) {
        viewModelScope.launch {
            try {
                val snapshot = withContext(Dispatchers.Default) { BackupCodec.decode(raw) }
                withContext(Dispatchers.IO) { repository.importBackup(snapshot) }
                snackbar.value = "Backup imported."
            } catch (error: Exception) {
                snackbar.value = error.message ?: "Could not import backup."
            }
        }
    }

    fun consumeSnackbar() {
        snackbar.value = null
    }

    fun showMessage(message: String) {
        snackbar.value = message
    }

    fun openSnowfall(customerId: String, date: String = selectedDate.value) {
        selectSnowfallCustomer(customerId)
        snowfallDate.value = date
        tab.value = AppTab.Snowfall
        loadSnowfall()
    }

    fun selectSnowfallCustomer(customerId: String) {
        snowfallCustomerId.value = customerId
        locationOverrideDraft.value = weatherSettings.locationOverride(customerId)
        snowfallComparison.value = null
        snowfallError.value = null
    }

    fun setSnowfallDate(date: String) {
        snowfallDate.value = date
        loadSnowfall()
    }

    fun setSnowUnit(unit: SnowUnit) {
        snowUnit.value = unit
        weatherSettings.saveUnit(unit)
        viewModelScope.launch {
            refreshBadges(customers.value, selectedDate.value, unit)
        }
    }

    fun updateLocationOverrideDraft(value: String) {
        locationOverrideDraft.value = value
    }

    fun saveLocationOverride() {
        val customerId = snowfallCustomerId.value ?: return
        weatherSettings.saveLocationOverride(customerId, locationOverrideDraft.value)
        snackbar.value = "Location override saved."
        loadSnowfall(forceRefresh = true)
    }

    fun loadSnowfall(forceRefresh: Boolean = false) {
        val customer = customers.value.firstOrNull { it.id == snowfallCustomerId.value }
            ?: customers.value.firstOrNull()
        if (customer == null) {
            snowfallError.value = "Add a customer to look up property snowfall."
            return
        }
        if (snowfallCustomerId.value == null) {
            snowfallCustomerId.value = customer.id
            locationOverrideDraft.value = weatherSettings.locationOverride(customer.id)
        }
        val location = weatherSettings.locationOverride(customer.id).ifBlank { customer.address }
        if (location.isBlank()) {
            snowfallError.value = "This customer has no address. Add an address or a location override."
            snowfallComparison.value = null
            return
        }
        viewModelScope.launch {
            snowfallLoading.value = true
            snowfallError.value = null
            try {
                val comparison = withContext(Dispatchers.IO) {
                    snowfallRepository.loadComparison(location, snowfallDate.value, forceRefresh)
                }
                snowfallComparison.value = comparison
                refreshBadges(customers.value, selectedDate.value, snowUnit.value)
            } catch (error: Exception) {
                snowfallError.value = error.message ?: "Could not load snowfall."
                snowfallComparison.value = null
            } finally {
                snowfallLoading.value = false
            }
        }
    }

    private suspend fun refreshBadges(list: List<Customer>, date: String, unit: SnowUnit) {
        val badges = withContext(Dispatchers.IO) {
            list.associate { customer ->
                val location = weatherSettings.locationOverride(customer.id).ifBlank { customer.address }
                val cached = if (location.isBlank()) null else snowfallRepository.peekCachedDaily(location, date)
                customer.id to if (cached == null) {
                    "Snowfall"
                } else {
                    "❄ ${SnowfallMath.formatAmount(cached, unit)}"
                }
            }
        }
        snowfallBadges.value = badges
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
                        weatherSettings = app.weatherSettings,
                    ) as T
                }
            }
    }
}

private data class Quint<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
