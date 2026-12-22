package ca.keithburke.snowplowroute.data.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Encodes and decodes backups compatible with the HTML app's snowPlowData_v2 payload.
 * Import is tolerant of wrapper objects, alternate field names, and numeric ids.
 */
object BackupCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(snapshot: BackupSnapshot): String {
        val root = buildJsonObject {
            put("version", 2)
            put("key", "snowPlowData_v2")
            put(
                "customers",
                buildJsonArray {
                    snapshot.customers.forEach { customer ->
                        add(
                            buildJsonObject {
                                put("id", customer.id)
                                put("name", customer.name)
                                put("address", customer.address)
                                put("phone", customer.phone)
                                put("plowCost", customer.plowCost)
                                put("saltCost", customer.saltCost)
                                put("notes", customer.notes)
                            },
                        )
                    }
                },
            )
            put(
                "routes",
                buildJsonObject {
                    snapshot.routes.toSortedMap().forEach { (date, stops) ->
                        put(
                            date,
                            buildJsonArray {
                                stops.sortedBy { it.sortOrder }.forEach { stop ->
                                    add(
                                        buildJsonObject {
                                            put("customerId", stop.customerId)
                                            put("sortOrder", stop.sortOrder)
                                            put("completed", stop.completed)
                                            put("plowCount", stop.plowCount)
                                            put("saltCount", stop.saltCount)
                                            if (!stop.photoDataUrl.isNullOrBlank()) {
                                                put("photo", stop.photoDataUrl)
                                            }
                                        },
                                    )
                                }
                            },
                        )
                    }
                },
            )
            put(
                "reports",
                buildJsonArray {
                    snapshot.reports.sortedBy { it.date }.forEach { report ->
                        add(
                            buildJsonObject {
                                put("date", report.date)
                                put("reportText", report.reportText)
                                put("totalAmount", report.totalAmount)
                                put("createdAt", report.createdAt)
                            },
                        )
                    }
                },
            )
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    fun decode(raw: String): BackupSnapshot {
        val element = try {
            json.parseToJsonElement(raw.trim())
        } catch (error: Exception) {
            throw BackupFormatException("Backup file is not valid JSON.", error)
        }
        val root = unwrap(element)
        val customers = parseCustomers(root)
        val routes = parseRoutes(root)
        val reports = parseReports(root)
        if (customers.isEmpty() && routes.isEmpty() && reports.isEmpty()) {
            throw BackupFormatException("Backup file does not contain snow plow customers, routes, or reports.")
        }
        return BackupSnapshot(customers, routes, reports)
    }

    private fun unwrap(element: JsonElement): JsonObject {
        val obj = element as? JsonObject
            ?: throw BackupFormatException("Backup JSON must be an object.")
        val nested = obj["snowPlowData_v2"] ?: obj["snowPlowData"] ?: obj["data"]
        return when (nested) {
            null, JsonNull -> obj
            is JsonObject -> nested
            is JsonPrimitive -> {
                val inner = nested.contentOrNull
                    ?: throw BackupFormatException("snowPlowData_v2 value is empty.")
                unwrap(json.parseToJsonElement(inner))
            }
            else -> obj
        }
    }

    private fun parseCustomers(root: JsonObject): List<BackupCustomer> {
        val array = root["customers"] as? JsonArray ?: return emptyList()
        return array.mapIndexedNotNull { index, item ->
            val obj = item as? JsonObject ?: return@mapIndexedNotNull null
            val name = stringOf(obj, "name", "customerName")?.trim().orEmpty()
            if (name.isEmpty()) return@mapIndexedNotNull null
            BackupCustomer(
                id = stringOf(obj, "id", "customerId") ?: "imported-$index",
                name = name,
                address = stringOf(obj, "address").orEmpty(),
                phone = stringOf(obj, "phone", "phoneNumber").orEmpty(),
                plowCost = doubleOf(obj, "plowCost", "plow", "plowPrice") ?: 0.0,
                saltCost = doubleOf(obj, "saltCost", "salt", "saltPrice") ?: 0.0,
                notes = stringOf(obj, "notes", "note").orEmpty(),
            )
        }
    }

    private fun parseRoutes(root: JsonObject): Map<String, List<BackupStop>> {
        val routesElement = root["routes"] ?: root["dailyRoutes"] ?: root["daily_routes"] ?: return emptyMap()
        return when (routesElement) {
            is JsonObject -> routesElement.mapValues { (_, value) -> parseStopList(value) }
                .filterKeys { it.matches(DATE_REGEX) }
            is JsonArray -> routesElement.mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                val date = stringOf(obj, "date") ?: return@mapNotNull null
                val stops = parseStopList(obj["stops"] ?: obj["customers"] ?: obj["route"] ?: JsonArray(emptyList()))
                date to stops
            }.toMap()
            else -> emptyMap()
        }
    }

