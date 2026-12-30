package auth.service

import auth.model.CloudRatingDownload
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseAuthServiceImplTest {

    private val ratings = (1..5).map { CloudRatingDownload(it, "MOVIE", 5f) }

    private fun TestScope.server() = FakeSupabase(StandardTestDispatcher(testScheduler)).apply {
        backups["ana"] = FakeSupabase.Backup(ratings = ratings)
    }

    @Test
    fun `reads every page in a stable order`() = runTest {
        val server = server().apply { maxRows = 2 }
        val token = server.session("ana").accessToken

        val result = SupabaseAuthServiceImpl(server.client).fetchCloudRatings(token, "ana")

        assertEquals(ratings, assertIs<AuthResult.Success<List<CloudRatingDownload>>>(result).data)
        assertEquals(listOf("0", "2", "4"), server.requests.map { it.url.parameters["offset"] })
        assertEquals("content_id.asc,media_type.asc", server.requests.first().url.parameters["order"])
        assertEquals("count=exact", server.requests.first().headers["Prefer"])
    }

    @Test
    fun `reads until an empty page when there is no total`() = runTest {
        val server = server().apply {
            maxRows = 2
            sendTotal = false
        }
        val token = server.session("ana").accessToken

        val result = SupabaseAuthServiceImpl(server.client).fetchCloudRatings(token, "ana")

        assertEquals(ratings, assertIs<AuthResult.Success<List<CloudRatingDownload>>>(result).data)
        assertEquals(4, server.requests.size)
    }

    @Test
    fun `an error carries the HTTP status, and none when there is no answer`() = runTest {
        val server = server()
        val service = SupabaseAuthServiceImpl(server.client)

        assertEquals(401, assertIs<AuthResult.Error>(service.fetchCloudRatings("expired", "ana")).statusCode)
        assertEquals(401, assertIs<AuthResult.Error>(service.signOut("expired")).statusCode)
        assertEquals(400, assertIs<AuthResult.Error>(service.refreshToken("unknown")).statusCode)

        server.offline = true
        assertNull(assertIs<AuthResult.Error>(service.signOut("expired")).statusCode)
        assertNull(assertIs<AuthResult.Error>(service.fetchCloudRatings("expired", "ana")).statusCode)
    }
}
