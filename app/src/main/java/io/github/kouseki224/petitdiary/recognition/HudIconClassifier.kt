package io.github.kouseki224.petitdiary.recognition

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

// HUD 小图标分类模型：32x32 RGB -> 24 -> 40 -> 64 -> 80 -> 25 类
// 权重文件：assets/model/hud/hud_icon_tiny.bin（归属与许可见 NOTICE）。
enum class HudIconClass(val label: String) {
    BgEmpty("bg_empty"),
    RodCastNormal("rod_cast_normal"),
    RodBiteYellow("rod_bite_yellow"),
    RodReelWheel("rod_reel_wheel"),
    RodAimCharge("rod_aim_charge"),
    RodAimRed("rod_aim_red"),
    TongsBtn("tongs_btn"),
    AxeBtn("axe_btn"),
    NetBtn("net_btn"),
    ShovelBtn("shovel_btn"),
    WateringBtn("watering_btn"),
    TerrainBtn("terrain_btn"),
    HandInteract("hand_interact"),
    SprintBtn("sprint_btn"),
    JumpBtn("jump_btn"),
    WheelRodBadge("wheel_rod_badge"),
    TopPhone("top_phone"),
    TopOnline("top_online"),
    TopBackpack("top_backpack"),
    TopPlanetBuild("top_planet_build"),
    TopLuomiFootprint("top_luomi_footprint"),
    TopStarbay("top_starbay"),
    TopStarboat("top_starboat"),
    TopActivity("top_activity"),
    UiCloseBtn("ui_close_btn"),
}

class HudPrediction(
    val label: HudIconClass,
    val confidence: Float,
    val probs: FloatArray,
) {
    fun is_(expected: HudIconClass, minConfidence: Float = 0.72f): Boolean =
        label == expected && confidence >= minConfidence
}

data class HudFrameInput(
    val cast: ByteArray,
    val wheel: ByteArray,
    val sprint: ByteArray,
    val topPhone: ByteArray? = null,
    val topBackpack: ByteArray? = null,
)

enum class HudActionState(val label: String) {
    UNKNOWN("未知"),
    IDLE_WORLD("空闲"),
    IDLE_ROD("持竿空闲"),
    CAST_WAITING("抛竿等咬"),
    BITE("咬钩"),
    REELING("收线"),
}

