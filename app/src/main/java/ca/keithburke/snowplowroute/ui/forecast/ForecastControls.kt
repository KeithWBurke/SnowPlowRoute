package ca.keithburke.snowplowroute.ui.forecast

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.keithburke.snowplowroute.domain.CityForecast
import ca.keithburke.snowplowroute.domain.ForecastSlot
import ca.keithburke.snowplowroute.domain.RollingForecast
import ca.keithburke.snowplowroute.domain.ServiceArea
import ca.keithburke.snowplowroute.domain.SnowUnit
import ca.keithburke.snowplowroute.domain.SnowfallMath
import ca.keithburke.snowplowroute.ui.components.AppCard
import ca.keithburke.snowplowroute.ui.components.TruckButton
import ca.keithburke.snowplowroute.ui.theme.CardBorder
import ca.keithburke.snowplowroute.ui.theme.CostGreen
import ca.keithburke.snowplowroute.ui.theme.PrimaryBlue
import ca.keithburke.snowplowroute.ui.theme.SlateCard
import ca.keithburke.snowplowroute.ui.theme.TextMuted
import ca.keithburke.snowplowroute.ui.theme.TextPrimary
import ca.keithburke.snowplowroute.ui.theme.WarningAmber

@Composable
fun CityAndUnitRow(
    city: String,
    unit: SnowUnit,
    onCityClick: () -> Unit,
    onUnitChange: (SnowUnit) -> Unit,
    temperatureUnits: Boolean = false,
    onRefresh: (() -> Unit)? = null,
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
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (temperatureUnits) {
                UnitChip("°C", unit == SnowUnit.CM) { onUnitChange(SnowUnit.CM) }
                UnitChip("°F", unit == SnowUnit.INCH) { onUnitChange(SnowUnit.INCH) }
            } else {
                UnitChip("cm", unit == SnowUnit.CM) { onUnitChange(SnowUnit.CM) }
                UnitChip("in", unit == SnowUnit.INCH) { onUnitChange(SnowUnit.INCH) }
            }
            if (onRefresh != null) {
                Text(
                    text = "↻",
                    color = TextMuted,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable(onClick = onRefresh)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
fun CityPickerDialog(
    selectedCity: String,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose city") },
        text = {
            CityPicker(
                selectedCity = selectedCity,
                draft = draft,
                onDraftChange = onDraftChange,
                onSelect = onSelect,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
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
fun ForecastSection(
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
            CurrentTemperatureStrip(forecast, unit)
            AppCard {
                Text("Upcoming forecast", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                forecast.slots.forEach { slot ->
                    ForecastSlotRow(slot, unit)
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun CurrentTemperatureStrip(forecast: CityForecast, unit: SnowUnit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SlateCard, RoundedCornerShape(12.dp))
            .border(1.dp, PrimaryBlue, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(forecast.current.icon, fontSize = 16.sp, maxLines = 1)
        Text("Now", color = TextMuted, fontSize = 13.sp, maxLines = 1)
        Text(
            text = RollingForecast.formatTemperature(forecast.current.temperatureC, unit),
            color = TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = forecast.current.condition,
            color = TextPrimary,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        forecast.current.feelsLikeC?.let {
            Text(
                text = "Feels ${RollingForecast.formatTemperature(it, unit)}",
                color = TextMuted,
                fontSize = 13.sp,
                maxLines = 1,
            )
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
