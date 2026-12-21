package ru.volk.gallerymobile.ui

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.volk.gallerymobile.data.GalleryRepository
import ru.volk.gallerymobile.data.Settings

@Composable
fun SettingsScreen(onBack: () -> Unit = {}, onSaved: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { GalleryRepository(context) }

    var base by remember { mutableStateOf(Settings.baseUrl(context)) }
    var user by remember { mutableStateOf(Settings.username(context)) }
    var pass by remember { mutableStateOf(Settings.password(context)) }
    var voice by remember { mutableStateOf(Settings.voiceEnabled(context)) }
    var delayMs by remember { mutableStateOf(Settings.searchDelayMs(context)) }

    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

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
                Icons.Filled.ArrowBack,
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
        Text(
            "Адрес галереи. Дома: http://192.168.1.10:8091/ — снаружи: https://gallery.example.com/",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = base,
            onValueChange = { base = it; result = null },
            label = { Text("Адрес сервера") },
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
            Switch(checked = voice, onCheckedChange = { voice = it })
            Spacer(Modifier.width(12.dp))
            Text("Голосовой поиск", fontSize = 16.sp, color = MaterialTheme.colorScheme.onBackground)
        }

        Spacer(Modifier.height(4.dp))
        Text(
            "Задержка поиска: ${(delayMs / 1000.0).toString().let { if (it.endsWith(".0")) it.dropLast(2) else it }} с",
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            "Сколько ждать после конца ввода, прежде чем искать. Меньше — резче, больше — меньше запросов.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = delayMs.toFloat(),
            onValueChange = { delayMs = (it / 100f).toInt() * 100L },
            valueRange = 300f..4000f,
            steps = 36
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip(
                label = "Проверить связь",
                active = false,
                onClick = {
                    testing = true
                    result = null
                    scope.launch {
                        result = repo.testConnection(base, user.trim(), pass)
                        testing = false
                    }
                }
            )
            if (testing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        result?.let {
            Text(
                text = it,
                fontSize = 14.sp,
                color = if (it.startsWith("OK")) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
            )
        }

        Spacer(Modifier.height(4.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip(
                label = "Сохранить",
                active = true,
                onClick = {
                    Settings.save(context, base, user, pass, voice)
                    Settings.setSearchDelayMs(context, delayMs)
                    onSaved()
                }
            )
            Chip(
                label = "Сбросить адрес",
                active = false,
                onClick = {
                    base = "http://192.168.1.10:8091/"
                    user = "guest"
                    pass = ""
                    result = null
                }
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "Токен живёт 30 дней. Приложение логинится само при запуске; " +
                "если пароль сменили — впиши новый здесь.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Собрано Волком · отдельный репозиторий, код галереи не тронут",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
