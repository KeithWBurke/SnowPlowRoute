package ca.keithburke.snowplowroute.data.cloud

data class CloudSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
    val expiresAtEpochMs: Long,
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis(), skewMs: Long = 60_000L): Boolean =
        nowMs >= (expiresAtEpochMs - skewMs)
}

enum class CloudSyncStatus {
    SignedOut,
    Synced,
    Syncing,
    Error,
}

data class CloudSyncState(
    val status: CloudSyncStatus = CloudSyncStatus.SignedOut,
    val email: String? = null,
    val lastEmail: String = "",
    val lastSyncedAtEpochMs: Long? = null,
    val errorMessage: String? = null,
    val biometricAvailable: Boolean = false,
    val biometricSignInEnabled: Boolean = false,
    val appLockEnabled: Boolean = false,
    val canBiometricSignIn: Boolean = false,
)

data class RemoteCustomer(
    val id: String,
    val userId: String,
    val name: String,
    val address: String,
    val phone: String,
    val plowCost: Double,
    val saltCost: Double,
    val notes: String,
    val sortOrder: Int,
    val updatedAt: String? = null,
)

data class RemoteRouteEntry(
    val id: String,
    val userId: String,
    val routeDate: String,
    val customerId: String,
    val customerName: String,
    val plowCount: Int,
    val saltCount: Int,
    val plowCost: Double,
    val saltCost: Double,
    val notes: String,
    val sortOrder: Int,
    val completed: Boolean,
    val updatedAt: String? = null,
)

data class RemoteDayReport(
    val id: String,
    val userId: String,
    val routeDate: String,
    val totalAmount: Double,
    val totalPlows: Int,
    val totalSalts: Int,
    val reportText: String,
    val completedAt: String? = null,
)

data class RemoteUserPreferences(
    val userId: String,
    val selectedCity: String,
    val preferredUnit: String,
    val updatedAt: String? = null,
)

data class LocalCustomerSnapshot(
    val id: String,
    val name: String,
    val address: String,
    val phone: String,
    val plowCost: Double,
    val saltCost: Double,
    val notes: String,
    val sortOrder: Int,
)

data class LocalRouteSnapshot(
    val date: String,
    val customerId: String,
    val sortOrder: Int,
    val completed: Boolean,
    val plowCount: Int,
    val saltCount: Int,
    val photoPath: String?,
    val customerName: String,
    val plowCost: Double,
    val saltCost: Double,
    val notes: String,
)

data class LocalReportSnapshot(
    val date: String,
    val reportText: String,
    val totalAmount: Double,
    val createdAt: Long,
    val totalPlows: Int,
    val totalSalts: Int,
)
