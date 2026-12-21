package ru.volk.gallerymobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.volk.gallerymobile.data.GalleryRepository
import ru.volk.gallerymobile.data.Settings

/** Состояние проверки связи — только для показа внизу экрана. */
private sealed class LinkState {
    /** Ещё не проверяли: человек вводит данные, дёргать сервер нельзя. */
    object Idle : LinkState()
    object Checking : LinkState()
    object Ok : LinkState()
    class Fail(val text: String) : LinkState()
}

/**
 * Настройки. Кнопки «Сохранить» нет: адрес/логин/пароль пишутся сами, когда
 * человек закончил ввод, — и только потом проверяется связь.
 *
 * Так сделано специально: сервер блокирует IP после 8 неудачных логинов
 * в минуту, а автопроверка на каждой паузе в наборе съедала этот лимит
 * за один заход в настройки.
 *
 * Стёртое поле — это тоже значение. Оно сохраняется пустым и остаётся пустым
 * после перезапуска: умолчания подставляются только пока ключа нет вовсе.
 */
@OptIn(ExperimentalMaterialApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    onCredsChanged: () -> Unit = {},
    onDelayChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val repo = remember { GalleryRepository(context) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    var base by remember { mutableStateOf(Settings.baseUrl(context)) }
    var user by remember { mutableStateOf(Settings.username(context)) }
    var pass by remember { mutableStateOf(Settings.password(context)) }
    var delayMs by remember { mutableStateOf(Settings.searchDelayMs(context)) }
    var themeMode by remember { mutableStateOf(WebColors.mode) }
    var langCode by remember { mutableStateOf(Lang.code) }

    // что уже сохранено — чтобы не дёргать сервер и ленту впустую
    var savedBase by remember { mutableStateOf(Settings.baseUrl(context)) }
    var savedUser by remember { mutableStateOf(Settings.username(context)) }
    var savedPass by remember { mutableStateOf(Settings.password(context)) }

    // фокус на любом из полей = человек ещё набирает
    var baseFocus by remember { mutableStateOf(false) }
    var userFocus by remember { mutableStateOf(false) }
    var passFocus by remember { mutableStateOf(false) }
    val typing = baseFocus || userFocus || passFocus

    var link by remember { mutableStateOf<LinkState>(LinkState.Idle) }
    var refreshing by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }

    // отпечаток введённых данных, для которых получен результат проверки.
    // Нужен, чтобы отличать «результат по этим данным» от «результат по старым»:
    // иначе человек правит пароль, а внизу висит вердикт от предыдущей попытки.
    val sig = "$base|${user.trim()}|$pass"
    var resultSig by remember { mutableStateOf<String?>(null) }

    suspend fun doCheck() {
        // Пароль может быть пустым по-настоящему (гостевой вход) — его не требуем.
        // А без адреса и логина проверять нечего.
        if (base.isBlank()) {
            link = LinkState.Fail(
                t("Укажите адрес сервера в настройках", "Set the server address in settings")
            )
            return
        }
        if (user.isBlank()) {
            link = LinkState.Fail(
                t(
                    "Проверьте в настройках логин и пароль для подключения к серверу",
                    "Check the login and password for the server in settings"
                )
            )
            return
        }
        link = LinkState.Checking
        resultSig = null
        // На главном экране те же тексты, что показываются здесь — поэтому
        // формулировки одинаковые: человек не должен гадать, где ошибка.
        val res = repo.testConnection(base, user.trim(), pass)
        link = if (res.startsWith("OK")) LinkState.Ok else LinkState.Fail(res)
        resultSig = sig
    }

    suspend fun check() {
        if (checking) return
        checking = true
        try {
            doCheck()
        } finally {
            checking = false
        }
    }

    // Одна проверка на «устоявшийся» ввод.
    //
    // Фокус сам по себе ненадёжен: человек может набрать пароль и остаться
    // в поле, а без проверки он решит, что приложение сломалось. Поэтому
    // ждём тишины в наборе. «Готово» на клавиатуре снимает фокус и ускоряет
    // дело до 300 мс — но и без него проверка случится через 3 секунды.
    LaunchedEffect(typing, base, user, pass) {
        // Сравниваем в нормализованном виде, а не сырой текст поля: адрес
        // "gallery.local:8091" и "http://gallery.local:8091/" — одно и то же,
        // и без нормализации проверка крутилась бы на каждом переключении
        // фокуса (а сервер блокирует IP после 8 неудачных логинов в минуту).
        // Текст в поле при этом не трогаем — иначе курсор прыгал бы под руками.
        val changed = Settings.normalizedBaseUrl(base) != savedBase || user.trim() != savedUser || pass != savedPass
        if (!changed) return@LaunchedEffect
        delay(if (typing) 1500 else 300)

        // Сохраняем всегда, даже пустое: стёртое поле — это тоже решение,
        // и оно должно пережить закрытие экрана. Раньше пустое значение
        // блокировало запись, а поле при следующем входе возвращало умолчание —
        // выглядело как «не сохраняется».
        Settings.save(context, base, user, pass)

        savedBase = Settings.baseUrl(context)
        savedUser = Settings.username(context)
        savedPass = Settings.password(context)
        onCredsChanged()
        check()
    }

    // Первый заход: связь показываем сразу, но без записи в лог — просто «кто там»
    LaunchedEffect(Unit) {
        check()
    }

    // задержка поиска — сохраняем сразу
    LaunchedEffect(delayMs) {
        Settings.setSearchDelayMs(context, delayMs)
        onDelayChanged()
    }

    val pullState = rememberPullRefreshState(
        refreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                check()
                refreshing = false
            }
        }
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(WebColors.Bg)
            .pullRefresh(pullState)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = t("Назад", "Back"),
                    tint = WebColors.Muted,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onBack() }
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    t("Настройки", "Settings"),
                    fontSize = 24.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            OutlinedTextField(
                value = base,
                onValueChange = { base = it },
                label = { Text(t("Адрес сервера", "Server address")) },
                placeholder = { Text(t("URL или IP:порт", "URL or IP:port"), fontSize = 14.sp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { baseFocus = it.isFocused }
            )

            OutlinedTextField(
                value = user,
                onValueChange = { user = it },
                label = { Text(t("Логин", "Username")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { userFocus = it.isFocused }
            )

            OutlinedTextField(
                value = pass,
                onValueChange = { pass = it },
                label = { Text(t("Пароль", "Password")) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        // «Готово» = закончил: убираем клавиатуру и проверяем сразу
                        focus.clearFocus()
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { passFocus = it.isFocused }
            )

            Text(
                t(
                    "Проверка запустится сама, когда закончишь ввод, — или нажми «Готово» на клавиатуре.",
                    "The check starts by itself when you finish typing — or tap “Done” on the keyboard."
                ),
                fontSize = 12.sp,
                color = WebColors.Muted
            )

            Spacer(Modifier.height(6.dp))

            // ---------- внешний вид
            SectionTitle(t("Внешний вид", "Appearance"))
            SegmentedRow(
                options = listOf(
                    "dark" to t("Тёмная", "Dark"),
                    "light" to t("Светлая", "Light"),
                    "system" to t("Как в системе", "System")
                ),
                selected = themeMode,
                onSelect = {
                    themeMode = it
                    WebColors.mode = it
                    Settings.setThemeMode(context, it)
                }
            )

            Spacer(Modifier.height(6.dp))

            // ---------- язык
            SectionTitle(t("Язык", "Language"))
            SegmentedRow(
                options = listOf("ru" to "Русский", "en" to "English"),
                selected = langCode,
                onSelect = {
                    langCode = it
                    Lang.set(it)
                    Settings.setLang(context, it)
                }
            )

            Spacer(Modifier.height(6.dp))

            Text(
                t(
                    "Задержка поиска: ${(delayMs / 1000.0).toString().let { v -> if (v.endsWith(".0")) v.dropLast(2) else v }} с",
                    "Search delay: ${(delayMs / 1000.0).toString().let { v -> if (v.endsWith(".0")) v.dropLast(2) else v }} s"
                ),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                t(
                    "Сколько ждать после конца ввода, прежде чем искать.",
                    "How long to wait after typing before searching."
                ),
                fontSize = 12.sp,
                color = WebColors.Muted
            )
            Slider(
                value = delayMs.toFloat(),
                onValueChange = { delayMs = (it / 100f).toInt() * 100L },
                valueRange = 300f..4000f,
                steps = 36
            )

            Spacer(Modifier.height(10.dp))
            LinkStatus(link, typing, resultSig == sig, base.isBlank() || user.isBlank())
            Spacer(Modifier.height(24.dp))
        }

        PullRefreshIndicator(
            refreshing = refreshing,
            state = pullState,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding(),
            backgroundColor = WebColors.Panel2,
            contentColor = WebColors.Accent,
            scale = true
        )
    }
}

/** Строка состояния связи: зелёная точка — ок, красная — ошибка, спиннер — проверяю. */
@Composable
private fun LinkStatus(link: LinkState, typing: Boolean, fresh: Boolean, incomplete: Boolean) {
    // Нет адреса или логина — проверять нечего, и обещать проверку нельзя.
    // Раньше в этом случае висело серое «Проверю через пару секунд…» вечно.
    if (incomplete) {
        val msg = if (typing) {
            t("Заполни адрес и логин — тогда проверю связь", "Fill in address and login to test the connection")
        } else {
            t("Адрес или логин пустой — проверять нечего", "Address or login is empty — nothing to check")
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(WebColors.Muted))
            Spacer(Modifier.width(10.dp))
            Text(msg, color = WebColors.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        }
        return
    }

    // Есть готовый вердикт по текущим данным — показываем его, даже если человек
    // ещё сидит в поле. Иначе он видит, как строка краснеет, но не видит причину.
    val showResult = fresh && (link is LinkState.Ok || link is LinkState.Fail)
    val color = when {
        showResult && link is LinkState.Ok -> WebColors.Ok
        showResult && link is LinkState.Fail -> WebColors.Bad
        else -> WebColors.Muted
    }
    val text = when {
        showResult && link is LinkState.Ok -> t("Соединение установлено", "Connected")
        showResult && link is LinkState.Fail -> (link as LinkState.Fail).text
        link is LinkState.Checking -> t("Проверяю…", "Checking…")
        typing -> t("Проверю через пару секунд…", "Will check in a couple of seconds…")
        link is LinkState.Idle -> t("Состояние связи неизвестно", "Connection state unknown")
        else -> t("Данные изменены, проверю…", "Credentials changed, checking…")
    }

    // без панели: строка состояния — просто надпись на общем фоне
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (link is LinkState.Checking && !typing) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = WebColors.Muted
            )
        } else {
            Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        }
        Spacer(Modifier.width(10.dp))
        Text(text, color = color, fontSize = 13.sp, modifier = Modifier.weight(1f))
    }
}

/** Заголовок раздела настроек — мелкий, серый, без украшений. */
@Composable
private fun SectionTitle(text: String) {
    Text(text, fontSize = 12.sp, color = WebColors.Muted)
}

/**
 * Ряд кнопок-переключателей (тема, язык). Ровно как чипы в галерее:
 * Panel2 + Line, активная — AccentSoft + AccentText.
 */
@Composable
private fun SegmentedRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (key, label) ->
            val active = key == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) WebColors.AccentSoft else WebColors.Panel2)
                    .border(
                        1.dp,
                        if (active) WebColors.Accent.copy(alpha = 0.45f) else WebColors.Line,
                        RoundedCornerShape(9.dp)
                    )
                    .clickable { onSelect(key) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 13.sp,
                    color = if (active) WebColors.AccentText else WebColors.Text
                )
            }
        }
    }
}
