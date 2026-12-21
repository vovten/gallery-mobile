package ru.volk.gallerymobile.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.request.ImageRequest
import ru.volk.gallerymobile.data.ApiFactory
import ru.volk.gallerymobile.data.Photo

/**
 * Окно «Поделиться» — как в веб-версии: публичная ссылка + мессенджеры.
 * Ссылку создаёт сервер (POST /api/share), она живёт ~30 дней и не требует входа.
 * Значки мессенджеров — родные, из установленных приложений.
 */
@Composable
fun ShareSheet(
    photo: Photo,
    link: String?,
    daysLeft: Int,
    busy: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val thumb = ApiFactory.absolute(context, photo.thumb ?: photo.full)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable { onClose() }
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clickable(enabled = false) {}
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Поделиться",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Закрыть",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp).clickable { onClose() }
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        if (thumb != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(thumb).crossfade(true).build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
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
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when {
                                busy -> "Готовлю ссылку…"
                                link == null -> "Не удалось создать ссылку"
                                daysLeft > 0 -> "Ссылка работает без входа · $daysLeft дн."
                                else -> "Ссылка работает без входа"
                            },
                            fontSize = 12.sp,
                            color = if (link == null && !busy) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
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

/** Мессенджер: подпись, эмодзи-запаска, пакеты для родного значка и ссылка. */
private class Target(
    val label: String,
    val glyph: String,
    val packages: List<String>,
    val url: (String, String) -> String
)

private fun targetsFor(link: String, title: String): List<Target> {
    val u = Uri.encode(link)
    val t = Uri.encode(title)
    val both = Uri.encode("$title $link")
    return listOf(
        Target("Telegram", "✈️", listOf("org.telegram.messenger", "org.thunderdog.challegram")) { _, _ ->
            "tg://msg_url?url=$u&text=$t"
        },
        Target("MAX", "🟣", listOf("ru.oneme.app", "ru.max.messenger", "com.max.messenger")) { _, _ ->
            "https://max.ru/:share?text=$both"
        },
        Target("ВКонтакте", "🔵", listOf("com.vkontakte.android")) { _, _ ->
            "https://vk.com/share.php?url=$u&title=$t"
        },
        Target("Одноклассники", "🟠", listOf("ru.ok.android", "ru.ok.messages")) { _, _ ->
            "https://connect.ok.ru/offer?url=$u&title=$t"
        },
        Target("E-mail", "✉️", listOf("com.google.android.gm", "ru.mail.mailapp")) { _, _ ->
            "mailto:?subject=$t&body=$both"
        }
    )
}

/** Родной значок установленного приложения; null — если его нет. */
private fun nativeIcon(context: Context, packages: List<String>): ImageBitmap? {
    val pm = context.packageManager
    for (pkg in packages) {
        val d: Drawable? = try {
            pm.getApplicationIcon(pkg)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        } catch (e: Exception) {
            null
        }
        if (d != null) {
            return try {
                d.toBitmap(96, 96).asImageBitmap()
            } catch (e: Exception) {
                null
            }
        }
    }
    return null
}

@Composable
private fun ShareTargets(link: String, title: String, context: Context) {
    val targets = remember(link) { targetsFor(link, title) }
    val icons = remember(link) { targets.map { nativeIcon(context, it.packages) } }

    Column {
        targets.chunked(3).forEachIndexed { rowIndex, row ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEachIndexed { i, target ->
                    Surface(
                        onClick = { openUrl(context, target.url(link, title)) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            Modifier.padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val bmp = icons[rowIndex * 3 + i]
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = target.label,
                                    modifier = Modifier.size(28.dp)
                                )
                            } else {
                                Text(target.glyph, fontSize = 20.sp)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                target.label,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "Скопировать ссылку",
                color = MaterialTheme.colorScheme.onPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(vertical = 13.dp).fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(8.dp))
        Surface(
            onClick = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    putExtra(Intent.EXTRA_TEXT, "$title\n$link")
                }
                try {
                    context.startActivity(Intent.createChooser(intent, "Поделиться"))
                } catch (e: Exception) {
                    copyToClipboard(context, link)
                }
            },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "Другие приложения…",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 15.sp,
                modifier = Modifier.padding(vertical = 13.dp).fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        /* приложения нет — ничего не делаем */
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Ссылка на фото", text))
    android.widget.Toast.makeText(context, "Ссылка скопирована", android.widget.Toast.LENGTH_SHORT).show()
}
