package io.github.kouseki224.petitdiary.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.CatalogIcon
import io.github.kouseki224.petitdiary.ui.components.QualityCatalogIcon
import io.github.kouseki224.petitdiary.ui.components.DiaryCard
import io.github.kouseki224.petitdiary.ui.components.RadiantShimmerHost
import io.github.kouseki224.petitdiary.ui.components.RadiantShimmerOverlay
import io.github.kouseki224.petitdiary.ui.components.ThemeAssetImage
import io.github.kouseki224.petitdiary.ui.components.ThemeMotif
import io.github.kouseki224.petitdiary.ui.components.insetDashedBorder
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.LocalThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.cardShape
import io.github.kouseki224.petitdiary.ui.theme.heroShape
import io.github.kouseki224.petitdiary.ui.theme.pillShape
import io.github.kouseki224.petitdiary.ui.theme.statusGradient
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal const val DEMO_HOME = 0
internal const val DEMO_STATS = 1
internal const val DEMO_BACKPACK = 2
internal const val DEMO_ENTRY = 3

// 演示页物种必须和内置图鉴的图标路径一一对应，避免名字与图鉴对不上
private val SPECIES_ICONS = mapOf(
    "青带凤蝶" to "catalog/icons/44069.webp",
    "彩虹鱥" to "catalog/icons/41086.webp",
    "马口鱼" to "catalog/icons/41061.webp",
    "翡翠斑马鱼" to "catalog/icons/41081.webp",
    "绿岩龙虾" to "catalog/icons/43093.webp",
    "心鸟蛤" to "catalog/icons/43018.webp",
    "红月雷龙" to "catalog/icons/41008.webp",
    "亮朽木甲" to "catalog/icons/44132.webp",
    "锯角雪萤" to "catalog/icons/44136.webp",
    "天使红虾" to "catalog/icons/43055.webp",
    "红翡翠球马陆" to "catalog/icons/44130.webp",
    "矮酸臭蚁" to "catalog/icons/44129.webp",
    "猩红蜻蜓" to "catalog/icons/44125.webp",
)

private fun speciesIcon(name: String): String = SPECIES_ICONS[name] ?: "catalog/icons/41001.webp"

private data class DemoStatsRow(
    val name: String,
    val qty: Int,
    val coin: Int,
    val priceLine: String,
    val tag: String,
    val gold: Boolean,
    val radiantQty: Int = 0,
)

private data class DemoBagCard(
    val name: String,
    val qty: Int,
    val radiant: Int,
    val gold: Boolean,
    val recent: String,
)

private val statsRows = listOf(
    DemoStatsRow("绿岩龙虾", 5, 1030, "1★197 / 2★217 / 3★256 碎钱", "焕彩", false, 1),
    DemoStatsRow("青带凤蝶", 27, 992, "1★35 / 2★39 / 3★46 碎钱", "焕彩", false, 2),
    DemoStatsRow("翡翠斑马鱼", 26, 1166, "1★43 / 2★47 / 3★56 碎钱", "焕彩", false, 1),
    DemoStatsRow("锯角雪萤", 9, 395, "1★42 / 2★46 / 3★55 碎钱", "焕彩", false, 1),
    DemoStatsRow("天使红虾", 2, 142, "1★68 / 2★75 / 3★88 碎钱", "焕彩", false, 2),
    DemoStatsRow("红翡翠球马陆", 5, 821, "1★157 / 2★173 / 3★204 碎钱", "金色", true),
    DemoStatsRow("亮朽木甲", 3, 564, "1★180 / 2★198 / 3★234 碎钱", "金色", true),
)

private val backpackCards = listOf(
    DemoBagCard("绿岩龙虾", 5, 1, false, "12-29 16:07"),
    DemoBagCard("青带凤蝶", 27, 2, false, "12-30 07:15"),
    DemoBagCard("翡翠斑马鱼", 26, 1, false, "12-30 05:51"),
    DemoBagCard("锯角雪萤", 9, 1, false, "12-30 05:28"),
    DemoBagCard("天使红虾", 2, 2, false, "12-29 18:04"),
    DemoBagCard("红翡翠球马陆", 5, 0, true, "12-29 19:16"),
)

private data class ShowcaseItem(val name: String, val prefix: String, val qty: Int, val gold: Boolean)

private val showcaseItems = listOf(
    ShowcaseItem("翡翠斑马鱼", "✦ 焕彩", 1, false),
    ShowcaseItem("锯角雪萤", "✦ 焕彩", 1, false),
    ShowcaseItem("红翡翠球马陆", "金", 5, true),
)

private fun zeroInt(base: Int, remaining: Float): Int = (base * remaining).roundToInt()

private fun zeroComma(base: Int, remaining: Float): String =
    NumberFormat.getIntegerInstance(Locale.US).format(zeroInt(base, remaining))

private fun zeroDec1(base: Float, remaining: Float): String =
    String.format(Locale.US, "%.1f", base * remaining)

