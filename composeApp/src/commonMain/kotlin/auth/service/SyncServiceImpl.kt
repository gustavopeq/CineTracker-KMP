package auth.service

import auth.platform.LibraryStash
import auth.platform.TokenStorage
import co.touchlab.kermit.Logger
import database.dao.LibraryDao
import database.repository.SettingsRepository
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class SyncServiceImpl(
    private val authService: SupabaseAuthService,
    private val sessionManager: SessionManager,
    private val tokenStorage: TokenStorage,
    private val libraryDao: LibraryDao,
    private val stash: LibraryStash,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope
) : SyncService {

    private val log = Logger.withTag("SyncService")

    /** One sync, sign-out or account deletion at a time. */
    private val lock = Mutex()
    private val edits = MutableStateFlow(0)
    private var debounceJob: Job? = null
    private var failureReported = false

    override val notice: StateFlow<SyncNotice?> = sessionManager.notice.asStateFlow()

    override fun noticeShown() {
        sessionManager.notice.value = null
    }

    override fun requestUpload() {
        edits.update { it + 1 }
        settings.setHasLocalChanges(true)
        if (tokenStorage.getUserId() == null) return
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(UPLOAD_DEBOUNCE_MS)
            // A separate coroutine, so the next edit cancels only the wait and never a request in flight.
            scope.launch { syncInBackground() }
        }
    }

    override fun retryPending() {
        scope.launch {
            val userId = tokenStorage.getUserId() ?: return@launch
            val pending = settings.hasLocalChanges() ||
                settings.getBackupHash() == null ||
                settings.getLocalDataOwner() != userId
            if (pending) syncInBackground()
        }
    }

    override suspend fun sync(): AuthResult<Unit> = lock.withLock {
        syncLocked().also { report(it, askedByUser = true) }
    }

    override suspend fun signOut(): AuthResult<Unit> {
        debounceJob?.cancel()
        return lock.withLock {
            val userId = tokenStorage.getUserId()
            var revoked: AuthResult<Unit> = AuthResult.Success(Unit)
            if (userId != null) {
                if (!isBackedUp(userId)) withTimeoutOrNull(SIGN_OUT_BACKUP_TIMEOUT_MS) { syncLocked() }
                // The server does not accept an expired token to end a session.
                sessionManager.refresh()
                revoked = sessionManager.authorized(userId) { authService.signOut(it) }
            }
            sessionManager.clear()
            // Lists that are not in the backup stay on the phone for the next sign-in of this account.
            if (userId != null) {
                var wiped = false
                libraryDao.update { rows ->
                    wiped = isBackedUp(userId)
                    if (wiped) defaultLibrary().toRows() else rows
                }
                if (wiped) forgetOwner()
            }
            failureReported = false
            sessionManager.notice.value = null
            revoked
        }
    }

    override suspend fun deleteAccount(): AuthResult<Unit> {
        debounceJob?.cancel()
        return lock.withLock {
            val userId = tokenStorage.getUserId() ?: return@withLock AuthResult.Error("Signed out")
            sessionManager.refresh()
            val result = sessionManager.authorized(userId) { authService.deleteAccount(it) }
            if (result is AuthResult.Success) {
                sessionManager.clear()
                stash.delete(userId)
                val owner = settings.getLocalDataOwner()
                if (owner == null || owner == userId) {
                    libraryDao.replace(defaultLibrary().toRows())
                    forgetOwner()
                }
                sessionManager.notice.value = null
            }
            result
        }
    }

    private suspend fun syncInBackground() = lock.withLock {
        if (tokenStorage.getUserId() != null) report(syncLocked(), askedByUser = false)
    }

    /** A background failure is shown once, then stays quiet until a backup works again. */
    private fun report(result: AuthResult<Unit>, askedByUser: Boolean) {
        if (result is AuthResult.Success) {
            failureReported = false
            sessionManager.notice.compareAndSet(SyncNotice.BACKUP_FAILED, null)
        } else if (sessionManager.notice.value != SyncNotice.SIGN_IN_AGAIN && (askedByUser || !failureReported)) {
            failureReported = true
            sessionManager.notice.value = SyncNotice.BACKUP_FAILED
        }
    }

    private suspend fun syncLocked(): AuthResult<Unit> {
        val userId = tokenStorage.getUserId() ?: return AuthResult.Error("Signed out")
        return try {
            switchOwnerIfNeeded(userId)
            reconcile(userId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No message: it can contain titles, ids or URLs.
            log.e { "Backup failed: ${e::class.simpleName}" }
            AuthResult.Error("Backup failed")
        }
    }

    /** The lists of another account are saved aside, never merged into this one. */
    private suspend fun switchOwnerIfNeeded(userId: String) {
        val owner = settings.getLocalDataOwner()
        if (owner == userId) return
        if (owner != null) {
            libraryDao.update { rows ->
                val local = rows.toSnapshot()
                if (!local.hasNoUserData()) {
                    val earlier = stash.read(owner)?.let(::decodeLibrary)
                    stash.write(owner, (earlier?.let { mergeLibraries(local, it) } ?: local).encode())
                }
                defaultLibrary().toRows()
            }
            settings.setBackupHash(null)
            settings.setSendingBackupHash(null)
            settings.setSyncedListNames(emptyMap())
            settings.setHasLocalChanges(false)
        }
        // Lists made as a guest belong to the first account that signs in.
        settings.setLocalDataOwner(userId)
    }

    private suspend fun reconcile(userId: String): AuthResult<Unit> {
        val lists = when (val result = sessionManager.authorized(userId) { authService.fetchCloudLists(it, userId) }) {
            is AuthResult.Success -> result.data
            is AuthResult.Error -> return failed("read lists", result)
        }
        val content = when (
            val result = sessionManager.authorized(userId) { authService.fetchCloudContent(it, userId) }
        ) {
            is AuthResult.Success -> result.data
            is AuthResult.Error -> return failed("read titles", result)
        }
        val ratings = when (
            val result = sessionManager.authorized(userId) { authService.fetchCloudRatings(it, userId) }
        ) {
            is AuthResult.Success -> result.data
            is AuthResult.Error -> return failed("read ratings", result)
        }
        val cloud = backupLibrary(lists, content, ratings)
            ?: return failed("read", AuthResult.Error("The backup changed while it was read"))
        val cloudHash = cloud.contentHash()
        val saved = stash.read(userId)?.let(::decodeLibrary)

        var editsAtRead = 0
        val rows = libraryDao.update { rows ->
            editsAtRead = edits.value
            val current = rows.toSnapshot()
            val local = saved?.let { mergeLibraries(current, it) } ?: current
            val next = reconciled(local, cloud, cloudHash, hasSavedLists = saved != null)
            if (next.sameRowsAs(current)) rows else next.toRows()
        }

        val result = rows.toSnapshot()
        val resultHash = result.contentHash()
        // The server replaces the whole backup, so a library without lists would empty it.
        val needsUpload = result.lists.isNotEmpty() &&
            (resultHash != cloudHash || result.hasMovesMissingFrom(cloud))
        if (needsUpload) settings.setHasLocalChanges(true)
        settings.setBackupHash(cloudHash)
        settings.setSyncedListNames(cloud.customListNames())
        settings.setSendingBackupHash(null)
        stash.delete(userId)

        if (needsUpload) {
            // If the answer gets lost, the next sync still recognizes its own upload.
            settings.setSendingBackupHash(resultHash)
            val upload = sessionManager.authorized(userId) { authService.uploadSnapshot(it, result) }
            if (upload is AuthResult.Error) return failed("upload", upload)
            settings.setBackupHash(resultHash)
            settings.setSyncedListNames(result.customListNames())
            settings.setSendingBackupHash(null)
        }
        markBackedUp(editsAtRead)
        return AuthResult.Success(Unit)
    }

    private fun reconciled(
        local: LibrarySnapshot,
        cloud: LibrarySnapshot,
        cloudHash: String,
        hasSavedLists: Boolean
    ): LibrarySnapshot {
        val backupHash = settings.getBackupHash()
        return when {
            hasSavedLists -> merged(local, cloud)
            // The backup is as this phone last left it, so the phone is ahead, deletions included.
            cloudHash == backupHash || cloudHash == settings.getSendingBackupHash() ->
                local.withNewerOrderOf(cloud)
            // Another device changed the backup and this phone has nothing new.
            backupHash != null && !settings.hasLocalChanges() && cloud.lists.isNotEmpty() ->
                cloud.withNewerOrderOf(local)
            else -> merged(local, cloud)
        }
    }

    private fun merged(local: LibrarySnapshot, cloud: LibrarySnapshot): LibrarySnapshot {
        val (mine, theirs) = alignRenamedLists(local, cloud, settings.getSyncedListNames())
        return mergeLibraries(mine, theirs)
    }

    private fun failed(step: String, error: AuthResult.Error): AuthResult.Error {
        log.e { "Backup failed at $step, HTTP ${error.statusCode ?: "none"}" }
        return error
    }

    private fun markBackedUp(editsAtRead: Int) {
        if (edits.value != editsAtRead) return
        settings.setHasLocalChanges(false)
        // An edit may have landed between the check and the write.
        if (edits.value != editsAtRead) settings.setHasLocalChanges(true)
    }

    private fun isBackedUp(userId: String): Boolean = settings.getLocalDataOwner() == userId &&
        !settings.hasLocalChanges() &&
        settings.getBackupHash() != null

    private fun forgetOwner() {
        settings.setLocalDataOwner(null)
        settings.setBackupHash(null)
        settings.setSendingBackupHash(null)
        settings.setSyncedListNames(emptyMap())
        settings.setHasLocalChanges(false)
    }

    private companion object {
        const val UPLOAD_DEBOUNCE_MS = 2_000L
        const val SIGN_OUT_BACKUP_TIMEOUT_MS = 5_000L
    }
}