class HudFishingSnapshot(
    val cast: HudPrediction,
    val wheel: HudPrediction,
    val sprint: HudPrediction,
    val topPhone: HudPrediction? = null,
    val topBackpack: HudPrediction? = null,
) {
    // 顶部手机/背包入口可见说明主 HUD 在画面中；两个槽位同时消失通常意味进入了菜单/弹窗
    fun topBarVisible(minConfidence: Float = 0.62f): Boolean {
        val phone = topPhone
        val backpack = topBackpack
        val phoneHit = phone != null && (
            phone.is_(HudIconClass.TopPhone, minConfidence) ||
                phone.is_(HudIconClass.TopOnline, minConfidence)
            )
        val backpackHit = backpack != null && backpack.is_(HudIconClass.TopBackpack, minConfidence)
        return phoneHit || backpackHit
    }

    fun topBarHidden(minConfidence: Float = 0.62f): Boolean {
        if (topPhone == null && topBackpack == null) return false
        val phoneAbsent = topPhone == null || !(
            topPhone.is_(HudIconClass.TopPhone, minConfidence) ||
                topPhone.is_(HudIconClass.TopOnline, minConfidence)
            )
        val backpackAbsent = topBackpack == null || !topBackpack.is_(HudIconClass.TopBackpack, minConfidence)
        return phoneAbsent && backpackAbsent
    }

    fun isActiveBiteOrReel(minConfidence: Float = 0.72f): Boolean =
        cast.is_(HudIconClass.RodBiteYellow, minConfidence) ||
            cast.is_(HudIconClass.RodReelWheel, minConfidence)

    fun isIdleRodEquipped(minConfidence: Float = 0.72f): Boolean {
        val rodPresent = cast.is_(HudIconClass.RodCastNormal, minConfidence) ||
            wheel.is_(HudIconClass.WheelRodBadge, minConfidence)
        if (!rodPresent) return false
        val auxPresent = (isToolWheelIcon(wheel.label) && wheel.confidence >= 0.65f) ||
            sprint.is_(HudIconClass.SprintBtn, 0.65f)
        return auxPresent
    }

    fun isIdleWorldHud(minConfidence: Float = 0.72f): Boolean {
        if (isActiveBiteOrReel(minConfidence)) return false
        return (isToolWheelIcon(wheel.label) && wheel.confidence >= minConfidence) ||
            sprint.is_(HudIconClass.SprintBtn, minConfidence)
    }

    fun actionState(): HudActionState = when {
        cast.is_(HudIconClass.RodBiteYellow, 0.65f) -> HudActionState.BITE
        cast.is_(HudIconClass.RodReelWheel, 0.65f) -> HudActionState.REELING
        isIdleRodEquipped(0.72f) -> HudActionState.IDLE_ROD
        cast.is_(HudIconClass.RodCastNormal, 0.72f) -> HudActionState.CAST_WAITING
        isIdleWorldHud(0.72f) -> HudActionState.IDLE_WORLD
        else -> HudActionState.UNKNOWN
    }

    fun isActiveFishing(): Boolean {
        val s = actionState()
        return s == HudActionState.BITE || s == HudActionState.REELING || s == HudActionState.CAST_WAITING
    }

    fun detectedCategory(): String? {
        val castCat = if (cast.confidence >= 0.72f) categoryOf(cast.label) else null
        val wheelCat = if (wheel.confidence >= 0.72f) categoryOf(wheel.label) else null
        // 非钓竿工具优先于鱼竿：避免切换工具的过渡帧中旧钓竿槽位把类别锁成鱼
        if (wheelCat == "insect" || wheelCat == "shore") return wheelCat
        if (castCat == "insect" || castCat == "shore") return castCat
        return castCat ?: wheelCat
    }

    fun hasConfidentNonHarvestTool(): Boolean {
        fun other(p: HudPrediction): Boolean = p.confidence >= 0.78f && when (p.label) {
            HudIconClass.AxeBtn, HudIconClass.ShovelBtn, HudIconClass.WateringBtn,
            HudIconClass.TerrainBtn, HudIconClass.HandInteract -> true
            else -> false
        }
        return other(cast) || other(wheel)
    }

    companion object {
        fun isToolWheelIcon(c: HudIconClass): Boolean = when (c) {
            HudIconClass.WheelRodBadge, HudIconClass.TongsBtn, HudIconClass.AxeBtn,
            HudIconClass.NetBtn, HudIconClass.ShovelBtn, HudIconClass.WateringBtn,
            HudIconClass.TerrainBtn, HudIconClass.HandInteract -> true
            else -> false
        }

        fun categoryOf(c: HudIconClass): String? = when (c) {
            HudIconClass.RodCastNormal, HudIconClass.RodBiteYellow,
            HudIconClass.RodReelWheel, HudIconClass.WheelRodBadge -> "fish"
            HudIconClass.NetBtn -> "insect"
            HudIconClass.TongsBtn -> "shore"
            else -> null
        }
    }
}

class HudIconModel(weightsBytes: ByteArray) {
    private val c0W: FloatArray
    private val c0B: FloatArray
    private val c1W: FloatArray
    private val c1B: FloatArray
    private val c2W: FloatArray
    private val c2B: FloatArray
    private val c3W: FloatArray
    private val c3B: FloatArray
    private val fcW: FloatArray
    private val fcB: FloatArray