private fun zeroDuration(baseSeconds: Int, remaining: Float): String {
    val total = (baseSeconds * remaining).roundToInt()
    val h = total / 3600
    val m = (total % 3600) / 60
    return if (h > 0) "${h}时${m.toString().padStart(2, '0')}分" else "${m}分钟"
}

private fun remainingOf(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    val eased = p * p * (3f - 2f * p)
    return 1f - eased
}

@Composable
internal fun DemoAppPage(
    step: Int,
    progress: Float,
    autoPauseOn: Boolean,
    standalone: Boolean = false,
) {
    val tokens = LocalDiaryTokens.current
    val p = progress.coerceIn(0f, 1f)
    val remaining = remainingOf(p)
    val activeTab = when (step) {
        DEMO_HOME -> 0
        DEMO_STATS -> 2
        DEMO_BACKPACK, DEMO_ENTRY -> 3
        else -> 0
    }
    RadiantShimmerHost {
        Column(Modifier.fillMaxSize().background(tokens.bg)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(top = if (standalone) 12.dp else 38.dp)
                        .padding(bottom = if (standalone) 20.dp else 228.dp),
                ) {
                    when (step) {
                        DEMO_STATS -> DemoStatsContent(remaining)
                        DEMO_BACKPACK -> DemoBackpackContent(remaining)
                        DEMO_ENTRY -> DemoRecordEntryContent()
                        else -> DemoHomeContent(remaining, p, autoPauseOn)
                    }
                }
            }
            DemoBottomNav(activeTab)
        }
    }
}

@Composable
private fun DemoBottomNav(active: Int) {
    val tokens = LocalDiaryTokens.current
    val items = listOf(
        "首页" to AppIcons.Home,
        "历史" to AppIcons.History,
        "统计" to AppIcons.Chart,
        "背包" to AppIcons.Bag,
        "设置" to AppIcons.Gear,
    )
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
                .clip(RoundedCornerShape(26.dp))
                .background(tokens.surface)
                .border(1.dp, tokens.primary.copy(alpha = 0.24f), RoundedCornerShape(26.dp))
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == active
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(21.dp))
                        .background(if (selected) tokens.primary else Color.Transparent),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        item.second,
                        null,
                        Modifier.size(17.dp),
                        tint = if (selected) tokens.onPrimary else tokens.muted,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.first,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selected) tokens.onPrimary else tokens.muted,
                    )
                }
            }
        }
    }
}

// ---------------- Home ----------------

