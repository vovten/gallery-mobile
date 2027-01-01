package ru.volk.gallerymobile.logic

/**
 * Как показывать человека в списках: сначала имя и фамилия, потом полное имя,
 * потом логин. Логин — это для входа, а не для чтения; «vovten» в списке родни
 * выглядит как ошибка, если известно, что это Владимир.
 *
 * Отдельно — буква для аватара, когда фото нет.
 */

fun userDisplayName(
    firstName: String?,
    lastName: String?,
    fullName: String?,
    username: String?
): String {
    val full = ((firstName ?: "").trim() + " " + (lastName ?: "").trim()).trim()
    return full
        .ifEmpty { (fullName ?: "").trim() }
        .ifEmpty { (username ?: "").trim() }
}

/** Первая буква имени (или логина); «?» — если и там пусто. */
fun userInitial(firstName: String?, username: String?): String {
    val name = (firstName ?: "").trim().ifEmpty { (username ?: "").trim() }
    return name.take(1).uppercase().ifEmpty { "?" }
}
