package ru.vovten.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * The first sign-in with a temporary password: until one's own is set, the server
 * gives neither photos nor settings — so the screen covers the whole app instead of
 * hanging as a dialog over a half-loaded feed.
 *
 * We do not ask for the current (temporary) password a second time: it has just been
 * entered and lies in the settings. If the admin managed to change it at their side,
 * the server answers "the current password is wrong" — then the way is to the settings,
 * and the screen will say so.
 */
@Composable
fun PwdGateScreen(viewModel: GalleryViewModel) {
    var one by remember { mutableStateOf("") }
    var two by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun send() {
        err = null
        when {
            one.length < 8 ->
                err =
                    t(
                        "Новый пароль: минимум 8 символов",
                        "New password: at least 8 characters",
                    )
            one != two -> err = t("Пароли не совпадают", "Passwords do not match")
            else -> {
                busy = true
                scope.launch {
                    val e = viewModel.changeOwnPassword(one)
                    busy = false
                    if (e != null) {
                        err = e
                    } else {
                        one = ""
                        two = ""
                    }
                }
            }
        }
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(WebColors.Bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = t("Смените пароль", "Change your password"),
            fontSize = 22.sp,
            color = WebColors.Text,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text =
                t(
                    "Вам выдан временный пароль. Придумайте свой — без этого в галерею не пустят.",
                    "You were given a temporary password. Choose your own — the gallery stays closed until then.",
                ),
            fontSize = 13.sp,
            color = WebColors.Muted,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(22.dp))

        OutlinedTextField(
            value = one,
            onValueChange = {
                one = it
                err = null
            },
            label = { Text(t("Новый пароль", "New password")) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next,
                ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = two,
            onValueChange = {
                two = it
                err = null
            },
            label = { Text(t("Ещё раз", "Repeat password")) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
            modifier = Modifier.fillMaxWidth(),
        )

        if (err != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = err ?: "",
                fontSize = 13.sp,
                color = WebColors.Bad,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { send() },
            enabled = !busy,
            shape = RoundedCornerShape(14.dp),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = WebColors.Accent,
                    contentColor = WebColors.AccentText,
                ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (busy) {
                    t("Сохраняю…", "Saving…")
                } else {
                    t("Сохранить пароль", "Save password")
                },
                fontSize = 15.sp,
            )
        }
    }
}
