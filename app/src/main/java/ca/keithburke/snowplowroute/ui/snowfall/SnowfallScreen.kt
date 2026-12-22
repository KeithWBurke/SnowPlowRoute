package ca.keithburke.snowplowroute.ui.snowfall

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.keithburke.snowplowroute.domain.CityForecast
import ca.keithburke.snowplowroute.domain.DateFormats
import ca.keithburke.snowplowroute.domain.ForecastSlot
import ca.keithburke.snowplowroute.domain.HourlySnowPoint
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
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun SnowfallScreen(state: SnowPlowUiState, viewModel: SnowPlowViewModel) {
    var month by remember(state.snowfallDate) {
        mutableStateOf(YearMonth.from(DateFormats.parse(state.snowfallDate)))
    }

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
        AppCard {
            Text("Local Snowfall", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            CityPicker(
                selectedCity = state.serviceArea,
                draft = state.serviceAreaDraft,
                onDraftChange = viewModel::updateServiceAreaDraft,
                onSelect = viewModel::selectServiceArea,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = state.snowfallComparison?.let { "Station ${it.stationName}" }
                    ?: "Nearest Environment Canada station",
                color = TextMuted,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UnitChip("cm", state.snowUnit == SnowUnit.CM) { viewModel.setSnowUnit(SnowUnit.CM) }
                UnitChip("in", state.snowUnit == SnowUnit.INCH) { viewModel.setSnowUnit(SnowUnit.INCH) }
            }
        }

        ForecastSection(
            forecast = state.cityForecast,
            loading = state.forecastLoading,
            error = state.forecastError,
            unit = state.snowUnit,
            onRetry = { viewModel.loadForecast(forceRefresh = true) },
        )

        AppCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TruckOutlinedButton("◀", { month = month.minusMonths(1) }, modifier = Modifier.weight(0.7f))
                Text(
                    DateFormats.displayMonth(month),
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1.6f),
                    fontSize = 18.sp,
                )
                TruckOutlinedButton("▶", { month = month.plusMonths(1) }, modifier = Modifier.weight(0.7f))
            }
            Spacer(Modifier.height(8.dp))
            MonthCalendar(
                month = month,
                selectedDate = state.snowfallDate,
                onSelect = { viewModel.setSnowfallDate(it) },
            )
        }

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
private fun MonthCalendar(
    month: YearMonth,
    selectedDate: String,
    onSelect: (String) -> Unit,
) {
    val firstDay = month.atDay(1)
    val startOffset = firstDay.dayOfWeek.value % 7
    val days = month.lengthOfMonth()
    val cells = startOffset + days
    val rows = (cells + 6) / 7
    Column {
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { label ->
                Text(
                    label,
                    color = TextMuted,
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        repeat(rows) { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(7) { col ->
                    val index = row * 7 + col
                    val day = index - startOffset + 1
                    if (day in 1..days) {
                        val date = DateFormats.format(LocalDate.of(month.year, month.month, day))
                        val selected = date == selectedDate
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .background(if (selected) PrimaryBlue else SlateCard, RoundedCornerShape(10.dp))
                                .border(1.dp, if (selected) PrimaryBlue else CardBorder, RoundedCornerShape(10.dp))
                                .clickable { onSelect(date) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("$day", color = TextPrimary, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                        }
                    } else {
                        Spacer(Modifier.weight(1f).height(48.dp))
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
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
    AppCard {
        Text("Hourly Snowfall", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Amount per hour", color = TextMuted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        if (!comparison.hourlyAvailable) {
            Text(comparison.hourlyNote ?: SnowfallMath.HOURLY_UNAVAILABLE, color = WarningAmber)
        } else {
            HourlySnowChart(points = comparison.hourlyCumulative, unit = unit)
        }
    }
}

@Composable
private fun SnowCard(title: String, subtitle: String, value: String, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier) {
        Text(title, color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = CostGreen, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = TextMuted, fontSize = 12.sp)
    }
}

@Composable
private fun HourlySnowChart(points: List<HourlySnowPoint>, unit: SnowUnit) {
    var selected by remember { mutableStateOf<HourlySnowPoint?>(null) }
    val maxHourlyCm = points.maxOfOrNull { it.hourlyCm } ?: 0.0
    val scale = remember(maxHourlyCm, unit) { SnowfallMath.hourlyChartScale(maxHourlyCm, unit) }
    val axisWidth = 56.dp
    val chartHeight = 220.dp
    val gridColor = CardBorder.copy(alpha = 0.9f)
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(chartHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .width(axisWidth)
                .fillMaxHeight()
                .padding(end = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            scale.ticks.asReversed().forEach { tick ->
                Text(
                    text = SnowfallMath.formatAxisTick(tick, unit),
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        if (points.isEmpty()) return@detectTapGestures
                        val slot = size.width / points.size
                        val index = (offset.x / slot).toInt().coerceIn(0, points.lastIndex)
                        selected = points[index]
                    }
                },
        ) {
            val slot = size.width / points.size.coerceAtLeast(1)
            val plotHeight = size.height
            scale.ticks.forEach { tick ->
                val y = plotHeight - ((tick / scale.maxDisplay) * plotHeight).toFloat()
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.5f,
                    pathEffect = dash,
                )
            }
            drawLine(
                color = TextMuted,
                start = Offset(0f, 0f),
                end = Offset(0f, plotHeight),
                strokeWidth = 2f,
            )
            points.forEachIndexed { index, point ->
                val displayValue = SnowfallMath.convert(point.hourlyCm, unit)
                val barHeight = ((displayValue / scale.maxDisplay) * plotHeight).toFloat()
                val left = index * slot + slot * 0.18f
                val width = slot * 0.64f
                drawRect(
                    color = if (selected?.hour == point.hour) CostGreen else PrimaryBlue,
                    topLeft = Offset(left, plotHeight - barHeight),
                    size = Size(width, barHeight.coerceAtLeast(if (point.hourlyCm > 0.0) 2f else 0f)),
                )
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.width(axisWidth))
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(0, 6, 12, 18, 23).forEach { hour ->
                Text(SnowfallMath.hourLabel(hour), color = TextMuted, fontSize = 11.sp)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    val inspected = selected ?: points.maxByOrNull { it.hourlyCm } ?: points.firstOrNull()
    if (inspected != null) {
        Text(
            text = "${SnowfallMath.hourLabel(inspected.hour)} · ${SnowfallMath.formatAmount(inspected.hourlyCm, unit)}",
            color = TextPrimary,
            fontSize = 14.sp,
        )
        Text("Tap a bar to inspect snowfall for that hour.", color = TextMuted, fontSize = 12.sp)
    }
}
