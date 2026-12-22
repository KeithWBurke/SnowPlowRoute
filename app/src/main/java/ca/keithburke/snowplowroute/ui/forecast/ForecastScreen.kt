package ca.keithburke.snowplowroute.ui.forecast

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.keithburke.snowplowroute.ui.SnowPlowUiState
import ca.keithburke.snowplowroute.ui.SnowPlowViewModel
import ca.keithburke.snowplowroute.ui.theme.TextMuted

@Composable
fun ForecastScreen(state: SnowPlowUiState, viewModel: SnowPlowViewModel) {
    var showCityPicker by remember { mutableStateOf(false) }

    LaunchedEffect(state.serviceArea) {
        if (state.cityForecast == null && !state.forecastLoading && state.forecastError == null) {
            viewModel.loadForecast()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CityAndUnitRow(
            city = state.serviceArea,
            unit = state.snowUnit,
            onCityClick = {
                viewModel.updateServiceAreaDraft(state.serviceArea)
                showCityPicker = true
            },
            onUnitChange = viewModel::setSnowUnit,
            temperatureUnits = true,
            onRefresh = { viewModel.loadForecast(forceRefresh = true) },
        )
        ForecastSection(
            forecast = state.cityForecast,
            loading = state.forecastLoading,
            error = state.forecastError,
            unit = state.snowUnit,
            onRetry = { viewModel.loadForecast(forceRefresh = true) },
        )
        Text(
            text = "Forecast: Open-Meteo (Environment Canada GEM for Canada)",
            color = TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 8.dp),
        )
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
