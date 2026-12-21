package ru.volk.gallerymobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch
import ru.volk.gallerymobile.data.GalleryRepository
import ru.volk.gallerymobile.data.Settings

/**
 * Настройки. Кнопки «Сохранить» нет — всё пишется само:
 * текст после паузы в наборе, ползунок сразу.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    onCredsChanged: () -> Unit = {},
    onDelayChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { GalleryRepository(context) }

    var base by remember { mutableStateOf(Settings.baseUrl(context)) }
    var user by remember { mutableStateOf(Settings.username(context)) }
    var pass by remember { mutableStateOf(Settings.password(context)) }
    var delayMs by remember { mutableStateOf(Settings.searchDelayMs(context)) }

    // что уже сохранено — чтобы не дёргать сервер впустую
    val savedBase = remember { Settings.baseUrl(context) }
    val savedUser = remember { Settings.username(context) }
    val savedPass = remember { Settings.password(context) }

    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    // автосохранение адреса/логина/пароля: пауза 700 мс после последней буквы
    LaunchedEffect(base, user, pass) {
        if (base == savedBase && user == savedUser && pass == savedPass) return@LaunchedEffect
        delay(700)
        Settings.save(context, base, user, pass)
        onCredsChanged()
    }

    // задержка поиска — сохраняем сразу, она ни на что не влияет кроме debounce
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
                contentDescription = "Назад",
                tint = WebColors.Muted,
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onBack() }
            )
            Spacer(Modifier.width(10.dp))
            Text("Настройки", fontSize = 24.sp, color = MaterialTheme.colorScheme.onBackground)
        }

        OutlinedTextField(
            value = base,
            onValueChange = { base = it; result = null },
            label = { Text("Адрес сервера") },
            placeholder = { Text("http://…", fontSize = 14.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = user,
            onValueChange = { user = it; result = null },
            label = { Text("Логин") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = pass,
            onValueChange = { pass = it; result = null },
            label = { Text("Пароль") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsButton(
                label = "Проверить связь",
                primary = false,
                onClick = {
                    testing = true
                    result = null
                    scope.launch {
                        result = repo.testConnection(base, user.trim(), pass)
                        testing = false
                    }
                }
            )
            Spacer(Modifier.width(12.dp))
            if (testing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = WebColors.Accent
                )
            }
        }

        result?.let {
            Text(
                text = it,
                fontSize = 13.sp,
                color = if (it.startsWith("OK")) WebColors.AccentText else MaterialTheme.colorScheme.error
            )
        }

        Spacer(Modifier.height(6.dp))

        Text(
            "Задержка поиска: ${(delayMs / 1000.0).toString().let { v -> if (v.endsWith(".0")) v.dropLast(2) else v }} с",
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            "Сколько ждать после конца ввода, прежде чем искать.",
            fontSize = 12.sp,
            color = WebColors.Muted
        )
        Slider(
            value = delayMs.toFloat(),
            onValueChange = { delayMs = (it / 100f).toInt() * 100L },
            valueRange = 300f..4000f,
            steps = 36
        )
    }
}

@Composable
private fun SettingsButton(label: String, primary: Boolean, onClick: () -> Unit) {
    val bg = if (primary) WebColors.AccentSoft else WebColors.Panel2
    val line = if (primary) WebColors.Accent.copy(alpha = 0.5f) else WebColors.Line
    val fg = if (primary) WebColors.AccentText else WebColors.Text
    Row(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(1.dp, line, RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = fg, fontSize = 13.5.sp)
    }
}
