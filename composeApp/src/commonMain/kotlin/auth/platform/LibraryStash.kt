package auth.platform

/** Private files holding the lists of an account that is not signed in, so another account never gets them. */
interface LibraryStash {
    fun read(userId: String): String?

    /** Throws if the file cannot be saved. */
    fun write(userId: String, json: String)
    fun delete(userId: String)
}
