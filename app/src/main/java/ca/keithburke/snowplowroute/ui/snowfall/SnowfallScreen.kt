package ca.keithburke.snowplowroute.ui.snowfall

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.keithburke.snowplowroute.domain.DateFormats
import ca.keithburke.snowplowroute.domain.SnowUnit
import ca.keithburke.snowplowroute.domain.SnowfallComparison
import ca.keithburke.snowplowroute.domain.SnowfallMath
import ca.keithburke.snowplowroute.ui.SnowPlowUiState
import ca.keithburke.snowplowroute.ui.SnowPlowViewModel
import ca.keithburke.snowplowroute.ui.components.AppCard
import ca.keithburke.snowplowroute.ui.components.TruckButton
import ca.keithburke.snowplowroute.ui.components.TruckOutlinedButton
import ca.keithburke.snowplowroute.ui.forecast.CityAndUnitRow
import ca.keithburke.snowplowroute.ui.forecast.CityPickerDialog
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
        CityPickerDialog(
            selectedCity = state.serviceArea,
            draft = state.serviceAreaDraft,
            onDraftChange = viewModel::updateServiceAreaDraft,
            onSelect = { city ->
                viewModel.selectServiceArea(city)
                showCityPicker = false
            },
            onDismiss = {
                showCityPicker = false
                viewModel.updateServiceAreaDraft(state.serviceArea)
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
