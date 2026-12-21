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
 * Окно «Поделиться» — как в веб-версии: публичная ссылка + приложения.
 * Ссылку создаёт сервер (POST /api/share), она живёт ~30 дней и не требует входа.
 * Приложения берутся из системы — со своими настоящими иконками.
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

/** Приложение, умеющее принять текст: имя, пакет и настоящая иконка. */
private class ShareApp(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap?
)

/** Спрашиваем у системы, какие приложения умеют «поделиться текстом». */
private fun installedShareApps(context: Context, limit: Int = 8): List<ShareApp> {
    val pm = context.packageManager
    val probe = Intent(Intent.ACTION_SEND).apply { type = "text/plain" }
    val resolved = try {
        pm.queryIntentActivities(probe, PackageManager.MATCH_ALL)
    } catch (e: Exception) {
        emptyList()
    }
    return resolved.asSequence()
        .filter { it.activityInfo != null }
        .filter { it.activityInfo.packageName != context.packageName }
        .distinctBy { it.activityInfo.packageName }
        .take(limit)
        .mapNotNull { ri ->
            val info = ri.activityInfo ?: return@mapNotNull null
            val icon: Drawable? = try {
                info.loadIcon(pm)
            } catch (e: Exception) {
                null
            }
            ShareApp(
                label = ri.loadLabel(pm).toString(),
                packageName = info.packageName,
                icon = try {
                    icon?.toBitmap(96, 96)?.asImageBitmap()
                } catch (e: Exception) {
                    null
                }
            )
        }
        .toList()
}

@Composable
private fun ShareTargets(link: String, title: String, context: Context) {
    val apps = remember(context, link) { installedShareApps(context) }

    Column {
        if (apps.isNotEmpty()) {
            apps.chunked(4).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    row.forEach { app ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { sendTo(context, app.packageName, link, title) }
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                val bmp = app.icon
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = app.label,
                                        modifier = Modifier.size(42.dp)
                                    )
                                } else {
                                    Text(
                                        app.label.take(1).uppercase(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                app.label,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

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

/** Поделиться в конкретное приложение — стандартным системным интентом. */
private fun sendTo(context: Context, packageName: String, link: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, "$title\n$link")
        setPackage(packageName)
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        copyToClipboard(context, link)
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Ссылка на фото", text))
    android.widget.Toast.makeText(context, "Ссылка скопирована", android.widget.Toast.LENGTH_SHORT).show()
}
