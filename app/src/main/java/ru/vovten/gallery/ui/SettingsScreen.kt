package ru.vovten.gallery.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentEnforcement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.vovten.gallery.data.CrashLog
import ru.vovten.gallery.data.GalleryRepository
import ru.vovten.gallery.data.MediaFolder
import ru.vovten.gallery.data.MediaFolders
import ru.vovten.gallery.data.PhoneUpload
import ru.vovten.gallery.data.Settings
import ru.vovten.gallery.data.VAlbum
import ru.vovten.gallery.logic.isCleartextToInternet
import ru.vovten.gallery.logic.humanSizeShort as humanSize

/** The connection check state — only for showing at the bottom of the screen. */
private sealed class LinkState {
    /** Not checked yet: the person is entering data, the server must not be bothered. */
    object Idle : LinkState()

    object Checking : LinkState()

    object Ok : LinkState()

    class Fail(val text: String) : LinkState()
}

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

/**
 * The sign-out icon: a half-open door and an arrow out — the same sign as the
 * "Sign out" button in the web. We draw it ourselves: there is no
 * material-icons-extended in the project, and adding a dependency for one icon
 * is not allowed (the build runs offline).
 */
@Composable
private fun LogoutIcon(
    tint: Color,
    mod: Modifier = Modifier.size(22.dp),
) {
    // the parameter is not named size: inside Canvas(size) DrawScope has its own
    // size field, and referring to it is shadowed — the compiler complains at width()
    Canvas(mod) {
        val w = size.width
        val h = size.height
        val sw = w * 0.10f
        // the door: three sides of the frame, the right one open
        drawLine(tint, Offset(w * 0.12f, h * 0.10f), Offset(w * 0.12f, h * 0.90f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.12f, h * 0.10f), Offset(w * 0.48f, h * 0.10f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.12f, h * 0.90f), Offset(w * 0.48f, h * 0.90f), sw, StrokeCap.Round)
        // the arrow out
        drawLine(tint, Offset(w * 0.44f, h * 0.50f), Offset(w * 0.90f, h * 0.50f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.70f, h * 0.29f), Offset(w * 0.90f, h * 0.50f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.70f, h * 0.71f), Offset(w * 0.90f, h * 0.50f), sw, StrokeCap.Round)
    }
}

