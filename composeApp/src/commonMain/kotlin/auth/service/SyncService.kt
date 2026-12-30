package auth.service

import kotlinx.coroutines.flow.StateFlow

enum class SyncNotice { BACKUP_FAILED, SIGN_IN_AGAIN }

/** Keeps the lists and ratings of the signed-in user and their cloud backup the same. */
interface SyncService {
    val notice: StateFlow<SyncNotice?>
    fun noticeShown()

    /** Call after every change to the user's lists or ratings. */
    fun requestUpload()

    /** Finishes a backup that did not go through; call on app start and on return to the foreground. */
    fun retryPending()

    /** Brings phone and backup together now; a failure is always reported in [notice]. */
    suspend fun sync(): AuthResult<Unit>

    suspend fun signOut(): AuthResult<Unit>

    suspend fun deleteAccount(): AuthResult<Unit>
}
