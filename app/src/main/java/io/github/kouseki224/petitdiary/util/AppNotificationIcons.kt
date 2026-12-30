package io.github.kouseki224.petitdiary.util

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import io.github.kouseki224.petitdiary.BuildConfig
import io.github.kouseki224.petitdiary.R
import kotlin.math.roundToInt

object AppNotificationIcons {
    private const val LARGE_ICON_PX = 192
    private const val ADAPTIVE_VIEWPORT_RATIO = 1.5f

    @Volatile
    private var cachedIcon: Bitmap? = null

    @Volatile
    private var cachedKey: String? = null

    fun largeIcon(context: Context): Bitmap? = iconBitmap(context, LARGE_ICON_PX)

    @Synchronized
    fun iconBitmap(context: Context, sizePx: Int = LARGE_ICON_PX): Bitmap? {
        val size = sizePx.coerceIn(48, 512)
        val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val key = "${BuildConfig.VERSION_CODE}:${if (night) 1 else 0}:$size"
        cachedIcon?.takeIf { !it.isRecycled && cachedKey == key }?.let { return it }
        return runCatching {
            // 直接用自带前景与底色按自适应安全区合成，不经过系统图标缓存
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(
                context.getColor(
                    if (night) R.color.ic_launcher_background_dark else R.color.ic_launcher_background,
                ),
            )
            val fgRes = if (night) R.drawable.ic_launcher_foreground_dark else R.drawable.ic_launcher_foreground_light
            val foreground = context.getDrawable(fgRes) ?: return@runCatching null
            val layerSize = (size * ADAPTIVE_VIEWPORT_RATIO).roundToInt()
            val offset = ((size - layerSize) / 2f).roundToInt()
            foreground.setBounds(offset, offset, offset + layerSize, offset + layerSize)
            foreground.draw(canvas)
            cachedIcon = bitmap
            cachedKey = key
            bitmap
        }.getOrNull()
    }
}
