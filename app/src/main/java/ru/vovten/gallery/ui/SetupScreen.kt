package ru.vovten.gallery.ui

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
 * The first screen while the connection is not configured.
 *
 * There is deliberately no server address baked into the build: the app is for
 * home use and must not knock on an unknown address from someone else's network.
 * So instead of an empty grid with an error there is a short instruction and one
 * button.
 */
@Composable
fun SetupScreen(onOpenSettings: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(WebColors.Bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text =
                t(
                    "Для работы приложения настройте подключение к серверу",
                    "Set up the server connection to use the app",
                ),
            fontSize = 20.sp,
            color = WebColors.Text,
            textAlign = TextAlign.Center,
            lineHeight = 28.sp,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(14.dp),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = WebColors.Accent,
                    contentColor = WebColors.AccentText,
                ),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp),
        ) {
            Text(
                text = t("Открыть настройки", "Open settings"),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
