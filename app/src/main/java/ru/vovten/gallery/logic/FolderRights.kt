package ru.vovten.gallery.logic

/*
 * Folder rights: granted roots and the subfolders crossed out inside them.
 *
 * The rules match the web admin panel, and they are not about UI but about what
 * travels to the server. Hence pure functions, no Compose and no models: a string
 * in, a string out, everything testable on the JVM.
 */

/** Root name without a path: "/photos/public/" → "public". An empty path is returned as is. */
fun rootTitle(path: String): String = path.trimEnd('/').substringAfterLast('/').ifBlank { path }

/**
 * Keep the top paths only: when both "/photos/public" and "/photos/public/2026"
 * are ticked, storing the parent is enough — the child is already inside it (the
 * web panel does the same).
 */
fun topRoots(checked: Set<String>): List<String> = checked.filter { p -> checked.none { q -> q != p && p.startsWith("$q/") } }.sorted()

/** The nearest ticked ancestor of a path, or null. */
fun coveredBy(
    path: String,
    checked: Set<String>,
): String? {
    var i = path.lastIndexOf('/')
    while (i > 0) {
        val p = path.substring(0, i)
        if (p in checked) return p
        i = p.lastIndexOf('/')
    }
    return null
}

/** The nearest cross-out (the path itself or an ancestor), or null. */
fun deniedBy(
    path: String,
    deny: Set<String>,
): String? {
    if (path in deny) return path
    var i = path.lastIndexOf('/')
    while (i > 0) {
        val p = path.substring(0, i)
        if (p in deny) return p
        i = p.lastIndexOf('/')
    }
    return null
}

/** Cross-outs: top ones only, and only inside a granted root. */
fun topDeny(
    roots: Set<String>,
    deny: Set<String>,
): List<String> {
    val tops = topRoots(roots)
    return deny.filter { p ->
        tops.any { p.startsWith("$it/") } && deny.none { q -> q != p && p.startsWith("$q/") }
    }.sorted()
}
