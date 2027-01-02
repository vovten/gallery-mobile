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

/** The host part of an address, without the scheme, the port and the brackets of IPv6. */
fun hostOf(raw: String): String {
    val v = normalizeBaseUrl(raw)
    if (v.isEmpty()) return ""
    var host = v.substringAfter("://").substringBefore('/')
    // "user:pass@host" is not our format, but the address field takes anything
    host = host.substringAfter('@')
    if (host.startsWith("[")) return host.substringAfter('[').substringBefore(']').lowercase()
    // "host:8091" — the port is separated by the last colon; IPv6 without brackets
    // ("fd00::1") would be cut wrongly, but such an address has to be bracketed.
    return host.substringBefore(':').lowercase()
}

/**
 * Is the host ours — the home network or the machine itself — rather than the open
 * internet?
 *
 * Clear text (`http://`) is acceptable only here: inside the flat the traffic does
 * not leave the wire, while on the internet the password and the photos travel
 * through other people's routers. The same rule as in the web version, which also
 * lives behind the home router.
 *
 * Everything that looks like a local name ("tnas-7291", "nas.local") counts as
 * ours too: the home DNS resolves such names, and there is no way to tell a local
 * single-label name from a public one.
 */
fun isPrivateHost(host: String): Boolean {
    val h = host.trim().lowercase().removeSurrounding("[", "]")
    if (h.isEmpty()) return false
    if (h == "localhost" || h == "::1" || h == "0.0.0.0") return true
    if (LOCAL_SUFFIXES.any { h.endsWith(it) }) return true
    val v4 = ipv4Parts(h)
    return when {
        // IPv6: only the ranges that do not leave the flat are ours.
        h.contains(':') -> isLocalV6(h)
        // A dotted IPv4 is ours only inside the home ranges.
        v4 != null -> isPrivateV4(v4)
        // A single-label name ("nas", "tnas-7291") is a home one: public names
        // always have a dot.
        else -> !h.contains('.')
    }
}

/** Suffixes the home router hands out. */
private val LOCAL_SUFFIXES = listOf(".local", ".lan", ".home", ".internal")

/** Link-local (fe80::/10) and unique local (fc00::/7) IPv6 do not leave the flat. */
private fun isLocalV6(h: String): Boolean =
    h.startsWith("fe8") || h.startsWith("fe9") || h.startsWith("fea") ||
        h.startsWith("feb") || h.startsWith("fc") || h.startsWith("fd")

/** The four bytes of a dotted IPv4 address, or null when it is not one. */
private fun ipv4Parts(h: String): List<Int>? {
    val parts = h.split('.')
    if (parts.size != 4) return null
    val nums = parts.map { it.toIntOrNull() ?: return null }
    return if (nums.all { it in 0..255 }) nums else null
}

/** 10/8, loopback, 192.168/16, 172.16/12 and 169.254/16 are ours. */
private fun isPrivateV4(p: List<Int>): Boolean {
    val a = p[0]
    val b = p[1]
    return a == 10 || a == 127 || (a == 192 && b == 168) ||
        (a == 172 && b in 16..31) || (a == 169 && b == 254)
}

/**
 * Does this address send the password and the photos in clear text over the open
 * internet? That is the case the settings screen warns about.
 */
fun isCleartextToInternet(raw: String): Boolean {
    val v = normalizeBaseUrl(raw)
    if (v.isEmpty()) return false
    if (!v.lowercase().startsWith("http://")) return false
    val host = hostOf(v)
    if (host.isBlank()) return false
    return !isPrivateHost(host)
}

/**
 * The key under which a downloaded clip is kept on the phone.
 *
 * The access token travels in the query string and changes between sessions, so a
 * URL taken as is would look like a new clip every time and the cache would never
 * be hit. Everything except `token` is kept: for `/img/full/?p=…` the path itself
 * names the file.
 */
fun cacheKey(url: String): String {
    val cut = url.indexOf('?')
    if (cut < 0) return url
    val base = url.substring(0, cut)
    val rest =
        url.substring(cut + 1)
            .split('&')
            .filter { it.isNotBlank() && !it.startsWith("token=") }
    return if (rest.isEmpty()) base else base + "?" + rest.joinToString("&")
}
