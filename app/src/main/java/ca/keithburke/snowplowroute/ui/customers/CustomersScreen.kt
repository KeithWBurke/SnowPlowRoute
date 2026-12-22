package ca.keithburke.snowplowroute.ui.customers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.keithburke.snowplowroute.domain.Customer
import ca.keithburke.snowplowroute.ui.SnowPlowUiState
import ca.keithburke.snowplowroute.ui.SnowPlowViewModel
import ca.keithburke.snowplowroute.ui.components.AppCard
import ca.keithburke.snowplowroute.ui.components.AppTextField
import ca.keithburke.snowplowroute.ui.components.ConfirmDialog
import ca.keithburke.snowplowroute.ui.components.EmptyState
import ca.keithburke.snowplowroute.ui.components.KeyValueRow
import ca.keithburke.snowplowroute.ui.components.TruckButton
import ca.keithburke.snowplowroute.ui.components.TruckOutlinedButton
import ca.keithburke.snowplowroute.ui.theme.CostGreen
import ca.keithburke.snowplowroute.ui.theme.DangerRed
import ca.keithburke.snowplowroute.ui.theme.TextMuted
import ca.keithburke.snowplowroute.ui.theme.TextPrimary
import java.util.Locale

@Composable
fun CustomersScreen(state: SnowPlowUiState, viewModel: SnowPlowViewModel) {
    var pendingDelete by remember { mutableStateOf<Customer?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppCard {
            Text(
                text = if (state.editingCustomerId == null) "Add Customer" else "Edit Customer",
                color = TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            AppTextField(state.form.name, { viewModel.updateForm { form -> form.copy(name = it) } }, "Name *")
            Spacer(Modifier.height(8.dp))
            AppTextField(state.form.address, { viewModel.updateForm { form -> form.copy(address = it) } }, "Address")
            Spacer(Modifier.height(8.dp))
            AppTextField(
                state.form.phone,
                { viewModel.updateForm { form -> form.copy(phone = it) } },
                "Phone",
                keyboardType = KeyboardType.Phone,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(
                    state.form.plowCost,
                    { viewModel.updateForm { form -> form.copy(plowCost = it) } },
                    "Plow cost",
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Decimal,
                )
                AppTextField(
                    state.form.saltCost,
                    { viewModel.updateForm { form -> form.copy(saltCost = it) } },
                    "Salt cost",
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Decimal,
                )
            }
            Spacer(Modifier.height(8.dp))
            AppTextField(
                state.form.notes,
                { viewModel.updateForm { form -> form.copy(notes = it) } },
                "Notes",
                singleLine = false,
                minLines = 3,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                TruckButton(
                    text = if (state.editingCustomerId == null) "Add Customer" else "Save Changes",
                    onClick = viewModel::saveCustomer,
                    modifier = Modifier.weight(1f),
                )
                if (state.editingCustomerId != null) {
                    TruckOutlinedButton(
                        text = "Cancel",
                        onClick = viewModel::cancelEdit,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (state.customers.isEmpty()) {
            EmptyState(
                title = "No customers yet",
                body = "Add your first property above. Name is required; plow and salt costs default to $0.",
            )
        } else {
            state.customers.forEach { customer ->
                CustomerCard(
                    customer = customer,
                    snowfallBadge = state.snowfallBadges[customer.id] ?: "Snowfall",
                    onEdit = { viewModel.startEdit(customer) },
                    onDelete = { pendingDelete = customer },
                    onSnowfall = { viewModel.openSnowfall(customer.id) },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    pendingDelete?.let { customer ->
        ConfirmDialog(
            title = "Delete customer?",
            message = "Delete ${customer.name}? This also removes them from saved daily routes.",
            confirmLabel = "Delete",
            onConfirm = {
                viewModel.deleteCustomer(customer.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun CustomerCard(
    customer: Customer,
    snowfallBadge: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSnowfall: () -> Unit,
) {
    AppCard {
        Text(customer.name, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        KeyValueRow("Address", customer.address)
        KeyValueRow("Phone", customer.phone)
        KeyValueRow("Plow", money(customer.plowCost), CostGreen)
        KeyValueRow("Salt", money(customer.saltCost), CostGreen)
        if (customer.notes.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(customer.notes, color = TextMuted, fontSize = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        TruckOutlinedButton(
            text = snowfallBadge,
            onClick = onSnowfall,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            TruckButton("Edit", onEdit, modifier = Modifier.weight(1f))
            TruckButton("Delete", onDelete, modifier = Modifier.weight(1f), containerColor = DangerRed)
        }
    }
}

private fun money(amount: Double): String = String.format(Locale.US, "$%.2f", amount)
