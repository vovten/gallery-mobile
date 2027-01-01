package ru.vovten.gallery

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
import ru.vovten.gallery.data.CrashLog
import ru.vovten.gallery.data.GalleryRepository
import ru.vovten.gallery.data.Settings
import ru.vovten.gallery.ui.AppRoot
import ru.vovten.gallery.ui.GalleryMobileTheme
import ru.vovten.gallery.ui.GalleryViewModel
import ru.vovten.gallery.ui.Lang
import ru.vovten.gallery.ui.WebColors

class MainActivity : ComponentActivity() {

    /**
     * The model is kept in a field: returning to the app must re-read the rights.
     * An admin edits the account on the fly (enabled uploads — the folder must
     * appear), and Compose state does not learn about that by itself.
     */
    private var vm: GalleryViewModel? = null

    override fun onResume() {
        super.onResume()
        // no latch: the person really came back to the app, a rare event
        vm?.reloadMe(0L)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // install the handler before the first frame, or the earliest crash is lost
        CrashLog.install(this)

        // read the theme and the language before the first frame, or another palette flashes
        WebColors.mode = Settings.themeMode(this)
        Lang.set(Settings.lang(this))

        setContent {
            val context = LocalContext.current
            val systemDark = isSystemInDarkTheme()
            // "follow the system" mode listens to the OS theme live
            SideEffect {
                WebColors.systemDark = systemDark
                // the system bars and the window background follow the palette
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
                val model = remember { GalleryViewModel() }
                // remember for onResume: the rights are re-read there
                SideEffect { vm = model }
                val vm = model
                val repo = remember { GalleryRepository(context) }

                LaunchedEffect(Unit) { vm.attach(repo) }
                AppRoot(viewModel = vm)
            }
        }
    }
}
