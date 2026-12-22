package ca.keithburke.snowplowroute.ui.route

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ca.keithburke.snowplowroute.data.photo.MmsPhotoShare
import ca.keithburke.snowplowroute.data.photo.PhotoStorage
import ca.keithburke.snowplowroute.domain.DateFormats
import ca.keithburke.snowplowroute.domain.DayReportGenerator
import ca.keithburke.snowplowroute.domain.RouteStopUi
import ca.keithburke.snowplowroute.ui.SnowPlowUiState
import ca.keithburke.snowplowroute.ui.SnowPlowViewModel
import ca.keithburke.snowplowroute.ui.components.AppCard
import ca.keithburke.snowplowroute.ui.components.ConfirmDialog
import ca.keithburke.snowplowroute.ui.components.EmptyState
import ca.keithburke.snowplowroute.ui.components.TruckButton
import ca.keithburke.snowplowroute.ui.components.TruckOutlinedButton
import ca.keithburke.snowplowroute.ui.emailText
import ca.keithburke.snowplowroute.ui.shareText
import ca.keithburke.snowplowroute.ui.theme.CardBorder
import ca.keithburke.snowplowroute.ui.theme.CostGreen
import ca.keithburke.snowplowroute.ui.theme.DangerRed
import ca.keithburke.snowplowroute.ui.theme.PrimaryBlue
import ca.keithburke.snowplowroute.ui.theme.SlateBg
import ca.keithburke.snowplowroute.ui.theme.SlateCard
import ca.keithburke.snowplowroute.ui.theme.SuccessGreen
import ca.keithburke.snowplowroute.ui.theme.TextMuted
import ca.keithburke.snowplowroute.ui.theme.TextPrimary
import ca.keithburke.snowplowroute.ui.theme.WarningAmber
import coil.compose.AsyncImage
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyRouteScreen(
    state: SnowPlowUiState,
    viewModel: SnowPlowViewModel,
    photoStorage: PhotoStorage,
) {
    val context = LocalContext.current
    var showDatePicker by remember { mutableStateOf(false) }
    var showLoadDialog by remember { mutableStateOf(false) }
    var pendingRemove by remember { mutableStateOf<RouteStopUi?>(null) }
    var photoChooserFor by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCustomerId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRouteDate by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPhotoFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var viewerPath by remember { mutableStateOf<String?>(null) }
    var askDeletePhotos by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    var confirmDeletePhotos by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val customerId = pendingCustomerId ?: photoChooserFor
        val routeDate = pendingRouteDate ?: state.selectedDate
        photoChooserFor = null
        pendingCustomerId = null
        pendingRouteDate = null
        pendingPhotoFilePath = null
        if (uri != null && customerId != null) {
            viewModel.savePhotoFromUri(customerId, uri, routeDate)
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val path = pendingPhotoFilePath
        val customerId = pendingCustomerId
        val routeDate = pendingRouteDate ?: state.selectedDate
        val file = path?.let { File(it) }
        pendingCustomerId = null
        pendingRouteDate = null
        pendingPhotoFilePath = null
        if (success && file != null && file.exists() && file.length() > 0L && customerId != null) {
            viewModel.savePhotoFromFile(customerId, file, routeDate)
        } else {
            file?.delete()
            if (success) {
                viewModel.showMessage("The camera did not save a photo. Try again.")
            }
        }
    }
    fun launchCameraCapture() {
        val path = pendingPhotoFilePath
        if (path.isNullOrBlank()) {
            viewModel.showMessage("Could not prepare a camera file.")
            return
        }
        try {
            cameraLauncher.launch(photoStorage.uriForFile(File(path)))
        } catch (error: Exception) {
            pendingCustomerId = null
            pendingRouteDate = null
            pendingPhotoFilePath = null
            File(path).delete()
            viewModel.showMessage(error.message ?: "Could not open the camera app.")
        }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            pendingPhotoFilePath?.let { File(it).delete() }
            pendingCustomerId = null
            pendingRouteDate = null
            pendingPhotoFilePath = null
            viewModel.showMessage("Camera permission is required to take a proof photo.")
        }
    }
    val saveReportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        val report = state.savedReport ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        context.contentResolver.openOutputStream(uri)?.use { it.write(report.reportText.toByteArray()) }
        viewModel.showMessage("Report saved.")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TruckOutlinedButton("◀", { viewModel.shiftDate(-1) }, modifier = Modifier.weight(0.7f))
                TruckButton(
                    text = state.selectedDate,
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1.6f),
                )
                TruckOutlinedButton("▶", { viewModel.shiftDate(1) }, modifier = Modifier.weight(0.7f))
            }
            Spacer(Modifier.height(8.dp))
            TruckButton(
                text = "Load Customers",
                onClick = { showLoadDialog = true },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        AppCard(borderColor = SuccessGreen) {
            Text(
                text = "Day Total: ${DayReportGenerator.money(state.dayTotal)}",
                color = CostGreen,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Text("Only completed stops are included.", color = TextMuted, fontSize = 13.sp)
        }

        if (state.routeStops.isEmpty()) {
            EmptyState(
                title = "No stops for this day",
                body = "Tap Load Customers to add properties to ${state.selectedDate}.",
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.routeStops.forEach { stop ->
                    RouteStopCard(
                    stop = stop,
                    onToggle = { viewModel.toggleCompleted(stop) },
                    onMoveUp = { viewModel.moveStop(stop, -1) },
                    onMoveDown = { viewModel.moveStop(stop, 1) },
                    onPlow = { viewModel.setPlowCount(stop, it) },
                    onSalt = { viewModel.setSaltCount(stop, it) },
                    onAddPhoto = {
                        photoChooserFor = stop.stop.customerId
                    },
                    onViewPhoto = { stop.stop.photoPath?.let { viewerPath = it } },
                    onTextPhoto = {
                        val path = stop.stop.photoPath ?: return@RouteStopCard
                        try {
                            MmsPhotoShare.launch(
                                context = context,
                                photoStorage = photoStorage,
                                photoPath = path,
                                phoneNumber = stop.phone,
                                messageText = "Proof of service for ${stop.customerName} on ${stop.stop.date}",
                            )
                        } catch (error: Exception) {
                            viewModel.showMessage(error.message ?: "Could not attach the photo.")
                        }
                    },
                    onSharePhoto = {
                        val path = stop.stop.photoPath ?: return@RouteStopCard
                        try {
                            MmsPhotoShare.launch(
                                context = context,
                                photoStorage = photoStorage,
                                photoPath = path,
                                phoneNumber = stop.phone,
                                messageText = "Proof of service for ${stop.customerName} on ${stop.stop.date}",
                            )
                        } catch (error: Exception) {
                            viewModel.showMessage(error.message ?: "Could not share the photo.")
                        }
                    },
                    onRemove = { pendingRemove = stop },
                    )
                }
            }
        }

        TruckButton(
            text = "Complete Day & Save Report",
            onClick = {
                viewModel.completeDay {
                    askDeletePhotos = true
                }
            },
            modifier = Modifier.fillMaxWidth(),
            containerColor = SuccessGreen,
        )
        if (state.savedReport != null) {
            TruckOutlinedButton(
                text = "Open Saved Day Report",
                onClick = { showReport = true },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        TruckOutlinedButton(
            text = "Delete Photos for This Day",
            onClick = { confirmDeletePhotos = true },
            modifier = Modifier.fillMaxWidth(),
            contentColor = DangerRed,
        )
        Spacer(Modifier.height(24.dp))
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = DateFormats.utcMillis(state.selectedDate))
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { viewModel.setDate(DateFormats.fromUtcMillis(it)) }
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

    if (showLoadDialog) {
        LoadCustomersDialog(
            customers = state.customers,
            alreadyOnRoute = state.routeStops.map { it.stop.customerId }.toSet(),
            onDismiss = { showLoadDialog = false },
            onConfirm = { ids ->
                viewModel.loadCustomers(ids)
                showLoadDialog = false
            },
        )
    }

    photoChooserFor?.let { customerId ->
        AlertDialog(
            onDismissRequest = { photoChooserFor = null },
            title = { Text("Add Photo") },
            text = { Text("Take a proof-of-service photo or pick one from the gallery.") },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        val file = photoStorage.createCameraCaptureFile()
                        pendingCustomerId = customerId
                        pendingRouteDate = state.selectedDate
                        pendingPhotoFilePath = file.absolutePath
                        photoChooserFor = null
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            launchCameraCapture()
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    } catch (error: Exception) {
                        viewModel.showMessage(error.message ?: "Could not open the camera app.")
                    }
                }) { Text("Camera") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        pendingCustomerId = customerId
                        pendingRouteDate = state.selectedDate
                        pendingPhotoFilePath = null
                        photoChooserFor = null
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text("Gallery") }
                    TextButton(onClick = { photoChooserFor = null }) { Text("Cancel") }
                }
            },
        )
    }

    pendingRemove?.let { stop ->
        ConfirmDialog(
            title = "Remove stop?",
            message = "Remove ${stop.customerName} from ${stop.stop.date}?",
            confirmLabel = "Remove",
            onConfirm = {
                viewModel.removeStop(stop)
                pendingRemove = null
            },
            onDismiss = { pendingRemove = null },
        )
    }

    if (askDeletePhotos) {
        ConfirmDialog(
            title = "Delete today's photos?",
            message = "The day report is saved. Delete photos for ${state.selectedDate} now?",
            confirmLabel = "Delete Photos",
            onConfirm = {
                askDeletePhotos = false
                viewModel.deletePhotosForSelectedDay()
                showReport = true
            },
            onDismiss = {
                askDeletePhotos = false
                showReport = true
            },
        )
    }

    if (confirmDeletePhotos) {
        ConfirmDialog(
            title = "Delete photos for this day?",
            message = "Photos for ${state.selectedDate} will be removed. The saved report is kept.",
            confirmLabel = "Delete Photos",
            onConfirm = {
                confirmDeletePhotos = false
                viewModel.deletePhotosForSelectedDay()
            },
            onDismiss = { confirmDeletePhotos = false },
        )
    }

    if (showReport) {
        val report = state.savedReport
        if (report != null) {
            DayReportDialog(
                reportText = report.reportText,
                date = report.date,
                onEmail = { emailText(context, "Snow Plow Route Report ${report.date}", report.reportText) },
                onShare = { shareText(context, "Snow Plow Route Report ${report.date}", report.reportText) },
                onCopy = {
                    // handled inside dialog
                },
                onSave = { saveReportLauncher.launch("snow-plow-report-${report.date}.txt") },
                onDeletePhotos = {
                    showReport = false
                    confirmDeletePhotos = true
                },
                onClose = { showReport = false },
            )
        } else {
            showReport = false
        }
    }

    viewerPath?.let { path ->
        Dialog(
            onDismissRequest = { viewerPath = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SlateBg)
                    .clickable { viewerPath = null },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = File(path),
                    contentDescription = "Proof of service photo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompactCountChip(label: String, value: Int, price: String, onChange: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        FilterChip(
            selected = value > 0,
            onClick = { expanded = true },
            label = {
                Text(
                    text = "$label $value · $price",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            },
            modifier = Modifier
                .menuAnchor()
                .heightIn(min = 36.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = PrimaryBlue,
                selectedLabelColor = Color.White,
                containerColor = SlateCard,
                labelColor = TextPrimary,
            ),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            (0..6).forEach { count ->
                DropdownMenuItem(
                    text = { Text("$count") },
                    onClick = {
                        onChange(count)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun CompactIconButton(label: String, onClick: () -> Unit, contentColor: Color = TextPrimary) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .size(36.dp),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CardBorder),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
    ) {
        Text(text = label, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CompactActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    if (filled) {
        androidx.compose.material3.Button(
            onClick = onClick,
            modifier = modifier.height(36.dp),
            shape = RoundedCornerShape(10.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = PrimaryBlue,
                contentColor = Color.White,
            ),
        ) {
            Text(text = text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.height(36.dp),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, CardBorder),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
        ) {
            Text(text = text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun RouteStopCard(
    stop: RouteStopUi,
    onToggle: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onPlow: (Int) -> Unit,
    onSalt: (Int) -> Unit,
    onAddPhoto: () -> Unit,
    onViewPhoto: () -> Unit,
    onTextPhoto: () -> Unit,
    onSharePhoto: () -> Unit,
    onRemove: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        border = BorderStroke(1.5.dp, if (stop.stop.completed) SuccessGreen else Color(0xFF334155)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = stop.stop.completed,
                    onCheckedChange = { onToggle() },
                    modifier = Modifier.size(40.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stop.customerName,
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (stop.address.isNotBlank()) {
                        Text(
                            text = stop.address,
                            color = TextMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CompactIconButton("↑", onMoveUp)
                    CompactIconButton("↓", onMoveDown)
                    CompactIconButton("×", onRemove, contentColor = DangerRed)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CompactCountChip("Plow", stop.stop.plowCount, DayReportGenerator.money(stop.plowCost), onPlow)
                CompactCountChip("Salt", stop.stop.saltCount, DayReportGenerator.money(stop.saltCost), onSalt)
                Spacer(Modifier.weight(1f))
                Text(
                    text = DayReportGenerator.money(stop.lineTotal),
                    color = if (stop.stop.completed) CostGreen else WarningAmber,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
            }

            if (stop.notes.isNotBlank()) {
                Text(
                    text = stop.notes,
                    color = TextMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val photoPath = stop.stop.photoPath
            if (photoPath.isNullOrBlank()) {
                CompactActionButton(
                    text = "Take Photo",
                    onClick = onAddPhoto,
                    filled = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AsyncImage(
                        model = File(photoPath),
                        contentDescription = "Stop photo thumbnail",
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onViewPhoto),
                        contentScale = ContentScale.Crop,
                    )
                    CompactActionButton("Retake", onAddPhoto, modifier = Modifier.weight(1f))
                    if (stop.phone.isNotBlank()) {
                        CompactActionButton("Text Photo", onTextPhoto, filled = true, modifier = Modifier.weight(1.2f))
                    }
                    CompactActionButton("Share", onSharePhoto, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LoadCustomersDialog(
    customers: List<ca.keithburke.snowplowroute.domain.Customer>,
    alreadyOnRoute: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    val selectable = customers.filterNot { it.id in alreadyOnRoute }
    var selected by remember { mutableStateOf(selectable.map { it.id }.toSet()) }
    val allSelected = selectable.isNotEmpty() && selected.containsAll(selectable.map { it.id })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Load Customers") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (customers.isEmpty()) {
                    Text("Add customers first.")
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = allSelected,
                            onCheckedChange = { checked ->
                                selected = if (checked) selectable.map { it.id }.toSet() else emptySet()
                            },
                        )
                        Text("Select All")
                    }
                    customers.forEach { customer ->
                        val already = customer.id in alreadyOnRoute
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = already || customer.id in selected,
                                enabled = !already,
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + customer.id else selected - customer.id
                                },
                            )
                            Text(if (already) "${customer.name} (already on route)" else customer.name)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected.toList()) }) { Text("Add to Route") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun DayReportDialog(
    reportText: String,
    date: String,
    onEmail: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onSave: () -> Unit,
    onDeletePhotos: () -> Unit,
    onClose: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Day Report $date") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(reportText, color = TextPrimary, fontSize = 14.sp)
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onEmail) { Text("Email Report") }
                TextButton(onClick = onShare) { Text("Share Report") }
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(reportText))
                    onCopy()
                }) { Text("Copy to Clipboard") }
                TextButton(onClick = onSave) { Text("Save Report (.txt)") }
                TextButton(onClick = onDeletePhotos) { Text("Delete Photos") }
                TextButton(onClick = onClose) { Text("Close") }
            }
        },
    )
}
