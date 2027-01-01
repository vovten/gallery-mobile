package ru.vovten.gallery.logic

/**
 * Bringing a server address to a canonical form.
 *
 * People type "192.168.1.51:8091" — no scheme, no trailing slash. Retrofit would
 * build a request into nowhere from that, so the address is normalised once on
 * save and later compared with the typed one ("did it change?"), so the field is
 * never rewritten behind the user's back.
 *
 * An empty string is a deliberate choice ("I erased the address"), so it comes
 * back as is.
 */
fun normalizeBaseUrl(raw: String): String {
    var v = raw.trim()
    if (v.isEmpty()) return ""
    val lower = v.lowercase()
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) v = "http://$v"
    // The scheme is left alone (its case does not matter); trailing slashes are
    // reduced to one: "host//", "host" and "host/" are the same server.
    val scheme = v.substringBefore("://") + "://"
    val rest = v.substringAfter("://")
    return scheme + rest.trim('/') + "/"
}

/** Does this look like an address worth saving at all (it has a host)? */
fun looksLikeAddress(raw: String): Boolean {
    val v = normalizeBaseUrl(raw)
    if (v.isEmpty()) return false
    val hostPart = v.substringAfter("://").substringBefore('/')
    return hostPart.isNotBlank() && !hostPart.startsWith(":") && !hostPart.startsWith(".")
}
