package auth.service

import auth.model.AuthTokens
import auth.platform.LibraryStash
import auth.platform.TokenStorage
import database.dao.LibraryDao
import database.model.ContentEntity
import database.model.ListEntity
import database.model.PersonalRatingEntity
import database.repository.SettingsRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope

class FakeLibraryDao : LibraryDao {
    private var lists = defaultLibrary().toRows().lists
    private var content = emptyList<ContentEntity>()
    private var ratings = emptyList<PersonalRatingEntity>()

    override suspend fun lists() = lists
    override suspend fun content() = content
    override suspend fun ratings() = ratings
    override suspend fun deleteLists() {
        lists = emptyList()
    }
    override suspend fun deleteContent() {
        content = emptyList()
    }
    override suspend fun deleteRatings() {
        ratings = emptyList()
    }
    override suspend fun insertLists(lists: List<ListEntity>) {
        this.lists += lists
    }
    override suspend fun insertContent(content: List<ContentEntity>) {
        this.content += content
    }
    override suspend fun insertRatings(ratings: List<PersonalRatingEntity>) {
        this.ratings += ratings
    }
}

class FakeStash : LibraryStash {
    val files = mutableMapOf<String, String>()
    override fun read(userId: String) = files[userId]
    override fun write(userId: String, json: String) {
        files[userId] = json
    }
    override fun delete(userId: String) {
        files.remove(userId)
    }
}

/** One install of the app against [server], with real sync, session and HTTP code. */
class TestPhone(private val server: FakeSupabase, scope: CoroutineScope) {
    var tokens: AuthTokens? = null
    var owner: String? = null
    var backupHash: String? = null
    var sendingHash: String? = null
    var hasChanges = false

    private val tokenStorage: TokenStorage = mockk {
        every { saveTokens(any()) } answers { tokens = firstArg() }
        every { clearTokens() } answers { tokens = null }
        every { getAccessToken() } answers { tokens?.accessToken }
        every { getRefreshToken() } answers { tokens?.refreshToken }
        every { getUserId() } answers { tokens?.userId }
    }
    private val settings: SettingsRepository = mockk {
        every { getLocalDataOwner() } answers { owner }
        every { setLocalDataOwner(any()) } answers { owner = firstArg() }
        every { getBackupHash() } answers { backupHash }
        every { setBackupHash(any()) } answers { backupHash = firstArg() }
        every { getSendingBackupHash() } answers { sendingHash }
        every { setSendingBackupHash(any()) } answers { sendingHash = firstArg() }
        every { hasLocalChanges() } answers { hasChanges }
        every { setHasLocalChanges(any()) } answers { hasChanges = firstArg() }
    }

    val dao = FakeLibraryDao()
    val stash = FakeStash()
    val service = SupabaseAuthServiceImpl(server.client)
    val session = SessionManager(service, tokenStorage)
    val sync = SyncServiceImpl(service, session, tokenStorage, dao, stash, settings, scope)

    suspend fun signIn(userId: String): AuthResult<Unit> {
        session.start(server.session(userId))
        return sync.sync()
    }

    suspend fun add(contentId: Int, listId: Int = 1) {
        dao.insertContent(
            listOf(ContentEntity(contentId = contentId, mediaType = "MOVIE", listId = listId, createdAt = 1L))
        )
        sync.requestUpload()
    }

    suspend fun remove(contentId: Int) {
        val kept = dao.content().filterNot { it.contentId == contentId }
        dao.deleteContent()
        dao.insertContent(kept)
        sync.requestUpload()
    }

    suspend fun titles(): Set<Int> = dao.content().map { it.contentId }.toSet()
}
