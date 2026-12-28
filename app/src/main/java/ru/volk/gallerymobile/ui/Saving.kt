package ru.volk.gallerymobile.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Общая плашка «Сохранение…» для всего приложения.
 *
 * Считает не экран, а сетевой слой ([ru.volk.gallerymobile.data.SavingInterceptor]):
 * любой запрос, который что-то пишет на сервер, поднимает счётчик. Так плашка
 * появляется и там, где о ней забыли бы: избранное, скрытие, дата фото,
 * альбомы, учётки, настройки, лица.
 *
 * Показ держим минимум [MIN_MS]: иначе на быстром ответе она мигает и человек
 * не понимает, сохранилось ли вообще. Вова просил 1,5–2 секунды — берём 1,8.
 */
object Saving {
    const val MIN_MS = 1800L

    /** Сколько записей сейчас в полёте. */
    var pending by mutableStateOf(0)
        private set

    /** Что писать в плашке: «Сохранение…» или «Удаление…». */
    var label by mutableStateOf("Сохранение…")
        private set

    /** Видимость считает [SavingOverlay] — там есть корутина и время. */
    var visible by mutableStateOf(false)
        internal set

    fun begin(text: String) {
        if (pending == 0) label = text
        pending++
    }

    fun end() {
        if (pending > 0) pending--
    }
}

/** Пилюля с крутилкой — её показывают и оверлей, и диалоги. */
@Composable
fun SavingPill() {
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(WebColors.Panel2)
            .border(1.dp, WebColors.Line, RoundedCornerShape(10.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            color = WebColors.Accent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(Saving.label, color = WebColors.Text, fontSize = 13.sp)
    }
}

/**
 * Слой поверх всего приложения. Ставится последним ребёнком в корневой Box:
 * плашка всегда в центре активного экрана, тапы не перехватывает
 * (у Box без обработчиков нет pointer input).
 */
@Composable
fun SavingOverlay() {
    // До какого момента плашка обязана висеть: считаем от начала записи,
    // а не от конца, иначе серия быстрых правок мигала бы каждую.
    var until by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Saving.pending) {
        if (Saving.pending > 0) {
            val now = SystemClock.uptimeMillis()
            if (now + Saving.MIN_MS > until) until = now + Saving.MIN_MS
            Saving.visible = true
        } else if (Saving.visible) {
            val left = until - SystemClock.uptimeMillis()
            if (left > 0) delay(left)
            if (Saving.pending == 0) Saving.visible = false
        }
    }

    if (Saving.visible) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SavingPill() }
    }
}
