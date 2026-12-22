package ca.keithburke.snowplowroute.ui.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.keithburke.snowplowroute.data.cloud.CloudSyncState
import ca.keithburke.snowplowroute.data.cloud.CloudSyncStatus
import ca.keithburke.snowplowroute.ui.components.TruckButton
import ca.keithburke.snowplowroute.ui.components.TruckOutlinedButton
import ca.keithburke.snowplowroute.ui.theme.CardBorder
import ca.keithburke.snowplowroute.ui.theme.PrimaryBlue
import ca.keithburke.snowplowroute.ui.theme.SlateCard
import ca.keithburke.snowplowroute.ui.theme.TextMuted
import ca.keithburke.snowplowroute.ui.theme.TextPrimary
import ca.keithburke.snowplowroute.ui.theme.WarningAmber
import java.text.DateFormat
import java.util.Date

@Composable
fun CloudSyncDialog(
    state: CloudSyncState,
    onDismiss: () -> Unit,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String) -> Unit,
    onBiometricSignIn: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onBiometricSignInEnabled: (Boolean) -> Unit,
    onAppLockEnabled: (Boolean) -> Unit,
) {
    var email by remember(state.lastEmail) { mutableStateOf(state.lastEmail) }
    var password by remember { mutableStateOf("") }
    val signedIn = state.status != CloudSyncStatus.SignedOut && !state.email.isNullOrBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateCard,
        title = {
            Text("Cloud Sync", color = TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = statusLabel(state),
                    color = if (state.status == CloudSyncStatus.Error) WarningAmber else TextMuted,
                    fontSize = 14.sp,
                )
                if (signedIn) {
                    Text(state.email.orEmpty(), color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = state.lastSyncedAtEpochMs?.let { "Last synced ${formatTime(it)}" }
                            ?: "Not synced yet",
                        color = TextMuted,
                        fontSize = 13.sp,
                    )
                    Text(
                        "You stay signed in after closing the app.",
                        color = TextMuted,
                        fontSize = 13.sp,
                    )
                    state.errorMessage?.let { Text(it, color = WarningAmber, fontSize = 13.sp) }
                    if (state.biometricAvailable) {
                        ToggleRow(
                            label = "Biometric Sign-In",
                            checked = state.biometricSignInEnabled,
                            onCheckedChange = onBiometricSignInEnabled,
                        )
                        ToggleRow(
                            label = "Lock App with Biometrics",
                            checked = state.appLockEnabled,
                            onCheckedChange = onAppLockEnabled,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    TruckButton(
                        text = if (state.status == CloudSyncStatus.Syncing) "Syncing…" else "Sync Now",
                        onClick = onSyncNow,
                        enabled = state.status != CloudSyncStatus.Syncing,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TruckOutlinedButton(
                        text = "Sign Out",
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        "The app keeps working offline. Sign in once and you stay signed in.",
                        color = TextMuted,
                        fontSize = 13.sp,
                    )
                    if (state.canBiometricSignIn) {
                        TruckButton(
                            text = "Sign in with Biometrics",
                            onClick = onBiometricSignIn,
                            enabled = state.status != CloudSyncStatus.Syncing,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    CloudField(email, { email = it }, "Email", KeyboardType.Email)
                    CloudField(password, { password = it }, "Password", KeyboardType.Password, password = true)
                    state.errorMessage?.let { Text(it, color = WarningAmber, fontSize = 13.sp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TruckButton(
                            text = "Sign In",
                            onClick = { onSignIn(email, password) },
                            enabled = state.status != CloudSyncStatus.Syncing,
                            modifier = Modifier.weight(1f),
                        )
                        TruckOutlinedButton(
                            text = "Create Account",
                            onClick = { onSignUp(email, password) },
                            enabled = state.status != CloudSyncStatus.Syncing,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = TextPrimary)
            }
        },
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CloudField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType,
    password: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedBorderColor = PrimaryBlue,
            unfocusedBorderColor = CardBorder,
            focusedLabelColor = TextMuted,
            unfocusedLabelColor = TextMuted,
            cursorColor = PrimaryBlue,
        ),
    )
}

fun cloudChipLabel(state: CloudSyncState): String = when (state.status) {
    CloudSyncStatus.SignedOut -> "Cloud · Signed out"
    CloudSyncStatus.Synced -> "Cloud · Synced"
    CloudSyncStatus.Syncing -> "Cloud · Syncing"
    CloudSyncStatus.Error -> "Cloud · Error"
}

private fun statusLabel(state: CloudSyncState): String = when (state.status) {
    CloudSyncStatus.SignedOut -> "Signed out"
    CloudSyncStatus.Synced -> "Synced"
    CloudSyncStatus.Syncing -> "Syncing"
    CloudSyncStatus.Error -> state.errorMessage ?: "Error"
}

private fun formatTime(epochMs: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMs))
