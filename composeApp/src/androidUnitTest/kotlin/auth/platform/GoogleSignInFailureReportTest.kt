package auth.platform

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class GoogleSignInFailureReportTest {

    @Test
    fun `user cancellation is not reported`() {
        assertNull(googleSignInFailureReport(GetCredentialCancellationException("user closed the sheet")))
    }

    @Test
    fun `cancellation with a status code is reported`() {
        val report = googleSignInFailureReport(GetCredentialCancellationException("[16] Account reauth failed."))

        assertEquals("google_sign_in_failed: TYPE_USER_CANCELED [16]", report)
    }

    @Test
    fun `report never includes the error message`() {
        val report = googleSignInFailureReport(NoCredentialException("no credential for someone@example.com"))

        assertEquals("google_sign_in_failed: TYPE_NO_CREDENTIAL", report)
    }

    @Test
    fun `other errors are reported by class name`() {
        val report = googleSignInFailureReport(IllegalStateException("secret"))

        assertEquals("google_sign_in_failed: IllegalStateException", report)
    }
}
