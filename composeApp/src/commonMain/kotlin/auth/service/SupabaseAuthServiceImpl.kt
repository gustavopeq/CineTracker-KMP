package auth.service

import auth.model.CloudContentDownload
import auth.model.CloudListDownload
import auth.model.CloudRatingDownload
import auth.model.SupabaseEmailSignInRequest
import auth.model.SupabaseErrorResponse
import auth.model.SupabaseIdTokenRequest
import auth.model.SupabaseRefreshRequest
import auth.model.SupabaseSessionResponse
import auth.model.SupabaseSignUpMetadata
import auth.model.SupabaseSignUpRequest
import auth.model.UploadSnapshotRequest
import auth.model.UserPreferencesDto
import co.touchlab.kermit.Logger
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal const val AUTH_CALLBACK_URL = "com.projects.cinetracker://auth-callback"

class SupabaseAuthServiceImpl(private val client: HttpClient) : SupabaseAuthService {

    private val log = Logger.withTag("SupabaseAuth")
    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        name: String
    ): AuthResult<SupabaseSessionResponse> = safeCall {
        client.post("auth/v1/signup") {
            setBody(
                SupabaseSignUpRequest(
                    email = email,
                    password = password,
                    data = SupabaseSignUpMetadata(fullName = name)
                )
            )
        }
    }

    override suspend fun signInWithEmail(email: String, password: String): AuthResult<SupabaseSessionResponse> =
        safeCall {
            client.post("auth/v1/token?grant_type=password") {
                setBody(SupabaseEmailSignInRequest(email = email, password = password))
            }
        }

    override suspend fun signInWithIdToken(
        provider: String,
        idToken: String,
        nonce: String?
    ): AuthResult<SupabaseSessionResponse> = safeCall {
        client.post("auth/v1/token?grant_type=id_token") {
            setBody(SupabaseIdTokenRequest(provider = provider, idToken = idToken, nonce = nonce))
        }
    }

    override suspend fun refreshToken(refreshToken: String): AuthResult<SupabaseSessionResponse> = safeCall {
        client.post("auth/v1/token?grant_type=refresh_token") {
            setBody(SupabaseRefreshRequest(refreshToken = refreshToken))
        }
    }

    override suspend fun signOut(accessToken: String): AuthResult<Unit> = unitCall("Sign out failed") {
        client.post("auth/v1/logout") {
            // Without a scope the server also ends the sessions on the user's other devices.
            parameter("scope", "local")
            bearerAuth(accessToken)
        }
    }

    override suspend fun deleteAccount(accessToken: String): AuthResult<Unit> = unitCall("Account deletion failed") {
        client.post("rest/v1/rpc/delete_own_account") {
            bearerAuth(accessToken)
        }
    }

    override suspend fun resetPassword(email: String): AuthResult<Unit> = unitCall("Password reset failed") {
        client.post("auth/v1/recover") {
            parameter("redirect_to", AUTH_CALLBACK_URL)
            setBody(buildJsonObject { put("email", email) })
        }
    }

    override suspend fun updatePassword(accessToken: String, newPassword: String): AuthResult<Unit> =
        unitCall("Password update failed") {
            client.put("auth/v1/user") {
                bearerAuth(accessToken)
                setBody(buildJsonObject { put("password", newPassword) })
            }
        }

    override suspend fun fetchUserPreferences(
        accessToken: String,
        userId: String
    ): AuthResult<List<UserPreferencesDto>> = safeCall {
        client.get("rest/v1/user_preferences?user_id=eq.$userId&select=*") {
            bearerAuth(accessToken)
        }
    }

    override suspend fun upsertUserPreferences(accessToken: String, dto: UserPreferencesDto): AuthResult<Unit> =
        unitCall("Failed to save preferences") {
            client.post("rest/v1/user_preferences") {
                bearerAuth(accessToken)
                header("Prefer", "resolution=merge-duplicates, return=minimal")
                setBody(dto)
            }
        }

    override suspend fun uploadSnapshot(accessToken: String, request: UploadSnapshotRequest): AuthResult<Unit> =
        unitCall("Upload snapshot failed") {
            client.post("rest/v1/rpc/upload_snapshot") {
                bearerAuth(accessToken)
                setBody(request)
            }
        }

    override suspend fun fetchCloudLists(accessToken: String, userId: String): AuthResult<List<CloudListDownload>> =
        fetchAll(accessToken, "cloud_lists", userId, order = "local_list_id.asc")

    override suspend fun fetchCloudContent(
        accessToken: String,
        userId: String
    ): AuthResult<List<CloudContentDownload>> =
        fetchAll(accessToken, "cloud_content", userId, order = "list_id.asc,content_id.asc,media_type.asc")

    override suspend fun fetchCloudRatings(accessToken: String, userId: String): AuthResult<List<CloudRatingDownload>> =
        fetchAll(accessToken, "cloud_ratings", userId, order = "content_id.asc,media_type.asc")

    /** Reads page by page, because the server cuts long answers short without saying so. */
    private suspend inline fun <reified T> fetchAll(
        accessToken: String,
        table: String,
        userId: String,
        order: String
    ): AuthResult<List<T>> = try {
        val rows = mutableListOf<T>()
        var failure: AuthResult.Error? = null
        do {
            val response = client.get("rest/v1/$table") {
                bearerAuth(accessToken)
                parameter("user_id", "eq.$userId")
                parameter("select", "*")
                parameter("order", order)
                parameter("offset", rows.size)
                parameter("limit", PAGE_SIZE)
                header("Prefer", "count=exact")
            }
            var more = false
            if (response.status.isSuccess()) {
                val page = response.body<List<T>>()
                rows += page
                // "0-999/1500": without a total, only an empty page ends the loop.
                val total = response.headers[HttpHeaders.ContentRange]?.substringAfter('/')?.toIntOrNull()
                more = page.isNotEmpty() && (total == null || rows.size < total)
            } else {
                failure = AuthResult.Error(parseError(response.bodyAsText()), response.status.value)
            }
        } while (more)
        failure ?: AuthResult.Success(rows)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // The class only: the message can contain the URL, which has the user id.
        log.e { "Backup read failed: ${e::class.simpleName}" }
        AuthResult.Error(e.message ?: "Unknown error")
    }

    private suspend inline fun unitCall(fallback: String, block: () -> HttpResponse): AuthResult<Unit> = try {
        val response = block()
        if (response.status.isSuccess()) {
            AuthResult.Success(Unit)
        } else {
            AuthResult.Error(parseError(response.bodyAsText()), response.status.value)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AuthResult.Error(e.message ?: fallback)
    }

    private suspend inline fun <reified T> safeCall(block: () -> HttpResponse): AuthResult<T> = try {
        val response = block()
        if (response.status.isSuccess()) {
            log.d { "Auth request succeeded: ${response.status}" }
            AuthResult.Success(response.body<T>())
        } else {
            log.e { "Auth request failed: ${response.status}" }
            AuthResult.Error(parseError(response.bodyAsText()), response.status.value)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.e { "Auth request exception: ${e::class.simpleName}" }
        AuthResult.Error(e.message ?: "Unknown error")
    }

    private fun parseError(body: String): String = try {
        lenientJson.decodeFromString<SupabaseErrorResponse>(body).getErrorMessage()
    } catch (e: Exception) {
        body.ifEmpty { "Unknown error" }
    }

    private companion object {
        const val PAGE_SIZE = 1000
    }
}
