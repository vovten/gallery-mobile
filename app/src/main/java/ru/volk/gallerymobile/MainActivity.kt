package ru.volk.gallerymobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import ru.volk.gallerymobile.data.GalleryRepository
import ru.volk.gallerymobile.ui.AppRoot
import ru.volk.gallerymobile.ui.GalleryMobileTheme
import ru.volk.gallerymobile.ui.GalleryViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GalleryMobileTheme {
                val context = LocalContext.current
                val vm = remember { GalleryViewModel() }
                val repo = remember { GalleryRepository(context) }

                LaunchedEffect(Unit) { vm.attach(repo) }

                AppRoot(viewModel = vm)
            }
        }
    }
}
