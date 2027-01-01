package ru.volk.gallerymobile.logic

/**
 * Приведение адреса сервера к канону.
 *
 * Человек вводит «192.168.1.51:8091» — без схемы и без слэша на конце. Retrofit
 * с таким адресом собирает запрос в никуда, поэтому адрес нормализуется один раз
 * при сохранении и потом сравнивается с введённым («изменилось ли»), чтобы поле
 * не переписывалось молча.
 *
 * Пустая строка — это осознанный выбор («стёр адрес»), её и возвращаем.
 */
fun normalizeBaseUrl(raw: String): String {
    var v = raw.trim()
    if (v.isEmpty()) return ""
    val lower = v.lowercase()
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) v = "http://$v"
    // Схему не трогаем (её регистр безразличен), а хвостовые слэши сводим к одному:
    // «host//», «host» и «host/» — это один и тот же сервер.
    val scheme = v.substringBefore("://") + "://"
    val rest = v.substringAfter("://")
    return scheme + rest.trim('/') + "/"
}

/** Похоже ли на адрес, который вообще имеет смысл сохранять (есть хост). */
fun looksLikeAddress(raw: String): Boolean {
    val v = normalizeBaseUrl(raw)
    if (v.isEmpty()) return false
    val hostPart = v.substringAfter("://").substringBefore('/')
    return hostPart.isNotBlank() && !hostPart.startsWith(":") && !hostPart.startsWith(".")
}
