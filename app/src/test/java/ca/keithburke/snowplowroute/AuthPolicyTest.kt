package ca.keithburke.snowplowroute

import ca.keithburke.snowplowroute.data.auth.AuthPolicy
import ca.keithburke.snowplowroute.data.auth.XorSecretBox
import ca.keithburke.snowplowroute.data.cloud.CloudSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthPolicyTest {
    private val session = CloudSession(
        accessToken = "access",
        refreshToken = "refresh",
        userId = "user-1",
        email = "keith@example.com",
        expiresAtEpochMs = 1_000_000L,
    )

    @Test
    fun persistedSessionKeepsUserSignedInUntilExplicitSignOut() {
        assertTrue(AuthPolicy.isSignedIn(session))
        assertFalse(AuthPolicy.isSignedIn(null))
        assertFalse(AuthPolicy.needsRefresh(session, nowMs = 900_000L))
        assertTrue(AuthPolicy.needsRefresh(session, nowMs = 1_000_000L))
    }

    @Test
    fun rememberedEmailPrefillsAfterSignOut() {
        assertEquals("keith@example.com", AuthPolicy.rememberedEmail("keith@example.com", null))
        assertEquals("keith@example.com", AuthPolicy.rememberedEmail("old@example.com", "keith@example.com"))
        assertEquals("", AuthPolicy.rememberedEmail(null, null))
    }

    @Test
    fun biometricSignInRequiresToggleVaultAndSignedOutState() {
        assertTrue(
            AuthPolicy.canBiometricSignIn(
                biometricsAvailable = true,
                biometricSignInEnabled = true,
                hasBiometricVault = true,
                signedIn = false,
            ),
        )
        assertFalse(
            AuthPolicy.canBiometricSignIn(
                biometricsAvailable = false,
                biometricSignInEnabled = true,
                hasBiometricVault = true,
                signedIn = false,
            ),
        )
        assertFalse(
            AuthPolicy.canBiometricSignIn(
                biometricsAvailable = true,
                biometricSignInEnabled = true,
                hasBiometricVault = true,
                signedIn = true,
            ),
        )
    }

    @Test
    fun appLockDefaultsOffAndOnlyAppliesWhenSignedIn() {
        assertFalse(AuthPolicy.shouldLockApp(lockEnabled = false, signedIn = true, biometricsAvailable = true))
        assertTrue(AuthPolicy.shouldLockApp(lockEnabled = true, signedIn = true, biometricsAvailable = true))
        assertFalse(AuthPolicy.shouldLockApp(lockEnabled = true, signedIn = false, biometricsAvailable = true))
        assertFalse(AuthPolicy.canOfferBiometricControls(false))
        assertTrue(AuthPolicy.canOfferBiometricControls(true))
    }

    @Test
    fun secretBoxRoundTripProtectsRefreshTokenPayload() {
        val box = XorSecretBox("unit-test")
        val sealed = box.encrypt(session.refreshToken)
        assertTrue(sealed != session.refreshToken)
        assertEquals(session.refreshToken, box.decrypt(sealed))
    }
}
