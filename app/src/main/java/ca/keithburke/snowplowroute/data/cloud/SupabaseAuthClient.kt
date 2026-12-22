package ca.keithburke.snowplowroute.data.cloud

class SupabaseAuthClient(
    private val http: SupabaseHttp,
    private val sessionStore: SupabaseSessionStore,
) {
    fun currentSession(): CloudSession? = sessionStore.session()

    fun signIn(email: String, password: String): CloudSession {
        val raw = http.request(
            method = "POST",
            path = "/auth/v1/token?grant_type=password",
            body = SupabasePayloads.authBody(email, password),
        )
        val session = SupabasePayloads.parseSession(raw, email.trim())
        sessionStore.save(session)
        return session
    }

    fun signUp(email: String, password: String): CloudSession {
        val raw = http.request(
            method = "POST",
            path = "/auth/v1/signup",
            body = SupabasePayloads.authBody(email, password),
        )
        val session = runCatching { SupabasePayloads.parseSession(raw, email.trim()) }.getOrElse {
            throw IllegalStateException(
                "Account created. If email confirmation is required, confirm the email, then sign in.",
            )
        }
        sessionStore.save(session)
        return session
    }

    fun signOut() {
        sessionStore.clear()
    }

    fun validSession(): CloudSession {
        val current = sessionStore.session() ?: throw IllegalStateException("Sign in to sync.")
        if (!current.isExpired()) return current
        val raw = http.request(
            method = "POST",
            path = "/auth/v1/token?grant_type=refresh_token",
            body = SupabasePayloads.refreshBody(current.refreshToken),
        )
        val refreshed = SupabasePayloads.parseSession(raw, current.email)
        sessionStore.save(refreshed)
        return refreshed
    }
}
