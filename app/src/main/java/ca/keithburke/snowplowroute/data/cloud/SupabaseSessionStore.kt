package ca.keithburke.snowplowroute.data.cloud

import android.content.Context

class SupabaseSessionStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun session(): CloudSession? {
        val access = prefs.getString(KEY_ACCESS, null) ?: return null
        val refresh = prefs.getString(KEY_REFRESH, null) ?: return null
        val userId = prefs.getString(KEY_USER, null) ?: return null
        val email = prefs.getString(KEY_EMAIL, "").orEmpty()
        val expires = prefs.getLong(KEY_EXPIRES, 0L)
        if (access.isBlank() || refresh.isBlank() || userId.isBlank()) return null
        return CloudSession(access, refresh, userId, email, expires)
    }

    fun save(session: CloudSession) {
        prefs.edit()
            .putString(KEY_ACCESS, session.accessToken)
            .putString(KEY_REFRESH, session.refreshToken)
            .putString(KEY_USER, session.userId)
            .putString(KEY_EMAIL, session.email)
            .putLong(KEY_EXPIRES, session.expiresAtEpochMs)
            .apply()
    }

    fun clear() {
        prefs.edit()
            .remove(KEY_ACCESS)
            .remove(KEY_REFRESH)
            .remove(KEY_USER)
            .remove(KEY_EMAIL)
            .remove(KEY_EXPIRES)
            .apply()
    }

    fun lastSyncedAt(): Long? = prefs.getLong(KEY_LAST_SYNC, 0L).takeIf { it > 0L }

    fun saveLastSyncedAt(epochMs: Long) {
        prefs.edit().putLong(KEY_LAST_SYNC, epochMs).apply()
    }

    fun pendingCustomerDeletes(): Set<String> =
        prefs.getStringSet(KEY_DELETE_CUSTOMERS, emptySet()).orEmpty()

    fun pendingRouteDeletes(): Set<String> =
        prefs.getStringSet(KEY_DELETE_ROUTES, emptySet()).orEmpty()

    fun markCustomerDeleted(id: String) {
        prefs.edit().putStringSet(KEY_DELETE_CUSTOMERS, pendingCustomerDeletes() + id).apply()
    }

    fun markRouteDeleted(date: String, customerId: String) {
        val id = SupabasePayloads.routeEntryId(date, customerId)
        prefs.edit().putStringSet(KEY_DELETE_ROUTES, pendingRouteDeletes() + id).apply()
    }

    fun clearPendingDeletes() {
        prefs.edit()
            .remove(KEY_DELETE_CUSTOMERS)
            .remove(KEY_DELETE_ROUTES)
            .apply()
    }

    companion object {
        private const val PREFS = "snow_plow_cloud_session"
        private const val KEY_ACCESS = "access_token"
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_USER = "user_id"
        private const val KEY_EMAIL = "email"
        private const val KEY_EXPIRES = "expires_at"
        private const val KEY_LAST_SYNC = "last_synced_at"
        private const val KEY_DELETE_CUSTOMERS = "pending_customer_deletes"
        private const val KEY_DELETE_ROUTES = "pending_route_deletes"
    }
}