/** The used-space bar on the server: used / total / free. */
@Composable
private fun SpaceBar(
    used: Long,
    quota: Long,
) {
    if (quota <= 0L) return
    val frac = (used.toFloat() / quota.toFloat()).coerceIn(0f, 1f)
    val pct = (frac * 100f).toInt()
    val left = (quota - used).coerceAtLeast(0L)
    // We change the colour in advance: right at the border the server will start
    // refusing uploads, and it is better to see it before files rain errors.
    val barColor =
        when {
            frac >= 0.95f -> WebColors.Bad
            frac >= 0.85f -> WebColors.AccentText
            else -> WebColors.Accent
        }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                t("Место на сервере", "Server space"),
                fontSize = 12.sp,
                color = WebColors.Muted,
            )
            Spacer(Modifier.weight(1f))
            Text(
                humanSize(used) + " " + t("из", "of") + " " + humanSize(quota),
                fontSize = 12.sp,
                color = WebColors.Muted,
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(WebColors.Line),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(frac)
                    .fillMaxHeight()
                    .background(barColor),
            )
        }
        Text(
            t("занято %d%% · свободно ", "%d%% used · ").format(pct) + humanSize(left),
            fontSize = 11.sp,
            color = if (frac >= 0.85f) barColor else WebColors.Muted,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/**
 * "Uploading photos and videos": a separate tab in the settings.
 *
 * The rules are simple and explicit: the tick turns uploading on, the person picks
 * the folders themselves (the app does not decide for them), the progress shows
 * the current file, its folder and the percentage, and errors are visible as a
 * list and can be copied.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhoneUploadSection(
    context: Context,
    onEnabled: () -> Unit = {},
) {
    val st by PhoneUpload.status.collectAsState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var server by remember { mutableStateOf<Boolean?>(null) }
    var used by remember { mutableStateOf(0L) }
    var quota by remember { mutableStateOf(0L) }
    // The tick is the only switch: on, and the phone quietly hands over the chosen
    // folders; off, and everything stops.
    var syncOn by remember { mutableStateOf(Settings.phoneSyncOn(context)) }
    // The chosen folders live in the screen state: an unsaved choice must be visible
    // at once, not after coming back.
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
            val list =
                withContext(Dispatchers.IO) {
                    runCatching { MediaFolders.list(context) }.getOrElse { emptyList() }
                }
            folders = list
            foldersLoaded = true
        }
    }

    fun hasPerms(): Boolean {
        val list =
            if (Build.VERSION.SDK_INT >= 33) {
                arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            } else {
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        return list.all {
            ContextCompat.checkSelfPermission(context, it) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    val perms =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { granted ->
            if (granted.values.any { it }) {
                // Permission granted — we show the folders at once, otherwise it is unclear
                // what to do next.
                loadFolders()
                showFolders = true
                if (wantEnable) {
                    PhoneUpload.enable(context)
                    syncOn = true
                    onEnabled()
                }
            } else if (wantEnable) {
                launcherError =
                    t(
                        "Без доступа к фото выгрузка невозможна",
                        "Upload needs access to your photos",
                    )
            }
            wantEnable = false
        }

    fun askPerms() {
        val list =
            if (Build.VERSION.SDK_INT >= 33) {
                arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            } else {
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        perms.launch(list)
    }

    fun toggle(on: Boolean) {
        // Any trouble at launch goes to the screen, not into "the app has closed".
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
            // No folders chosen — we offer to choose right away: otherwise the tick is
            // on while there is nothing to upload, and that looks like a breakdown.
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
        // The admin stopped allowing it — we also drop our tick, otherwise it lies.
        // But only when the server said so explicitly: `s == null` means "we did not
        // ask" (network/session), and dropping it because of that is not allowed —
        // otherwise the tick cleared itself after installation and uploads stalled.
        if (s != null && s.enabled == false && Settings.phoneSyncOn(context)) {
            PhoneUpload.disable(context)
            syncOn = false
        } else if (Settings.phoneSyncOn(context)) {
            // The tick is on — the upload runs by itself. This used to only return the
            // schedule (once every 6 hours), and right after installation the block was
            // silent until the person unticked and ticked the box again.
            PhoneUpload.schedule(context)
            if (Settings.phoneDirs(context).isNotEmpty() &&
                !PhoneUpload.status.value.running
            ) {
                PhoneUpload.start(context)
            }
        }
    }

    // Three states, not two. While the server has not answered — "checking", not the
    // block itself: the upload UI used to flash for half a second for those who are
    // not allowed it, and only then disappear. A refusal is also said in words, not
    // with an empty tab.
    if (server == null) {
        Text(
            t("Проверяю доступ к выгрузке…", "Checking upload access…"),
            color = WebColors.Muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
        return
    }
    if (server == false) {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(
                t(
                    "Выгрузка фото и видео на сервер недоступна",
                    "Uploading photos and videos to the server is not available",
                ),
                color = WebColors.Text,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                t(
                    "Обратитесь к администратору — он может включить её для вашей учётной записи.",
                    "Ask the administrator — they can enable it for your account.",
                ),
                color = WebColors.Muted,
                fontSize = 12.sp,
            )
        }
        return
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        // The same trick as in the "View" rows: without a minimum 48 dp target the
        // tick shifted to the right and did not align to the left edge.
        CompositionLocalProvider(
            LocalMinimumInteractiveComponentEnforcement provides false,
        ) {
            Checkbox(
                checked = syncOn,
                onCheckedChange = { toggle(it) },
                colors = CheckboxDefaults.colors(checkedColor = WebColors.Accent),
            )
        }
        Text(
            t("Выгружать фото и видео на сервер", "Upload photos and videos to the server"),
            fontSize = 14.sp,
            color = WebColors.Text,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { showInfo = true }) {
            Text("ⓘ", fontSize = 18.sp, color = WebColors.Muted)
        }
    }

    // ---------- folders: what exactly goes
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
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
    ) {
        Text(
            if (dirs.isEmpty()) {
                t("Выбрать каталоги", "Choose folders")
            } else {
                t(
                    "Каталоги: %d · %d файлов · %s",
                    "Folders: %d · %d files · %s",
                ).format(dirs.size, chosenCount, humanSize(chosenSize))
            },
            fontSize = 13.sp,
            color = WebColors.Accent,
        )
    }
    if (dirs.isEmpty()) {
        Text(
            t(
                "Пока не отмечено ни одного каталога — выгружать нечего.",
                "No folders selected yet — nothing to upload.",
            ),
            fontSize = 11.sp,
            color = WebColors.Muted,
        )
    }

    // ---------- progress
    if (st.running) {
        val total = st.total.coerceAtLeast(1)
        LinearProgressIndicator(
            progress = (st.done.toFloat() / total).coerceIn(0f, 1f),
            modifier = Modifier.fillMaxWidth().height(6.dp).padding(top = 4.dp),
            color = WebColors.Accent,
        )
        // The percentage of the current file: one video of half a gigabyte otherwise
        // looks like "stuck", even when everything is going.
        val pct =
            if (st.currentSize > 0) {
                (st.currentPart * 100 / st.currentSize).toInt().coerceIn(0, 100)
            } else {
                0
            }
        Text(
            t("%d из %d · %s", "%d of %d · %s")
                .format(st.done, st.total, st.message.ifBlank { t("Работаю", "Working") }) +
                (if (st.currentSize > 0) " · $pct%" else "") +
                (if (st.skipped > 0) t(" · пропущено %d", " · skipped %d").format(st.skipped) else ""),
            fontSize = 12.sp,
            color = WebColors.Muted,
        )
        if (st.current.isNotBlank()) {
            Text(t("Файл: ", "File: ") + st.current, fontSize = 11.sp, color = WebColors.Muted)
        }
        if (st.from.isNotBlank()) {
            Text(
                t("Каталог: ", "Folder: ") + st.from.trimEnd('/'),
                fontSize = 11.sp,
                color = WebColors.Muted,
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
                st.message,
                fontSize = 12.sp,
                color = if (st.problem) WebColors.Bad else WebColors.Muted,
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

    // ---------- space on the server
    // Always shown, including during an upload: otherwise it is unclear how much
    // more will fit and whether it is time to free some space.
    SpaceBar(
        used = maxOf(used, st.used),
        quota = if (st.quota > 0) st.quota else quota,
    )

    // ---------- errors: as a list and with copying
    if (st.errors.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text(
            t("Ошибки (%d):", "Errors (%d):").format(st.errors.size),
            fontSize = 12.sp,
            color = WebColors.Bad,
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
                    fontSize = 12.sp,
                    color = WebColors.Accent,
                )
            }
            if (st.errors.size > 8) {
                Text(
                    t("показаны последние 8 из %d", "showing last 8 of %d").format(st.errors.size),
                    fontSize = 10.sp,
                    color = WebColors.Muted,
                )
            }
        }
    }

    // ---------- choosing folders
    if (showFolders) {
        AlertDialog(
            onDismissRequest = { showFolders = false },
            title = { Text(t("Каталоги телефона", "Phone folders")) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        t(
                            "Отметьте, откуда выгружать. Внутри отмеченного каталога берутся все фото и видео.",
                            "Tick the folders to upload from. Everything inside a ticked folder is taken.",
                        ),
                        fontSize = 12.sp,
                        color = WebColors.Muted,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (!foldersLoaded) {
                        Text(t("Читаю каталоги…", "Reading folders…"), fontSize = 12.sp)
                    } else if (folders.isEmpty()) {
                        Text(
                            t(
                                "Каталогов не видно. Проверьте доступ к фото.",
                                "No folders visible. Check photo access.",
                            ),
                            fontSize = 12.sp,
                            color = WebColors.Bad,
                        )
                    }
                    folders.forEach { f ->
                        val on = dirs.contains(f.path)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier =
                                Modifier.fillMaxWidth().clickable {
                                    saveDirs(if (on) dirs - f.path else dirs + f.path)
                                },
                        ) {
                            Checkbox(
                                checked = on,
                                onCheckedChange = { saveDirs(if (on) dirs - f.path else dirs + f.path) },
                                colors = CheckboxDefaults.colors(checkedColor = WebColors.Accent),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(f.path, fontSize = 13.sp, color = WebColors.Text)
                                Text(
                                    t("%d фото · %d видео · %s", "%d photos · %d videos · %s")
                                        .format(f.photos, f.videos, humanSize(f.size)),
                                    fontSize = 11.sp,
                                    color = WebColors.Muted,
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
                    // Folders were picked with the tick on — let it start at once.
                    if (syncOn && dirs.isNotEmpty()) PhoneUpload.start(context)
                }) { Text(t("Готово", "Done")) }
            },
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
                                "battery is not low.",
                        ),
                        fontSize = 13.sp,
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
                                "• You have %1\$s available. Need more — ask the administrator.",
                        ).format(humanSize(quota)),
                        fontSize = 13.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) { Text(t("Понятно", "Got it")) }
            },
        )
    }
}

/**
 * The eye for the password field — it repeats the icon from the web sign-in form:
 * a closed eye with lashes when the password is hidden, an open one with a pupil
 * when it is shown. Drawn by hand on a 24×24 grid, so we do not pull in an extra
 * icon library.
 */
@Composable
private fun EyeIcon(open: Boolean) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(22.dp)) {
        val k = size.width / 24f
        val st = Stroke(width = 2f * k, cap = StrokeCap.Round)

        fun o(
            x: Float,
            y: Float,
        ) = Offset(x * k, y * k)
        if (!open) {
            // the eyelid: an arc downwards from (2,8) to (22,8)
            val lid =
                Path().apply {
                    moveTo(2f * k, 8f * k)
                    quadraticBezierTo(12f * k, 19f * k, 22f * k, 8f * k)
                }
            drawPath(lid, tint, style = st)
            // four lashes
            drawLine(tint, o(4f, 14.2f), o(5.7f, 12.2f), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(tint, o(20f, 14.2f), o(18.3f, 12.2f), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(tint, o(8.6f, 17f), o(9.3f, 14.2f), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(tint, o(15.4f, 17f), o(14.7f, 14.2f), strokeWidth = 2f * k, cap = StrokeCap.Round)
        } else {
            // the open eye: two eyelids plus a pupil
            val upper =
                Path().apply {
                    moveTo(2f * k, 12f * k)
                    quadraticBezierTo(12f * k, 2.5f * k, 22f * k, 12f * k)
                }
            val lower =
                Path().apply {
                    moveTo(2f * k, 12f * k)
                    quadraticBezierTo(12f * k, 21.5f * k, 22f * k, 12f * k)
                }
            drawPath(upper, tint, style = st)
            drawPath(lower, tint, style = st)
            drawCircle(tint, radius = 3f * k, center = o(12f, 12f), style = st)
        }
    }
}

/** The connection status line: a green dot — ok, red — an error, a spinner — checking. */
@Composable
private fun LinkStatus(
    link: LinkState,
    typing: Boolean,
    fresh: Boolean,
    incomplete: Boolean,
) {
    // No address or login — there is nothing to check, and we cannot promise a check.
    // This used to leave a grey "I will check in a couple of seconds…" hanging forever.
    if (incomplete) {
        val msg =
            if (typing) {
                t("Заполни адрес и логин — тогда проверю связь", "Fill in address and login to test the connection")
            } else {
                t("Адрес или логин пустой — проверять нечего", "Address or login is empty — nothing to check")
            }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(WebColors.Muted))
            Spacer(Modifier.width(10.dp))
            Text(msg, color = WebColors.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        }
        return
    }

    // There is a ready verdict for the current data — we show it, even if the person
    // is still sitting in the field. Otherwise they watch the line turn red without
    // seeing the reason.
    val showResult = fresh && (link is LinkState.Ok || link is LinkState.Fail)
    val color =
        when {
            showResult && link is LinkState.Ok -> WebColors.Ok
            showResult && link is LinkState.Fail -> WebColors.Bad
            else -> WebColors.Muted
        }
    val text =
        when {
            showResult && link is LinkState.Ok -> t("Соединение установлено", "Connected")
            showResult && link is LinkState.Fail -> (link as LinkState.Fail).text
            link is LinkState.Checking -> t("Проверяю…", "Checking…")
            typing -> t("Проверю через пару секунд…", "Will check in a couple of seconds…")
            link is LinkState.Idle -> t("Состояние связи неизвестно", "Connection state unknown")
            else -> t("Данные изменены, проверю…", "Credentials changed, checking…")
        }

    // no panel: the status line is just a label on the common background
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (link is LinkState.Checking && !typing) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = WebColors.Muted,
            )
        } else {
            Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        }
        Spacer(Modifier.width(10.dp))
        Text(text, color = color, fontSize = 13.sp, modifier = Modifier.weight(1f))
    }
}