    init {
        val dis = DataInputStream(ByteArrayInputStream(weightsBytes))
        val magic = ByteArray(4)
        dis.readFully(magic)
        require(String(magic, Charsets.US_ASCII) == "PHUD") { "bad hud weights magic" }
        require(dis.readInt() == 1) { "unsupported hud weights version" }
        val scales = FloatArray(5) { dis.readFloat() }
        c0B = readFloats(dis, 24)
        c1B = readFloats(dis, 40)
        c2B = readFloats(dis, 64)
        c3B = readFloats(dis, 80)
        fcB = readFloats(dis, 25)
        c0W = readInt8Dequant(dis, 648, scales[0])
        c1W = readInt8Dequant(dis, 8640, scales[1])
        c2W = readInt8Dequant(dis, 23040, scales[2])
        c3W = readInt8Dequant(dis, 46080, scales[3])
        fcW = readInt8Dequant(dis, 2000, scales[4])
    }

    fun classify(rgb32: ByteArray): HudPrediction? {
        if (rgb32.size < 32 * 32 * 3) return null
        var minV = 255
        var maxV = 0
        for (i in 0 until 32 * 32 * 3) {
            val v = rgb32[i].toInt() and 0xFF
            if (v < minV) minV = v
            if (v > maxV) maxV = v
        }
        if (maxV - minV < 18) {
            val probs = FloatArray(25); probs[0] = 1f
            return HudPrediction(HudIconClass.BgEmpty, 1f, probs)
        }
        val b16_24 = conv0(rgb32)
        val b16_40 = conv3x3Relu(b16_24, 16, 24, 40, c1W, c1B)
        val b8_40 = maxPool2x2(b16_40, 16, 40)
        val b8_64 = conv3x3Relu(b8_40, 8, 40, 64, c2W, c2B)
        val b4_64 = maxPool2x2(b8_64, 8, 64)
        val b4_80 = conv3x3Relu(b4_64, 4, 64, 80, c3W, c3B)
        val gap = FloatArray(80)
        for (p in 0 until 16) {
            val base = p * 80
            for (c in 0 until 80) gap[c] += b4_80[base + c]
        }
        for (c in 0 until 80) gap[c] *= 1f / 16f
        val logits = fcB.copyOf()
        for (c in 0 until 80) {
            val v = gap[c]
            val wb = c * 25
            for (o in 0 until 25) logits[o] += v * fcW[wb + o]
        }
        var maxLogit = logits[0]
        for (i in 1 until 25) if (logits[i] > maxLogit) maxLogit = logits[i]
        var sum = 0.0
        val exps = FloatArray(25)
        for (i in 0 until 25) {
            val e = exp((logits[i] - maxLogit).toDouble()).toFloat()
            exps[i] = e
            sum += e
        }
        if (sum <= 0.0) return null
        var best = 0
        var bestProb = -1f
        val probs = FloatArray(25)
        for (i in 0 until 25) {
            val p = (exps[i] / sum).toFloat()
            probs[i] = p
            if (p > bestProb) {
                bestProb = p
                best = i
            }
        }
        return HudPrediction(HudIconClass.values()[best], bestProb, probs)
    }

    private fun conv0(rgb: ByteArray): FloatArray {
        val out = FloatArray(16 * 16 * 24)
        for (oy in 0 until 16) {
            val iy0 = oy * 2 - 1
            for (ox in 0 until 16) {
                val ix0 = ox * 2 - 1
                val acc = c0B.copyOf()
                for (ky in 0 until 3) {
                    val iy = iy0 + ky
                    if (iy < 0 || iy >= 32) continue
                    for (kx in 0 until 3) {
                        val ix = ix0 + kx
                        if (ix < 0 || ix >= 32) continue
                        val si = (iy * 32 + ix) * 3
                        val r = (rgb[si].toInt() and 0xFF) / 255f
                        val g = (rgb[si + 1].toInt() and 0xFF) / 255f
                        val b = (rgb[si + 2].toInt() and 0xFF) / 255f
                        val wb = ((ky * 3 + kx) * 3) * 24
                        for (oc in 0 until 24) {
                            acc[oc] += r * c0W[wb + oc] + g * c0W[wb + 24 + oc] + b * c0W[wb + 48 + oc]
                        }
                    }
                }
                val outBase = (oy * 16 + ox) * 24
                for (oc in 0 until 24) {
                    val v = acc[oc]
                    out[outBase + oc] = if (v > 0f) v else 0f
                }
            }
        }
        return out
    }

