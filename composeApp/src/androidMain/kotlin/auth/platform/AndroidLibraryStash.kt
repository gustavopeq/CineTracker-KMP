package auth.platform

import android.content.Context
import java.io.File
import java.io.IOException

class AndroidLibraryStash(context: Context) : LibraryStash {
    // noBackupFilesDir is never part of Android's system backup or device transfer.
    private val directory = context.noBackupFilesDir

    override fun read(userId: String): String? = file(userId).takeIf { it.exists() }?.readText()

    override fun write(userId: String, json: String) {
        val temporary = File(directory, "${file(userId).name}.tmp")
        temporary.writeText(json)
        if (!temporary.renameTo(file(userId))) throw IOException("Could not save the library file")
    }

    override fun delete(userId: String) {
        file(userId).delete()
    }

    private fun file(userId: String) = File(
        directory,
        "library_${userId.filter {
            it.isLetterOrDigit() || it == '-'
        }}.json"
    )
}
