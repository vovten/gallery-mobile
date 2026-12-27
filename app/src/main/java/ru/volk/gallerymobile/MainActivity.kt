package ru.volk.gallerymobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import ru.volk.gallerymobile.data.CrashLog
import ru.volk.gallerymobile.data.GalleryRepository
import ru.volk.gallerymobile.data.Settings
import ru.volk.gallerymobile.ui.AppRoot
import ru.volk.gallerymobile.ui.GalleryMobileTheme
import ru.volk.gallerymobile.ui.GalleryViewModel
import ru.volk.gallerymobile.ui.Lang
import ru.volk.gallerymobile.ui.WebColors

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // обработчик ставим до первого кадра: иначе самый ранний краш потеряется
        CrashLog.install(this)

        // тему и язык читаем до первого кадра, иначе будет вспышка другой палитры
        WebColors.mode = Settings.themeMode(this)
        Lang.set(Settings.lang(this))

        setContent {
            val context = LocalContext.current
            val systemDark = isSystemInDarkTheme()
            // режим «как в системе» слушает тему ОС на лету
            SideEffect {
                WebColors.systemDark = systemDark
                // системные полосы и фон окна подстраиваются под палитру
                val bg = WebColors.Bg.toArgb()
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bg))
                @Suppress("DEPRECATION")
                window.statusBarColor = bg
                @Suppress("DEPRECATION")
                window.navigationBarColor = bg
                WindowCompat.getInsetsController(window, window.decorView)
                    .isAppearanceLightStatusBars = !WebColors.dark
            }

            GalleryMobileTheme {
                val vm = remember { GalleryViewModel() }
                val repo = remember { GalleryRepository(context) }

                LaunchedEffect(Unit) { vm.attach(repo) }
                AppRoot(viewModel = vm)
            }
        }
    }
}
