package ca.keithburke.snowplowroute.data.auth

import ca.keithburke.snowplowroute.data.cloud.CloudSession

object AuthPolicy {
    fun isSignedIn(session: CloudSession?): Boolean =
        session != null &&
            session.accessToken.isNotBlank() &&
            session.refreshToken.isNotBlank() &&
            session.userId.isNotBlank()

    fun needsRefresh(session: CloudSession?, nowMs: Long = System.currentTimeMillis()): Boolean =
        session != null && session.isExpired(nowMs)

    fun canOfferBiometricControls(biometricsAvailable: Boolean): Boolean = biometricsAvailable

    fun canBiometricSignIn(
        biometricsAvailable: Boolean,
        biometricSignInEnabled: Boolean,
        hasBiometricVault: Boolean,
        signedIn: Boolean,
    ): Boolean = biometricsAvailable && biometricSignInEnabled && hasBiometricVault && !signedIn

    fun shouldLockApp(
        lockEnabled: Boolean,
        signedIn: Boolean,
        biometricsAvailable: Boolean,
    ): Boolean = lockEnabled && signedIn && biometricsAvailable

    fun rememberedEmail(lastEmail: String?, sessionEmail: String?): String =
        sessionEmail?.takeIf { it.isNotBlank() } ?: lastEmail.orEmpty()
}
