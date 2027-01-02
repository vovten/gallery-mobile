package ru.vovten.gallery.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Languages. Russian by default; English so the app does not look homemade to
 * people who do not use Russian. Translations sit right in the call sites:
 * `t("Все фото", "All photos")` shows both variants side by side, and there is no
 * need to chase a string in resources.
 */
object Lang {
    var code by mutableStateOf("ru")
        private set

    val isRu: Boolean get() = code == "ru"

    fun set(value: String) {
        code = if (value == "en") "en" else "ru"
    }

    fun t(
        ru: String,
        en: String,
    ): String = if (isRu) ru else en

    /** Months in the nominative case — for breadcrumbs, cards and captions. */
    private val MONTHS_RU =
        listOf(
            "Январь",
            "Февраль",
            "Март",
            "Апрель",
            "Май",
            "Июнь",
            "Июль",
            "Август",
            "Сентябрь",
            "Октябрь",
            "Ноябрь",
            "Декабрь",
        )

    private val MONTHS_EN =
        listOf(
            "January",
            "February",
            "March",
            "April",
            "May",
            "June",
            "July",
            "August",
            "September",
            "October",
            "November",
            "December",
        )

    /** The genitive case — "21 декабря 2026". */
    private val MONTHS_GEN_RU =
        listOf(
            "января",
            "февраля",
            "марта",
            "апреля",
            "мая",
            "июня",
            "июля",
            "августа",
            "сентября",
            "октября",
            "ноября",
            "декабря",
        )

    fun month(index1: Int): String =
        if (isRu) {
            MONTHS_RU.getOrElse(index1 - 1) { index1.toString() }
        } else {
            MONTHS_EN.getOrElse(index1 - 1) { index1.toString() }
        }

    /** "21 декабря 2026" / "December 21, 2026". */
    fun dateLong(
        day: Int,
        month1: Int,
        year: Int,
    ): String =
        if (isRu) {
            "$day ${MONTHS_GEN_RU.getOrElse(month1 - 1) { month1.toString() }} $year"
        } else {
            "${month(month1)} $day, $year"
        }

    /** "29 декабря" from MM-DD: the day and the month in the genitive case. */
    fun dayLabel(mmdd: String): String {
        val parts = mmdd.split("-")
        val m = parts.getOrNull(0)?.toIntOrNull() ?: return ""
        val d = parts.getOrNull(1)?.toIntOrNull() ?: return ""
        if (m !in 1..12) return ""
        return if (isRu) {
            "$d ${MONTHS_GEN_RU.getOrElse(m - 1) { m.toString() }}"
        } else {
            "${MONTHS_EN[m - 1]} $d"
        }
    }

    /** "21.12.2026" — the same in both locales, but kept here for consistency. */
    fun months(): List<String> = if (isRu) MONTHS_RU else MONTHS_EN
}

/** A short alias for places where `Lang.` is too long. */
fun t(
    ru: String,
    en: String,
): String = Lang.t(ru, en)
