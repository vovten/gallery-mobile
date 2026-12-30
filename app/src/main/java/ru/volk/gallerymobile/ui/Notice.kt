package ru.volk.gallerymobile.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Лёгкий текст по центру экрана — единственное сообщение приложения.
 *
 * Живёт вне Compose-дерева, поэтому сказать можно откуда угодно: из жеста в
 * просмотрщике, из листа «поделиться», из настроек. Плашек и всплывашек внизу
 * больше нет: там фильтры и счётчики, и сообщение читается как часть
 * интерфейса, а не как ответ сервера.
 */
object Notice {
    /** Текущий текст; пустая строка = ничего не показываем. */
    var text by mutableStateOf("")

    /** Номер сообщения: одинаковый текст, сказанный дважды, покажется снова. */
    var seq by mutableStateOf(0)
        private set

    fun say(message: String) {
        if (message.isBlank()) return
        text = message
        seq++
    }

    fun clear() {
        text = ""
    }
}
