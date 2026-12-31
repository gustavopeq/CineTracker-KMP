package auth.service

import auth.model.CloudContentDownload
import auth.model.CloudListDownload
import auth.model.CloudRatingDownload
import auth.model.SupabaseRefreshRequest
import auth.model.SupabaseSessionResponse
import auth.model.SupabaseUser
import auth.model.UploadSnapshotRequest
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** The parts of the Supabase HTTP API the app uses, in memory. Uploads replace everything, like the real one. */
class FakeSupabase(dispatcher: CoroutineDispatcher) {

    data class Backup(
        val lists: List<CloudListDownload> = emptyList(),
        val content: List<CloudContentDownload> = emptyList(),
        val ratings: List<CloudRatingDownload> = emptyList()
    )

    val backups = mutableMapOf<String, Backup>()
    private val accessTokens = mutableMapOf<String, String>()
    private val refreshTokens = mutableMapOf<String, String>()
    private var issued = 0

    var offline = false
    var failReads = false
    var failUploads = false
    var loseUploadAnswer = false
    var maxRows = 1000
    var sendTotal = true

    /** False for a server without the sort_order column. */
    var storesOrder = true
    var uploadGate: CompletableDeferred<Unit>? = null
    var refreshGate: CompletableDeferred<Unit>? = null

    var uploads = 0
    var refreshes = 0
    var deletedAccounts = mutableListOf<String>()
    val requests = mutableListOf<HttpRequestData>()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val client = HttpClient(MockEngine) {
        engine {
            this.dispatcher = dispatcher
            addHandler { handle(it) }
        }
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        defaultRequest {
            url("https://fake.test/")
            contentType(ContentType.Application.Json)
        }
    }

    fun session(userId: String): SupabaseSessionResponse {
        issued++
        accessTokens["access-$issued"] = userId
        refreshTokens["refresh-$issued"] = userId
        return SupabaseSessionResponse("access-$issued", "refresh-$issued", 3600, SupabaseUser(userId))
    }

    fun expireAccessTokens() = accessTokens.clear()

    fun revokeSessions() {
        accessTokens.clear()
        refreshTokens.clear()
    }

    fun titles(userId: String): Set<Int> = backups[userId]?.content?.map { it.contentId }?.toSet().orEmpty()

    private suspend fun MockRequestHandleScope.handle(request: HttpRequestData): HttpResponseData {
        requests += request
        if (offline) throw IOException("offline")
        val path = request.url.encodedPath.removePrefix("/")
        if (path == "auth/v1/token") return refresh(request)
        val userId = accessTokens[request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")]
            ?: return error(HttpStatusCode.Unauthorized)
        return when (path) {
            "auth/v1/logout" -> respond("", HttpStatusCode.NoContent)
            "rest/v1/rpc/delete_own_account" -> {
                backups.remove(userId)
                deletedAccounts += userId
                respond("", HttpStatusCode.NoContent)
            }
            "rest/v1/rpc/upload_snapshot" -> upload(userId, request)
            "rest/v1/cloud_lists" -> page(request, backup(userId).lists, CloudListDownload.serializer())
            "rest/v1/cloud_content" -> page(request, backup(userId).content, CloudContentDownload.serializer())
            "rest/v1/cloud_ratings" -> page(request, backup(userId).ratings, CloudRatingDownload.serializer())
            else -> error(HttpStatusCode.NotFound)
        }
    }

    private fun backup(userId: String) = backups[userId] ?: Backup()

    private suspend fun MockRequestHandleScope.refresh(request: HttpRequestData): HttpResponseData {
        refreshGate?.await()
        val token = json.decodeFromString<SupabaseRefreshRequest>(request.body.toByteArray().decodeToString())
        val userId = refreshTokens.remove(token.refreshToken) ?: return error(HttpStatusCode.BadRequest)
        refreshes++
        return ok(json.encodeToString(SupabaseSessionResponse.serializer(), session(userId)))
    }

    private suspend fun MockRequestHandleScope.upload(userId: String, request: HttpRequestData): HttpResponseData {
        val body = json.decodeFromString<UploadSnapshotRequest>(request.body.toByteArray().decodeToString())
        uploadGate?.await()
        if (failUploads) return error(HttpStatusCode.InternalServerError)
        uploads++
        backups[userId] = Backup(
            lists = body.lists.map {
                CloudListDownload("list-${it.localListId}", it.localListId, it.listName, it.isDefault)
            },
            content = body.content.map { item ->
                CloudContentDownload(
                    contentId = item.contentId,
                    mediaType = item.mediaType,
                    listId = "list-${item.localListId}".takeIf {
                        body.lists.any { it.localListId == item.localListId }
                    },
                    createdAt = item.createdAt,
                    sortOrder = item.sortOrder.takeIf { storesOrder },
                    title = item.title,
                    posterPath = item.posterPath,
                    voteAverage = item.voteAverage
                )
            },
            ratings = body.ratings.map { CloudRatingDownload(it.contentId, it.mediaType, it.rating) }
        )
        if (loseUploadAnswer) throw IOException("connection lost")
        return respond("", HttpStatusCode.NoContent)
    }

    private fun <T> MockRequestHandleScope.page(
        request: HttpRequestData,
        rows: List<T>,
        serializer: kotlinx.serialization.KSerializer<T>
    ): HttpResponseData {
        if (failReads) return error(HttpStatusCode.InternalServerError)
        val offset = request.url.parameters["offset"]?.toInt() ?: 0
        val limit = minOf(request.url.parameters["limit"]?.toInt() ?: maxRows, maxRows)
        val page = rows.drop(offset).take(limit)
        val range = if (page.isEmpty()) "*" else "$offset-${offset + page.size - 1}"
        return respond(
            json.encodeToString(ListSerializer(serializer), page),
            if (page.size < rows.size) HttpStatusCode.PartialContent else HttpStatusCode.OK,
            headersOf(
                HttpHeaders.ContentType to listOf("application/json"),
                HttpHeaders.ContentRange to listOf("$range/${if (sendTotal) rows.size else "*"}")
            )
        )
    }

    private fun MockRequestHandleScope.ok(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun MockRequestHandleScope.error(status: HttpStatusCode) =
        respond("""{"message":"${status.description}"}""", status)
}
