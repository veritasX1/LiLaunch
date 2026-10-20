package app.lawnchair.ui.preferences.components

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.graphics.drawable.Drawable
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import app.lawnchair.util.scaleDownToDisplaySize
import app.lawnchair.wallpaper.LiWallpaper
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ColumnScope.WithWallpaper(
    modifier: Modifier = Modifier,
    displayWallpaperButton: Boolean = true,
    content: @Composable ColumnScope.(wallpaper: Drawable?) -> Unit,
) {
    // LiLaunch: kein Knopf „Hintergrundbild anzeigen“ – er fragte nach Dateirechten, die LiLaunch
    // nicht hat und nicht will (READ_MEDIA_IMAGES/READ_EXTERNAL_STORAGE sind entfernt). Die Vorschau
    // zeigt das in LiLaunch gesetzte Bild (Michelle 0.2.102, 9af8e6e9)
    val wallpaperDrawable = wallpaperDrawable(hasPermission = false)

    content(wallpaperDrawable)
}

@Composable
fun WallpaperPreview(
    wallpaper: Drawable?,
    modifier: Modifier = Modifier,
) {
    val painter = rememberDrawablePainter(wallpaper)
    Image(
        painter = painter,
        contentDescription = "",
        modifier = modifier,
        contentScale = ContentScale.FillHeight,
    )
}

@SuppressLint("MissingPermission")
@Composable
fun wallpaperDrawable(
    hasPermission: Boolean,
): Drawable? {
    val context = LocalContext.current
    val wallpaperManager = remember { WallpaperManager.getInstance(context) }
    val wallpaperInfo = wallpaperManager.wallpaperInfo

    val wallpaperDrawable by produceState<Drawable?>(
        key1 = hasPermission,
        initialValue = null,
    ) {
        value = when {
            wallpaperInfo != null -> wallpaperInfo.loadThumbnail(context.packageManager)

            hasPermission -> {
                withContext(Dispatchers.IO) {
                    wallpaperManager.drawable?.let {
                        val size = Size(it.intrinsicWidth, it.intrinsicHeight).scaleDownToDisplaySize(context)
                        val bitmap = it.toBitmap(size.width, size.height)
                        bitmap.toDrawable(context.resources)
                    }
                }
            }

            else -> withContext(Dispatchers.IO) {
                LiWallpaper.previewBitmap(context)?.toDrawable(context.resources)
            }
        }
    }

    return wallpaperDrawable
}
