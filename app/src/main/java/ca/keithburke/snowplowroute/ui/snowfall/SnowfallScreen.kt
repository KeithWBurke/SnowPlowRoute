package ca.keithburke.snowplowroute.ui.snowfall

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.keithburke.snowplowroute.domain.CityForecast
import ca.keithburke.snowplowroute.domain.DateFormats
import ca.keithburke.snowplowroute.domain.ForecastSlot
import ca.keithburke.snowplowroute.domain.RollingForecast
import ca.keithburke.snowplowroute.domain.ServiceArea
import ca.keithburke.snowplowroute.domain.SnowUnit
import ca.keithburke.snowplowroute.domain.SnowfallComparison
import ca.keithburke.snowplowroute.domain.SnowfallMath
import ca.keithburke.snowplowroute.ui.SnowPlowUiState
import ca.keithburke.snowplowroute.ui.SnowPlowViewModel
import ca.keithburke.snowplowroute.ui.components.AppCard
import ca.keithburke.snowplowroute.ui.components.TruckButton
import ca.keithburke.snowplowroute.ui.components.TruckOutlinedButton
import ca.keithburke.snowplowroute.ui.theme.CardBorder
import ca.keithburke.snowplowroute.ui.theme.CostGreen
import ca.keithburke.snowplowroute.ui.theme.PrimaryBlue
import ca.keithburke.snowplowroute.ui.theme.SlateCard
import ca.keithburke.snowplowroute.ui.theme.SuccessGreen
import ca.keithburke.snowplowroute.ui.theme.TextMuted
import ca.keithburke.snowplowroute.ui.theme.TextPrimary
import ca.keithburke.snowplowroute.ui.theme.WarningAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnowfallScreen(state: SnowPlowUiState, viewModel: SnowPlowViewModel) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }

    LaunchedEffect(state.serviceArea, state.snowfallDate) {
        if (state.snowfallComparison == null && !state.snowfallLoading && state.snowfallError == null) {
            viewModel.loadSnowfall()
        }
        if (state.cityForecast == null && !state.forecastLoading && state.forecastError == null) {
            viewModel.loadForecast()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SnowfallDateRow(
            selectedDate = state.snowfallDate,
            onPrevious = { viewModel.shiftSnowfallDate(-1) },
            onNext = { viewModel.shiftSnowfallDate(1) },
            onOpenPicker = { showDatePicker = true },
            onToday = { viewModel.setSnowfallDate(DateFormats.today()) },
        )

        CityAndUnitRow(
            city = state.serviceArea,
            unit = state.snowUnit,
            onCityClick = {
                viewModel.updateServiceAreaDraft(state.serviceArea)
                showCityPicker = true
            },
            onUnitChange = viewModel::setSnowUnit,
        )

        ForecastSection(
            forecast = state.cityForecast,
            loading = state.forecastLoading,
            error = state.forecastError,
            unit = state.snowUnit,
            onRetry = { viewModel.loadForecast(forceRefresh = true) },
        )

        when {
            state.snowfallLoading -> {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = PrimaryBlue, modifier = Modifier.size(28.dp))
                        Text("Loading snowfall for ${state.snowfallDate}…", color = TextPrimary)
                    }
                }
            }
            state.snowfallError != null -> {
                AppCard(borderColor = WarningAmber) {
                    Text(state.snowfallError, color = WarningAmber, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    TruckButton("Retry", { viewModel.loadSnowfall(forceRefresh = true) }, modifier = Modifier.fillMaxWidth())
                }
            }
            state.snowfallComparison != null -> {
                ComparisonSection(state.snowfallComparison, state.snowUnit)
            }
        }

        Text(
            text = SnowfallMath.ECCC_ATTRIBUTION,
            color = TextMuted,
            fontSize = 12.sp,
        )
        Text(
            text = "Forecast: Open-Meteo (Environment Canada GEM for Canada)",
            color = TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 24.dp),
        )
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = DateFormats.utcMillis(state.snowfallDate))
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { viewModel.setSnowfallDate(DateFormats.fromUtcMillis(it)) }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showCityPicker) {
        AlertDialog(
            onDismissRequest = {
                showCityPicker = false
                viewModel.updateServiceAreaDraft(state.serviceArea)
            },
            title = { Text("Choose city") },
            text = {
                CityPicker(
                    selectedCity = state.serviceArea,
                    draft = state.serviceAreaDraft,
                    onDraftChange = viewModel::updateServiceAreaDraft,
                    onSelect = { city ->
                        viewModel.selectServiceArea(city)
                        showCityPicker = false
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showCityPicker = false
                    viewModel.updateServiceAreaDraft(state.serviceArea)
                }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun SnowfallDateRow(
    selectedDate: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenPicker: () -> Unit,
    onToday: () -> Unit,
) {
    val viewingPast = selectedDate < DateFormats.today()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TruckOutlinedButton("◀", onPrevious, modifier = Modifier.weight(0.7f))
        TruckButton(
            text = "${DateFormats.displayDate(selectedDate)} ▾",
            onClick = onOpenPicker,
            modifier = Modifier.weight(2.2f),
        )
        TruckOutlinedButton("▶", onNext, modifier = Modifier.weight(0.7f))
        if (viewingPast) {
            FilterChip(
                selected = false,
                onClick = onToday,
                label = { Text("Today", fontWeight = FontWeight.Bold) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = SlateCard,
                    labelColor = TextPrimary,
                ),
            )
        }
    }
}

@Composable
private fun CityAndUnitRow(
    city: String,
    unit: SnowUnit,
    onCityClick: () -> Unit,
    onUnitChange: (SnowUnit) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$city ▾",
            color = TextMuted,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clickable(onClick = onCityClick)
                .padding(vertical = 6.dp, horizontal = 2.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            UnitChip("cm", unit == SnowUnit.CM) { onUnitChange(SnowUnit.CM) }
            UnitChip("in", unit == SnowUnit.INCH) { onUnitChange(SnowUnit.INCH) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CityPicker(
    selectedCity: String,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val query = if (expanded) draft else selectedCity
    val typingCustom = expanded && draft.trim() != selectedCity
    val matches = if (typingCustom) ServiceArea.filterCities(draft) else ServiceArea.POPULAR_CITIES
    val typedCity = draft.trim()
    val showCustom = typingCustom && typedCity.isNotBlank() && ServiceArea.matchPopularCity(typedCity) == null

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = query,
            onValueChange = {
                onDraftChange(it)
                expanded = true
            },
            label = { Text("City") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            singleLine = true,
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = {
            expanded = false
            onDraftChange(selectedCity)
        }) {
            matches.forEach { city ->
                DropdownMenuItem(
                    text = { Text(city.label) },
                    onClick = {
                        onSelect(city.label)
                        expanded = false
                    },
                )
            }
            if (showCustom) {
                DropdownMenuItem(
                    text = { Text("Use “$typedCity”") },
                    onClick = {
                        onSelect(typedCity)
                        expanded = false
                    },
                )
            } else if (matches.isEmpty()) {
                DropdownMenuItem(
                    text = { Text(ServiceArea.OTHER_CITY_LABEL) },
                    onClick = { expanded = true },
                    enabled = false,
                )
            }
        }
    }
}

@Composable
private fun ForecastSection(
    forecast: CityForecast?,
    loading: Boolean,
    error: String?,
    unit: SnowUnit,
    onRetry: () -> Unit,
) {
    when {
        loading && forecast == null -> {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = PrimaryBlue, modifier = Modifier.size(28.dp))
                    Text("Loading current temperature and forecast…", color = TextPrimary)
                }
            }
        }
        error != null && forecast == null -> {
            AppCard(borderColor = WarningAmber) {
                Text(error, color = WarningAmber, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                TruckButton("Retry forecast", onRetry, modifier = Modifier.fillMaxWidth())
            }
        }
        forecast != null -> {
            AppCard(borderColor = PrimaryBlue) {
                Text("Current Temperature", color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${forecast.current.icon}  ${RollingForecast.formatTemperature(forecast.current.temperatureC, unit)}",
                    color = TextPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(forecast.current.condition, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                forecast.current.feelsLikeC?.let {
                    Text(
                        "Feels like ${RollingForecast.formatTemperature(it, unit)}",
                        color = TextMuted,
                        fontSize = 13.sp,
                    )
                }
            }
            AppCard {
                Text("Upcoming forecast", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                forecast.slots.forEach { slot ->
                    ForecastSlotRow(slot, unit)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun ForecastSlotRow(slot: ForecastSlot, unit: SnowUnit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SlateCard, RoundedCornerShape(12.dp))
            .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(slot.icon, fontSize = 22.sp)
        Column(modifier = Modifier.weight(1f)) {
            Text(slot.label, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(slot.condition, color = TextMuted, fontSize = 13.sp)
            val extras = buildList {
                if (slot.snowfallCm > 0.0) add("Snow ${SnowfallMath.formatAmount(slot.snowfallCm, unit)}")
                if (slot.precipProbability > 0) add("${slot.precipProbability}% precip")
            }
            if (extras.isNotEmpty()) {
                Text(extras.joinToString(" · "), color = WarningAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(
            RollingForecast.formatTemperature(slot.temperatureC, unit),
            color = CostGreen,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
        )
    }
}

@Composable
private fun UnitChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontWeight = FontWeight.Bold) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = PrimaryBlue,
            selectedLabelColor = Color.White,
            containerColor = SlateCard,
            labelColor = TextPrimary,
        ),
    )
}

@Composable
private fun ComparisonSection(comparison: SnowfallComparison, unit: SnowUnit) {
    AppCard(borderColor = SuccessGreen) {
        Text(comparison.stationName, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Station ${comparison.climateIdentifier} · ${comparison.selectedDate}", color = TextMuted, fontSize = 13.sp)
        if (comparison.fromCache) {
            Text("Loaded from local cache", color = CostGreen, fontSize = 12.sp)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        SnowCard(
            title = "This Year",
            subtitle = comparison.selectedDate,
            value = SnowfallMath.formatAmount(comparison.thisYear?.dailySnowCm, unit),
            modifier = Modifier.weight(1f),
        )
        SnowCard(
            title = "Last Year",
            subtitle = DateFormats.sameDateLastYear(comparison.selectedDate),
            value = SnowfallMath.formatAmount(comparison.lastYear?.dailySnowCm, unit),
            modifier = Modifier.weight(1f),
        )
    }
    SnowCard(
        title = "Historical Average",
        subtitle = comparison.climatology?.let { "${it.sampleYears} prior years on this date" } ?: "No baseline yet",
        value = SnowfallMath.formatAmount(comparison.climatology?.meanCm, unit),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SnowCard(title: String, subtitle: String, value: String, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier) {
        Text(title, color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = CostGreen, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = TextMuted, fontSize = 12.sp)
    }
}
