package io.github.kouseki224.petitdiary.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kouseki224.petitdiary.Screen
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.data.UiStateCache
import io.github.kouseki224.petitdiary.LocalTabVisible
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.qualityCardStyle
import io.github.kouseki224.petitdiary.ui.theme.QualityGold
import io.github.kouseki224.petitdiary.ui.theme.QualityGray
import io.github.kouseki224.petitdiary.ui.theme.QualityPurple
import io.github.kouseki224.petitdiary.ui.theme.QualityUnknown
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.LocalThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.LocalUiStyle
import io.github.kouseki224.petitdiary.ui.theme.ThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import io.github.kouseki224.petitdiary.ui.theme.cardShape
import io.github.kouseki224.petitdiary.ui.theme.buttonShape

private val CardShadow = Color(0x1A605228)

/** 圆角卡片容器（白底 + 轻阴影） */
@Composable
fun DiaryCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val shape = cardShape()
    val dashed = LocalThemeAccent.current == ThemeAccent.MIANDUOLI
    val borderColor = if (dashed) tokens.accentColor.copy(alpha = 0.42f) else tokens.line.copy(alpha = 0.65f)
    Box(
        modifier
            .shadow(3.dp, shape, ambientColor = CardShadow, spotColor = CardShadow)
            .clip(shape)
            .background(tokens.surface)
            .then(
                if (dashed) Modifier.insetDashedBorder(borderColor, cornerRadius = 22.dp, strokeWidth = 1.1.dp, inset = 5.dp)
                else Modifier.border(1.dp, borderColor, shape)
            ),
    ) {
        Column(Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun AppTabBar(current: Screen, onSelect: (Screen) -> Unit) {
    val pendingCount by rememberVisibleFlow(UiStateCache.pendingCount, LocalTabVisible.current, 0)
    val tokens = LocalDiaryTokens.current
    val style = LocalUiStyle.current
    val dockShape = if (style == UiStyle.BENTO) RoundedCornerShape(27.dp) else RoundedCornerShape(18.dp, 18.dp, 20.dp, 8.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .background(tokens.bg)
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(62.dp)
                .clip(dockShape)
                .background(tokens.surface)
                .border(1.dp, tokens.primary.copy(alpha = 0.24f), dockShape)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabItem("首页", AppIcons.Home, current == Screen.Home, badge = pendingCount) { onSelect(Screen.Home) }
            tabItem("历史", AppIcons.History, current == Screen.History, badge = 0) { onSelect(Screen.History) }
            tabItem("统计", AppIcons.Chart, current == Screen.Stats, badge = 0) { onSelect(Screen.Stats) }
            tabItem("背包", AppIcons.Bag, current == Screen.Atlas, badge = 0) { onSelect(Screen.Atlas) }
            tabItem("设置", AppIcons.Gear, current == Screen.Settings, badge = 0) { onSelect(Screen.Settings) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.tabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badge: Int,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val style = LocalUiStyle.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val color by animateColorAsState(
        targetValue = if (selected) tokens.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "tabColor",
    )
    val background by animateColorAsState(
        targetValue = if (selected) tokens.primary else Color.Transparent,
        animationSpec = tween(180),
        label = "tabBg",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(90),
        label = "tabScale",
    )
    val itemShape = if (style == UiStyle.BENTO) RoundedCornerShape(21.dp) else RoundedCornerShape(12.dp, 12.dp, 13.dp, 5.dp)
    Box(
        Modifier
            .weight(1f)
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(itemShape)
            .background(background)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                Icon(icon, null, Modifier.size(23.dp), tint = color)
                if (badge > 0) {
                    Box(
                        Modifier
                            .offset(x = 9.dp, y = (-3).dp)
                            .size(15.dp)
                            .background(MaterialTheme.colorScheme.error, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (badge > 99) "99+" else badge.toString(),
                            color = MaterialTheme.colorScheme.onError,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.W800,
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(label, color = color, fontSize = 10.sp, fontWeight = if (selected) FontWeight.W700 else FontWeight.W500)
        }
    }
}

fun Modifier.pressClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = tween(90),
        label = "pressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
}

// 图标解码放 IO 线程并缓存，滚动时不再逐格在主线程解 webp。
// 317 张 ≤128px 图标每张约 64KB，缓存放大到 32MB 避免翻回时反复解码/抖动。
private val iconCache = object : android.util.LruCache<String, android.graphics.Bitmap>(32 * 1024 * 1024) {
    override fun sizeOf(key: String, value: android.graphics.Bitmap): Int = value.byteCount
}

/** 后台预加载图鉴图标：顺序解码填满缓存，滚动时直接命中内存，不再触发 IO 解码。 */
suspend fun preloadIcons(context: android.content.Context, paths: List<String>) {
    withContext(Dispatchers.IO) {
        for (p in paths) {
            if (p.isBlank() || iconCache.get(p) != null) continue
            val bmp = decodeIcon(context, p) ?: continue
            iconCache.put(p, bmp)
        }
    }
}

private fun decodeIcon(context: android.content.Context, path: String): android.graphics.Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 128 || bounds.outHeight / (sample * 2) >= 128) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts) }
}.getOrNull()

@Composable
fun CatalogIcon(iconPath: String?, size: Dp, modifier: Modifier = Modifier, bare: Boolean = false) {
    val context = LocalContext.current
    // 按 iconPath 重建状态：列表项复用/插入导致图标路径变化时，避免沿用上一张图的 Bitmap
    var bitmap by remember(iconPath) {
        mutableStateOf(iconPath?.let { iconCache.get(it) })
    }
    if (bitmap == null && iconPath != null) {
        LaunchedEffect(iconPath) {
            val bmp = withContext(Dispatchers.IO) { decodeIcon(context, iconPath) }
            if (bmp != null) {
                iconCache.put(iconPath, bmp)
                bitmap = bmp
            }
        }
    }
    Box(
        modifier
            .size(size)
            .then(
                if (bare) Modifier
                else Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            ),
        contentAlignment = Alignment.Center,
    ) {
        val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().padding(if (bare) 0.dp else 2.dp),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

@Composable
fun QualityCatalogIcon(
    iconPath: String?,
    quality: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    iconSize: Dp = size - 6.dp,
    shape: Shape = RoundedCornerShape(10.dp),
) {
    val tokens = LocalDiaryTokens.current
    val effectiveQuality = quality?.takeIf { it.isNotBlank() } ?: Quality.UNKNOWN
    val style = remember(effectiveQuality, tokens) { qualityCardStyle(effectiveQuality, tokens) }
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(style.bg)
            .border(1.dp, style.border, shape),
        contentAlignment = Alignment.Center,
    ) {
        CatalogIcon(iconPath, iconSize, bare = true)
    }
}

fun qualityColor(quality: String): Color = when (quality) {
    Quality.GRAY -> QualityGray
    Quality.GOLD -> QualityGold
    Quality.PURPLE -> QualityPurple
    else -> QualityUnknown
}

@Composable
fun RadiantBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            "✦ 焕彩",
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.W800,
        )
    }
}

