package ru.volk.gallerymobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Первый экран, пока подключение не настроено.
 *
 * Адреса сервера в сборке нет намеренно: приложение домашнее и живёт в чужой
 * сети не должно стучаться в неизвестный адрес. Поэтому вместо пустой сетки
 * с ошибкой — короткая инструкция и одна кнопка.
 */
@Composable
fun SetupScreen(onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WebColors.Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = t("Нужно настроить", "Setup required"),
            fontSize = 15.sp,
            color = WebColors.Accent,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = t("Укажите адрес сервера в настройках", "Set the server address in settings"),
            fontSize = 26.sp,
            color = WebColors.Text,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = t(
                "Настройки — шестерёнка в правом верхнем углу. Там же логин и пароль.",
                "Settings is the gear icon in the top right corner. Login and password are there too."
            ),
            fontSize = 16.sp,
            color = WebColors.Muted,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = WebColors.Accent,
                contentColor = WebColors.AccentText
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
        ) {
            Text(
                text = t("Открыть настройки", "Open settings"),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