    private fun conv3x3Relu(
        input: FloatArray,
        h: Int,
        ci: Int,
        co: Int,
        weights: FloatArray,
        bias: FloatArray,
    ): FloatArray {
        val out = FloatArray(h * h * co)
        for (oy in 0 until h) {
            for (ox in 0 until h) {
                val acc = bias.copyOf()
                for (ky in 0 until 3) {
                    val iy = oy + ky - 1
                    if (iy < 0 || iy >= h) continue
                    for (kx in 0 until 3) {
                        val ix = ox + kx - 1
                        if (ix < 0 || ix >= h) continue
                        val spBase = (iy * h + ix) * ci
                        val wBase = ((ky * 3 + kx) * ci) * co
                        for (ic in 0 until ci) {
                            val v = input[spBase + ic]
                            if (v == 0f) continue
                            val wb = wBase + ic * co
                            for (oc in 0 until co) {
                                acc[oc] += v * weights[wb + oc]
                            }
                        }
                    }
                }
                val outBase = (oy * h + ox) * co
                for (oc in 0 until co) {
                    val v = acc[oc]
                    out[outBase + oc] = if (v > 0f) v else 0f
                }
            }
        }
        return out
    }

    private fun maxPool2x2(input: FloatArray, h: Int, c: Int): FloatArray {
        val oh = h / 2
        val out = FloatArray(oh * oh * c)
        for (oy in 0 until oh) {
            for (ox in 0 until oh) {
                val base00 = ((oy * 2) * h + ox * 2) * c
                val base01 = base00 + c
                val base10 = ((oy * 2 + 1) * h + ox * 2) * c
                val base11 = base10 + c
                val dst = (oy * oh + ox) * c
                for (ch in 0 until c) {
                    out[dst + ch] = max(
                        max(input[base00 + ch], input[base01 + ch]),
                        max(input[base10 + ch], input[base11 + ch]),
                    )
                }
            }
        }
        return out
    }

    private fun readFloats(dis: DataInputStream, n: Int): FloatArray =
        FloatArray(n) { dis.readFloat() }

    private fun readInt8Dequant(dis: DataInputStream, n: Int, scale: Float): FloatArray =
        FloatArray(n) { dis.readByte().toFloat() * scale }
}

object HudIconModelLoader {
    @Volatile private var cachedModel: HudIconModel? = null
    private var loadAttempted = false

    fun load(context: Context): HudIconModel? {
        cachedModel?.let { return it }
        return synchronized(this) {
            cachedModel ?: run {
                if (loadAttempted) return@synchronized null
                loadAttempted = true
                runCatching {
                    val bytes = context.assets.open("model/hud/hud_icon_tiny.bin").use { it.readBytes() }
                    HudIconModel(bytes).also { cachedModel = it }
                }.getOrNull()
            }
        }
    }

    fun probe(model: HudIconModel, input: HudFrameInput): HudFishingSnapshot? {
        val cast = model.classify(input.cast) ?: return null
        val wheel = model.classify(input.wheel) ?: return null
        val sprint = model.classify(input.sprint) ?: return null
        val topPhone = input.topPhone?.let { model.classify(it) }
        val topBackpack = input.topBackpack?.let { model.classify(it) }
        return HudFishingSnapshot(cast, wheel, sprint, topPhone, topBackpack)
    }
}
