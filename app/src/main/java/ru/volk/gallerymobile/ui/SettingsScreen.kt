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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ru.volk.gallerymobile.data.GalleryRepository
import ru.volk.gallerymobile.data.Settings

/** Состояние проверки связи — только для показа внизу экрана. */
private sealed class LinkState {
    object Idle : LinkState()
    object Checking : LinkState()
    object Ok : LinkState()
    class Fail(val text: String) : LinkState()
}

/**
 * Настройки. Кнопок нет: всё сохраняется само, связь проверяется сама
 * через паузу после правки — внизу просто строка состояния.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    onCredsChanged: () -> Unit = {},
    onDelayChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val repo = remember { GalleryRepository(context) }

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

    var link by remember { mutableStateOf<LinkState>(LinkState.Idle) }

    // адрес/логин/пароль: пауза 700 мс → сохранить → проверить связь
    LaunchedEffect(base, user, pass) {
        if (base.isBlank() || user.isBlank() || pass.isBlank()) {
            link = LinkState.Fail(t("Заполни адрес, логин и пароль", "Fill in address, login and password"))
            return@LaunchedEffect
        }
        link = LinkState.Checking
        delay(700)
        if (base != savedBase || user.trim() != savedUser || pass != savedPass) {
            Settings.save(context, base, user, pass)
            savedBase = Settings.baseUrl(context)
            savedUser = Settings.username(context)
            savedPass = Settings.password(context)
            onCredsChanged()
        }
        val res = repo.testConnection(base, user.trim(), pass)
        link = if (res.startsWith("OK")) LinkState.Ok else LinkState.Fail(res)
    }

    // задержка поиска — сохраняем сразу
    LaunchedEffect(delayMs) {
        Settings.setSearchDelayMs(context, delayMs)
        onDelayChanged()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WebColors.Bg)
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
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = user,
            onValueChange = { user = it },
            label = { Text(t("Логин", "Username")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = pass,
            onValueChange = { pass = it },
            label = { Text(t("Пароль", "Password")) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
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
        LinkStatus(link)
    }
}

/** Строка состояния связи: зелёная точка — ок, красная — ошибка, спиннер — проверяю. */
@Composable
private fun LinkStatus(link: LinkState) {
    val color = when (link) {
        is LinkState.Ok -> WebColors.Ok
        is LinkState.Fail -> WebColors.Bad
        else -> WebColors.Muted
    }
    val text = when (link) {
        LinkState.Idle, LinkState.Checking -> t("Проверяю…", "Checking…")
        LinkState.Ok -> t("Соединение установлено", "Connected")
        is LinkState.Fail -> link.text
    }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(WebColors.Panel)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (link is LinkState.Checking || link is LinkState.Idle) {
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
