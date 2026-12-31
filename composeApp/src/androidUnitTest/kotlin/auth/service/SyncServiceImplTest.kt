package auth.service

import auth.model.AuthTokens
import auth.model.CloudContentDownload
import auth.model.CloudListDownload
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncServiceImplTest {

    private fun syncTest(block: suspend TestScope.(FakeSupabase, TestPhone) -> Unit) = runTest {
        val server = FakeSupabase(StandardTestDispatcher(testScheduler))
        block(server, TestPhone(server, this))
    }

    private fun TestScope.phone(server: FakeSupabase) = TestPhone(server, this)

    // region sign-in

    @Test
    fun `guest lists are uploaded when the account has no backup`() = syncTest { server, phone ->
        phone.add(1)

        phone.signIn(ANA)

        assertEquals(setOf(1), server.titles(ANA))
        assertEquals(setOf(1), phone.titles())
        assertEquals(ANA, phone.owner)
        assertEquals(false, phone.hasChanges)
    }

    @Test
    fun `an empty phone downloads the backup without uploading`() = syncTest { server, phone ->
        seed(server, ANA, 1, 2)
        val uploads = server.uploads

        phone.signIn(ANA)

        assertEquals(setOf(1, 2), phone.titles())
        assertEquals(uploads, server.uploads)
    }

    @Test
    fun `guest lists and the backup are merged`() = syncTest { server, phone ->
        seed(server, ANA, 1)
        phone.add(2)

        phone.signIn(ANA)

        assertEquals(setOf(1, 2), phone.titles())
        assertEquals(setOf(1, 2), server.titles(ANA))
    }

    @Test
    fun `an install without a stored backup fingerprint merges`() = syncTest { server, phone ->
        seed(server, ANA, 1)
        phone.owner = ANA
        phone.add(2)

        phone.signIn(ANA)

        assertEquals(setOf(1, 2), server.titles(ANA))
    }

    @Test
    fun `a failed read on a clean phone does not overwrite the backup`() = syncTest { server, phone ->
        seed(server, ANA, 1, 2)
        val uploads = server.uploads
        server.failReads = true

        val result = phone.signIn(ANA)

        assertIs<AuthResult.Error>(result)
        assertEquals(SyncNotice.BACKUP_FAILED, phone.sync.notice.value)
        assertEquals(uploads, server.uploads)
        assertEquals(setOf(1, 2), server.titles(ANA))
    }

    @Test
    fun `a backup that does not fit together changes nothing`() = syncTest { server, phone ->
        server.backups[ANA] = FakeSupabase.Backup(
            lists = listOf(CloudListDownload("new-id", 1, "watchlist", true)),
            content = listOf(CloudContentDownload(1, "MOVIE", listId = "old-id", createdAt = 1L))
        )
        phone.add(2)

        assertIs<AuthResult.Error>(phone.signIn(ANA))

        assertEquals(setOf(2), phone.titles())
        assertEquals(0, server.uploads)
    }

    @Test
    fun `a backup larger than one answer is read completely`() = syncTest { server, phone ->
        seed(server, ANA, 1, 2, 3, 4, 5)
        server.maxRows = 2

        phone.signIn(ANA)

        assertEquals(setOf(1, 2, 3, 4, 5), phone.titles())
    }

    // endregion

    // region two phones

    @Test
    fun `a phone with nothing new takes the changes of the other phone, deletions included`() =
        syncTest { server, phone ->
            val other = phone(server)
            phone.add(1)
            phone.add(2)
            phone.signIn(ANA)
            other.signIn(ANA)
            other.remove(1)
            advanceUntilIdle()

            phone.sync.sync()

            assertEquals(setOf(2), phone.titles())
        }

    @Test
    fun `an out-of-date phone does not wipe what the other phone added`() = syncTest { server, phone ->
        val other = phone(server)
        phone.signIn(ANA)
        other.signIn(ANA)
        other.add(1)
        advanceUntilIdle()

        phone.add(2)
        advanceUntilIdle()

        assertEquals(setOf(1, 2), server.titles(ANA))
        assertEquals(setOf(1, 2), phone.titles())
    }

    // endregion

    // region order

    @Test
    fun `a new order reaches the other phone`() = syncTest { server, phone ->
        val other = twoPhonesWithThreeTitles(server, phone)

        phone.reorder(3, 1, 2, at = 1_000L)
        advanceUntilIdle()
        other.sync.sync()

        assertEquals(listOf(3, 1, 2), other.order())
        assertEquals(listOf(3, 1, 2), server.order(ANA))
    }

    @Test
    fun `an out-of-date phone with an edit keeps the new order`() = syncTest { server, phone ->
        val other = twoPhonesWithThreeTitles(server, phone)
        phone.reorder(3, 1, 2, at = 1_000L)
        advanceUntilIdle()

        other.add(4)
        advanceUntilIdle()

        assertEquals(listOf(3, 1, 2, 4), other.order())
        assertEquals(listOf(3, 1, 2, 4), server.order(ANA))
    }

    @Test
    fun `an older move does not undo a newer one`() = syncTest { server, phone ->
        val other = twoPhonesWithThreeTitles(server, phone)
        server.offline = true
        other.reorder(2, 3, 1, at = 1_000L)
        advanceUntilIdle()
        server.offline = false

        phone.reorder(3, 1, 2, at = 2_000L)
        advanceUntilIdle()
        other.sync.sync()

        assertEquals(listOf(3, 1, 2), other.order())
        assertEquals(listOf(3, 1, 2), server.order(ANA))
    }

    @Test
    fun `a server without the column does not lose the order on the phone`() = syncTest { server, phone ->
        server.storesOrder = false
        twoPhonesWithThreeTitles(server, phone)

        phone.reorder(3, 1, 2, at = 1_000L)
        advanceUntilIdle()
        phone.sync.sync()

        assertEquals(listOf(3, 1, 2), phone.order())
    }

    @Test
    fun `a backup without positions keeps the date order`() = syncTest { server, phone ->
        server.storesOrder = false
        seed(server, ANA, 1, 2)

        phone.signIn(ANA)

        assertTrue(phone.dao.content().all { it.sortOrder == it.createdAt })
    }

    @Test
    fun `every uploaded title says its position`() = syncTest { server, phone ->
        phone.add(1)

        phone.signIn(ANA)

        val upload = server.requests.last { it.url.encodedPath.endsWith("upload_snapshot") }
        // The server keeps what it has when the key is absent, as old app versions leave it out.
        assertTrue("\"sort_order\":1" in upload.body.toByteArray().decodeToString())
    }

    // endregion

    // region renamed lists

    @Test
    fun `an out-of-date phone with an edit does not bring back the old name`() = syncTest { server, phone ->
        val other = twoPhonesWithAList(server, phone)
        phone.rename(3, "scary")
        advanceUntilIdle()

        other.add(2, listId = 3)
        advanceUntilIdle()

        assertEquals(listOf("scary"), other.customLists())
        assertEquals(listOf("scary"), server.customLists(ANA))
        assertEquals(setOf(1, 2), server.titles(ANA))
    }

    @Test
    fun `a rename survives an edit made on the other phone first`() = syncTest { server, phone ->
        val other = twoPhonesWithAList(server, phone)
        other.add(2, listId = 3)
        advanceUntilIdle()

        phone.rename(3, "scary")
        advanceUntilIdle()

        assertEquals(listOf("scary"), phone.customLists())
        assertEquals(listOf("scary"), server.customLists(ANA))
        assertEquals(setOf(1, 2), phone.titles())
    }

    // endregion

    // region edits

    @Test
    fun `an edit is uploaded after the delay`() = syncTest { server, phone ->
        phone.signIn(ANA)

        phone.add(1)
        advanceUntilIdle()

        assertEquals(setOf(1), server.titles(ANA))
        assertEquals(false, phone.hasChanges)
    }

    @Test
    fun `a deletion is not brought back`() = syncTest { server, phone ->
        phone.add(1)
        phone.signIn(ANA)

        phone.remove(1)
        advanceUntilIdle()
        phone.sync.sync()

        assertEquals(emptySet(), server.titles(ANA))
        assertEquals(emptySet(), phone.titles())
    }

    @Test
    fun `a deletion survives an upload whose answer was lost`() = syncTest { server, phone ->
        phone.add(1)
        phone.add(2)
        phone.signIn(ANA)
        server.loseUploadAnswer = true
        phone.remove(1)
        advanceUntilIdle()
        server.loseUploadAnswer = false

        phone.remove(2)
        advanceUntilIdle()

        assertEquals(emptySet(), server.titles(ANA))
        assertEquals(emptySet(), phone.titles())
    }

    @Test
    fun `an edit made during an upload is uploaded next`() = syncTest { server, phone ->
        phone.signIn(ANA)
        val gate = CompletableDeferred<Unit>()
        server.uploadGate = gate
        phone.add(1)
        advanceTimeBy(DEBOUNCE + 1)
        runCurrent()

        phone.add(2)
        server.uploadGate = null
        gate.complete(Unit)
        runCurrent()

        assertTrue(phone.hasChanges)
        advanceUntilIdle()
        assertEquals(setOf(1, 2), server.titles(ANA))
        assertEquals(false, phone.hasChanges)
    }

    @Test
    fun `a background failure is reported once and cleared by the next success`() = syncTest { server, phone ->
        phone.signIn(ANA)
        server.failUploads = true
        phone.add(1)
        advanceUntilIdle()
        assertEquals(SyncNotice.BACKUP_FAILED, phone.sync.notice.value)
        phone.sync.noticeShown()

        phone.add(2)
        advanceUntilIdle()
        assertNull(phone.sync.notice.value)

        server.failUploads = false
        phone.sync.retryPending()
        advanceUntilIdle()
        assertEquals(setOf(1, 2), server.titles(ANA))
    }

    @Test
    fun `retryPending does nothing when everything is backed up`() = syncTest { server, phone ->
        phone.signIn(ANA)
        val requests = server.requests.size

        phone.sync.retryPending()
        advanceUntilIdle()

        assertEquals(requests, server.requests.size)
    }

    // endregion

    // region session

    @Test
    fun `an expired token is refreshed and the edit uploaded`() = syncTest { server, phone ->
        phone.signIn(ANA)
        server.expireAccessTokens()

        phone.add(1)
        advanceUntilIdle()

        assertEquals(setOf(1), server.titles(ANA))
        assertEquals(1, server.refreshes)
    }

    @Test
    fun `an upgraded install with an expired token backs up its lists on start`() = syncTest { server, phone ->
        seed(server, ANA, 1)
        // What the old app left behind: stored tokens and local titles, but no owner or backup fingerprint.
        val old = server.session(ANA)
        phone.tokens = AuthTokens(old.accessToken, old.refreshToken, ANA, "")
        phone.add(1)
        phone.add(2)
        server.expireAccessTokens()

        phone.sync.retryPending()
        advanceUntilIdle()

        assertEquals(1, server.refreshes)
        assertEquals(setOf(1, 2), server.titles(ANA))
        assertEquals(setOf(1, 2), phone.titles())
        assertEquals(false, phone.hasChanges)
        assertNotNull(phone.backupHash)
        assertTrue(phone.tokens?.refreshToken != old.refreshToken)
        assertNull(phone.sync.notice.value)
    }

    @Test
    fun `two requests rejected at once refresh only once`() = syncTest { server, phone ->
        phone.signIn(ANA)
        server.expireAccessTokens()

        val first = async { phone.session.authorized(ANA) { phone.service.fetchCloudLists(it, ANA) } }
        val second = async { phone.session.authorized(ANA) { phone.service.fetchCloudRatings(it, ANA) } }

        assertIs<AuthResult.Success<*>>(first.await())
        assertIs<AuthResult.Success<*>>(second.await())
        assertEquals(1, server.refreshes)
    }

    @Test
    fun `a rejected refresh signs out and keeps the lists`() = syncTest { server, phone ->
        var signedOut = false
        phone.session.onSignedOut = { signedOut = true }
        phone.signIn(ANA)
        server.revokeSessions()

        phone.add(1)
        advanceUntilIdle()

        assertTrue(signedOut)
        assertNull(phone.tokens)
        assertEquals(SyncNotice.SIGN_IN_AGAIN, phone.sync.notice.value)
        assertEquals(setOf(1), phone.titles())
        assertEquals(ANA, phone.owner)

        phone.signIn(ANA)
        assertEquals(setOf(1), server.titles(ANA))
    }

    @Test
    fun `being offline keeps the session`() = syncTest { server, phone ->
        phone.signIn(ANA)
        server.expireAccessTokens()
        server.offline = true

        phone.add(1)
        advanceUntilIdle()

        assertNotNull(phone.tokens)
        assertTrue(phone.hasChanges)
    }

    // endregion

    // region sign-out

    @Test
    fun `sign-out right after an edit backs it up, then clears the phone`() = syncTest { server, phone ->
        phone.signIn(ANA)
        phone.add(1)

        phone.sync.signOut()
        advanceUntilIdle()

        assertEquals(setOf(1), server.titles(ANA))
        assertEquals(emptySet(), phone.titles())
        assertNull(phone.tokens)
        assertNull(phone.owner)
    }

    @Test
    fun `sign-out ends only this session`() = syncTest { server, phone ->
        phone.signIn(ANA)

        phone.sync.signOut()

        val logout = server.requests.single { it.url.encodedPath.endsWith("logout") }
        assertEquals("local", logout.url.parameters["scope"])
    }

    @Test
    fun `sign-out with an expired token keeps the newer title`() = syncTest { server, phone ->
        phone.signIn(ANA)
        server.expireAccessTokens()
        phone.add(1)

        phone.sync.signOut()
        phone.signIn(ANA)

        assertEquals(setOf(1), phone.titles())
        assertEquals(setOf(1), server.titles(ANA))
    }

    @Test
    fun `sign-out after a failed upload keeps the change on the phone`() = syncTest { server, phone ->
        phone.signIn(ANA)
        server.failUploads = true
        phone.add(1)
        advanceUntilIdle()

        phone.sync.signOut()

        assertEquals(setOf(1), phone.titles())
        server.failUploads = false
        phone.signIn(ANA)
        assertEquals(setOf(1), server.titles(ANA))
    }

    @Test
    fun `sign-out during an upload waits for it`() = syncTest { server, phone ->
        phone.signIn(ANA)
        val gate = CompletableDeferred<Unit>()
        server.uploadGate = gate
        phone.add(1)
        advanceTimeBy(DEBOUNCE + 1)
        runCurrent()

        val signOut = async { phone.sync.signOut() }
        runCurrent()
        assertNotNull(phone.tokens)
        server.uploadGate = null
        gate.complete(Unit)
        signOut.await()

        assertEquals(setOf(1), server.titles(ANA))
        assertEquals(emptySet(), phone.titles())
    }

    @Test
    fun `sign-out during a refresh leaves no session behind`() = syncTest { server, phone ->
        phone.signIn(ANA)
        server.expireAccessTokens()
        val gate = CompletableDeferred<Unit>()
        server.refreshGate = gate
        phone.add(1)
        advanceTimeBy(DEBOUNCE + 1)
        runCurrent()

        val signOut = async { phone.sync.signOut() }
        runCurrent()
        gate.complete(Unit)
        signOut.await()
        advanceUntilIdle()

        assertNull(phone.tokens)
        assertEquals(setOf(1), server.titles(ANA))
    }

    // endregion

    // region accounts

    @Test
    fun `lists that could not be backed up never reach another account`() = syncTest { server, phone ->
        phone.signIn(ANA)
        server.offline = true
        phone.add(1)
        advanceUntilIdle()
        phone.sync.signOut()
        server.offline = false

        phone.signIn(BEN)

        assertEquals(emptySet(), phone.titles())
        assertEquals(emptySet(), server.titles(BEN))

        phone.sync.signOut()
        phone.signIn(ANA)

        assertEquals(setOf(1), phone.titles())
        assertEquals(setOf(1), server.titles(ANA))
        assertTrue(phone.stash.files.isEmpty())
    }

    @Test
    fun `deleting the account clears the phone`() = syncTest { server, phone ->
        phone.signIn(ANA)
        phone.add(1)
        server.expireAccessTokens()

        val result = phone.sync.deleteAccount()
        advanceUntilIdle()

        assertIs<AuthResult.Success<Unit>>(result)
        assertEquals(listOf(ANA), server.deletedAccounts)
        assertEquals(emptySet(), phone.titles())
        assertNull(phone.tokens)
        assertNull(phone.owner)
    }

    @Test
    fun `a failed account deletion keeps everything`() = syncTest { server, phone ->
        phone.signIn(ANA)
        phone.add(1)
        server.offline = true

        assertIs<AuthResult.Error>(phone.sync.deleteAccount())

        assertEquals(setOf(1), phone.titles())
        assertNotNull(phone.tokens)
    }

    // endregion

    private suspend fun TestScope.twoPhonesWithThreeTitles(server: FakeSupabase, phone: TestPhone): TestPhone {
        val other = phone(server)
        listOf(1, 2, 3).forEach { phone.add(it) }
        phone.signIn(ANA)
        other.signIn(ANA)
        advanceUntilIdle()
        return other
    }

    private suspend fun TestScope.twoPhonesWithAList(server: FakeSupabase, phone: TestPhone): TestPhone {
        val other = phone(server)
        phone.createList(3, "horror")
        phone.add(1, listId = 3)
        phone.signIn(ANA)
        other.signIn(ANA)
        advanceUntilIdle()
        return other
    }

    private fun FakeSupabase.order(userId: String) =
        backups.getValue(userId).content.sortedByDescending { it.sortOrder }.map { it.contentId }

    private fun FakeSupabase.customLists(userId: String) =
        backups.getValue(userId).lists.filterNot { it.isDefault }.map { it.listName }

    /** Fills the backup of [userId] as another phone would. */
    private suspend fun TestScope.seed(server: FakeSupabase, userId: String, vararg titles: Int) {
        val other = phone(server)
        titles.forEach { other.add(it) }
        other.signIn(userId)
        advanceUntilIdle()
    }

    private companion object {
        const val ANA = "ana"
        const val BEN = "ben"
        const val DEBOUNCE = 2_000L
    }
}
