package ru.volk.gallerymobile.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Обновление «потянуть вниз»: маленькая крутилка по центру экрана.
 *
 * Штатный PullRefreshIndicator рисует кольцо у верхней кромки — оно то
 * появляется на полкадра, то наезжает на шапку, и Вова просил его убрать.
 * Жест остаётся тот же (rememberPullRefreshState), просто без своего кольца.
 */
object Refresh {
    /** Сколько минимум держим крутилку, чтобы она не мигнула одним кадром. */
    const val MIN_MS = 1500L
}

/**
 * Показывает «обновляемся» не меньше [minMs] с момента старта: иначе на быстром
 * ответе (а сервер локальный, отвечает за 100 мс) кольцо мигало и казалось,
 * что свайп не сработал.
 */
@Composable
fun rememberHeldRefreshing(raw: Boolean, minMs: Long = Refresh.MIN_MS): Boolean {
    var shownAt by remember { mutableStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(raw) {
        if (raw) {
            if (!held) {
                shownAt = System.currentTimeMillis()
                held = true
            }
        } else if (held) {
            val left = minMs - (System.currentTimeMillis() - shownAt)
            if (left > 0L) delay(left)
            held = false
        }
    }
    return held || raw
}

/**
 * Крутилка по центру. Тапов не забирает: у Box без обработчиков жестов
 * касания уходят в список под ней, так что можно листать, пока идёт обновление.
 */
@Composable
fun RefreshSpinner(visible: Boolean, modifier: Modifier = Modifier) {
    if (!visible) return
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            color = WebColors.Accent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(34.dp)
        )
    }
}