@Composable
private fun DemoHomeContent(remaining: Float, progress: Float, autoPauseOn: Boolean) {
    val tokens = LocalDiaryTokens.current
    val accent = LocalThemeAccent.current
    val dateLine = remember { SimpleDateFormat("M月d日 E", Locale.CHINA).format(Date()) }
    val zeroed = progress >= 0.999f
    val today = zeroInt(15, remaining)
    val coins = zeroComma(347, remaining)

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(tokens.butterSoft)
                    .border(1.dp, tokens.butter.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Sparkle, null, Modifier.size(17.dp), tint = tokens.primary)
            }
            Spacer(Modifier.width(9.dp))
            Text(
                "星布谷地 · $dateLine",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(tokens.surface)
                .border(1.dp, tokens.line.copy(alpha = 0.75f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Bell, null, Modifier.size(17.dp), tint = tokens.ink)
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "下午好，种星人",
            fontSize = 19.5.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = tokens.titleFont,
            color = tokens.ink,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Row(
            Modifier
                .clip(pillShape())
                .background(tokens.surface)
                .border(1.dp, tokens.line.copy(alpha = 0.75f), pillShape())
                .padding(start = 4.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ThemeAssetImage(accent = accent, size = 26.dp, circular = true)
            Spacer(Modifier.width(4.dp))
            Text(accent.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tokens.ink)
        }
        Spacer(Modifier.width(5.dp))
        Row(
            Modifier
                .clip(pillShape())
                .background(tokens.surface)
                .border(1.dp, tokens.line.copy(alpha = 0.75f), pillShape())
                .padding(start = 3.dp, end = 7.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(22.dp).clip(CircleShape).background(tokens.primarySoft),
                contentAlignment = Alignment.Center,
            ) {
                Text("种", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
            }
            Spacer(Modifier.width(4.dp))
            Text("种星人", fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
        }
    }
    Spacer(Modifier.height(9.dp))

    Box(
        Modifier
            .fillMaxWidth()
            .shadow(12.dp, heroShape(), ambientColor = tokens.heroMid.copy(alpha = 0.34f), spotColor = tokens.heroMid.copy(alpha = 0.34f))
            .clip(heroShape())
            .background(statusGradient()),
    ) {
        ThemeMotif(Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .clip(pillShape())
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), pillShape())
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(tokens.heroHi))
                    Spacer(Modifier.width(5.dp))
                    Text("记录已就绪", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("今日已入账", color = Color.White.copy(alpha = 0.82f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            today.toString(),
                            color = Color.White,
                            fontSize = 56.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = tokens.numberFont,
                            lineHeight = 58.sp,
                            letterSpacing = (-1.4).sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "只",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 9.dp),
                        )
                    }
                    if (remaining > 0.002f) {
                        Row(
                            Modifier
                                .clip(pillShape())
                                .background(Color.White.copy(alpha = 0.15f))
                                .border(1.dp, Color.White.copy(alpha = 0.15f), pillShape())
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("预计 ", color = Color.White.copy(alpha = 0.88f), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            Text("≈ $coins", color = tokens.heroHi, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, fontFamily = tokens.numberFont)
                            Text(" 碎钱", color = Color.White.copy(alpha = 0.82f), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(
                            "屏幕识别未启动 · 数据仅保存在本机",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 10.5.sp,
                        )
                    }
                }
                Box(Modifier.size(98.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .insetDashedBorder(
                                color = Color.White.copy(alpha = 0.32f),
                                cornerRadius = 48.dp,
                                strokeWidth = 1.1.dp,
                                inset = 1.dp,
                                dash = 3.5.dp,
                                gap = 3.5.dp,
                            ),
                    )
                    Box(
                        Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(46.dp, 54.dp, 50.dp, 55.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .border(2.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(46.dp, 54.dp, 50.dp, 55.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CatalogIcon(speciesIcon("青带凤蝶"), 82.dp, bare = true)
                    }
                    Icon(
                        AppIcons.Sparkle,
                        null,
                        Modifier.align(Alignment.TopEnd).size(16.dp),
                        tint = tokens.heroHi,
                    )
                    Icon(
                        AppIcons.Sparkle,
                        null,
                        Modifier.align(Alignment.BottomStart).size(11.dp),
                        tint = Color.White.copy(alpha = 0.65f),
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    Triple("鱼", AppIcons.Fish, 0),
                    Triple("虫", AppIcons.Bug, today),
                    Triple("岸", AppIcons.Shell, 0),
                ).forEach { (label, icon, count) ->
                    Row(
                        Modifier
                            .clip(pillShape())
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.13f), pillShape())
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(icon, null, Modifier.size(11.dp), tint = Color.White.copy(alpha = 0.9f))
                        Spacer(Modifier.width(3.dp))
                        Text("$label ", color = Color.White.copy(alpha = 0.9f), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        Text(count.toString(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.stopBg),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Play, null, Modifier.size(16.dp), tint = tokens.deep)
                Spacer(Modifier.width(6.dp))
                Text("开始记录", color = tokens.deep, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.height(5.dp))
            Text(
                "开始前需授权「屏幕录制」· 画面仅本机识别，不上传",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 9.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(7.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(11.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("切后台自动暂停", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                DemoSwitch(on = autoPauseOn, onColor = Color.White, thumbColor = tokens.primary)
                Spacer(Modifier.width(5.dp))
                Text(
                    if (autoPauseOn) "已开启" else "已关闭",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
    Spacer(Modifier.height(10.dp))

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DemoQuickTile(
            modifier = Modifier.weight(1f),
            icon = AppIcons.Game,
            title = "启动游戏",
            sub = "回到星布谷地",
            tileBg = tokens.skySoft,
            iconBg = tokens.sky,
            iconTint = Color.White,
        )
        DemoQuickTile(
            modifier = Modifier.weight(1f),
            icon = AppIcons.Edit,
            title = "手动补记",
            sub = "漏网之鱼",
            tileBg = tokens.accentSoft,
            iconBg = tokens.accentColor,
            iconTint = Color.White,
        )
    }
    Spacer(Modifier.height(11.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "最近收获",
            fontSize = 15.5.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = tokens.titleFont,
            color = tokens.ink,
            modifier = Modifier.weight(1f),
        )
        Text("全部 ›", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.primary)
    }
    Spacer(Modifier.height(8.dp))
    if (zeroed) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(tokens.surface.copy(alpha = 0.72f))
                .border(1.dp, tokens.line, RoundedCornerShape(20.dp))
                .padding(vertical = 22.dp, horizontal = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("还没有收获记录", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Spacer(Modifier.height(3.dp))
            Text(
                "开始记录或手动补记，第一颗星会出现在这里",
                fontSize = 10.5.sp,
                color = tokens.muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .clip(pillShape())
                    .background(tokens.primarySoft)
                    .padding(horizontal = 11.dp, vertical = 5.dp),
            ) {
                Text("先记一条", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = tokens.primary)
            }
        }
    } else {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .alpha(remaining.coerceIn(0f, 1f)),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DemoRecentItem("普", "彩虹鱥", "07:18", false)
            DemoRecentItem("普", "马口鱼", "07:17", false)
            DemoRecentItem("✦", "青带凤蝶", "焕彩 · 07:12", true)
        }
    }
}

@Composable
private fun DemoSwitch(
    on: Boolean,
    onColor: Color,
    thumbColor: Color,
    offColor: Color = Color.White.copy(alpha = 0.28f),
) {
    Box(
        Modifier
            .width(30.dp)
            .height(17.dp)
            .clip(pillShape())
            .background(if (on) onColor else offColor)
            .padding(2.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(13.dp).clip(CircleShape).background(thumbColor))
    }
}

@Composable
private fun DemoQuickTile(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    sub: String,
    tileBg: Color,
    iconBg: Color,
    iconTint: Color,
) {
    val tokens = LocalDiaryTokens.current
    Box(
        modifier
            .height(70.dp)
            .shadow(3.dp, RoundedCornerShape(21.dp), ambientColor = tokens.ink.copy(alpha = 0.10f), spotColor = tokens.ink.copy(alpha = 0.10f))
            .clip(RoundedCornerShape(21.dp))
            .background(tileBg),
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = 12.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(18.dp), tint = iconTint)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                Text(
                    sub,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            AppIcons.Chev,
            null,
            Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(12.dp),
            tint = tokens.muted,
        )
    }
}

@Composable
private fun DemoRecentItem(tag: String, name: String, sub: String, radiant: Boolean) {
    val tokens = LocalDiaryTokens.current
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .width(112.dp)
            .height(132.dp)
            .shadow(3.dp, shape, ambientColor = tokens.ink.copy(alpha = 0.08f), spotColor = tokens.ink.copy(alpha = 0.08f))
            .clip(shape)
            .background(tokens.surface)
            .border(1.dp, if (radiant) tokens.purple.copy(alpha = 0.28f) else tokens.line.copy(alpha = 0.75f), shape),
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .clip(pillShape())
                    .background(if (radiant) tokens.pinkSoft else tokens.surface2)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .align(Alignment.End),
            ) {
                Text(tag, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = if (radiant) tokens.purple else tokens.muted)
            }
            Spacer(Modifier.height(2.dp))
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(if (radiant) Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft)) else Brush.linearGradient(listOf(tokens.surface2, tokens.surface2))),
                contentAlignment = Alignment.Center,
            ) {
                CatalogIcon(speciesIcon(name), 46.dp, bare = true)
            }
            Spacer(Modifier.height(6.dp))
            Text(name, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(1.dp))
            Text(sub, fontSize = 8.5.sp, color = if (radiant) tokens.purple else tokens.muted, maxLines = 1)
        }
    }
}

// ---------------- Stats ----------------

@Composable
private fun DemoStatsContent(remaining: Float) {
    val tokens = LocalDiaryTokens.current
    val count = zeroInt(2232, remaining)
    val species = zeroInt(124, remaining)
    val sessions = zeroInt(60, remaining)
    val radiant = zeroInt(7, remaining)
    val gold = zeroInt(37, remaining)
    val purple = zeroInt(52, remaining)
    val normal = zeroInt(1670, remaining)
    val duration = zeroDuration(48840, remaining)
    val perHour = zeroDec1(164.4f, remaining)
    val profit = zeroComma(59895, remaining)
    val direct = zeroComma(58240, remaining)
    val soup = zeroComma(1656, remaining)
    val totalText = zeroComma(2232, remaining)

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "收获统计",
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = tokens.titleFont,
                    color = tokens.ink,
                )
                Spacer(Modifier.width(7.dp))
                Icon(AppIcons.Sparkle, null, Modifier.size(14.dp), tint = tokens.pink)
            }
            Text("按本地时间 06:00 切日 · 自动与手动汇总", fontSize = 10.5.sp, color = tokens.muted)
        }
        Row(
            Modifier
                .width(110.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(tokens.surface2)
                .border(1.dp, tokens.line, RoundedCornerShape(15.dp))
                .padding(3.dp),
        ) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(tokens.primary).padding(vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("简化", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tokens.onPrimary)
            }
            Box(Modifier.weight(1f).padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
                Text("详细", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
            }
        }
    }
    Spacer(Modifier.height(9.dp))
    DemoFilterRow("类别", listOf("全部", "鱼类", "昆虫", "海岸"), "全部")
    Spacer(Modifier.height(6.dp))
    DemoFilterRow("范围", listOf("全部", "本月", "近7日", "今日", "单日", "分次(场次)"), "全部")
    Spacer(Modifier.height(8.dp))
    Text(
        "$totalText 个 · $species 种 · $sessions 场",
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        color = tokens.muted,
    )
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        DemoKpiCard(
            modifier = Modifier.weight(1f),
            label = "全部收获",
            value = count.toString(),
            unit = "个",
            sub = "$species 种 · 焕彩 $radiant · 金 $gold 紫 $purple 普通 $normal",
            hero = true,
        )
        DemoKpiCard(
            modifier = Modifier.weight(1f),
            label = "游玩时长",
            value = duration,
            unit = "",
            sub = "时:分 · $sessions 场",
        )
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        DemoKpiCard(
            modifier = Modifier.weight(1f),
            label = "每小时收获",
            value = perHour,
            unit = "个/时",
            sub = "活跃时段均值",
        )
        DemoKpiCard(
            modifier = Modifier.weight(1f),
            label = "预计收益（估算）",
            value = profit,
            unit = "碎钱",
            sub = "直卖 $direct · 汤 +$soup",
            valueColor = tokens.gold,
            borderColor = tokens.gold,
        )
    }
    Spacer(Modifier.height(11.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "全部主角",
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = tokens.ink,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .clip(pillShape())
                .background(tokens.surface)
                .border(1.dp, tokens.line, pillShape())
                .padding(horizontal = 9.dp, vertical = 5.dp),
        ) {
            Text("按品质 ⌄", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
        }
    }
    Spacer(Modifier.height(7.dp))
    DiaryCard(Modifier.fillMaxWidth().alpha(remaining.coerceIn(0f, 1f))) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            statsRows.forEachIndexed { index, row ->
                if (index > 0) {
                    HorizontalDivider(Modifier.padding(vertical = 2.dp), thickness = 0.7.dp, color = tokens.line.copy(alpha = 0.55f))
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    QualityCatalogIcon(
                        speciesIcon(row.name),
                        if (row.gold) Quality.GOLD else Quality.PURPLE,
                        42.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(row.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = tokens.ink)
                            if (row.tag.isNotBlank()) {
                                Spacer(Modifier.width(5.dp))
                                DemoQualityBadge(row.tag, row.gold, tokens)
                            }
                        }
                        Text(row.priceLine, fontSize = 9.5.sp, color = tokens.muted, modifier = Modifier.padding(top = 1.dp))
                        if (row.radiantQty > 0) {
                            Text(
                                "其中焕彩 ${zeroInt(row.radiantQty, remaining)} 条",
                                fontSize = 8.5.sp,
                                color = tokens.gold,
                                modifier = Modifier.padding(top = 1.dp),
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("×${zeroInt(row.qty, remaining)} 只", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                        Text(
                            "≈ ${zeroInt(row.coin, remaining)} 碎钱",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.primary,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(
        "切「详细」可查看日历联动、趋势、物种筛选、场次对比与累计统计。",
        fontSize = 9.5.sp,
        color = tokens.muted,
        modifier = Modifier.padding(start = 3.dp),
    )
}

@Composable
private fun DemoKpiCard(
    modifier: Modifier,
    label: String,
    value: String,
    unit: String,
    sub: String,
    hero: Boolean = false,
    valueColor: Color? = null,
    borderColor: Color? = null,
) {
    val tokens = LocalDiaryTokens.current
    val shape = cardShape()
    val accent = borderColor ?: tokens.primary
    val base = if (hero) {
        Modifier.background(Brush.linearGradient(listOf(tokens.heroStart, tokens.heroMid, tokens.heroEnd)))
    } else {
        Modifier.background(tokens.surface).border(1.dp, tokens.line.copy(alpha = 0.6f), shape)
    }
    Row(
        modifier.height(IntrinsicSize.Min).clip(shape).then(base),
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(if (hero) Color.Transparent else accent))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 11.dp)) {
            Text(
                label,
                fontSize = 10.5.sp,
                color = if (hero) Color.White.copy(alpha = 0.85f) else tokens.muted,
            )
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 2.dp)) {
                Text(
                    value,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = tokens.numberFont,
                    color = if (hero) Color.White else (valueColor ?: tokens.ink),
                    lineHeight = 29.sp,
                )
                if (unit.isNotEmpty()) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        unit,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (hero) Color.White.copy(alpha = 0.8f) else (valueColor ?: tokens.muted),
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
            Text(
                sub,
                fontSize = 9.5.sp,
                lineHeight = 13.sp,
                color = if (hero) Color.White.copy(alpha = 0.78f) else tokens.muted,
                maxLines = 2,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

@Composable
private fun DemoFilterRow(label: String, options: List<String>, selected: String) {
    val tokens = LocalDiaryTokens.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = tokens.muted,
            modifier = Modifier.width(32.dp).padding(start = 2.dp),
        )
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { option ->
                val on = option == selected
                Box(
                    Modifier
                        .clip(pillShape())
                        .background(if (on) tokens.primary else tokens.surface)
                        .border(1.dp, if (on) tokens.primary else tokens.line, pillShape())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        option,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (on) tokens.onPrimary else tokens.muted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DemoQualityBadge(text: String, gold: Boolean, tokens: io.github.kouseki224.petitdiary.ui.theme.DiaryTokens) {
    if (gold) {
        Box(
            Modifier
                .clip(pillShape())
                .background(tokens.goldSoft)
                .border(1.dp, tokens.gold.copy(alpha = 0.35f), pillShape())
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(text, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = tokens.gold)
        }
    } else {
        Row(
            Modifier
                .clip(pillShape())
                .background(Brush.linearGradient(listOf(tokens.pink, tokens.lilac)))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Sparkle, null, Modifier.size(8.dp), tint = Color.White)
            Spacer(Modifier.width(2.dp))
            Text(text, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
    }
}

// ---------------- Backpack ----------------

@Composable
private fun DemoBackpackContent(remaining: Float) {
    val tokens = LocalDiaryTokens.current
    val total = zeroComma(2232, remaining)
    val species = zeroInt(124, remaining)
    val radiant = zeroInt(7, remaining)
    val today = zeroInt(15, remaining)
    val fade = remaining.coerceIn(0f, 1f)

    Text("BACKPACK · 我的背包", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary, letterSpacing = 0.8.sp)
    Spacer(Modifier.height(1.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("背包", fontSize = 29.sp, fontWeight = FontWeight.ExtraBold, fontFamily = tokens.titleFont, color = tokens.ink, lineHeight = 32.sp)
            Text("当前档案 种星人 · 图鉴 $species / 317 种", fontSize = 9.5.sp, color = tokens.muted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .clip(pillShape())
                    .background(tokens.primarySoft)
                    .border(1.dp, tokens.primary.copy(alpha = 0.28f), pillShape())
                    .padding(horizontal = 9.dp, vertical = 7.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Edit, null, Modifier.size(13.dp), tint = tokens.primary)
                    Spacer(Modifier.width(4.dp))
                    Text("手动补记", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
                }
            }
            Box(
                Modifier
                    .clip(pillShape())
                    .background(tokens.surface)
                    .border(1.dp, tokens.line, pillShape())
                    .padding(horizontal = 9.dp, vertical = 7.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Book, null, Modifier.size(13.dp), tint = tokens.primary)
                    Spacer(Modifier.width(4.dp))
                    Text("图鉴", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                    Spacer(Modifier.width(3.dp))
                    Text(species.toString(), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary, fontFamily = tokens.numberFont)
                }
            }
        }
    }
    Spacer(Modifier.height(9.dp))

    Box(
        Modifier
            .fillMaxWidth()
            .shadow(10.dp, cardShape(), ambientColor = tokens.ink.copy(alpha = 0.11f), spotColor = tokens.ink.copy(alpha = 0.11f))
            .clip(cardShape())
            .background(Brush.linearGradient(listOf(tokens.mintSoft, tokens.skySoft, tokens.pinkSoft)))
            .border(1.dp, tokens.primary.copy(alpha = 0.18f), cardShape()),
    ) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 10.dp)
                .size(100.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.35f)),
        )
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    drawOval(
                        color = tokens.butter.copy(alpha = 0.75f),
                        topLeft = Offset(size.width * 0.04f, size.height * 0.28f),
                        size = Size(size.width * 0.92f, size.height * 0.44f),
                        style = Stroke(width = 1.4.dp.toPx()),
                    )
                }
                Box(
                    Modifier
                        .size(60.dp)
                        .shadow(6.dp, CircleShape, ambientColor = tokens.ink.copy(alpha = 0.16f), spotColor = tokens.ink.copy(alpha = 0.16f))
                        .clip(CircleShape)
                        .background(tokens.surface)
                        .border(2.dp, tokens.primary.copy(alpha = 0.30f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    CatalogIcon(speciesIcon("青带凤蝶"), 50.dp, bare = true)
                }
                DemoHeroSatellite("翡翠斑马鱼", 26.dp, Modifier.align(Alignment.TopEnd))
                DemoHeroSatellite("锯角雪萤", 23.dp, Modifier.align(Alignment.BottomStart))
                DemoHeroSatellite("红翡翠球马陆", 21.dp, Modifier.align(Alignment.BottomEnd))
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text("背包陈列 · 当前档案", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted, letterSpacing = 0.2.sp)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(total, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, fontFamily = tokens.numberFont, color = tokens.ink, lineHeight = 30.sp)
                    Spacer(Modifier.width(4.dp))
                    Text("只入囊", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted, modifier = Modifier.padding(bottom = 3.dp))
                }
                Spacer(Modifier.height(5.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DemoHeroPill(tokens.primary, "图鉴 $species/317")
                    DemoHeroPill(tokens.purple, "焕彩 $radiant 次")
                    DemoHeroPill(tokens.gold, "今日 $today")
                }
            }
        }
    }
    Spacer(Modifier.height(9.dp))
    DemoShowcaseShelf(totalRadiant = radiant, highlightAdd = false, remaining = remaining)
    Spacer(Modifier.height(11.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("我的背包", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = tokens.titleFont, color = tokens.ink, modifier = Modifier.weight(1f))
        Text("$species 种 · $total 只", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = tokens.muted)
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier
                .clip(pillShape())
                .background(tokens.surface)
                .border(1.dp, tokens.line, pillShape())
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text("按品质 ⌄", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
        }
    }
    Spacer(Modifier.height(7.dp))
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DemoBagChip("全部 $species", true, tokens)
        DemoBagChip("鱼 ${zeroInt(53, remaining)}", false, tokens)
        DemoBagChip("虫 ${zeroInt(39, remaining)}", false, tokens)
        DemoBagChip("岸 ${zeroInt(32, remaining)}", false, tokens)
        DemoBagChip("✦ 只看焕彩", false, tokens)
    }
    Spacer(Modifier.height(6.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(17.dp))
            .background(tokens.surface)
            .border(1.dp, tokens.line.copy(alpha = 0.75f), RoundedCornerShape(17.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Search, null, Modifier.size(15.dp), tint = tokens.muted)
        Spacer(Modifier.width(7.dp))
        Text("搜索背包物种 / 产地 / 季节", fontSize = 10.5.sp, color = tokens.muted)
    }
    Spacer(Modifier.height(8.dp))
    Column(Modifier.fillMaxWidth().alpha(fade), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        backpackCards.chunked(3).forEach { rowItems ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { card ->
                    DemoBackpackCell(card, remaining, Modifier.weight(1f))
                }
                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DemoHeroSatellite(name: String, size: Dp, modifier: Modifier = Modifier) {
    val tokens = LocalDiaryTokens.current
    Box(
        modifier
            .size(size)
            .shadow(4.dp, CircleShape, ambientColor = tokens.ink.copy(alpha = 0.15f), spotColor = tokens.ink.copy(alpha = 0.15f))
            .clip(CircleShape)
            .background(tokens.surface)
            .border(1.dp, tokens.line, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        CatalogIcon(speciesIcon(name), size * 0.8f, bare = true)
    }
}

@Composable
private fun DemoHeroPill(dot: Color, text: String) {
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier
            .clip(pillShape())
            .background(tokens.surface.copy(alpha = 0.72f))
            .border(1.dp, tokens.line.copy(alpha = 0.7f), pillShape())
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(4.dp))
        Text(text, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = tokens.ink, maxLines = 1)
    }
}

@Composable
private fun DemoShowcaseShelf(totalRadiant: Int, highlightAdd: Boolean, remaining: Float) {
    val tokens = LocalDiaryTokens.current
    val shape = tileShape()
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(5.dp, shape, ambientColor = tokens.ink.copy(alpha = 0.10f), spotColor = tokens.ink.copy(alpha = 0.10f))
            .clip(shape)
            .background(tokens.surface)
            .border(1.dp, tokens.line, shape)
            .padding(start = 9.dp, end = 9.dp, top = 9.dp, bottom = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Sparkle, null, Modifier.size(13.dp), tint = tokens.purple)
            Spacer(Modifier.width(4.dp))
            Text("万象橱窗", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Spacer(Modifier.width(6.dp))
            Text(
                "焕彩 5 种 · $totalRadiant 次",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .clip(pillShape())
                    .background(if (highlightAdd) tokens.primary else tokens.primarySoft)
                    .border(
                        1.dp,
                        if (highlightAdd) tokens.primary else tokens.primary.copy(alpha = 0.28f),
                        pillShape(),
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    "＋ 录入",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (highlightAdd) tokens.onPrimary else tokens.primary,
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            showcaseItems.forEach { item ->
                DemoShowcaseCard(item, remaining)
            }
            DemoShowcaseAddCard()
        }
    }
}

@Composable
private fun DemoShowcaseCard(item: ShowcaseItem, remaining: Float) {
    val tokens = LocalDiaryTokens.current
    val shape = RoundedCornerShape(17.dp)
    val bg = if (item.gold) {
        Brush.linearGradient(listOf(Color(0xFFFFF4D0), Color(0xFFFFE7AC), Color(0xFFFFF9EB)))
    } else {
        Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft))
    }
    Box(
        Modifier
            .width(82.dp)
            .height(93.dp)
            .shadow(4.dp, shape, ambientColor = tokens.ink.copy(alpha = 0.10f), spotColor = tokens.ink.copy(alpha = 0.10f))
            .clip(shape)
            .background(bg)
            .border(1.5.dp, if (item.gold) tokens.gold.copy(alpha = 0.34f) else tokens.purple.copy(alpha = 0.30f), shape),
    ) {
        if (!item.gold) {
            RadiantShimmerOverlay(active = true, modifier = Modifier.matchParentSize(), strength = 0.85f)
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.58f)), contentAlignment = Alignment.Center) {
                CatalogIcon(speciesIcon(item.name), 40.dp, bare = true)
            }
            Spacer(Modifier.height(4.dp))
            Text(item.name, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                "${item.prefix} ×${zeroInt(item.qty, remaining)}",
                fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (item.gold) tokens.gold else tokens.purple,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DemoShowcaseAddCard() {
    val tokens = LocalDiaryTokens.current
    Box(
        Modifier
            .width(82.dp)
            .height(93.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(tokens.surface2)
            .insetDashedBorder(
                color = tokens.purple.copy(alpha = 0.42f),
                cornerRadius = 17.dp,
                strokeWidth = 1.2.dp,
                inset = 1.dp,
                dash = 4.dp,
                gap = 4.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(tokens.surface).border(1.dp, tokens.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("＋", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = tokens.purple)
            }
            Spacer(Modifier.height(5.dp))
            Text("录入焕彩", fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Text("手动收藏", fontSize = 7.5.sp, color = tokens.muted)
        }
    }
}

@Composable
private fun DemoBagChip(text: String, selected: Boolean, tokens: io.github.kouseki224.petitdiary.ui.theme.DiaryTokens) {
    val activeBg = tokens.ink
    val activeFg = tokens.bg
    Box(
        Modifier
            .clip(pillShape())
            .background(if (selected) activeBg else tokens.surface)
            .border(1.dp, if (selected) activeBg else tokens.line.copy(alpha = 0.75f), pillShape())
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(
            text,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (selected) activeFg else tokens.muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun DemoBackpackCell(card: DemoBagCard, remaining: Float, modifier: Modifier = Modifier) {
    val tokens = LocalDiaryTokens.current
    val shape = RoundedCornerShape(20.dp)
    val hasRadiant = card.radiant > 0
    val bgBrush = when {
        hasRadiant -> Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft))
        card.gold -> Brush.linearGradient(listOf(Color(0xFFFFF4D0), Color(0xFFFFE7AC), Color(0xFFFFF9EB)))
        else -> Brush.linearGradient(listOf(tokens.surface, tokens.surface2))
    }
    val metaColor = if (card.gold) Color(0xFF8E7547) else tokens.muted
    Box(
        modifier
            .heightIn(min = 160.dp)
            .shadow(if (hasRadiant) 5.dp else 3.dp, shape, ambientColor = tokens.ink.copy(alpha = 0.09f), spotColor = tokens.ink.copy(alpha = 0.09f))
            .clip(shape)
            .background(bgBrush, shape)
            .border(
                1.dp,
                when {
                    hasRadiant -> tokens.purple.copy(alpha = 0.30f)
                    card.gold -> tokens.gold.copy(alpha = 0.34f)
                    else -> tokens.line
                },
                shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = 27.dp.toPx(),
                center = Offset(size.width - 14.dp.toPx(), 14.dp.toPx()),
            )
        }
        if (hasRadiant) {
            RadiantShimmerOverlay(active = true, modifier = Modifier.matchParentSize())
        } else if (card.gold) {
            Icon(
                AppIcons.Sparkle,
                null,
                Modifier.align(Alignment.BottomEnd).padding(end = 9.dp, bottom = 20.dp).size(22.dp),
                tint = Color(0x2BB9821C),
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.58f)), contentAlignment = Alignment.Center) {
                CatalogIcon(speciesIcon(card.name), 56.dp, bare = true)
            }
            Spacer(Modifier.height(5.dp))
            Text(
                card.name,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            )
            Spacer(Modifier.height(2.dp))
            if (hasRadiant) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(AppIcons.Sparkle, null, Modifier.size(8.dp), tint = tokens.purple)
                    Text(
                        "焕彩 ×${zeroInt(card.radiant, remaining)}",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.purple,
                        maxLines = 1,
                    )
                }
            } else {
                Text(
                    "金 ×${zeroInt(card.qty, remaining)}",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.gold,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                "最近 ${card.recent}",
                fontSize = 7.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = metaColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .clip(pillShape())
                .background(tokens.surface.copy(alpha = 0.72f))
                .padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
            Text(
                "×${zeroInt(card.qty, remaining)}",
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = tokens.ink,
                lineHeight = 9.sp,
            )
        }
        Box(Modifier.align(Alignment.TopEnd).padding(5.dp)) {
            DemoBagQualityPill(if (hasRadiant) "焕彩" else "金", hasRadiant, card.gold, tokens)
        }
    }
}

@Composable
private fun DemoBagQualityPill(label: String, radiant: Boolean, gold: Boolean, tokens: io.github.kouseki224.petitdiary.ui.theme.DiaryTokens) {
    val fg = when {
        radiant -> tokens.purple
        gold -> tokens.gold
        else -> tokens.muted
    }
    Box(
        Modifier
            .height(17.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.84f))
            .border(1.dp, fg.copy(alpha = 0.30f), RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = fg, lineHeight = 9.sp)
    }
}

// ---------------- Record entry ----------------

@Composable
private fun DemoRecordEntryContent() {
    val tokens = LocalDiaryTokens.current
    Text("背包 · 万象橱窗", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary, letterSpacing = 0.6.sp)
    Spacer(Modifier.height(5.dp))
    Text(
        "想补录以前的焕彩？\n点这里「+ 录入」。",
        fontSize = 25.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFamily = tokens.titleFont,
        color = tokens.ink,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        "以后从相册选旧截图，系统会在本机识别物种与焕彩，并整理成收藏卡。",
        fontSize = 11.5.sp,
        lineHeight = 17.sp,
        color = tokens.muted,
    )
    Spacer(Modifier.height(13.dp))
    DemoShowcaseShelf(totalRadiant = 7, highlightAdd = true, remaining = 1f)
    Spacer(Modifier.height(10.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.surface.copy(alpha = 0.55f))
            .border(1.dp, tokens.line, RoundedCornerShape(14.dp))
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Shield, null, Modifier.size(15.dp), tint = tokens.primary)
        Spacer(Modifier.width(7.dp))
        Text(
            "补录的截图只在本机识别；生成收藏卡/分享图时会遮挡 UID。",
            fontSize = 10.5.sp,
            lineHeight = 16.sp,
            color = tokens.muted,
        )
    }
}
