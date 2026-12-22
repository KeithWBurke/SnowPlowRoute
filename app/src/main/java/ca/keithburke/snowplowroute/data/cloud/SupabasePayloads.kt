package ca.keithburke.snowplowroute.data.cloud

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

object SupabasePayloads {
    fun authBody(email: String, password: String): String =
        JSONObject()
            .put("email", email.trim())
            .put("password", password)
            .toString()

    fun refreshBody(refreshToken: String): String =
        JSONObject().put("refresh_token", refreshToken).toString()

    fun parseSession(raw: String, fallbackEmail: String = ""): CloudSession {
        val json = JSONObject(raw)
        val user = json.optJSONObject("user")
        val access = json.optString("access_token")
        val refresh = json.optString("refresh_token")
        val userId = user?.optString("id").orEmpty().ifBlank { json.optString("user_id") }
        val email = user?.optString("email").orEmpty().ifBlank { fallbackEmail }
        if (access.isBlank() || refresh.isBlank() || userId.isBlank()) {
            val message = json.optString("msg").ifBlank {
                json.optString("error_description").ifBlank {
                    json.optString("error").ifBlank { "Sign-in did not return a session." }
                }
            }
            throw IllegalStateException(message)
        }
        val expiresIn = json.optLong("expires_in", 3600L).coerceAtLeast(60L)
        val expiresAt = json.optLong("expires_at", 0L).takeIf { it > 0L }?.times(1000L)
            ?: (System.currentTimeMillis() + expiresIn * 1000L)
        return CloudSession(access, refresh, userId, email, expiresAt)
    }

    fun customersJson(userId: String, customers: List<LocalCustomerSnapshot>, updatedAt: String): String {
        val array = JSONArray()
        customers.forEach { customer ->
            array.put(
                JSONObject()
                    .put("id", customer.id)
                    .put("user_id", userId)
                    .put("name", customer.name)
                    .put("address", customer.address)
                    .put("phone", customer.phone)
                    .put("plow_cost", customer.plowCost)
                    .put("salt_cost", customer.saltCost)
                    .put("notes", customer.notes)
                    .put("sort_order", customer.sortOrder)
                    .put("updated_at", updatedAt),
            )
        }
        return array.toString()
    }

    fun routeEntriesJson(userId: String, stops: List<LocalRouteSnapshot>, updatedAt: String): String {
        val array = JSONArray()
        stops.forEach { stop ->
            array.put(
                JSONObject()
                    .put("id", routeEntryId(stop.date, stop.customerId))
                    .put("user_id", userId)
                    .put("route_date", stop.date)
                    .put("customer_id", stop.customerId)
                    .put("customer_name", stop.customerName)
                    .put("plow_count", stop.plowCount)
                    .put("salt_count", stop.saltCount)
                    .put("plow_cost", stop.plowCost)
                    .put("salt_cost", stop.saltCost)
                    .put("notes", stop.notes)
                    .put("sort_order", stop.sortOrder)
                    .put("completed", stop.completed)
                    .put("updated_at", updatedAt),
            )
        }
        return array.toString()
    }

    fun dayReportsJson(userId: String, reports: List<LocalReportSnapshot>): String {
        val array = JSONArray()
        reports.forEach { report ->
            array.put(
                JSONObject()
                    .put("id", report.date)
                    .put("user_id", userId)
                    .put("route_date", report.date)
                    .put("total_amount", report.totalAmount)
                    .put("total_plows", report.totalPlows)
                    .put("total_salts", report.totalSalts)
                    .put("report_text", report.reportText)
                    .put("completed_at", Instant.ofEpochMilli(report.createdAt).toString()),
            )
        }
        return array.toString()
    }

    fun preferencesJson(userId: String, selectedCity: String, preferredUnit: String, updatedAt: String): String =
        JSONObject()
            .put("user_id", userId)
            .put("selected_city", selectedCity)
            .put("preferred_unit", preferredUnit)
            .put("updated_at", updatedAt)
            .toString()

    fun parseCustomers(raw: String): List<RemoteCustomer> =
        jsonArray(raw).map { obj ->
            RemoteCustomer(
                id = obj.getString("id"),
                userId = obj.optString("user_id"),
                name = obj.optString("name"),
                address = obj.optString("address"),
                phone = obj.optString("phone"),
                plowCost = obj.optDouble("plow_cost", 0.0),
                saltCost = obj.optDouble("salt_cost", 0.0),
                notes = obj.optString("notes"),
                sortOrder = obj.optInt("sort_order", 0),
                updatedAt = obj.optString("updated_at").ifBlank { null },
            )
        }

    fun parseRouteEntries(raw: String): List<RemoteRouteEntry> =
        jsonArray(raw).map { obj ->
            RemoteRouteEntry(
                id = obj.optString("id"),
                userId = obj.optString("user_id"),
                routeDate = obj.optString("route_date"),
                customerId = obj.optString("customer_id"),
                customerName = obj.optString("customer_name"),
                plowCount = obj.optInt("plow_count", 1),
                saltCount = obj.optInt("salt_count", 0),
                plowCost = obj.optDouble("plow_cost", 0.0),
                saltCost = obj.optDouble("salt_cost", 0.0),
                notes = obj.optString("notes"),
                sortOrder = obj.optInt("sort_order", 0),
                completed = obj.optBoolean("completed", false),
                updatedAt = obj.optString("updated_at").ifBlank { null },
            )
        }

    fun parseDayReports(raw: String): List<RemoteDayReport> =
        jsonArray(raw).map { obj ->
            RemoteDayReport(
                id = obj.optString("id"),
                userId = obj.optString("user_id"),
                routeDate = obj.optString("route_date").ifBlank { obj.optString("id") },
                totalAmount = obj.optDouble("total_amount", 0.0),
                totalPlows = obj.optInt("total_plows", 0),
                totalSalts = obj.optInt("total_salts", 0),
                reportText = obj.optString("report_text"),
                completedAt = obj.optString("completed_at").ifBlank { null },
            )
        }

    fun parsePreferences(raw: String): RemoteUserPreferences? {
        val array = jsonArray(raw)
        val obj = array.firstOrNull() ?: return null
        return RemoteUserPreferences(
            userId = obj.optString("user_id"),
            selectedCity = obj.optString("selected_city"),
            preferredUnit = obj.optString("preferred_unit"),
            updatedAt = obj.optString("updated_at").ifBlank { null },
        )
    }

    fun routeEntryId(date: String, customerId: String): String = "$date:$customerId"

    fun nowIso(): String = Instant.now().toString()

    private fun jsonArray(raw: String): List<JSONObject> {
        if (raw.isBlank()) return emptyList()
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) return listOf(JSONObject(trimmed))
        val array = JSONArray(trimmed)
        return List(array.length()) { index -> array.getJSONObject(index) }
    }
}
