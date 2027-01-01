package ru.vovten.gallery.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.vovten.gallery.data.GalleryRepository
import ru.vovten.gallery.data.Settings
import ru.vovten.gallery.data.VAlbum
import ru.vovten.gallery.logic.isCleartextToInternet

/**
 * Settings. There is no "Save" button: the address/login/password write
 * themselves when the person finishes typing — and only then is the connection
 * checked.
 *
 * This is deliberate: the server blocks an IP after 8 failed logins per minute,
 * and an auto-check on every pause in typing would eat that limit in a single
 * visit to the settings.
 *
 * An erased field is a value too. It is saved empty and stays empty after a
 * restart: defaults are substituted only while the key does not exist at all.
 */
@OptIn(ExperimentalMaterialApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    onCredsChanged: () -> Unit = {},
    onDelayChanged: () -> Unit = {},
    /** Uploading was enabled — the server issued a personal folder, the feed must be re-read. */
    onUploadEnabled: () -> Unit = {},
    /** Signed out: we clear the feed and everything that was loaded under the person. */
    onLogout: () -> Unit = {},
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
    // Shelves on the main screen: two ticks. They live on the device, like the theme
    // and the language — on the phone and on the laptop they can differ.
    var memsOn by remember { mutableStateOf(Settings.memsOn(context)) }
    var eventsOn by remember { mutableStateOf(Settings.eventsOn(context)) }
    // Four tabs: general, view, search and upload. It used to be one long sheet,
    // and the upload block got lost between the language and the delay slider. The
    // explanation for a "View" tab item: it opens in a dialog and is closed with a
    // "Got it" button. It used to be one text for the whole tab, and it did not
    // answer the question "what does this item do?".
    var infoTitle by remember { mutableStateOf("") }
    var infoText by remember { mutableStateOf("") }

    // "View" — everything about showing: the shelves on the main screen and the hidden collections.
    var tab by remember { mutableStateOf("main") }

    // Other people's collections hidden locally. The list is fetched when the tab
    // opens: on "General" it is not needed, and an extra request on every visit is
    // not needed either.
    var hiddenAlbums by remember { mutableStateOf<List<VAlbum>>(emptyList()) }
    var hiddenLoaded by remember { mutableStateOf(false) }
    var hiddenBusyId by remember { mutableStateOf(0L) }
    LaunchedEffect(tab) {
        if (tab == "view") {
            hiddenAlbums = withContext(Dispatchers.IO) { repo.vAlbumsData().hidden }
            hiddenLoaded = true
        }
    }

    // what is already saved — so as not to bother the server and the feed for nothing
    var savedBase by remember { mutableStateOf(Settings.baseUrl(context)) }
    var savedUser by remember { mutableStateOf(Settings.username(context)) }
    var savedPass by remember { mutableStateOf(Settings.password(context)) }

    // focus in any of the fields = the person is still typing
    var baseFocus by remember { mutableStateOf(false) }
    var userFocus by remember { mutableStateOf(false) }
    var passFocus by remember { mutableStateOf(false) }
    // show the password: the same eye as on the web sign-in form
    var passVisible by remember { mutableStateOf(false) }
    val typing = baseFocus || userFocus || passFocus

    var link by remember { mutableStateOf<LinkState>(LinkState.Idle) }
    var refreshing by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    // While the check was running the data could change. A second request on top of
    // the first is forbidden (the server bans for frequent logins), so we mark
    // "need one more" and repeat right after the current one.
    var again by remember { mutableStateOf(false) }

    // the fingerprint of the entered data the check result was obtained for.
    // It is needed to tell "a result for this data" from "a result for the old data":
    // otherwise the person edits the password while a verdict from the previous
    // attempt hangs at the bottom. The address in the fingerprint is normalised:
    // when the check succeeds and the field is rewritten into the canonical form
    // ("domain" → "https://domain/"), it is the very same address, and the verdict
    // must not disappear because of it.
    val sig = "${Settings.normalizedBaseUrl(base)}|${user.trim()}|$pass"
    var resultSig by remember { mutableStateOf<String?>(null) }
    // the fingerprint of the data the server has already rejected by login/password:
    // we do not check again automatically — otherwise we arrange a ban for ourselves
    var failAuthSig by remember { mutableStateOf<String?>(null) }

    suspend fun doCheck(): GalleryRepository.CheckResult {
        // The password may really be empty (guest sign-in) — we do not require it.
        // And without an address and a login there is nothing to check.
        // The texts are short, without "in the settings": the person is on this screen already.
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
        // A watchdog: the address may point nowhere, and then TCP timeouts add up to
        // a minute of silence. "Checking…" must end in something.
        val res =
            try {
                kotlinx.coroutines.withTimeoutOrNull(30_000) {
                    repo.testConnection(base, user.trim(), pass)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // The screen was recomposed and cancelled the check — otherwise the spinner would hang forever.
                link = LinkState.Idle
                resultSig = null
                throw e
            }
        if (res == null) {
            val slow =
                t(
                    "Сервер не ответил за 30 секунд — проверьте адрес",
                    "The server did not answer in 30 seconds — check the address",
                )
            link = LinkState.Fail(slow)
            resultSig = sig
            return GalleryRepository.CheckResult(slow)
        }
        link = if (res.ok) LinkState.Ok else LinkState.Fail(res.msg)
        // We compute the fingerprint by the address that actually let us in: the
        // field is about to be rewritten into the canonical form, and the verdict must
        // stay "fresh", otherwise "I will check in a couple of seconds…" hangs at the
        // bottom forever.
        resultSig =
            if (res.ok && res.base.isNotBlank()) {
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

    // A refusal by login/password specifically (or because of a block after several
    // attempts). Such a result must not be written into the settings: the app would
    // start walking all requests with a knowingly wrong pair and finish off the
    // block. A network error can be saved — the data may be correct.
    fun isAuthFail(res: String): Boolean = res == repo.msgCheckCreds(inSettings = true) || res == repo.msgTooManyAttempts()

    // The single path "check and, if it let us in, save". Called both from the pause
    // in typing and from "Done" on the keyboard.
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
                // We save the address that actually let us in: if the person typed
                // "gallery.example.com" without a scheme, the settings keep the found
                // "https://gallery.example.com/".
                val good = res.base.ifBlank { base }
                Settings.save(context, good, user, pass)
                savedBase = Settings.baseUrl(context)
                savedUser = Settings.username(context)
                savedPass = Settings.password(context)
                // The field shows the canonical address: one can see which protocol was
                // used, and this same comparison silences a repeated check — "has it
                // changed" is now false.
                if (base != good) base = good
                onCredsChanged()
            } else if (isAuthFail(res.msg)) {
                // Remembered: we no longer knock automatically with this pair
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

    // One check per "settled" input.
    //
    // While someone is typing in the field — including erasing letters — not a single
    // request. After 2 seconds of silence — exactly one sign-in attempt.
    LaunchedEffect(typing, base, user, pass) {
        // The previous check could have been cancelled by a recomposition: "Checking…"
        // has no right to live on its own.
        if (link is LinkState.Checking && !checking) link = LinkState.Idle
        // We compare in the normalised form rather than the raw field text: the
        // address "gallery.local:8091" and "http://gallery.local:8091/" are the same,
        // and without normalisation the check would spin on every focus switch (while
        // the server blocks an IP after 8 failed logins per minute). The text in the
        // field is left alone — otherwise the cursor would jump under the hands.
        val changed = Settings.normalizedBaseUrl(base) != savedBase || user.trim() != savedUser || pass != savedPass
        if (!changed) return@LaunchedEffect
        delay(2000)

        // This same data was already rejected by login — we do not knock a second
        // time: every extra sign-in brings the one-minute block closer.
        if (failAuthSig == sig) {
            link = LinkState.Fail(repo.msgCheckCreds(inSettings = true))
            resultSig = sig
            return@LaunchedEffect
        }

        // We check first, then save. It used to be the other way round, and a
        // half-erased password had time to get into the settings: all requests went
        // with the wrong pair and the server closed access for a minute.
        verifyAndSave()
    }

    // Leaving the screen. If the data was edited but there was no time to check it
    // (or the server was unreachable) — we save, otherwise the edit is lost.
    // The only exception is a knowingly wrong pair: we do not write it, so as not
    // to break a working sign-in.
    val curBase by rememberUpdatedState(base)
    val curUser by rememberUpdatedState(user)
    val curPass by rememberUpdatedState(pass)
    DisposableEffect(Unit) {
        onDispose {
            val changed =
                Settings.normalizedBaseUrl(curBase) != savedBase ||
                    curUser.trim() != savedUser || curPass != savedPass
            if (changed && failAuthSig != "$curBase|${curUser.trim()}|$curPass") {
                Settings.save(context, curBase, curUser, curPass)
            }
        }
    }

    // First visit: we show the connection at once, but without writing to the journal — just "who is there"
    LaunchedEffect(Unit) {
        check()
    }

    // the search delay — saved at once
    LaunchedEffect(delayMs) {
        Settings.setSearchDelayMs(context, delayMs)
        onDelayChanged()
    }

    val pullState =
        rememberPullRefreshState(
            refreshing = refreshing,
            onRefresh = {
                scope.launch {
                    refreshing = true
                    check()
                    refreshing = false
                }
            },
        )

    val logoutLabel = t("Выйти", "Log out")

    // Sign-out moved from the bottom of the screen to the header: there it is visible
    // at once, while in the footer it lived behind three blocks and was found only
    // by scrolling.
    fun doLogout() {
        Settings.logout(context)
        pass = ""
        savedPass = ""
        // "a refusal for this pair just happened" is no longer about anything
        failAuthSig = null
        link = LinkState.Idle
        resultSig = null
        onLogout()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(WebColors.Bg)
            .pullRefresh(pullState),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = t("Назад", "Back"),
                    tint = WebColors.Muted,
                    modifier =
                        Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onBack() },
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    t("Настройки", "Settings"),
                    fontSize = 24.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.weight(1f))
                // Sign out — with an icon only: the word "Sign out" in the header reads
                // as a heading and argues with the screen title. A door with an arrow is
                // recognised without a label; for screen readers the label is in semantics.
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable { doLogout() }
                        .semantics { contentDescription = logoutLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    // An ordinary colour, not red: a red spot in the header reads as a
                    // failure, while signing out is a routine action.
                    LogoutIcon(WebColors.Muted, Modifier.size(19.dp))
                }
                Spacer(Modifier.width(8.dp))
                // Short and in the corner: during a conversation the build is visible,
                // and screen space is not spent on a separate line at the bottom.
                Text(
                    "v" + appVersion(context),
                    fontSize = 13.sp,
                    color = WebColors.Muted,
                )
            }

            // Four tabs in one row: the labels are short and the font is smaller —
            // "View" otherwise did not fit on narrow screens.
            SegmentedRow(
                options =
                    listOf(
                        "main" to t("Общие", "General"),
                        "view" to t("Просмотр", "View"),
                        "search" to t("Поиск", "Search"),
                        "upload" to t("Выгрузка", "Upload"),
                    ),
                selected = tab,
                onSelect = { tab = it },
                small = true,
            )

            if (tab == "main") {
                OutlinedTextField(
                    value = base,
                    onValueChange = { base = it },
                    label = { Text(t("Адрес сервера", "Server address")) },
                    // The scheme can be omitted: without it the app tries https and http
                    // itself and remembers the working variant.
                    placeholder = { Text(t("IP:порт или имя сервера", "IP:port or host name"), fontSize = 14.sp) },
                    singleLine = true,
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Next,
                        ),
                    keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .onFocusChanged { baseFocus = it.isFocused },
                )

                // A warning, not a ban: someone has an old http-only server. But the
                // person must know that the password and the photos leave the flat in
                // clear text.
                if (isCleartextToInternet(base)) {
                    Text(
                        t(
                            "Адрес в интернете, а соединение http: пароль и фото пойдут открыто. " +
                                "Включите https на сервере туда, где он смотрит наружу.",
                            "The address is on the internet while the connection is http: the password " +
                                "and the photos travel in clear text. Put https in front of the server where " +
                                "it faces the outside.",
                        ),
                        color = WebColors.Bad,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp, end = 4.dp),
                    )
                }

                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text(t("Логин", "Username")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .onFocusChanged { userFocus = it.isFocused },
                )

                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text(t("Пароль", "Password")) },
                    singleLine = true,
                    visualTransformation =
                        if (passVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                    trailingIcon = {
                        // like the web: a closed eye with lashes → an open one
                        IconButton(onClick = { passVisible = !passVisible }) {
                            EyeIcon(open = passVisible)
                        }
                    },
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                    keyboardActions =
                        KeyboardActions(
                            onDone = {
                                // "Done" = finished: we hide the keyboard and check at once,
                                // without waiting for two seconds of silence
                                focus.clearFocus()
                                scope.launch { verifyAndSave() }
                            },
                        ),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .onFocusChanged { passFocus = it.isFocused },
                )

                // The connection line right under the password: it used to hang at the very
                // bottom, behind the settings block, and nobody saw it without scrolling.
                LinkStatus(link, typing, resultSig == sig, base.isBlank() || user.isBlank())

                Spacer(Modifier.height(6.dp))

                // ---------- appearance
                SectionTitle(t("Внешний вид", "Appearance"))
                SegmentedRow(
                    options =
                        listOf(
                            "dark" to t("Тёмная", "Dark"),
                            "light" to t("Светлая", "Light"),
                            "system" to t("Как в системе", "System"),
                        ),
                    selected = themeMode,
                    onSelect = {
                        themeMode = it
                        WebColors.mode = it
                        Settings.setThemeMode(context, it)
                    },
                )

                Spacer(Modifier.height(6.dp))

                // ---------- language
                SectionTitle(t("Язык", "Language"))
                SegmentedRow(
                    options = listOf("ru" to "Русский", "en" to "English"),
                    selected = langCode,
                    onSelect = {
                        langCode = it
                        Lang.set(it)
                        Settings.setLang(context, it)
                    },
                )
            } else if (tab == "view") {
                // ---------- shelves on the main screen
                SectionTitle(t("На главной", "On the home screen"), big = true)
                CheckRow(
                    label = t("В этот день", "On this day"),
                    checked = memsOn,
                    onInfo = {
                        infoTitle = t("В этот день", "On this day")
                        infoText =
                            t(
                                "Фотографии этого же дня в прошлые годы. Тап по году " +
                                    "открывает ленту этого дня, «Все» — все годы сразу.",
                                "Photos from this date in past years. Tap a year to " +
                                    "open that day, “All” to see every year.",
                            )
                    },
                    onChecked = {
                        memsOn = it
                        Settings.setMemsOn(context, it)
                    },
                )
                CheckRow(
                    label = t("Собрать альбом?", "Build an album?"),
                    checked = eventsOn,
                    onInfo = {
                        infoTitle = t("Собрать альбом?", "Build an album?")
                        infoText =
                            t(
                                "Готовые подборки: поездки, праздники, дни рождения и " +
                                    "темы. «Собрать» создаёт из подборки альбом, " +
                                    "«Не надо» больше её не предлагает. Ленту подборок " +
                                    "можно листать свайпом.",
                                "Ready-made sets: trips, holidays, birthdays and themes. " +
                                    "“Build” turns one into an album, “No thanks” stops " +
                                    "suggesting it. Swipe the row to see more.",
                            )
                    },
                    onChecked = {
                        eventsOn = it
                        Settings.setEventsOn(context, it)
                    },
                )

                Spacer(Modifier.height(10.dp))

                // ---------- hidden collections
                SectionTitle(
                    t("Скрытые альбомы", "Hidden albums"),
                    big = true,
                    onInfo = {
                        infoTitle = t("Скрытые альбомы", "Hidden albums")
                        infoText =
                            t(
                                "Подборки, которые вы убрали из своего списка. Альбом " +
                                    "остаётся у владельца и у других людей — здесь его " +
                                    "можно вернуть.",
                                "Albums you removed from your own list. They stay with " +
                                    "the owner and other people — restore them here.",
                            )
                    },
                )
                if (!hiddenLoaded) {
                    Text(t("Загружаю…", "Loading…"), fontSize = 12.sp, color = WebColors.Muted)
                } else if (hiddenAlbums.isEmpty()) {
                    Text(
                        t("Нет скрытых альбомов.", "No hidden albums."),
                        fontSize = 12.sp,
                        color = WebColors.Muted,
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
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                a.displayName,
                                fontSize = 13.sp,
                                color = WebColors.Text,
                                maxLines = 2,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(WebColors.AccentSoft)
                                    .clickable(enabled = hiddenBusyId != a.id) {
                                        scope.launch {
                                            hiddenBusyId = a.id
                                            val err =
                                                withContext(Dispatchers.IO) {
                                                    repo.hideVAlbum(a.id, false)
                                                }
                                            hiddenAlbums =
                                                withContext(Dispatchers.IO) {
                                                    repo.vAlbumsData().hidden
                                                }
                                            hiddenBusyId = 0L
                                            // The feed list lives elsewhere — we ask
                                            // for it to be re-read, otherwise the album
                                            // comes back only after a restart.
                                            onUploadEnabled()
                                            if (err != null) {
                                                Notice.say(err)
                                            } else {
                                                Notice.say(
                                                    t("Альбом снова в подборках", "Album is back in your list"),
                                                )
                                            }
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    t("Вернуть", "Restore"),
                                    fontSize = 12.sp,
                                    color = WebColors.AccentText,
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
                // An explanation for the item: the dialog closes with a "Got it" button —
                // the text itself does not hang on screen and takes no space.
                if (infoText.isNotEmpty()) {
                    AlertDialog(
                        onDismissRequest = { infoText = "" },
                        title = { Text(infoTitle, fontSize = 16.sp) },
                        text = { Text(infoText, fontSize = 13.5.sp) },
                        confirmButton = {
                            TextButton(onClick = { infoText = "" }) {
                                Text(t("Понятно", "Got it"), color = WebColors.Accent)
                            }
                        },
                    )
                }
            } else if (tab == "search") {
                Text(
                    t(
                        "Задержка поиска: ${(delayMs / 1000.0).toString().let { v -> if (v.endsWith(".0")) v.dropLast(2) else v }} с",
                        "Search delay: ${(delayMs / 1000.0).toString().let { v -> if (v.endsWith(".0")) v.dropLast(2) else v }} s",
                    ),
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    t(
                        "Сколько ждать после конца ввода, прежде чем искать.",
                        "How long to wait after typing before searching.",
                    ),
                    fontSize = 12.sp,
                    color = WebColors.Muted,
                )
                Slider(
                    value = delayMs.toFloat(),
                    onValueChange = { delayMs = (it / 100f).toInt() * 100L },
                    valueRange = 300f..4000f,
                    steps = 36,
                )

                Spacer(Modifier.height(8.dp))
            } else {
                PhoneUploadSection(context, onUploadEnabled)
            }
        }

        RefreshSpinner(rememberHeldRefreshing(refreshing))
    }
}