    private fun parseStopList(element: JsonElement): List<BackupStop> {
        val array = element as? JsonArray ?: return emptyList()
        return array.mapIndexedNotNull { index, item ->
            val obj = item as? JsonObject ?: return@mapIndexedNotNull null
            val customerId = stringOf(obj, "customerId", "id", "customer_id") ?: return@mapIndexedNotNull null
            BackupStop(
                customerId = customerId,
                sortOrder = intOf(obj, "sortOrder", "order", "index") ?: index,
                completed = boolOf(obj, "completed", "done", "checked") ?: false,
                plowCount = (intOf(obj, "plowCount", "plows", "plow") ?: 1).coerceIn(0, 6),
                saltCount = (intOf(obj, "saltCount", "salt", "salts") ?: 0).coerceIn(0, 6),
                photoDataUrl = stringOf(obj, "photo", "photoDataUrl", "photoData", "image"),
            )
        }
    }

    private fun parseReports(root: JsonObject): List<BackupReport> {
        val reportsElement = root["reports"] ?: root["dayReports"] ?: root["day_reports"] ?: return emptyList()
        return when (reportsElement) {
            is JsonArray -> reportsElement.mapNotNull { parseReport(it, null) }
            is JsonObject -> reportsElement.mapNotNull { (date, value) -> parseReport(value, date) }
            else -> emptyList()
        }
    }

    private fun parseReport(element: JsonElement, fallbackDate: String?): BackupReport? {
        return when (element) {
            is JsonPrimitive -> {
                val date = fallbackDate ?: return null
                BackupReport(date, element.content, 0.0, 0L)
            }
            is JsonObject -> {
                val date = stringOf(element, "date") ?: fallbackDate ?: return null
                BackupReport(
                    date = date,
                    reportText = stringOf(element, "reportText", "text", "report").orEmpty(),
                    totalAmount = doubleOf(element, "totalAmount", "total", "dayTotal") ?: 0.0,
                    createdAt = longOf(element, "createdAt", "savedAt", "timestamp") ?: 0L,
                )
            }
            else -> null
        }
    }

    private fun stringOf(obj: JsonObject, vararg keys: String): String? {
        keys.forEach { key ->
            val value = obj[key] ?: return@forEach
            if (value is JsonNull) return@forEach
            val primitive = value as? JsonPrimitive ?: return@forEach
            val content = primitive.contentOrNull?.trim()
            if (!content.isNullOrEmpty()) return content
        }
        return null
    }

    private fun doubleOf(obj: JsonObject, vararg keys: String): Double? {
        keys.forEach { key ->
            val primitive = obj[key] as? JsonPrimitive ?: return@forEach
            primitive.doubleOrNull?.let { return it }
            primitive.contentOrNull?.toDoubleOrNull()?.let { return it }
        }
        return null
    }

    private fun intOf(obj: JsonObject, vararg keys: String): Int? =
        doubleOf(obj, *keys)?.toInt()

    private fun longOf(obj: JsonObject, vararg keys: String): Long? {
        keys.forEach { key ->
            val primitive = obj[key] as? JsonPrimitive ?: return@forEach
            primitive.longOrNull?.let { return it }
            primitive.contentOrNull?.toLongOrNull()?.let { return it }
        }
        return null
    }

    private fun boolOf(obj: JsonObject, vararg keys: String): Boolean? {
        keys.forEach { key ->
            val primitive = obj[key] as? JsonPrimitive ?: return@forEach
            primitive.booleanOrNull?.let { return it }
            when (primitive.contentOrNull?.lowercase()) {
                "true", "1", "yes" -> return true
                "false", "0", "no" -> return false
            }
        }
        return null
    }

    private val DATE_REGEX = Regex("""\d{4}-\d{2}-\d{2}""")
}
