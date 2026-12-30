package io.github.kouseki224.petitdiary.util

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import io.github.kouseki224.petitdiary.data.AccountUidReader
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.Species
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// 焕彩收藏的分享图生成与分享：A1 满幅星笺收藏卡 / 留影原图（默认品牌胶囊遮挡 UID）
object RadiantShareSupport {
    private const val SHARE_DIR = "share"
    private const val ALBUM_DIR = "种星日记"
    private const val CQ = 10.8f
    private const val CARD_W = 1080f
    private const val CARD_H = 1440f

    fun loadBitmap(context: Context, uriString: String, maxSide: Int = 2200): Bitmap? = runCatching {
        val uri = Uri.parse(uriString)
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val longest = max(w, h)
            if (longest > maxSide && longest > 0) {
                val scale = maxSide.toFloat() / longest
                decoder.setTargetSize(
                    max(1, (w * scale).roundToInt()),
                    max(1, (h * scale).roundToInt()),
                )
            }
        }
    }.getOrNull()

    fun loadAssetBitmap(context: Context, assetPath: String?, maxSize: Int = 320): Bitmap? {
        if (assetPath.isNullOrBlank()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.assets.open(assetPath).use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > maxSize * 2) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = context.assets.open(assetPath).use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
            val longest = max(raw.width, raw.height)
            if (longest > maxSize) {
                val scale = maxSize.toFloat() / longest
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    max(1, (raw.width * scale).roundToInt()),
                    max(1, (raw.height * scale).roundToInt()),
                    true,
                )
                if (scaled !== raw) raw.recycle()
                scaled
            } else raw
        }.getOrNull()
    }

    fun renderPhoto(shot: Bitmap, hideUid: Boolean): Bitmap {
        val out = shot.copy(Bitmap.Config.ARGB_8888, true)
            ?: shot.copy(Bitmap.Config.ARGB_8888, false)
        if (hideUid) {
            val canvas = Canvas(out)
            val roi = AccountUidReader.uidRoi(shot.width, shot.height)
            val uid = RectF(
                roi[0].toFloat(),
                roi[1].toFloat(),
                (roi[0] + roi[2]).toFloat(),
                (roi[1] + roi[3]).toFloat(),
            )
            val area = RectF(0f, 0f, shot.width.toFloat(), shot.height.toFloat())
            drawBrandCapsule(canvas, shot, uid, area, area, shot.height.toFloat())
        }
        return out
    }

    private fun drawA1Photo(canvas: Canvas, area: RectF, shot: Bitmap, hideUid: Boolean) {
        if (area.width() <= 0f || area.height() <= 0f || shot.width <= 0 || shot.height <= 0) return
        canvas.save()
        canvas.clipRect(area)
        val coverScale = max(area.width() / shot.width, area.height() / shot.height)
        val coverW = shot.width * coverScale
        val coverH = shot.height * coverScale
        val tiny = blurredAmbient(shot)
        val dst = RectF(
            area.centerX() - coverW / 2f,
            area.centerY() - coverH / 2f,
            area.centerX() + coverW / 2f,
            area.centerY() + coverH / 2f,
        )
        val ambientPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(tiny, null, dst, ambientPaint)
        tiny.recycle()

        val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, area.top, 0f, area.bottom,
                intArrayOf(0x4D0A202C, 0x0F081A26, 0x5C061622),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(area, scrim)

        val scale = area.width() / shot.width
        val sharpH = shot.height * scale
        val sharpTop = area.top + (area.height() - sharpH) / 2f
        val sharpRect = RectF(area.left, sharpTop, area.right, sharpTop + sharpH)
        val sharpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(shot, null, sharpRect, sharpPaint)
        if (hideUid) {
            val roi = AccountUidReader.uidRoi(shot.width, shot.height)
            val uid = RectF(
                area.left + roi[0] * scale,
                sharpTop + roi[1] * scale,
                area.left + (roi[0] + roi[2]) * scale,
                sharpTop + (roi[1] + roi[3]) * scale,
            )
            drawBrandCapsule(canvas, shot, uid, area, sharpRect, sharpTop + sharpH)
        }
        canvas.restore()
    }

    private fun blurredAmbient(shot: Bitmap): Bitmap {
        val maxDim = 160
        val scale = maxDim / max(shot.width, shot.height).toFloat()
        val w = max(16, (shot.width * scale).roundToInt())
        val h = max(12, (shot.height * scale).roundToInt())
        val small = Bitmap.createScaledBitmap(shot, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== shot) small.recycle()
        repeat(3) { boxBlurArgb(pixels, w, h, 4) }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun drawBrandCapsule(
        canvas: Canvas,
        source: Bitmap,
        uid: RectF,
        area: RectF,
        sharp: RectF,
        sharpBottom: Float,
    ) {
        val ph = max(uid.height() * 1.3f, area.width() * 0.056f)
        val fs = ph * 0.44f
        val starR = ph * 0.19f
        val gap = ph * 0.15f
        val padX = ph * 0.36f
        val label = "种星日记"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = 0xF2FFFFFF.toInt()
            textSize = fs
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.LEFT
        }
        val tw = textPaint.measureText(label)
        val pw = max(uid.width() * 1.08f, padX * 2f + starR * 2f + gap + tw)
        val margin = area.width() * 0.003f
        val right = min(uid.right + ph * 0.08f, area.right - margin)
        val bottom = min(uid.bottom + ph * 0.06f, sharpBottom - margin)
        val pill = RectF(right - pw, bottom - ph, right, bottom)
        val r = ph / 2f
        val clipPath = Path().apply { addRoundRect(pill, r, r, Path.Direction.CW) }

        canvas.save()
        canvas.clipPath(clipPath)
        if (sharp.width() > 0f && sharp.height() > 0f) {
            val map = sharp.width() / source.width
            if (map > 0f) {
                val sx = ((pill.left - sharp.left) / map).roundToInt().coerceIn(0, max(0, source.width - 1))
                val sy = ((pill.top - sharp.top) / map).roundToInt().coerceIn(0, max(0, source.height - 1))
                val sw = (pill.width() / map).roundToInt().coerceIn(1, max(1, source.width - sx))
                val sh = (pill.height() / map).roundToInt().coerceIn(1, max(1, source.height - sy))
                runCatching {
                    val crop = Bitmap.createBitmap(source, sx, sy, sw, sh)
                    val rows = 5
                    val cols = max(8, (pill.width() / (pill.height() / rows)).roundToInt())
                    val tiny = Bitmap.createScaledBitmap(crop, cols, rows, true)
                    if (tiny !== crop) crop.recycle()
                    val mosaicPaint = Paint().apply {
                        isAntiAlias = true
                        isFilterBitmap = false
                        isDither = false
                    }
                    canvas.drawBitmap(tiny, null, pill, mosaicPaint)
                    tiny.recycle()
                }
            }
        }
        val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, pill.top, 0f, pill.bottom,
                0xDB0A1824.toInt(), 0xF516283E.toInt(),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(pill, glass)
        val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, pill.top, 0f, pill.top + ph * 0.5f,
                0x2EFFFFFF, 0x00FFFFFF,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(pill.left, pill.top, pill.right, pill.top + ph * 0.5f, shine)
        canvas.restore()

        val borderWidth = max(1f, ph * 0.028f)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = borderWidth
            color = 0x6BFFFFFF
        }
        val inset = borderWidth / 2f
        canvas.drawRoundRect(
            RectF(pill.left + inset, pill.top + inset, pill.right - inset, pill.bottom - inset),
            r - inset,
            r - inset,
            borderPaint,
        )
        val total = starR * 2f + gap + tw
        val x0 = pill.left + (pw - total) / 2f
        val cy = pill.centerY()
        drawStar(canvas, x0 + starR, cy, starR, 0xFFFFE6A8.toInt())
        val fm = textPaint.fontMetrics
        canvas.drawText(label, x0 + starR * 2f + gap, cy - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun drawStar(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val path = Path()
        for (i in 0 until 8) {
            val ang = -Math.PI / 2 + i * Math.PI / 4
            val rad = if (i % 2 == 0) r else r * 0.34f
            val x = cx + (cos(ang) * rad).toFloat()
            val y = cy + (sin(ang) * rad).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        canvas.drawPath(path, paint)
    }

    fun renderCard(
        context: Context,
        species: Species,
        shot: Bitmap?,
        capturedAt: Long,
        hideUid: Boolean,
        palette: RadiantCardPalette,
        quote: String? = null,
        targetWidth: Int = 1080,
    ): Bitmap {
        val outW = targetWidth.coerceAtLeast(360)
        val outH = (outW * 4f / 3f).roundToInt()
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val renderScale = outW / CARD_W
        canvas.scale(renderScale, renderScale)

        val w = CARD_W
        val h = CARD_H
        val accent = palette.accentFor(species)
        val sans = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        val sansBold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val titleTf = if (palette.bento) Typeface.create(Typeface.SERIF, Typeface.BOLD) else sansBold

        fun textPaint(size: Float, color: Int, tf: Typeface, align: Paint.Align = Paint.Align.LEFT): Paint =
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                this.color = color
                textSize = size
                typeface = tf
                textAlign = align
            }

        // 外层：焕彩基底 + 品质柔光
        val outerR = if (palette.bento) 5.4f * CQ else 4.4f * CQ
        val outerPath = Path().apply {
            val radii = if (palette.bento) {
                floatArrayOf(outerR, outerR, outerR, outerR, outerR, outerR, outerR, outerR)
            } else {
                floatArrayOf(outerR, outerR, outerR, outerR, outerR, outerR, 1.5f * CQ, 1.5f * CQ)
            }
            addRoundRect(RectF(0f, 0f, w, h), radii, Path.Direction.CW)
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(palette.pinkSoft, palette.lilacSoft, palette.skySoft),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawPath(outerPath, bgPaint)
        canvas.save()
        canvas.clipPath(outerPath)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.88f, h * 0.04f, w * 0.58f,
                accent.glow, accent.glow and 0x00FFFFFF,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, glowPaint)
        canvas.restore()
        canvas.drawPath(
            outerPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = accent.rim
            },
        )

        // 内层晨露纸卡
        val pad = 3.1f * CQ
        val paper = RectF(pad, pad, w - pad, h - pad)
        val paperR = 4.1f * CQ
        val paperPath = Path().apply {
            addRoundRect(paper, paperR, paperR, Path.Direction.CW)
        }
        canvas.drawPath(
            paperPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.surface
                style = Paint.Style.FILL
            },
        )
        canvas.drawPath(
            paperPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = mixArgb(palette.line, 0x00000000, 0.8f)
            },
        )

        // A1 满幅留影
        val photoRect = RectF(paper.left, paper.top, paper.right, paper.top + paper.width() * 813f / 1000f)
        canvas.save()
        canvas.clipPath(paperPath)
        if (shot != null) {
            drawA1Photo(canvas, photoRect, shot, hideUid)
        } else {
            drawPhotoPlaceholder(canvas, photoRect, context, species)
        }
        canvas.restore()

        // 照片左上角标签
        val tagSize = 2.15f * CQ
        val tagTextPaint = textPaint(tagSize, Color.WHITE, sansBold).apply { letterSpacing = 0.03f }
        val tagText = "✦ 焕彩收藏"
        val tagTw = tagTextPaint.measureText(tagText)
        val tagH = 1.3f * CQ * 2f + tagSize * 1.35f
        val tagLeft = paper.left + 3.2f * CQ
        val tagTop = paper.top + 2.8f * CQ
        val tagRect = RectF(tagLeft, tagTop, tagLeft + tagTw + 2.5f * CQ * 2f, tagTop + tagH)
        canvas.drawRoundRect(
            tagRect,
            tagH / 2f,
            tagH / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x9E081216.toInt() },
        )
        canvas.drawRoundRect(
            tagRect,
            tagH / 2f,
            tagH / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = 0x38FFFFFF
            },
        )
        val tagFm = tagTextPaint.fontMetrics
        canvas.drawText(
            tagText,
            tagRect.left + 2.5f * CQ,
            tagRect.centerY() - (tagFm.ascent + tagFm.descent) / 2f,
            tagTextPaint,
        )

        // 正文
        val bodyPadH = 4.2f * CQ
        val bodyL = paper.left + bodyPadH
        val bodyR = paper.right - bodyPadH
        val bodyW = bodyR - bodyL
        val bodyTop = photoRect.bottom + 3.2f * CQ
        val bodyBottom = h - pad - 2.5f * CQ

        val iconSize = 10.2f * CQ
        val stampSize = 12.2f * CQ
        val headCenterY = bodyTop + stampSize / 2f

        val iconRect = RectF(bodyL, headCenterY - iconSize / 2f, bodyL + iconSize, headCenterY + iconSize / 2f)
        canvas.drawOval(
            iconRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    iconRect.left, iconRect.top, iconRect.right, iconRect.bottom,
                    intArrayOf(palette.pinkSoft, palette.lilacSoft, palette.skySoft),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )
        canvas.drawOval(
            iconRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = mixArgb(accent.accent, palette.line, 0.34f)
            },
        )
        val speciesIcon = loadAssetBitmap(context, species.iconPath, 200)
        if (speciesIcon != null) {
            val s = 7.8f * CQ
            val left = iconRect.centerX() - s / 2f
            val top = iconRect.centerY() - s / 2f
            canvas.drawBitmap(
                speciesIcon,
                null,
                RectF(left, top, left + s, top + s),
                Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
            )
            speciesIcon.recycle()
        }

        // 品质印章
        val stampCx = bodyR - stampSize / 2f
        val stampRect = RectF(stampCx - stampSize / 2f, headCenterY - stampSize / 2f, stampCx + stampSize / 2f, headCenterY + stampSize / 2f)
        canvas.save()
        canvas.rotate(8f, stampCx, headCenterY)
        canvas.drawOval(
            stampRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent.softFoil(palette.surface) },
        )
        val stampStroke = 0.45f * CQ
        canvas.drawOval(
            RectF(stampRect.left + stampStroke / 2f, stampRect.top + stampStroke / 2f, stampRect.right - stampStroke / 2f, stampRect.bottom - stampStroke / 2f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stampStroke
                color = mixArgb(accent.accent, 0x00000000, 0.34f)
            },
        )
        val starPaint = textPaint(3.4f * CQ, accent.accent, sansBold, Paint.Align.CENTER)
        val stampTextPaint = textPaint(1.65f * CQ, accent.accent, sansBold, Paint.Align.CENTER)
        val starLineH = 3.4f * CQ * 0.95f
        val labelLineH = 1.65f * CQ * 1.05f
        val blockTop = headCenterY - (starLineH + labelLineH) / 2f
        val starFm = starPaint.fontMetrics
        canvas.drawText("✦", stampCx, blockTop + (starLineH - (starFm.descent - starFm.ascent)) / 2f - starFm.ascent, starPaint)
        val stampFm = stampTextPaint.fontMetrics
        canvas.drawText(
            "焕彩收藏",
            stampCx,
            blockTop + starLineH + (labelLineH - (stampFm.descent - stampFm.ascent)) / 2f - stampFm.ascent,
            stampTextPaint,
        )
        canvas.restore()

        // 物种名与副标
        val copyLeft = iconRect.right + 2.8f * CQ
        val copyRight = stampRect.left - 2.8f * CQ
        val copyW = copyRight - copyLeft
        val nameSize = 5.4f * CQ
        val nameLineH = nameSize * 1.15f
        val subSize = 2.45f * CQ
        val subGap = 1.1f * CQ
        val subLineH = subSize * 1.35f
        val copyTop = headCenterY - (nameLineH + subGap + subLineH) / 2f
        val namePaint = textPaint(nameSize, palette.ink, titleTf)
        val nameText = ellipsize(species.name, namePaint, copyW)
        canvas.drawText(nameText, copyLeft, baselineFor(copyTop, nameLineH, namePaint), namePaint)

        val subPaint = textPaint(subSize, palette.muted, sansBold)
        val subAccentPaint = Paint(subPaint).apply { color = accent.accent }
        val subTop = copyTop + nameLineH + subGap
        val subBaseline = baselineFor(subTop, subLineH, subPaint)
        val prefix = "${Category.label(species.category)} · "
        val qualityText = radiantQualityLabel(species)
        var subX = copyLeft
        subX += subPaint.measureText(prefix)
        val prefixEnd = subX
        if (prefixEnd <= copyRight) canvas.drawText(prefix, copyLeft, subBaseline, subPaint)
        subX = prefixEnd + subAccentPaint.measureText(qualityText)
        if (subX <= copyRight) canvas.drawText(qualityText, prefixEnd, subBaseline, subAccentPaint)
        val suffix = species.location?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
        if (suffix.isNotEmpty()) {
            val avail = copyW - (subX - copyLeft)
            if (avail > 0f) canvas.drawText(ellipsize(suffix, subPaint, avail), subX, subBaseline, subPaint)
        }

        // 分隔线 + 收藏日期 / 编号
        val metaLineY = bodyTop + stampSize + 2.8f * CQ
        canvas.drawLine(
            bodyL, metaLineY, bodyR, metaLineY,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 1.5f
                color = mixArgb(palette.line, 0x00000000, 0.86f)
            },
        )
        val metaSize = 2.35f * CQ
        val metaLineH = metaSize * 1.35f
        val metaTop = metaLineY + 1f + 2.4f * CQ
        val metaPaint = textPaint(metaSize, palette.muted, sansBold)
        val metaBaseline = baselineFor(metaTop, metaLineH, metaPaint)
        val dateText = "收藏于 " + SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.CHINA).format(Date(capturedAt))
        canvas.drawText(ellipsize(dateText, metaPaint, bodyW * 0.72f), bodyL, metaBaseline, metaPaint)
        val noPaint = textPaint(2.15f * CQ, accent.accent, titleTf, Paint.Align.RIGHT)
        canvas.drawText(radiantSerial(species), bodyR, metaBaseline, noPaint)

        // 引文
        val quoteSize = 2.5f * CQ
        val quoteLineH = quoteSize * 1.5f
        val quoteTop = metaTop + metaLineH + 2.2f * CQ
        val quotePaint = textPaint(quoteSize, palette.muted, sans)
        val quoteText = quote?.takeIf { it.isNotBlank() } ?: RadiantQuote.fallback(species.name)
        canvas.drawText(
            ellipsize(quoteText, quotePaint, bodyW),
            bodyL,
            baselineFor(quoteTop, quoteLineH, quotePaint),
            quotePaint,
        )

        // 两格信息
        val gap = 1.8f * CQ
        val cellW = (bodyW - gap) / 2f
        val cellPadV = 1.8f * CQ
        val cellPadH = 2.2f * CQ
        val smallSize = 1.9f * CQ
        val valueSize = 2.5f * CQ
        val smallLineH = smallSize * 1.2f
        val valueLineH = valueSize * 1.2f
        val valueGap = 0.8f * CQ
        val cellH = cellPadV * 2f + smallLineH + valueGap + valueLineH
        val factsTop = quoteTop + quoteLineH + 2.4f * CQ
        val cellRadius = 2.2f * CQ
        val cellBg = mixArgb(palette.surface2, accent.soft, 0.42f)
        val cellBorder = mixArgb(palette.line, accent.accent, 0.20f)
        fun drawFact(cellLeft: Float, label: String, value: String, valueColor: Int) {
            val rect = RectF(cellLeft, factsTop, cellLeft + cellW, factsTop + cellH)
            canvas.drawRoundRect(rect, cellRadius, cellRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cellBg })
            canvas.drawRoundRect(
                rect,
                cellRadius,
                cellRadius,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 1.5f
                    color = cellBorder
                },
            )
            val labelPaint = textPaint(smallSize, palette.muted, sansBold)
            canvas.drawText(
                label,
                cellLeft + cellPadH,
                baselineFor(factsTop + cellPadV, smallLineH, labelPaint),
                labelPaint,
            )
            val valuePaint = textPaint(valueSize, valueColor, sansBold)
            canvas.drawText(
                ellipsize(value, valuePaint, cellW - cellPadH * 2f),
                cellLeft + cellPadH,
                baselineFor(factsTop + cellPadV + smallLineH + valueGap, valueLineH, valuePaint),
                valuePaint,
            )
        }
        drawFact(bodyL, "捕获地点", species.location?.takeIf { it.isNotBlank() } ?: "—", palette.ink)
        drawFact(bodyL + cellW + gap, "物种品质", qualityText, accent.accent)

        // 底部品牌
        val brandSize = 2.1f * CQ
        val brandLineH = brandSize * 1.35f
        val brandTop = bodyBottom - 0.4f * CQ - brandLineH
        val brandPaint = textPaint(brandSize, palette.muted, sansBold, Paint.Align.CENTER).apply { letterSpacing = 0.08f }
        val brandText = "种星日记 · 记录每一次焕彩"
        canvas.drawText(brandText, w / 2f, baselineFor(brandTop, brandLineH, brandPaint), brandPaint)
        val brandTw = brandPaint.measureText(brandText)
        val lineY = brandTop + brandLineH / 2f
        val brandLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 1.5f
            color = mixArgb(palette.line, accent.accent, 0.24f)
        }
        val lineGap = 1.4f * CQ
        canvas.drawLine(bodyL, lineY, w / 2f - brandTw / 2f - lineGap, lineY, brandLinePaint)
        canvas.drawLine(w / 2f + brandTw / 2f + lineGap, lineY, bodyR, lineY, brandLinePaint)
        return out
    }

    private fun drawPhotoPlaceholder(canvas: Canvas, area: RectF, context: Context, species: Species) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                area.left, area.top, area.right, area.bottom,
                intArrayOf(0xFF1E6470.toInt(), 0xFF193647.toInt(), 0xFF171F2F.toInt()),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(area, paint)
        paint.shader = null
        paint.color = 0x55FFE2A0
        canvas.drawCircle(area.right - area.width() * 0.14f, area.top + area.height() * 0.2f, area.width() * 0.15f, paint)
        paint.color = 0x446AE2B0
        canvas.drawCircle(area.left + area.width() * 0.15f, area.top + area.height() * 0.68f, area.width() * 0.18f, paint)
        val icon = loadAssetBitmap(context, species.iconPath, 300)
        if (icon != null) {
            val size = area.width() * 0.24f
            val left = area.centerX() - size / 2f
            val top = area.centerY() - size / 2f
            canvas.drawBitmap(
                icon,
                null,
                RectF(left, top, left + size, top + size),
                Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
            )
            icon.recycle()
        }
    }

    private fun baselineFor(lineTop: Float, lineHeight: Float, paint: Paint): Float {
        val fm = paint.fontMetrics
        val textH = fm.descent - fm.ascent
        return lineTop + (lineHeight - textH) / 2f - fm.ascent
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 0f) return ""
        if (paint.measureText(text) <= maxWidth) return text
        return runCatching {
            TextUtils.ellipsize(text, TextPaint(paint), maxWidth, TextUtils.TruncateAt.END).toString()
        }.getOrDefault(text)
    }

    fun writeTempShareFile(context: Context, bitmap: Bitmap): Uri? = runCatching {
        val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
        dir.listFiles()?.forEach { f -> if (f.lastModified() < cutoff) f.delete() }
        val file = File(dir, "radiant_share_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) return null
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()

    fun saveToGallery(context: Context, bitmap: Bitmap, speciesName: String): Boolean = runCatching {
        val safe = speciesName.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(24).ifEmpty { "radiant" }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "种星日记_焕彩_${safe}_$stamp.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM_DIR")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
        try {
            val ok = resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: false
            if (!ok) {
                runCatching { resolver.delete(uri, null, null) }
                return@runCatching false
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    }.getOrDefault(false)

    fun shareImage(context: Context, uri: Uri, text: String, chooserTitle: String = "分享焕彩收藏") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newUri(context.contentResolver, "焕彩收藏", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, chooserTitle)) }
    }

    fun shareText(species: Species): String {
        val quality = Quality.label(species.quality ?: Quality.UNKNOWN)
        return "✦ 焕彩收藏 · ${species.name}｜${Category.label(species.category)} · $quality\n" +
            "在种星日记收录了这只焕彩个体。\n#星布谷地 #种星日记"
    }
}
