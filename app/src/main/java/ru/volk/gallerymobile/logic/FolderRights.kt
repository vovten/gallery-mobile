package ru.volk.gallerymobile.logic

/**
 * Права на каталоги: выданные корни и вычеркнутые внутри них подпапки.
 *
 * Правила те же, что в веб-админке, и они не про интерфейс — про то, что уедет
 * на сервер. Поэтому чистыми функциями, без Compose и без моделей: строка входа,
 * строка выхода, всё проверяемо на JVM.
 */

/** Имя корня без пути: «/photos/public/» → «public». Пустой путь отдаём как есть. */
fun rootTitle(path: String): String =
    path.trimEnd('/').substringAfterLast('/').ifBlank { path }

/**
 * Оставить только верхние пути: если отмечено и «/photos/public», и
 * «/photos/public/2026», хранить надо только родителя — потомок уже входит
 * в него (так же делает веб).
 */
fun topRoots(checked: Set<String>): List<String> =
    checked.filter { p -> checked.none { q -> q != p && p.startsWith("$q/") } }.sorted()

/** Ближайший отмеченный предок пути — или null. */
fun coveredBy(path: String, checked: Set<String>): String? {
    var i = path.lastIndexOf('/')
    while (i > 0) {
        val p = path.substring(0, i)
        if (p in checked) return p
        i = p.lastIndexOf('/')
    }
    return null
}

/** Ближайшее вычеркивание (сам путь или предок) — или null. */
fun deniedBy(path: String, deny: Set<String>): String? {
    if (path in deny) return path
    var i = path.lastIndexOf('/')
    while (i > 0) {
        val p = path.substring(0, i)
        if (p in deny) return p
        i = p.lastIndexOf('/')
    }
    return null
}

/** Вычеркивания — только верхние и только внутри выданного корня. */
fun topDeny(roots: Set<String>, deny: Set<String>): List<String> {
    val tops = topRoots(roots)
    return deny.filter { p ->
        tops.any { p.startsWith("$it/") } && deny.none { q -> q != p && p.startsWith("$q/") }
    }.sorted()
}
