package auth.platform

import android.content.Context
import androidx.security.crypto.MasterKeys
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import auth.model.AuthTokens
import java.security.KeyStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TokenStorageTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val tokens = AuthTokens("access", "refresh", "user", "name")

    @After
    fun tearDown() {
        TokenStorage(context).clearTokens()
    }

    @Test
    fun lostMasterKey_resetsStorageInsteadOfCrashing() {
        TokenStorage(context).saveTokens(tokens)
        // saveTokens writes in the background. A late write would bring the old keyset back after the reset.
        context.getSharedPreferences("cinetracker_auth", Context.MODE_PRIVATE).edit().commit()
        // Same state as a restored backup: the prefs file survives, the Keystore key does not.
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            .deleteEntry(MasterKeys.AES256_GCM_SPEC.keystoreAlias)

        val storage = TokenStorage(context)

        assertNull(storage.getAuthTokens())
        storage.saveTokens(tokens)
        assertEquals(tokens, TokenStorage(context).getAuthTokens())
    }
}