/** The version from the manifest: BuildConfig is not enabled, but PackageManager is always there. */
private fun appVersion(context: android.content.Context): String =
    runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: ""

/** A settings section heading — small, grey, without decorations. */
@Composable
private fun SectionTitle(
    text: String,
    /** A bit larger: "View" has only two sections, and they got lost. */
    big: Boolean = false,
    /** The "i" circle next to a heading: the explanation opens in a dialog. */
    onInfo: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = if (big) 13.5.sp else 12.sp,
            color = if (big) WebColors.Text else WebColors.Muted,
        )
        if (onInfo != null) {
            Spacer(Modifier.width(6.dp))
            InfoMark(onInfo)
        }
    }
}

/**
 * The "i" next to a label — the same grey "ⓘ" as on the "Upload" tab.
 * The accent circle is gone: it read as an action button, and the letter inside
 * was not centred. The touch target is 34 dp — a finger hits it without aiming.
 */
@Composable
private fun InfoMark(onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text("ⓘ", fontSize = 18.sp, color = WebColors.Muted)
    }
}

/**
 * A row of toggle buttons (theme, language). Exactly like the chips in the
 * gallery: Panel2 + Line, the active one — AccentSoft + AccentText.
 */
@Composable
private fun SegmentedRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    /** Small font: for when there are four tabs and the labels are long. */
    small: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                        RoundedCornerShape(9.dp),
                    )
                    .clickable { onSelect(key) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = if (small) 12.sp else 13.sp,
                    maxLines = 1,
                    color = if (active) WebColors.AccentText else WebColors.Text,
                )
            }
        }
    }
}

/**
 * A short tick: a small box and a label. The whole row is clickable — aiming a
 * finger at an 18-pixel box is pointless.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckRow(
    label: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    /** An explanation for an item: the "i" stands on the right, opposite the row itself. */
    onInfo: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onChecked(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // By default the tick takes a 48 dp target and does not sit at the left edge
        // — we drop the minimum touch size, the row itself provides the target.
        CompositionLocalProvider(
            LocalMinimumInteractiveComponentEnforcement provides false,
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = { onChecked(it) },
                colors = CheckboxDefaults.colors(checkedColor = WebColors.Accent),
            )
        }
        Text(
            label,
            fontSize = 14.sp,
            color = WebColors.Text,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (onInfo != null) {
            // The same right edge on every row: the label stretches, the "i" does not.
            InfoMark(onInfo)
        }
    }
}
