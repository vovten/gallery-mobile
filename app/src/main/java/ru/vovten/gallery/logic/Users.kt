package ru.vovten.gallery.logic

/**
 * How to show a person in lists: first name and last name, then the full name,
 * then the login. A login is for signing in, not for reading; "vovten" in a
 * relatives list looks like a typo when everyone knows it is Vladimir.
 *
 * Separately: the letter for an avatar when there is no photo.
 */

fun userDisplayName(
    firstName: String?,
    lastName: String?,
    fullName: String?,
    username: String?,
): String {
    val full = ((firstName ?: "").trim() + " " + (lastName ?: "").trim()).trim()
    return full
        .ifEmpty { (fullName ?: "").trim() }
        .ifEmpty { (username ?: "").trim() }
}

/** The first letter of the name (or the login); "?" when both are empty. */
fun userInitial(
    firstName: String?,
    username: String?,
): String {
    val name = (firstName ?: "").trim().ifEmpty { (username ?: "").trim() }
    return name.take(1).uppercase().ifEmpty { "?" }
}
