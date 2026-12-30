package ru.volk.gallerymobile.ui

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.core.content.ContextCompat
import ru.volk.gallerymobile.data.GalleryRepository
import ru.volk.gallerymobile.data.CrashLog
import ru.volk.gallerymobile.data.MediaFolder
import ru.volk.gallerymobile.data.MediaFolders
import ru.volk.gallerymobile.data.PhoneUpload
import ru.volk.gallerymobile.data.Settings
import ru.volk.gallerymobile.data.VAlbum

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
    onDelayChanged: () -> Unit = {},
    /** Включили выгрузку — сервер выдал личную папку, ленту надо перечитать. */
    onUploadEnabled: () -> Unit = {},
    /** Вышли из аккаунта: чистим ленту и всё, что было загружено под человеком. */
    onLogout: () -> Unit = {}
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
    // Полки на главной: две галочки. Живут на устройстве, как тема и язык —
    // на телефоне и на ноутбуке они могут быть разными.
    var memsOn by remember { mutableStateOf(Settings.memsOn(context)) }
    var eventsOn by remember { mutableStateOf(Settings.eventsOn(context)) }
    // Четыре вкладки: общие, просмотр, поиск и выгрузка. Раньше всё было одной
    // простынёй, и блок выгрузки терялся между языком и ползунком задержки.
    // Пояснение к пункту вкладки «Просмотр»: открывается диалогом и
    // закрывается кнопкой «Понятно». Раньше это был один текст на всю
    // вкладку, и он не отвечал на вопрос «а этот пункт что делает?».
    var infoTitle by remember { mutableStateOf("") }
    var infoText by remember { mutableStateOf("") }

    // «Просмотр» — всё, что про показ: полки на главной и спрятанные подборки.
    var tab by remember { mutableStateOf("main") }

    // Чужие подборки, спрятанные у себя. Список тянем при открытии вкладки:
    // на «Общих» он не нужен, а лишний запрос на каждом заходе — тоже.
    var hiddenAlbums by remember { mutableStateOf<List<VAlbum>>(emptyList()) }
    var hiddenLoaded by remember { mutableStateOf(false) }
    var hiddenBusyId by remember { mutableStateOf(0L) }
    LaunchedEffect(tab) {
        if (tab == "view") {
            hiddenAlbums = withContext(Dispatchers.IO) { repo.vAlbumsData().hidden }
            hiddenLoaded = true
        }
    }

    // что уже сохранено — чтобы не дёргать сервер и ленту впустую
    var savedBase by remember { mutableStateOf(Settings.baseUrl(context)) }
    var savedUser by remember { mutableStateOf(Settings.username(context)) }
    var savedPass by remember { mutableStateOf(Settings.password(context)) }

    // фокус на любом из полей = человек ещё набирает
    var baseFocus by remember { mutableStateOf(false) }
    var userFocus by remember { mutableStateOf(false) }
    var passFocus by remember { mutableStateOf(false) }
    // показать пароль: тот же глазик, что на веб-форме входа
    var passVisible by remember { mutableStateOf(false) }
    val typing = baseFocus || userFocus || passFocus

    var link by remember { mutableStateOf<LinkState>(LinkState.Idle) }
    var refreshing by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    // Пока шла проверка, данные могли измениться. Второй запрос поверх первого
    // запрещён (сервер банит за частые логины), поэтому помечаем «надо ещё раз»
    // и повторяем сразу после текущей.
    var again by remember { mutableStateOf(false) }

    // отпечаток введённых данных, для которых получен результат проверки.
    // Нужен, чтобы отличать «результат по этим данным» от «результат по старым»:
    // иначе человек правит пароль, а внизу висит вердикт от предыдущей попытки.
    // Адрес в отпечатке — нормализованный: когда проверка удалась и поле
    // переписывается в канонический вид ("домен" → "https://домен/"), это тот
    // же самый адрес, и вердикт не должен из-за него пропадать.
    val sig = "${Settings.normalizedBaseUrl(base)}|${user.trim()}|$pass"
    var resultSig by remember { mutableStateOf<String?>(null) }
    // отпечаток данных, по которым сервер уже отказал по логину/паролю:
    // повторно автоматически не проверяем — иначе сами себе устраиваем бан
    var failAuthSig by remember { mutableStateOf<String?>(null) }

    suspend fun doCheck(): GalleryRepository.CheckResult {
        // Пароль может быть пустым по-настоящему (гостевой вход) — его не требуем.
        // А без адреса и логина проверять нечего.
        // Тексты — короткие, без «в настройках»: человек уже на этом экране.
        if (base.isBlank()) {
            val bad = repo.msgBadAddress(inSettings = true)
            link = LinkState.Fail(bad)
            return GalleryRepository.CheckResult(bad)
        }
        if (user.isBlank()) {
            val bad = repo.msgCheckCreds(inSettings = true)
            link = LinkState.Fail(bad)
            return GalleryRepository.CheckResult(bad)
        }
        link = LinkState.Checking
        resultSig = null
        // Сторож: адрес может указывать в никуда, и тогда TCP-таймауты
        // складываются в минуту молчания. «Проверяю…» обязано чем-то кончиться.
        val res = try {
            kotlinx.coroutines.withTimeoutOrNull(30_000) {
                repo.testConnection(base, user.trim(), pass)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Экран пересобрался и отменил проверку — иначе спиннер висел бы вечно.
            link = LinkState.Idle
            resultSig = null
            throw e
        }
        if (res == null) {
            val slow = t(
                "Сервер не ответил за 30 секунд — проверьте адрес",
                "The server did not answer in 30 seconds — check the address"
            )
            link = LinkState.Fail(slow)
            resultSig = sig
            return GalleryRepository.CheckResult(slow)
        }
        link = if (res.ok) LinkState.Ok else LinkState.Fail(res.msg)
        // Отпечаток считаем по адресу, которым реально пустили: поле сейчас
        // перепишется в канонический вид, и вердикт должен остаться «свежим»,
        // иначе внизу навсегда повиснет «Проверю через пару секунд…».
        resultSig = if (res.ok && res.base.isNotBlank()) {
            "${Settings.normalizedBaseUrl(res.base)}|${user.trim()}|$pass"
        } else {
            sig
        }
        return res
    }

    suspend fun check() {
        if (checking) {
            again = true
            return
        }
        checking = true
        try {
            doCheck()
        } finally {
            checking = false
        }
        if (again) {
            again = false
            check()
        }
    }

    // Отказ именно по логину/паролю (или из-за блокировки после нескольких
    // попыток). Такой результат нельзя записывать в настройки: приложение
    // начнёт ходить по всем запросам с заведомо неверной парой и добьёт
    // блокировку. Сетевую ошибку сохранять можно — данные могут быть верные.
    fun isAuthFail(res: String): Boolean =
        res == repo.msgCheckCreds(inSettings = true) || res == repo.msgTooManyAttempts()

    // Единый путь «проверить и, если пустило, сохранить». Вызывается и из
    // паузы в наборе, и по «Готово» на клавиатуре.
    suspend fun verifyAndSave() {
        if (checking) {
            again = true
            return
        }
        checking = true
        try {
            val res = doCheck()
            if (res.ok) {
                failAuthSig = null
                // Сохраняем адрес, которым реально пустили: если человек набрал
                // «gallery.example.com» без схемы, в настройках останется
                // найденное «https://gallery.example.com/».
                val good = res.base.ifBlank { base }
                Settings.save(context, good, user, pass)
                savedBase = Settings.baseUrl(context)
                savedUser = Settings.username(context)
                savedPass = Settings.password(context)
                // Поле показывает канонический адрес: видно, по какому
                // протоколу соединились, и это же сравнение гасит повторную
                // проверку — «изменилось ли» теперь false.
                if (base != good) base = good
                onCredsChanged()
            } else if (isAuthFail(res.msg)) {
                // Запомнили: по этой паре больше автоматически не стучимся
                failAuthSig = sig
            }
        } finally {
            checking = false
        }
        if (again) {
            again = false
            verifyAndSave()
        }
    }

    // Одна проверка на «устоявшийся» ввод.
    //
    // Пока в поле кто-то печатает — в том числе стирает буквы — ни одного
    // запроса. Через 2 секунды тишины — ровно одна попытка входа.
    LaunchedEffect(typing, base, user, pass) {
        // Прошлая проверка могла быть отменена пересборкой экрана: «Проверяю…»
        // не имеет права жить само по себе.
        if (link is LinkState.Checking && !checking) link = LinkState.Idle
        // Сравниваем в нормализованном виде, а не сырой текст поля: адрес
        // "gallery.local:8091" и "http://gallery.local:8091/" — одно и то же,
        // и без нормализации проверка крутилась бы на каждом переключении
        // фокуса (а сервер блокирует IP после 8 неудачных логинов в минуту).
        // Текст в поле при этом не трогаем — иначе курсор прыгал бы под руками.
        val changed = Settings.normalizedBaseUrl(base) != savedBase || user.trim() != savedUser || pass != savedPass
        if (!changed) return@LaunchedEffect
        delay(2000)

        // По этим же данным уже был отказ по логину — второй раз не стучимся:
        // каждый лишний вход приближает минутную блокировку.
        if (failAuthSig == sig) {
            link = LinkState.Fail(repo.msgCheckCreds(inSettings = true))
            resultSig = sig
            return@LaunchedEffect
        }

        // Сначала проверяем, потом сохраняем. Раньше было наоборот, и
        // полустёртый пароль успевал уехать в настройки: все запросы шли
        // с неверной парой и сервер закрывал доступ на минуту.
        verifyAndSave()
    }

    // Уход с экрана. Если данные правились, но проверить их не успели
    // (или сервер был недоступен) — сохраняем, иначе правка потеряется.
    // Единственное исключение — заведомо неверная пара: её не пишем,
    // чтобы не сломать рабочий вход.
    val curBase by rememberUpdatedState(base)
    val curUser by rememberUpdatedState(user)
    val curPass by rememberUpdatedState(pass)
    DisposableEffect(Unit) {
        onDispose {
            val changed = Settings.normalizedBaseUrl(curBase) != savedBase ||
                curUser.trim() != savedUser || curPass != savedPass
            if (changed && failAuthSig != "$curBase|${curUser.trim()}|$curPass") {
                Settings.save(context, curBase, curUser, curPass)
            }
        }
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

    val logoutLabel = t("Выйти", "Log out")
    // Выход вынесен из низа экрана в шапку: там его видно сразу, а в подвале
    // он жил за тремя блоками и находился только прокруткой.
    fun doLogout() {
        Settings.logout(context)
        pass = ""
        savedPass = ""
        // «только что был отказ по этой паре» больше не про что
        failAuthSig = null
        link = LinkState.Idle
        resultSig = null
        onLogout()
    }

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
                Spacer(Modifier.weight(1f))
                // Выход — только пиктограммой: слово «Выйти» в шапке читается
                // как заголовок и спорит с названием экрана. Дверь со стрелкой
                // узнаётся и без подписи; для чтения с экрана подпись в семантике.
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable { doLogout() }
                        .semantics { contentDescription = logoutLabel },
                    contentAlignment = Alignment.Center
                ) {
                    // Обычный цвет, не красный: в шапке красное пятно читается
                    // как авария, а выход — рядовое действие.
                    LogoutIcon(WebColors.Muted, Modifier.size(19.dp))
                }
                Spacer(Modifier.width(8.dp))
                // Коротко и в углу: при разговоре видно сборку, а место на экране
                // не тратится на отдельную строку внизу.
                Text(
                    "v" + appVersion(context),
                    fontSize = 13.sp,
                    color = WebColors.Muted
                )
            }

            // Четыре вкладки в одну строку: подписи короткие, а шрифт мельче —
            // «Просмотр» иначе не влезал на узких экранах.
            SegmentedRow(
                options = listOf(
                    "main" to t("Общие", "General"),
                    "view" to t("Просмотр", "View"),
                    "search" to t("Поиск", "Search"),
                    "upload" to t("Выгрузка", "Upload")
                ),
                selected = tab,
                onSelect = { tab = it },
                small = true
            )

            if (tab == "main") {
            OutlinedTextField(
                value = base,
                onValueChange = { base = it },
                label = { Text(t("Адрес сервера", "Server address")) },
                // Схему можно не писать: без неё приложение само пробует
                // https и http и запоминает рабочий вариант.
                placeholder = { Text(t("IP:порт или имя сервера", "IP:port or host name"), fontSize = 14.sp) },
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
                visualTransformation = if (passVisible) VisualTransformation.None
                else PasswordVisualTransformation(),
                trailingIcon = {
                    // как в вебе: закрытый глаз с ресничками → открытый
                    IconButton(onClick = { passVisible = !passVisible }) {
                        EyeIcon(open = passVisible)
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        // «Готово» = закончил: убираем клавиатуру и проверяем сразу,
                        // не дожидаясь двух секунд тишины
                        focus.clearFocus()
                        scope.launch { verifyAndSave() }
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { passFocus = it.isFocused }
            )

            // Строка связи — сразу под паролем: раньше она висела в самом низу,
            // за блоком настроек, и её никто не видел без прокрутки.
            LinkStatus(link, typing, resultSig == sig, base.isBlank() || user.isBlank())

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

            } else if (tab == "view") {
            // ---------- полки на главной
            SectionTitle(
                t("На главной", "On the home screen"),
                big = true,
                onInfo = {
                    infoTitle = t("На главной", "On the home screen")
                    infoText = t(
                        "Полки, которые появляются над лентой. «В этот день» — " +
                            "снимки этого же числа в прошлые годы. «Собрать " +
                            "альбом?» — готовые подборки из архива: поездки, " +
                            "праздники, дни рождения и темы вроде рыбалки. " +
                            "Выключенную полку можно вернуть здесь же.",
                        "The rows above the feed. “On this day” shows photos " +
                            "taken on today’s date in past years. “Build an " +
                            "album?” offers ready-made sets from your archive: " +
                            "trips, holidays, birthdays and themes like fishing."
                    )
                }
            )
            CheckRow(
                label = t("В этот день", "On this day"),
                checked = memsOn,
                onInfo = {
                    infoTitle = t("В этот день", "On this day")
                    infoText = t(
                        "Фотографии этого же дня в прошлые годы. Тап по году " +
                            "открывает ленту этого дня, «Все» — все годы сразу.",
                        "Photos from this date in past years. Tap a year to " +
                            "open that day, “All” to see every year."
                    )
                },
                onChecked = {
                    memsOn = it
                    Settings.setMemsOn(context, it)
                }
            )
            CheckRow(
                label = t("Собрать альбом?", "Build an album?"),
                checked = eventsOn,
                onInfo = {
                    infoTitle = t("Собрать альбом?", "Build an album?")
                    infoText = t(
                        "Готовые подборки: поездки, праздники, дни рождения и " +
                            "темы. «Собрать» создаёт из подборки альбом, " +
                            "«Не надо» больше её не предлагает. Ленту подборок " +
                            "можно листать свайпом.",
                        "Ready-made sets: trips, holidays, birthdays and themes. " +
                            "“Build” turns one into an album, “No thanks” stops " +
                            "suggesting it. Swipe the row to see more."
                    )
                },
                onChecked = {
                    eventsOn = it
                    Settings.setEventsOn(context, it)
                }
            )

            Spacer(Modifier.height(10.dp))

            // ---------- скрытые подборки
            SectionTitle(
                t("Скрытые альбомы", "Hidden albums"),
                big = true,
                onInfo = {
                    infoTitle = t("Скрытые альбомы", "Hidden albums")
                    infoText = t(
                        "Подборки, которые вы убрали из своего списка. Альбом " +
                            "остаётся у владельца и у других людей — здесь его " +
                            "можно вернуть.",
                        "Albums you removed from your own list. They stay with " +
                            "the owner and other people — restore them here."
                    )
                }
            )
            if (!hiddenLoaded) {
                Text(t("Загружаю…", "Loading…"), fontSize = 12.sp, color = WebColors.Muted)
            } else if (hiddenAlbums.isEmpty()) {
                Text(
                    t("Нет скрытых альбомов.", "No hidden albums."),
                    fontSize = 12.sp,
                    color = WebColors.Muted
                )
            } else {
                hiddenAlbums.forEach { a ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(WebColors.Panel2)
                            .border(1.dp, WebColors.Line, RoundedCornerShape(9.dp))
                            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            a.displayName,
                            fontSize = 13.sp,
                            color = WebColors.Text,
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(WebColors.AccentSoft)
                                .clickable(enabled = hiddenBusyId != a.id) {
                                    scope.launch {
                                        hiddenBusyId = a.id
                                        val err = withContext(Dispatchers.IO) {
                                            repo.hideVAlbum(a.id, false)
                                        }
                                        hiddenAlbums = withContext(Dispatchers.IO) {
                                            repo.vAlbumsData().hidden
                                        }
                                        hiddenBusyId = 0L
                                        // Список в ленте живёт в другом месте —
                                        // просим перечитать её, иначе альбом
                                        // вернётся только после перезапуска.
                                        onUploadEnabled()
                                        if (err != null) {
                                            Notice.say(err)
                                        } else {
                                            Notice.say(
                                                t("Альбом снова в подборках", "Album is back in your list")
                                            )
                                        }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                t("Вернуть", "Restore"),
                                fontSize = 12.sp,
                                color = WebColors.AccentText
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            // Пояснение к пункту: диалог закрывается кнопкой «Понятно» —
            // сам текст на экране не висит и места не занимает.
            if (infoText.isNotEmpty()) {
                AlertDialog(
                    onDismissRequest = { infoText = "" },
                    title = { Text(infoTitle, fontSize = 16.sp) },
                    text = { Text(infoText, fontSize = 13.5.sp) },
                    confirmButton = {
                        TextButton(onClick = { infoText = "" }) {
                            Text(t("Понятно", "Got it"), color = WebColors.Accent)
                        }
                    }
                )
            }
            } else if (tab == "search") {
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

            Spacer(Modifier.height(8.dp))
            } else {
                PhoneUploadSection(context, onUploadEnabled)
            }
        }

        RefreshSpinner(rememberHeldRefreshing(refreshing))
    }
}

/**
 * Пиктограмма выхода: приоткрытая дверь и стрелка наружу — тот же знак,
 * что у кнопки «Выйти» в вебе. Рисуем сами: material-icons-extended
 * в проекте нет, и добавлять зависимость ради одной иконки нельзя
 * (сборка идёт офлайн).
 */
@Composable
private fun LogoutIcon(tint: Color, mod: Modifier = Modifier.size(22.dp)) {
    // имя параметра не size: внутри Canvas(size) у DrawScope своё поле size,
    // и обращение к нему затеняется — компилятор ругается на width()
    Canvas(mod) {
        val w = size.width
        val h = size.height
        val sw = w * 0.10f
        // дверь: три стороны рамки, правая открыта
        drawLine(tint, Offset(w * 0.12f, h * 0.10f), Offset(w * 0.12f, h * 0.90f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.12f, h * 0.10f), Offset(w * 0.48f, h * 0.10f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.12f, h * 0.90f), Offset(w * 0.48f, h * 0.90f), sw, StrokeCap.Round)
        // стрелка наружу
        drawLine(tint, Offset(w * 0.44f, h * 0.50f), Offset(w * 0.90f, h * 0.50f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.70f, h * 0.29f), Offset(w * 0.90f, h * 0.50f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.70f, h * 0.71f), Offset(w * 0.90f, h * 0.50f), sw, StrokeCap.Round)
    }
}

/** Полоска занятого места на сервере: занято / всего / свободно. */
@Composable
private fun SpaceBar(used: Long, quota: Long) {
    if (quota <= 0L) return
    val frac = (used.toFloat() / quota.toFloat()).coerceIn(0f, 1f)
    val pct = (frac * 100f).toInt()
    val left = (quota - used).coerceAtLeast(0L)
    // Цвет меняем заранее: у самой границы сервер начнёт отказывать в выгрузке,
    // и лучше увидеть это до того, как файлы посыпятся ошибками.
    val barColor = when {
        frac >= 0.95f -> WebColors.Bad
        frac >= 0.85f -> WebColors.AccentText
        else -> WebColors.Accent
    }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                t("Место на сервере", "Server space"),
                fontSize = 12.sp, color = WebColors.Muted
            )
            Spacer(Modifier.weight(1f))
            Text(
                humanSize(used) + " " + t("из", "of") + " " + humanSize(quota),
                fontSize = 12.sp, color = WebColors.Muted
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(WebColors.Line)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(frac)
                    .fillMaxHeight()
                    .background(barColor)
            )
        }
        Text(
            t("занято %d%% · свободно ", "%d%% used · ").format(pct) + humanSize(left),
            fontSize = 11.sp,
            color = if (frac >= 0.85f) barColor else WebColors.Muted,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/**
 * «Выгрузка фото и видео»: отдельная вкладка в настройках.
 *
 * Правила простые и явные: галочка включает выгрузку, каталоги человек выбирает
 * сам (приложение не решает за него), прогресс показывает текущий файл, его
 * каталог и процент, а ошибки видно списком и можно скопировать.
 */
@Composable
private fun PhoneUploadSection(context: Context, onEnabled: () -> Unit = {}) {
    val st by PhoneUpload.status.collectAsState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var server by remember { mutableStateOf<Boolean?>(null) }
    var used by remember { mutableStateOf(0L) }
    var quota by remember { mutableStateOf(0L) }
    // Галочка — единственный выключатель: включил, и телефон потихоньку
    // отдаёт выбранные каталоги; выключил — всё останавливается.
    var syncOn by remember { mutableStateOf(Settings.phoneSyncOn(context)) }
    // Выбранные каталоги живут в состоянии экрана: несохранённый выбор
    // должен быть виден сразу, а не после перезахода.
    var dirs by remember { mutableStateOf(Settings.phoneDirs(context)) }
    var folders by remember { mutableStateOf<List<MediaFolder>>(emptyList()) }
    var foldersLoaded by remember { mutableStateOf(false) }
    var showFolders by remember { mutableStateOf(false) }
    var wantEnable by remember { mutableStateOf(false) }
    var launcherError by remember { mutableStateOf("") }
    var showInfo by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    fun saveDirs(next: Set<String>) {
        dirs = next
        Settings.setPhoneDirs(context, next)
    }

    fun loadFolders() {
        scope.launch {
            val list = withContext(Dispatchers.IO) {
                runCatching { MediaFolders.list(context) }.getOrElse { emptyList() }
            }
            folders = list
            foldersLoaded = true
        }
    }

    fun hasPerms(): Boolean {
        val list = if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        return list.all {
            ContextCompat.checkSelfPermission(context, it) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    val perms = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) {
            // Разрешение дали — сразу показываем каталоги, иначе непонятно,
            // что делать дальше.
            loadFolders()
            showFolders = true
            if (wantEnable) {
                PhoneUpload.enable(context)
                syncOn = true
                onEnabled()
            }
        } else if (wantEnable) {
            launcherError = t("Без доступа к фото выгрузка невозможна",
                              "Upload needs access to your photos")
        }
        wantEnable = false
    }

    fun askPerms() {
        val list = if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        perms.launch(list)
    }

    fun toggle(on: Boolean) {
        // Любая беда с запуском — на экран, а не в «приложение закрылось».
        try {
            if (!on) {
                PhoneUpload.disable(context)
                syncOn = false
                return
            }
            if (!hasPerms()) {
                wantEnable = true
                askPerms()
                return
            }
            if (!foldersLoaded) loadFolders()
            PhoneUpload.enable(context)
            syncOn = true
            onEnabled()
            // Каталоги не выбраны — сразу предлагаем выбрать: иначе галочка
            // стоит, а выгружать нечего, и это выглядит как поломка.
            if (dirs.isEmpty()) showFolders = true
        } catch (e: Exception) {
            CrashLog.save(context, Thread.currentThread(), e)
            launcherError = e.javaClass.simpleName + ": " + (e.message ?: "")
        }
    }

    LaunchedEffect(Unit) {
        val s = PhoneUpload.refreshState(context)
        server = s?.enabled
        used = s?.used ?: 0
        quota = s?.quota ?: 0
        if (hasPerms()) loadFolders()
        // Админ перестал разрешать — гасим и нашу галочку, иначе она врёт.
        // Но только когда сервер это прямо сказал: `s == null` значит «не
        // спросили» (сеть/сессия), и гасить из-за этого нельзя — иначе после
        // установки галочка сама снималась и выгрузка стояла.
        if (s != null && s.enabled == false && Settings.phoneSyncOn(context)) {
            PhoneUpload.disable(context)
            syncOn = false
        } else if (Settings.phoneSyncOn(context)) {
            // Галочка стоит — выгрузка идёт сама. Раньше здесь только возвращалось
            // расписание (раз в 6 часов), и сразу после установки в блоке была
            // тишина, пока человек не снимет и не поставит галочку обратно.
            PhoneUpload.schedule(context)
            if (Settings.phoneDirs(context).isNotEmpty() &&
                !PhoneUpload.status.value.running
            ) {
                PhoneUpload.start(context)
            }
        }
    }

    // Три состояния, а не два. Пока сервер не ответил — «проверяю», а не сам
    // блок: иначе интерфейс выгрузки мигал на полсекунды у тех, кому она
    // запрещена, и только потом пропадал. Отказ тоже говорим словами, а не
    // пустой вкладкой.
    if (server == null) {
        Text(
            t("Проверяю доступ к выгрузке…", "Checking upload access…"),
            color = WebColors.Muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
        return
    }
    if (server == false) {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(
                t("Выгрузка фото и видео на сервер недоступна",
                  "Uploading photos and videos to the server is not available"),
                color = WebColors.Text,
                fontSize = 14.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                t("Обратитесь к администратору — он может включить её для вашей учётной записи.",
                  "Ask the administrator — they can enable it for your account."),
                color = WebColors.Muted,
                fontSize = 12.sp
            )
        }
        return
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = syncOn,
            onCheckedChange = { toggle(it) },
            colors = CheckboxDefaults.colors(checkedColor = WebColors.Accent)
        )
        Text(
            t("Выгружать фото и видео на сервер", "Upload photos and videos to the server"),
            fontSize = 14.sp,
            color = WebColors.Text,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { showInfo = true }) {
            Text("ⓘ", fontSize = 18.sp, color = WebColors.Muted)
        }
    }

    // ---------- каталоги: что именно уезжает
    val chosen = folders.filter { dirs.contains(it.path) }
    val chosenCount = chosen.sumOf { it.photos + it.videos }
    val chosenSize = chosen.sumOf { it.size }

    TextButton(
        onClick = {
            if (!hasPerms()) {
                launcherError = ""
                askPerms()
            } else {
                if (!foldersLoaded) loadFolders()
                showFolders = true
            }
        },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
    ) {
        Text(
            if (dirs.isEmpty()) {
                t("Выбрать каталоги", "Choose folders")
            } else {
                t("Каталоги: %d · %d файлов · %s",
                  "Folders: %d · %d files · %s").format(dirs.size, chosenCount, humanSize(chosenSize))
            },
            fontSize = 13.sp,
            color = WebColors.Accent
        )
    }
    if (dirs.isEmpty()) {
        Text(
            t("Пока не отмечено ни одного каталога — выгружать нечего.",
              "No folders selected yet — nothing to upload."),
            fontSize = 11.sp,
            color = WebColors.Muted
        )
    }

    // ---------- прогресс
    if (st.running) {
        val total = st.total.coerceAtLeast(1)
        LinearProgressIndicator(
            progress = (st.done.toFloat() / total).coerceIn(0f, 1f),
            modifier = Modifier.fillMaxWidth().height(6.dp).padding(top = 4.dp),
            color = WebColors.Accent
        )
        // Процент текущего файла: одно видео на полгигабайта иначе выглядит
        // как «зависло», даже когда всё идёт.
        val pct = if (st.currentSize > 0) {
            (st.currentPart * 100 / st.currentSize).toInt().coerceIn(0, 100)
        } else 0
        Text(
            t("%d из %d · %s", "%d of %d · %s")
                .format(st.done, st.total, st.message.ifBlank { t("Работаю", "Working") }) +
                (if (st.currentSize > 0) " · $pct%" else "") +
                (if (st.skipped > 0) t(" · пропущено %d", " · skipped %d").format(st.skipped) else ""),
            fontSize = 12.sp,
            color = WebColors.Muted
        )
        if (st.current.isNotBlank()) {
            Text(t("Файл: ", "File: ") + st.current, fontSize = 11.sp, color = WebColors.Muted)
        }
        if (st.from.isNotBlank()) {
            Text(
                t("Каталог: ", "Folder: ") + st.from.trimEnd('/'),
                fontSize = 11.sp, color = WebColors.Muted
            )
        }
        if (st.folder.isNotBlank()) {
            Text(t("Куда: ", "To: ") + st.folder, fontSize = 11.sp, color = WebColors.Muted)
        }
    } else {
        if (st.folder.isNotBlank()) {
            Text(t("Куда: ", "To: ") + st.folder, fontSize = 11.sp, color = WebColors.Muted)
        }
        if (st.message.isNotBlank()) {
            Text(
                st.message, fontSize = 12.sp,
                color = if (st.problem) WebColors.Bad else WebColors.Muted
            )
        }
        if (syncOn && dirs.isNotEmpty() && (st.failed > 0 || (st.total > 0 && st.done < st.total))) {
            TextButton(onClick = {
                launcherError = ""
                PhoneUpload.start(context)
            }) { Text(t("Повторить сейчас", "Retry now"), fontSize = 13.sp) }
        }
        if (launcherError.isNotBlank()) {
            Text(launcherError, fontSize = 11.sp, color = WebColors.Bad)
        }
    }

    // ---------- место на сервере
    // Показываем всегда, в том числе во время выгрузки: иначе непонятно,
    // сколько ещё влезет и не пора ли освободить место.
    SpaceBar(
        used = maxOf(used, st.used),
        quota = if (st.quota > 0) st.quota else quota
    )

    // ---------- ошибки: списком и с копированием
    if (st.errors.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text(
            t("Ошибки (%d):", "Errors (%d):").format(st.errors.size),
            fontSize = 12.sp, color = WebColors.Bad
        )
        st.errors.takeLast(8).forEach { line ->
            Text("• " + line, fontSize = 11.sp, color = WebColors.Bad)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(st.errors.joinToString("\n")))
                copied = true
            }) {
                Text(
                    if (copied) t("Скопировано", "Copied") else t("Скопировать ошибки", "Copy errors"),
                    fontSize = 12.sp, color = WebColors.Accent
                )
            }
            if (st.errors.size > 8) {
                Text(
                    t("показаны последние 8 из %d", "showing last 8 of %d").format(st.errors.size),
                    fontSize = 10.sp, color = WebColors.Muted
                )
            }
        }
    }

    // ---------- выбор каталогов
    if (showFolders) {
        AlertDialog(
            onDismissRequest = { showFolders = false },
            title = { Text(t("Каталоги телефона", "Phone folders")) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        t("Отметьте, откуда выгружать. Внутри отмеченного каталога берутся все фото и видео.",
                          "Tick the folders to upload from. Everything inside a ticked folder is taken."),
                        fontSize = 12.sp, color = WebColors.Muted
                    )
                    Spacer(Modifier.height(6.dp))
                    if (!foldersLoaded) {
                        Text(t("Читаю каталоги…", "Reading folders…"), fontSize = 12.sp)
                    } else if (folders.isEmpty()) {
                        Text(
                            t("Каталогов не видно. Проверьте доступ к фото.",
                              "No folders visible. Check photo access."),
                            fontSize = 12.sp, color = WebColors.Bad
                        )
                    }
                    folders.forEach { f ->
                        val on = dirs.contains(f.path)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable {
                                saveDirs(if (on) dirs - f.path else dirs + f.path)
                            }
                        ) {
                            Checkbox(
                                checked = on,
                                onCheckedChange = { saveDirs(if (on) dirs - f.path else dirs + f.path) },
                                colors = CheckboxDefaults.colors(checkedColor = WebColors.Accent)
                            )
                            Column(Modifier.weight(1f)) {
                                Text(f.path, fontSize = 13.sp, color = WebColors.Text)
                                Text(
                                    t("%d фото · %d видео · %s", "%d photos · %d videos · %s")
                                        .format(f.photos, f.videos, humanSize(f.size)),
                                    fontSize = 11.sp, color = WebColors.Muted
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row {
                        TextButton(onClick = { saveDirs(folders.map { it.path }.toSet()) }) {
                            Text(t("Отметить все", "Select all"), fontSize = 12.sp)
                        }
                        TextButton(onClick = { saveDirs(emptySet()) }) {
                            Text(t("Снять все", "Clear all"), fontSize = 12.sp)
                        }
                        TextButton(onClick = { loadFolders() }) {
                            Text(t("Обновить", "Refresh"), fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showFolders = false
                    // Выбрали каталоги при включённой галочке — пусть начнёт сразу.
                    if (syncOn && dirs.isNotEmpty()) PhoneUpload.start(context)
                }) { Text(t("Готово", "Done")) }
            }
        )
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text(t("Выгрузка с телефона", "Upload from phone")) },
            text = {
                Column {
                    Text(
                        t(
                            "Пока галочка включена, приложение потихоньку копирует " +
                                "фото и видео из выбранных вами каталогов на сервер — " +
                                "в фоне, небольшими порциями, только по Wi-Fi и когда " +
                                "аккумулятор не на нуле.",
                            "While the box is ticked, the app quietly copies photos and " +
                                "videos from the folders you chose to the server — in the " +
                                "background, in small batches, Wi-Fi only and when the " +
                                "battery is not low."
                        ),
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        t(
                            "• Выгружаются только отмеченные каталоги — другие не трогаем.\n" +
                                "• На телефоне ничего не удаляется — файлы только копируются.\n" +
                                "• Как только файл доехал, он появляется в галерее и находится " +
                                "поиском, в том числе смысловым.\n" +
                                "• Вам доступно %1\$s. Нужно больше — попросите администратора.",
                            "• Only ticked folders are uploaded — the rest is untouched.\n" +
                                "• Nothing is deleted from the phone — files are only copied.\n" +
                                "• Once a file arrives it shows up in the gallery and in search, " +
                                "including semantic search.\n" +
                                "• You have %1\$s available. Need more — ask the administrator."
                        ).format(humanSize(quota)),
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) { Text(t("Понятно", "Got it")) }
            }
        )
    }
}

/** Размер по-человечески: «1,2 ГБ», «840 МБ». */
private fun humanSize(bytes: Long): String {
    val gb = 1024.0 * 1024 * 1024
    return when {
        bytes >= gb -> "%.1f ГБ".format(bytes / gb)
        bytes >= 1024 * 1024 -> "%d МБ".format(bytes / (1024 * 1024))
        bytes >= 1024 -> "%d КБ".format(bytes / 1024)
        else -> "$bytes Б"
    }
}

/**
 * Глаз для поля пароля — повторяет иконку с веб-формы входа: закрытый глаз
 * с ресничками, когда пароль скрыт, открытый со зрачком, когда показан.
 * Рисуем вручную по сетке 24×24, поэтому не тянем лишнюю библиотеку иконок.
 */
@Composable
private fun EyeIcon(open: Boolean) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(22.dp)) {
        val k = size.width / 24f
        val st = Stroke(width = 2f * k, cap = StrokeCap.Round)
        fun o(x: Float, y: Float) = Offset(x * k, y * k)
        if (!open) {
            // веко: дуга книзу от (2,8) к (22,8)
            val lid = Path().apply {
                moveTo(2f * k, 8f * k)
                quadraticBezierTo(12f * k, 19f * k, 22f * k, 8f * k)
            }
            drawPath(lid, tint, style = st)
            // четыре реснички
            drawLine(tint, o(4f, 14.2f), o(5.7f, 12.2f), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(tint, o(20f, 14.2f), o(18.3f, 12.2f), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(tint, o(8.6f, 17f), o(9.3f, 14.2f), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(tint, o(15.4f, 17f), o(14.7f, 14.2f), strokeWidth = 2f * k, cap = StrokeCap.Round)
        } else {
            // открытый глаз: два века + зрачок
            val upper = Path().apply {
                moveTo(2f * k, 12f * k)
                quadraticBezierTo(12f * k, 2.5f * k, 22f * k, 12f * k)
            }
            val lower = Path().apply {
                moveTo(2f * k, 12f * k)
                quadraticBezierTo(12f * k, 21.5f * k, 22f * k, 12f * k)
            }
            drawPath(upper, tint, style = st)
            drawPath(lower, tint, style = st)
            drawCircle(tint, radius = 3f * k, center = o(12f, 12f), style = st)
        }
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

/** Версия из манифеста: BuildConfig не включён, а PackageManager есть всегда. */
private fun appVersion(context: android.content.Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull() ?: ""

/** Заголовок раздела настроек — мелкий, серый, без украшений. */
@Composable
private fun SectionTitle(
    text: String,
    /** Чуть крупнее: у «Просмотра» разделов всего два, и они терялись. */
    big: Boolean = false,
    /** Кружок «i» напротив заголовка: пояснение открывается диалогом. */
    onInfo: (() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            fontSize = if (big) 13.5.sp else 12.sp,
            color = if (big) WebColors.Text else WebColors.Muted
        )
        if (onInfo != null) {
            Spacer(Modifier.width(6.dp))
            InfoCircle(onInfo)
        }
    }
}

/** Кружок «i»: маленькая кнопка рядом с подписью. */
@Composable
private fun InfoCircle(onClick: () -> Unit) {
    Box(
        Modifier
            .size(19.dp)
            .clip(CircleShape)
            .background(WebColors.Accent.copy(alpha = 0.18f))
            .border(1.dp, WebColors.Accent.copy(alpha = 0.55f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text("i", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = WebColors.Text)
    }
}

/**
 * Ряд кнопок-переключателей (тема, язык). Ровно как чипы в галерее:
 * Panel2 + Line, активная — AccentSoft + AccentText.
 */
@Composable
private fun SegmentedRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    /** Мелкий шрифт: когда вкладок четыре и подписи длинные. */
    small: Boolean = false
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
                    fontSize = if (small) 12.sp else 13.sp,
                    maxLines = 1,
                    color = if (active) WebColors.AccentText else WebColors.Text
                )
            }
        }
    }
}

/**
 * Короткая галочка: квадратик и подпись. Вся строка кликабельна — целиться
 * в 18-пиксельный квадрат пальцем бессмысленно.
 */
@Composable
private fun CheckRow(
    label: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    /** Пояснение к пункту: «i» стоит справа, напротив самой строки. */
    onInfo: (() -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onChecked(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onChecked(it) },
            colors = CheckboxDefaults.colors(checkedColor = WebColors.Accent)
        )
        Text(label, fontSize = 14.sp, color = WebColors.Text, maxLines = 1,
            modifier = Modifier.weight(1f, fill = false))
        if (onInfo != null) {
            Spacer(Modifier.weight(1f))
            InfoCircle(onInfo)
        }
    }
}
