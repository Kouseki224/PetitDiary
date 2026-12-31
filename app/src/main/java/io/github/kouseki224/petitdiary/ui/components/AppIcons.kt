package io.github.kouseki224.petitdiary.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * 线性风格图标（路径按界面规范绘制，1.8 描边圆角）。
 * 自绘替代 material-icons-extended，避免整库 dex 进入 APK。
 */
object AppIcons {
    val Home: ImageVector by lazy {
        icon(
            "Home",
            stroke("M3 10.5 12 3l9 7.5"),
            stroke("M5 9.5V21h14V9.5"),
            stroke("M9 21v-6h6v6"),
        )
    }
    val History: ImageVector by lazy {
        icon(
            "History",
            stroke("M12 21a9 9 0 1 0-9-9"),
            stroke("M12 7v5l3.5 2"),
            stroke("M3 12H3.5"),
        )
    }
    val Book: ImageVector by lazy {
        icon(
            "Book",
            stroke("M4 5a2 2 0 0 1 2-2h13v16H6a2 2 0 0 0-2 2z"),
            stroke("M4 19V5"),
            stroke("M9 7h6"),
        )
    }
    val Bag: ImageVector by lazy {
        icon(
            "Bag",
            stroke("M5 8.5h14l-1.2 11H6.2z"),
            stroke("M9 8.5V7a3 3 0 0 1 6 0v1.5"),
        )
    }
    // 设置：滑杆（三条滑轨 + 旋钮），比原来的圆形+放射线更像设置入口且不与太阳图标混淆
    val Gear: ImageVector by lazy {
        icon(
            "Sliders",
            stroke("M4 6.5h5M13 6.5h7"),
            stroke("M11 6.5m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0"),
            stroke("M4 12h2M10 12h10"),
            stroke("M8 12m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0"),
            stroke("M4 17.5h9M17 17.5h3"),
            stroke("M15 17.5m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0"),
        )
    }
    val Back: ImageVector by lazy { icon("Back", stroke("M15 5l-7 7 7 7")) }
    val Sun: ImageVector by lazy {
        icon(
            "Sun",
            stroke("M12 16.2a4.2 4.2 0 1 0 0-8.4 4.2 4.2 0 0 0 0 8.4z"),
            stroke("M12 2.6v2.2M12 19.2v2.2M2.6 12h2.2M19.2 12h2.2M5.2 5.2l1.6 1.6M17.2 17.2l1.6 1.6M18.8 5.2l-1.6 1.6M6.8 17.2l-1.6 1.6"),
        )
    }
    val Moon: ImageVector by lazy {
        icon("Moon", stroke("M20 14.2A8.2 8.2 0 0 1 9.8 4 8.2 8.2 0 1 0 20 14.2z"))
    }
    val Chev: ImageVector by lazy { icon("Chev", stroke("M9 5l7 7-7 7")) }
    val Search: ImageVector by lazy {
        icon(
            "Search",
            stroke("M11 17.5a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13z"),
            stroke("M16 16l4.5 4.5"),
        )
    }
    val Play: ImageVector by lazy { icon("Play", fill("M8 5.5v13l11-6.5z")) }
    val Stop: ImageVector by lazy { icon("Stop", fill("M9 7h6a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z")) }
    val Shield: ImageVector by lazy {
        icon(
            "Shield",
            stroke("M12 3l7 2.5V11c0 4.6-3 7.7-7 9.5C8 18.7 5 15.6 5 11V5.5z"),
            stroke("M9 11.5l2 2 4-4.5"),
        )
    }
    val Sparkle: ImageVector by lazy {
        icon(
            "Sparkle",
            stroke("M11 3l1.9 5.4L18.5 10l-5.6 1.6L11 17l-1.9-5.4L3.5 10l5.6-1.6z"),
            stroke("M18.5 14.5l.7 2 2 .7-2 .7-.7 2-.7-2-2-.7 2-.7z"),
        )
    }
    val Scan: ImageVector by lazy {
        icon(
            "Scan",
            stroke("M4 8V5.5A1.5 1.5 0 0 1 5.5 4H8M16 4h2.5A1.5 1.5 0 0 1 20 5.5V8M20 16v2.5a1.5 1.5 0 0 1-1.5 1.5H16M8 20H5.5A1.5 1.5 0 0 1 4 18.5V16"),
            stroke("M4 12h16"),
        )
    }
    val Test: ImageVector by lazy {
        icon(
            "Test",
            stroke("M9 3h6M10 3v5.5L5.5 17A2.5 2.5 0 0 0 8 21h8a2.5 2.5 0 0 0 2.5-4L14 8.5V3"),
            stroke("M7.5 14h9"),
        )
    }
    val Download: ImageVector by lazy {
        icon(
            "Download",
            stroke("M12 4v10M7.5 10.5 12 15l4.5-4.5"),
            stroke("M5 19h14"),
        )
    }
    val Swap: ImageVector by lazy {
        icon(
            "Swap",
            stroke("M7 7h10l-3-3M17 17H7l3 3"),
        )
    }
    val Close: ImageVector by lazy { icon("Close", stroke("M6 6l12 12M18 6L6 18")) }
    val Upload: ImageVector by lazy {
        icon(
            "Upload",
            stroke("M12 16V5M7 10l5-5 5 5M5 19h14"),
        )
    }
    val Volume: ImageVector by lazy {
        icon(
            "Volume",
            stroke("M4 9.5v5h3.5l4.5 3.5V6L7.5 9.5H4z"),
            stroke("M15.5 8.5c1.6 1.8 1.6 5.2 0 7"),
            stroke("M18 6c3 3 3 9 0 12"),
        )
    }
    val Bell: ImageVector by lazy {
        icon(
            "Bell",
            stroke("M6 9a6 6 0 0 1 12 0c0 4 1.5 5.5 2 6.5H4c.5-1 2-2.5 2-6.5z"),
            stroke("M10 19a2 2 0 0 0 4 0"),
        )
    }
    val Sliders: ImageVector by lazy {
        icon(
            "Sliders",
            stroke("M5 6h14M5 12h14M5 18h14"),
            fill("M9 6m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0"),
            fill("M15 12m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0"),
            fill("M8 18m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0"),
        )
    }
    val Trash: ImageVector by lazy {
        icon(
            "Trash",
            stroke("M5 7h14M9 7V5h6v2M8 7l.7 13h6.6L16 7"),
        )
    }
    val Game: ImageVector by lazy {
        icon(
            "Game",
            stroke("M3 12.5v-1a5 5 0 0 1 5-5h8a5 5 0 0 1 5 5v1a5 5 0 0 1-5 5H8a5 5 0 0 1-5-5z"),
            stroke("M8 10.5v4M6 12.5h4"),
            fill("M15.5 11m-1 0a1 1 0 1 0 2 0 1 1 0 1 0-2 0"),
            fill("M17.8 13.5m-1 0a1 1 0 1 0 2 0 1 1 0 1 0-2 0"),
        )
    }
    val Edit: ImageVector by lazy {
        icon(
            "Edit",
            stroke("M4 20h4L19.5 8.5a2.1 2.1 0 0 0-3-3L5 17z"),
            stroke("M13.5 7.5l3 3"),
        )
    }
    val Float: ImageVector by lazy {
        icon(
            "Float",
            stroke("M3 5.5h18v10H9l-5 4v-4H3z"),
            stroke("M7 9h10M7 12h6"),
        )
    }
    val Pause: ImageVector by lazy {
        icon("Pause", stroke("M8 5v14M16 5v14"))
    }
    val Chart: ImageVector by lazy {
        icon("Chart", stroke("M4 20V11M10 20V5M16 20v-7M21 20H3"))
    }
    val Grid: ImageVector by lazy {
        icon(
            "Grid",
            stroke("M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z"),
        )
    }
    val Trend: ImageVector by lazy {
        icon(
            "Trend",
            stroke("M4 19V5M4 19h16"),
            stroke("M7 15l4-5 3 3 5-6"),
        )
    }
    val Fish: ImageVector by lazy {
        icon(
            "Fish",
            stroke("M3.5 12c3-4 7.5-4 10.5 0-3 4-7.5 4-10.5 0z"),
            stroke("M14 12l4.5-3v6z"),
        )
    }
    val Bug: ImageVector by lazy {
        icon(
            "Bug",
            stroke("M12 8c2.2 0 4 1.8 4 4v2c0 2.2-1.8 4-4 4s-4-1.8-4-4v-2c0-2.2 1.8-4 4-4z"),
            stroke("M9 7l-2-2M15 7l2-2M6 12H3M21 12h-3M6 16l-3 2M18 16l3 2M8 19l-1 2M16 19l1 2"),
        )
    }
    val Shell: ImageVector by lazy {
        icon(
            "Shell",
            stroke("M12 4c4.5 0 8 3.8 8 8.5H4C4 7.8 7.5 4 12 4z"),
            stroke("M12 12.5V19M6 17.5h12"),
        )
    }
    val Flag: ImageVector by lazy {
        icon(
            "Flag",
            stroke("M6 20V4"),
            stroke("M6 5h11l-2.2 4L17 13H6"),
        )
    }
    val Star: ImageVector by lazy {
        icon(
            "Star",
            stroke("M12 3.5l2.7 5.5 6 .8-4.4 4.2 1.1 6L12 17.2 6.6 20l1.1-6L3.3 9.8l6-.8z"),
        )
    }
    val Drag: ImageVector by lazy {
        icon(
            "Drag",
            fill("M9 6m-1.2 0a1.2 1.2 0 1 0 2.4 0 1.2 1.2 0 1 0-2.4 0"),
            fill("M15 6m-1.2 0a1.2 1.2 0 1 0 2.4 0 1.2 1.2 0 1 0-2.4 0"),
            fill("M9 12m-1.2 0a1.2 1.2 0 1 0 2.4 0 1.2 1.2 0 1 0-2.4 0"),
            fill("M15 12m-1.2 0a1.2 1.2 0 1 0 2.4 0 1.2 1.2 0 1 0-2.4 0"),
            fill("M9 18m-1.2 0a1.2 1.2 0 1 0 2.4 0 1.2 1.2 0 1 0-2.4 0"),
            fill("M15 18m-1.2 0a1.2 1.2 0 1 0 2.4 0 1.2 1.2 0 1 0-2.4 0"),
        )
    }
    val Share: ImageVector by lazy {
        icon(
            "Share",
            stroke("M12 15V3"),
            stroke("M8 7l4-4 4 4"),
            stroke("M5 12v7a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-7"),
        )
    }
    val IdCard: ImageVector by lazy {
        icon(
            "IdCard",
            stroke("M4 5h16v14H4z"),
            stroke("M8.2 9.2m-1.8 0a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0-3.6 0"),
            stroke("M5.8 15c.4-1.6 1.3-2.4 2.4-2.4s2 .8 2.4 2.4"),
            stroke("M13.5 9h4M13.5 12h4M13.5 15h2.5"),
        )
    }
    val User: ImageVector by lazy {
        icon(
            "User",
            stroke("M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8z"),
            stroke("M4.5 21c.8-4 3.7-6 7.5-6s6.7 2 7.5 6"),
        )
    }
    val Display: ImageVector by lazy {
        icon(
            "Display",
            stroke("M3.5 5h17v11h-17z"),
            stroke("M8 20h8M12 16v4"),
            stroke("M7 10.5h10"),
        )
    }
    val Timer: ImageVector by lazy {
        icon(
            "Timer",
            stroke("M12 21a8.5 8.5 0 1 0 0-17 8.5 8.5 0 0 0 0 17z"),
            stroke("M12 8v4.5l3 1.8"),
            stroke("M9 2.5h6"),
        )
    }
    val Package: ImageVector by lazy {
        icon(
            "Package",
            stroke("M4 7.5 12 3l8 4.5v9L12 21l-8-4.5z"),
            stroke("M4 7.5 12 12l8-4.5M12 12v9"),
        )
    }
    val Opacity: ImageVector by lazy {
        icon(
            "Opacity",
            stroke("M12 3.5s6 6.2 6 10.2a6 6 0 0 1-12 0c0-4 6-10.2 6-10.2z"),
            stroke("M9.5 14.2a2.5 2.5 0 0 0 2.5 2.5"),
        )
    }
    val Eye: ImageVector by lazy {
        icon(
            "Eye",
            stroke("M2.5 12s3.5-6 9.5-6 9.5 6 9.5 6-3.5 6-9.5 6-9.5-6-9.5-6z"),
            stroke("M12 14.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z"),
        )
    }
    val Tap: ImageVector by lazy {
        icon(
            "Tap",
            stroke("M9 11V5.5a1.8 1.8 0 0 1 3.6 0V11"),
            stroke("M12.6 10V9a1.6 1.6 0 0 1 3.2 0v2M15.8 11.5v-.8a1.6 1.6 0 0 1 3.2 0V16a5 5 0 0 1-5 5h-1.7a5 5 0 0 1-4-2l-2.8-3.8a1.6 1.6 0 0 1 2.4-2.1L9 15"),
        )
    }
    val Bolt: ImageVector by lazy {
        icon(
            "Bolt",
            stroke("M13 2.5 5.5 13H11l-1 8.5L18 10h-5.5z"),
        )
    }
    val Camera: ImageVector by lazy {
        icon(
            "Camera",
            stroke("M4 7.5h4l1.5-2h5L16 7.5h4v11H4z"),
            stroke("M12 16a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7z"),
        )
    }
    val Filter: ImageVector by lazy {
        icon(
            "Filter",
            stroke("M3.5 5h17l-6.5 8v5l-4 1.5v-6.5z"),
        )
    }
    val Coins: ImageVector by lazy {
        icon(
            "Coins",
            stroke("M8 16a5.5 5.5 0 1 0 0-11 5.5 5.5 0 0 0 0 11z"),
            stroke("M15.5 7.2A5.5 5.5 0 0 1 16 18c-.8 0-1.6-.2-2.3-.5"),
            stroke("M8 8v5M6.2 9.5h3.6M6.2 11h3.6"),
        )
    }
    val Wrench: ImageVector by lazy {
        icon(
            "Wrench",
            stroke("M14.5 5.5a4.2 4.2 0 0 0-5.2 5.2L4 16l4 4 5.3-5.3a4.2 4.2 0 0 0 5.2-5.2l-2.7 2.7-2.2-.7-.7-2.2z"),
        )
    }
    val Megaphone: ImageVector by lazy {
        icon(
            "Megaphone",
            stroke("M4 10v4l3 .8V9.2zM7 9.2 19 4v14L7 14.8"),
            stroke("M9 15v4"),
        )
    }
    val Refresh: ImageVector by lazy {
        icon(
            "Refresh",
            stroke("M20 12a8 8 0 0 1-13.6 5.7M4 12a8 8 0 0 1 13.6-5.7"),
            stroke("M17.5 3.5v3.5H14M6.5 20.5V17H10"),
        )
    }
    val Compass: ImageVector by lazy {
        icon(
            "Compass",
            stroke("M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18z"),
            stroke("M15.5 8.5 13.5 13.5 8.5 15.5 10.5 10.5z"),
        )
    }
}

private class Spec(val d: String, val filled: Boolean = false)

private fun stroke(d: String) = Spec(d, filled = false)
private fun fill(d: String) = Spec(d, filled = true)

private fun icon(name: String, vararg paths: Spec): ImageVector {
    return ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        paths.forEach { p ->
            val nodes = PathParser().parsePathString(p.d).toNodes()
            if (p.filled) {
                addPath(
                    nodes,
                    pathFillType = PathFillType.NonZero,
                    fill = SolidColor(Color.Black),
                )
            } else {
                addPath(
                    nodes,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }
    }.build()
}
