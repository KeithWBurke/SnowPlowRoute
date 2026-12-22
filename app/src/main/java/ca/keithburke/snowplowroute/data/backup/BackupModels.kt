package ca.keithburke.snowplowroute.data.backup

data class BackupCustomer(
    val id: String,
    val name: String,
    val address: String = "",
    val phone: String = "",
    val plowCost: Double = 0.0,
    val saltCost: Double = 0.0,
    val notes: String = "",
)

data class BackupStop(
    val customerId: String,
    val sortOrder: Int = 0,
    val completed: Boolean = false,
    val plowCount: Int = 1,
    val saltCount: Int = 0,
    val photoDataUrl: String? = null,
)

data class BackupReport(
    val date: String,
    val reportText: String,
    val totalAmount: Double,
    val createdAt: Long,
)

data class BackupSnapshot(
    val customers: List<BackupCustomer>,
    val routes: Map<String, List<BackupStop>>,
    val reports: List<BackupReport>,
)

class BackupFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)
