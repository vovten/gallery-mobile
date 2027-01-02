package ru.vovten.gallery.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import ru.vovten.gallery.R
import ru.vovten.gallery.data.ApiFactory
import ru.vovten.gallery.data.Photo

/**
 * The "Share" window — like in the web version: a public link + messengers.
 * The link is created by the server (POST /api/share), it lives ~30 days and does not
 * require signing in. The messenger icons are native, from the installed apps.
 */
@Composable
fun ShareSheet(
    photo: Photo,
    link: String?,
    daysLeft: Int,
    busy: Boolean,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val thumb = ApiFactory.absolute(context, photo.thumb ?: photo.full)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable { onClose() },
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clickable(enabled = false) {},
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        t("Поделиться", "Share"),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = t("Закрыть", "Close"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp).clickable { onClose() },
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        if (thumb != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(thumb).crossfade(true).build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            photo.displayTitle,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when {
                                busy -> t("Готовлю ссылку…", "Preparing link…")
                                link == null -> t("Не удалось создать ссылку", "Could not create link")
                                daysLeft > 0 ->
                                    t(
                                        "Ссылка работает без входа · $daysLeft дн.",
                                        "Public link · $daysLeft days left",
                                    )
                                else -> t("Ссылка работает без входа", "Public link, no login needed")
                            },
                            fontSize = 12.sp,
                            color =
                                if (link == null && !busy) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                        )
                    }
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                if (link != null) {
                    Spacer(Modifier.height(14.dp))
                    ShareTargets(link = link, title = photo.displayTitle, context = context)
                }
            }
        }
    }
}

/**
 * A messenger: the label, the brand logo (as SVG in the web version),
 * the brand colour and the address to open.
 */
private class Target(
    val label: String,
    val logo: Int,
    val brand: Long?, // null — цвет зашит в сам рисунок (MAX)
    val url: (String, String) -> String,
)

private fun targetsFor(
    link: String,
    title: String,
): List<Target> {
    val u = Uri.encode(link)
    val t = Uri.encode(title)
    val both = Uri.encode("$title $link")
    return listOf(
        Target("Telegram", R.drawable.ic_share_tg, 0xFF29A9EB) { _, _ ->
            "tg://msg_url?url=$u&text=$t"
        },
        Target("MAX", R.drawable.ic_share_max, null) { _, _ ->
            "https://max.ru/:share?text=$both"
        },
        Target(t("ВКонтакте", "VK"), R.drawable.ic_share_vk, 0xFF0077FF) { _, _ ->
            "https://vk.com/share.php?url=$u&title=$t"
        },
        Target(t("Одноклассники", "OK"), R.drawable.ic_share_ok, 0xFFEE8208) { _, _ ->
            "https://connect.ok.ru/offer?url=$u&title=$t"
        },
        Target("E-mail", R.drawable.ic_share_mail, 0xFF9AA7BD) { _, _ ->
            "mailto:?subject=$t&body=$both"
        },
    )
}

@Composable
private fun ShareTargets(
    link: String,
    title: String,
    context: Context,
) {
    val targets = remember(link, Lang.code) { targetsFor(link, title) }

    Column {
        targets.chunked(3).forEach { row ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { target ->
                    Surface(
                        onClick = { openUrl(context, target.url(link, title)) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            Modifier.padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                painterResource(target.logo),
                                contentDescription = target.label,
                                tint = target.brand?.let { Color(it) } ?: Color.Unspecified,
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                target.label,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        Spacer(Modifier.height(4.dp))
        Surface(
            onClick = { copyToClipboard(context, link) },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                t("Скопировать ссылку", "Copy link"),
                color = MaterialTheme.colorScheme.onPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(vertical = 13.dp).fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(8.dp))
        Surface(
            onClick = {
                val intent =
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, title)
                        putExtra(Intent.EXTRA_TEXT, "$title\n$link")
                    }
                try {
                    context.startActivity(Intent.createChooser(intent, t("Поделиться", "Share")))
                } catch (e: Exception) {
                    copyToClipboard(context, link)
                }
            },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                t("Другие приложения…", "Other apps…"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 15.sp,
                modifier = Modifier.padding(vertical = 13.dp).fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun openUrl(
    context: Context,
    url: String,
) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        // there is no app — we do nothing
    }
}

private fun copyToClipboard(
    context: Context,
    text: String,
) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(t("Ссылка на фото", "Photo link"), text))
    Notice.say(t("Ссылка скопирована", "Link copied"))
}
