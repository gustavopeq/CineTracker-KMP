package auth.platform

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.numberWithBool
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosLibraryStash : LibraryStash {

    override fun read(userId: String): String? {
        val path = path(userId)
        if (!NSFileManager.defaultManager.fileExistsAtPath(path)) return null
        return requireNotNull(NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)) {
            "Could not read the library file"
        }
    }

    override fun write(userId: String, json: String) {
        val saved = NSString.create(string = json)
            .writeToFile(path(userId), atomically = true, encoding = NSUTF8StringEncoding, error = null)
        check(saved) { "Could not save the library file" }
    }

    override fun delete(userId: String) {
        NSFileManager.defaultManager.removeItemAtPath(path(userId), null)
    }

    private fun path(userId: String) =
        "${directory()}/library_${userId.filter { it.isLetterOrDigit() || it == '-' }}.json"

    // Kept out of iCloud and computer backups.
    private fun directory(): String {
        val support = requireNotNull(
            NSFileManager.defaultManager.URLForDirectory(
                directory = NSApplicationSupportDirectory,
                inDomain = NSUserDomainMask,
                appropriateForURL = null,
                create = true,
                error = null
            )?.path
        )
        val path = "$support/library_stash"
        NSFileManager.defaultManager.createDirectoryAtPath(path, true, null, null)
        NSURL.fileURLWithPath(path).setResourceValue(
            NSNumber.numberWithBool(true),
            forKey = NSURLIsExcludedFromBackupKey,
            error = null
        )
        return path
    }
}