// 背包最近记录同款渐变焕彩标签（仅用于指定页面）
@Composable
fun RadiantRecordBadge(modifier: Modifier = Modifier, text: String = "焕彩") {
    val tokens = LocalDiaryTokens.current
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Brush.linearGradient(listOf(tokens.pink, tokens.lilac, tokens.sky)))
            .padding(horizontal = 5.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Sparkle, null, Modifier.size(8.dp), tint = Color.White)
        Spacer(Modifier.width(2.dp))
        Text(text, fontSize = 7.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
    }
}

@Composable
fun QualityBadge(quality: String, modifier: Modifier = Modifier) {
    val color = qualityColor(quality)
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            Quality.label(quality),
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.W800,
        )
    }
}

/** 分区标题：左侧加粗标题 + 右侧浅色备注 */
@Composable
fun SectionHeader(title: String, note: String? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 15.5.sp, fontWeight = FontWeight.W800, fontFamily = LocalDiaryTokens.current.titleFont)
        Spacer(Modifier.weight(1f))
        note?.let {
            Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 顶栏：标题 + 副标题 + 右侧 36dp 方形图标按钮 */
@Composable
fun HeaderBar(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val tokens = LocalDiaryTokens.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 23.sp, fontWeight = FontWeight.W800, fontFamily = tokens.titleFont)
                Spacer(Modifier.width(7.dp))
                ThemeMark()
            }
            Text(
                subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

/** 36dp 方形图标按钮（chip 底、圆角 12） */
@Composable
fun SquareIconButton(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    val shape = buttonShape()
    Box(
        modifier
            .size(38.dp)
            .pressClickable(pressedScale = 0.92f, onClick = onClick)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(19.dp), tint = tint)
    }
}

/** 二级页顶栏：返回按钮 + 居中标题 */
@Composable
fun SubHeader(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SquareIconButton(AppIcons.Back, onClick = onBack)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.W800)
            subtitle?.let {
                Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Box(Modifier.widthIn(min = 36.dp), contentAlignment = Alignment.Center) {
            trailing?.invoke()
        }
    }
}

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(
            text,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun rememberSpeciesList(): List<Species> {
    return ServiceLocator.catalog.speciesFlow.collectAsStateWithLifecycle().value
}

@Composable
fun SpeciesRow(species: Species, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(pressedScale = 0.985f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QualityCatalogIcon(species.iconPath, species.quality, 42.dp)
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                species.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.W700,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    io.github.kouseki224.petitdiary.data.Category.label(species.category),
                    species.location?.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        QualityBadge(species.quality ?: Quality.UNKNOWN)
    }
}
