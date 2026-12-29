package ru.volk.gallerymobile.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Языки. По умолчанию русский; английский — чтобы приложение не выглядело
 * кустарно у тех, кто им не пользуется. Переводы лежат прямо в вызовах:
 * `t("Все фото", "All photos")` — так видно оба варианта рядом и не нужно
 * бегать за строкой в ресурсы.
 */
object Lang {

    var code by mutableStateOf("ru")
        private set

    val isRu: Boolean get() = code == "ru"

    fun set(value: String) {
        code = if (value == "en") "en" else "ru"
    }

    fun t(ru: String, en: String): String = if (isRu) ru else en

    /** Месяцы в именительном падеже — для крошек, карточек и подписей. */
    private val MONTHS_RU = listOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
    )

    private val MONTHS_EN = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    /** Родительный падеж — «21 декабря 2026». */
    private val MONTHS_GEN_RU = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    )

    fun month(index1: Int): String =
        if (isRu) MONTHS_RU.getOrElse(index1 - 1) { index1.toString() }
        else MONTHS_EN.getOrElse(index1 - 1) { index1.toString() }

    /** «21 декабря 2026» / «December 21, 2026». */
    fun dateLong(day: Int, month1: Int, year: Int): String = if (isRu) {
        "$day ${MONTHS_GEN_RU.getOrElse(month1 - 1) { month1.toString() }} $year"
    } else {
        "${month(month1)} $day, $year"
    }

    /** «29 декабря» из MM-DD: число и месяц в родительном падеже. */
    fun dayLabel(mmdd: String): String {
        val parts = mmdd.split("-")
        val m = parts.getOrNull(0)?.toIntOrNull() ?: return ""
        val d = parts.getOrNull(1)?.toIntOrNull() ?: return ""
        if (m !in 1..12) return ""
        return if (isRu) "$d ${MONTHS_GEN_RU.getOrElse(m - 1) { m.toString() }}"
        else "${MONTHS_EN[m - 1]} $d"
    }

    /** «21.12.2026» — одинаково в обеих локалях, но на всякий случай здесь. */
    fun months(): List<String> = if (isRu) MONTHS_RU else MONTHS_EN
}

/** Короткий псевдоним для мест, где `Lang.` слишком длинно. */
fun t(ru: String, en: String): String = Lang.t(ru, en)
