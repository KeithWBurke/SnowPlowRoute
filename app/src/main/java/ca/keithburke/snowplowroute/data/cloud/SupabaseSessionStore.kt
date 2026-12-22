package ca.keithburke.snowplowroute.data.cloud

import android.content.Context
import ca.keithburke.snowplowroute.data.auth.KeystoreSecretBox
import ca.keithburke.snowplowroute.data.auth.SecretBox

class SupabaseSessionStore(
    context: Context,
    private val secretBox: SecretBox = KeystoreSecretBox(),
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun session(): CloudSession? = readSession(KEY_ACCESS, KEY_REFRESH, KEY_USER, KEY_EMAIL, KEY_EXPIRES)

    fun save(session: CloudSession) {
        writeSession(session, KEY_ACCESS, KEY_REFRESH, KEY_USER, KEY_EMAIL, KEY_EXPIRES)
        prefs.edit().putString(KEY_LAST_EMAIL, session.email).apply()
        if (biometricSignInEnabled()) {
            saveBiometricVault(session)
        }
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

    fun lastEmail(): String = prefs.getString(KEY_LAST_EMAIL, "").orEmpty()

    fun lastSyncedAt(): Long? = prefs.getLong(KEY_LAST_SYNC, 0L).takeIf { it > 0L }

    fun saveLastSyncedAt(epochMs: Long) {
        prefs.edit().putLong(KEY_LAST_SYNC, epochMs).apply()
    }

    fun biometricSignInEnabled(): Boolean = prefs.getBoolean(KEY_BIOMETRIC_SIGN_IN, false)

    fun setBiometricSignInEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_SIGN_IN, enabled).apply()
        if (enabled) {
            session()?.let { saveBiometricVault(it) }
        } else {
            clearBiometricVault()
        }
    }

    fun appLockEnabled(): Boolean = prefs.getBoolean(KEY_APP_LOCK, false)

    fun setAppLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK, enabled).apply()
    }

    fun biometricVault(): CloudSession? =
        readSession(KEY_VAULT_ACCESS, KEY_VAULT_REFRESH, KEY_VAULT_USER, KEY_VAULT_EMAIL, KEY_VAULT_EXPIRES)

    fun saveBiometricVault(session: CloudSession) {
        writeSession(session, KEY_VAULT_ACCESS, KEY_VAULT_REFRESH, KEY_VAULT_USER, KEY_VAULT_EMAIL, KEY_VAULT_EXPIRES)
    }

    fun restoreFromBiometricVault(): CloudSession? {
        val vault = biometricVault() ?: return null
        save(vault)
        return vault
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

    private fun writeSession(
        session: CloudSession,
        accessKey: String,
        refreshKey: String,
        userKey: String,
        emailKey: String,
        expiresKey: String,
    ) {
        prefs.edit()
            .putString(accessKey, seal(session.accessToken))
            .putString(refreshKey, seal(session.refreshToken))
            .putString(userKey, session.userId)
            .putString(emailKey, session.email)
            .putLong(expiresKey, session.expiresAtEpochMs)
            .apply()
    }

    private fun readSession(
        accessKey: String,
        refreshKey: String,
        userKey: String,
        emailKey: String,
        expiresKey: String,
    ): CloudSession? {
        val access = open(prefs.getString(accessKey, null)) ?: return null
        val refresh = open(prefs.getString(refreshKey, null)) ?: return null
        val userId = prefs.getString(userKey, null) ?: return null
        val email = prefs.getString(emailKey, "").orEmpty()
        val expires = prefs.getLong(expiresKey, 0L)
        if (access.isBlank() || refresh.isBlank() || userId.isBlank()) return null
        val session = CloudSession(access, refresh, userId, email, expires)
        if (!isSealed(prefs.getString(accessKey, null)) || !isSealed(prefs.getString(refreshKey, null))) {
            writeSession(session, accessKey, refreshKey, userKey, emailKey, expiresKey)
        }
        return session
    }

    private fun clearBiometricVault() {
        prefs.edit()
            .remove(KEY_VAULT_ACCESS)
            .remove(KEY_VAULT_REFRESH)
            .remove(KEY_VAULT_USER)
            .remove(KEY_VAULT_EMAIL)
            .remove(KEY_VAULT_EXPIRES)
            .apply()
    }

    private fun seal(value: String): String = ENC_PREFIX + secretBox.encrypt(value)

    private fun open(stored: String?): String? {
        if (stored.isNullOrBlank()) return null
        return if (isSealed(stored)) {
            runCatching { secretBox.decrypt(stored.removePrefix(ENC_PREFIX)) }.getOrNull()
        } else {
            stored
        }
    }

    private fun isSealed(stored: String?): Boolean = stored?.startsWith(ENC_PREFIX) == true

    companion object {
        private const val PREFS = "snow_plow_cloud_session"
        private const val ENC_PREFIX = "enc:"
        private const val KEY_ACCESS = "access_token"
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_USER = "user_id"
        private const val KEY_EMAIL = "email"
        private const val KEY_EXPIRES = "expires_at"
        private const val KEY_LAST_EMAIL = "last_email"
        private const val KEY_LAST_SYNC = "last_synced_at"
        private const val KEY_BIOMETRIC_SIGN_IN = "biometric_sign_in"
        private const val KEY_APP_LOCK = "app_lock"
        private const val KEY_VAULT_ACCESS = "vault_access_token"
        private const val KEY_VAULT_REFRESH = "vault_refresh_token"
        private const val KEY_VAULT_USER = "vault_user_id"
        private const val KEY_VAULT_EMAIL = "vault_email"
        private const val KEY_VAULT_EXPIRES = "vault_expires_at"
        private const val KEY_DELETE_CUSTOMERS = "pending_customer_deletes"
        private const val KEY_DELETE_ROUTES = "pending_route_deletes"
    }
}
