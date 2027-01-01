package io.github.kouseki224.petitdiary.recognition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class AuxAssistTest {
    @Test
    fun dialogueParserExtractsSpeciesFromCatchSentence() {
        val p = DialogueAssist.parse(listOf("第一次钓到了虹鳟"))
        assertNotNull(p)
        assertEquals("虹鳟", p!!.name)
        assertTrue(p.hasCatchCue)
        assertTrue(p.newCue)
        assertFalse(p.radiant)
    }

    @Test
    fun dialogueParserTakesTailAfterDescriptiveModifier() {
        val p = DialogueAssist.parse(listOf("钓到了喜欢啃食螺蛳的青鱼"))
        assertNotNull(p)
        assertEquals("青鱼", p!!.name)
    }

    @Test
    fun dialogueParserMarksRadiantAndStripsSuffix() {
        val p = DialogueAssist.parse(listOf("捕获了红月雷龙的焕彩个体！"))
        assertNotNull(p)
        assertEquals("红月雷龙", p!!.name)
        assertTrue(p.radiant)
    }

    @Test
    fun dialogueParserExtractsSpeciesFromNetCatchRadiantSentence() {
        val p = DialogueAssist.parse(
            listOf("更好的生态让生物焕发了新光彩！", "网到了青带凤蝶的焕彩个体。"),
        )
        assertNotNull(p)
        assertEquals("青带凤蝶", p!!.name)
        assertTrue(p.hasCatchCue)
        assertTrue(p.radiant)
    }

    @Test
    fun radiantDescriptionWithoutCatchCueCanMatchSpeciesInRaw() {
        val p = DialogueAssist.parse(listOf("喜欢在海床刨坑的天使红虾的焕彩个体"))
        assertNotNull(p)
        assertNull(p!!.name)
        assertTrue(p.radiant)
        assertFalse(p.hasCatchCue)
        val matched = DialogueAssist.findLongestMention(
            p.raw,
            listOf("红虾" to "red", "天使红虾" to "angel"),
        )
        assertEquals("angel", matched)
    }

    @Test
    fun dialogueParserIgnoresOrdinaryChatterAndQuestions() {
        assertNull(DialogueAssist.parse(listOf("今天天气真不错")))
        val q = DialogueAssist.parse(listOf("你钓到了什么？"))
        assertNull(q?.name)
    }

    @Test
    fun bubblePixelMetricsDetectsCreamBubble() {
        val w = 64
        val h = 40
        val px = IntArray(w * h) { 0xFF000000.toInt() }
        for (y in 4 until h - 4) {
            for (x in 4 until w - 4) {
                px[y * w + x] = (0xFF shl 24) or (236 shl 16) or (234 shl 8) or 212
            }
        }
        // 加少量文字墨迹像素
        for (i in 10 until 30) px[(h / 2) * w + i] = (0xFF shl 24) or (40 shl 16) or (40 shl 8) or 40
        val m = DialogueAssist.measureBubblePixels(px, w, h, step = 1)
        assertTrue(m.hasCreamBubble, "cream=${m.creamRatio} ink=${m.inkRatio}")
        val blank = DialogueAssist.measureBubblePixels(IntArray(w * h) { 0xFF000000.toInt() }, w, h, step = 1)
        assertFalse(blank.hasCreamBubble)
    }

    @Test
    fun hudTopSlotsStayInBounds() {
        val top = HudSlotSampler.topSlots(2400, 1080)
        assertTrue(top.phone.cx > 0f && top.phone.cy > 0f)
        assertTrue(top.backpack.cx < 2400f && top.backpack.cy > 0f)
        assertEquals(2400f - 53f * 1.5f, top.backpack.cx, 0.01f)
    }

    @Test
    fun biteAudioDetectorDoesNotTriggerOnSilence() {
        val d = BiteAudioDetector()
        val buf = FloatArray(480)
        repeat(100) { assertFalse(d.feed(buf, buf.size)) }
    }

    @Test
    fun biteAudioDetectorDetectsNarrowBandKnockWithBounce() {
        val d = BiteAudioDetector()
        val sr = 48000.0
        d.feed(FloatArray(24000), 24000)
        val sig = FloatArray(14400)
        fun addBurst(start: Int, len: Int, amp: Double, freq: Double) {
            for (i in 0 until len) {
                val s = kotlin.math.sin(Math.PI * i / (len - 1))
                val env = s * s
                sig[start + i] += (amp * env * kotlin.math.sin(2.0 * Math.PI * freq * i / sr)).toFloat()
            }
        }
        addBurst(480, 384, 0.9, 4000.0)
        addBurst(480 + 576, 336, 0.55, 4000.0)
        var detected = false
        var off = 0
        while (off < sig.size) {
            val n = minOf(480, sig.size - off)
            val chunk = FloatArray(n) { sig[off + it] }
            if (d.feed(chunk, n)) detected = true
            off += n
        }
        assertTrue(detected, "synthetic knock should be detected")
    }

    @Test
    fun rowToastVisualRequiresBadgeAndDarkPill() {
        val w = 240
        val h = 120
        val rh = 24f
        val left = 90f
        val cy = 60f
        val cx = left - 1.19f * rh
        val px = IntArray(w * h) { 0xFF8FA84A.toInt() } // 亮色场景背景
        // 暗底吐司胶囊
        for (y in 32 until 88) for (x in 20 until 200) px[y * w + x] = 0xFF27361F.toInt()
        // 圆形徽章
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - cx
            val dy = y - cy
            if (dx * dx + dy * dy <= (rh * 0.86f) * (rh * 0.86f)) px[y * w + x] = 0xFFC8BFA0.toInt()
        }
        // 白字
        for (y in 50 until 72) for (x in 90 until 96) px[y * w + x] = 0xFFFFFFFF.toInt()
        for (y in 50 until 72) for (x in 106 until 112) px[y * w + x] = 0xFFFFFFFF.toInt()
        val row = listOf(LineBox("鳀鱼", 0.9f, left, cy - rh / 2, left + 70f, cy + rh / 2))
        val visual = analyzeRowToastVisual(px, w, h, row)
        assertTrue(visual.strong, "badge=${visual.badgeContrast} dark=${visual.darkRatio} white=${visual.whiteRatio}")
        // 明亮背景同一行没有吐司视觉
        val bright = IntArray(w * h) { 0xFFD8E0B0.toInt() }
        assertFalse(analyzeRowToastVisual(bright, w, h, row).strong)
    }

    @Test
    fun friendToastPixelFeatureDistinguishesShiftedMainAndGraySubline() {
        val w = 240
        val h = 120
        val rh = 24f
        val left = 80f
        val cy = 48f
        val px = IntArray(w * h) { 0xFF27361F.toInt() }
        // 主行白字整体位于中心线上方
        for (y in 24 until 42) for (x in 80 until 86) px[y * w + x] = 0xFFFFFFFF.toInt()
        // 下方灰色昵称副行
        for (y in 58 until 68) for (x in 80 until 130) px[y * w + x] = 0xFFA8A8A8.toInt()
        val row = listOf(LineBox("虹鳟", 0.9f, left, cy - rh / 2, left + 50f, cy + rh / 2))
        assertTrue(rowLooksLikeFriendToast(px, w, h, row))
        // 正常居中白字 + 无灰字副行
        val normal = IntArray(w * h) { 0xFF27361F.toInt() }
        for (y in 48 until 70) for (x in 80 until 86) normal[y * w + x] = 0xFFFFFFFF.toInt()
        assertFalse(rowLooksLikeFriendToast(normal, w, h, row))
    }

    @Test
    fun selfNicknameParserAcceptsHighConfidenceProfileAndRejectsUiOrUid() {
        assertEquals("星空旅人", SelfNicknameReader.parse(listOf(" 星空 旅人 " to 0.96f)))
        assertNotNull(SelfNicknameReader.parse(listOf("Alice_01" to 0.95f)))
        assertNull(SelfNicknameReader.parse(listOf("星空旅人" to 0.40f)))
        assertNull(SelfNicknameReader.parse(listOf("UID:123456" to 0.99f)))
        assertNull(SelfNicknameReader.parse(listOf("地图" to 0.99f)))
        assertEquals("abc_1", SelfNicknameReader.normalize(" Ａ B C_1 "))
    }

    @Test
    fun friendToastTextRulesRejectBroadcastAndKeepBenignSubline() {
        assertTrue(FriendToastFilter.hasFriendMarker("好友的渔获"))
        assertTrue(FriendToastFilter.hasFriendMarker("送给你的虹鳟"))
        assertTrue(FriendToastFilter.hasSelfCatchVerb("钓到了虹鳟"))
        assertTrue(FriendToastFilter.hasSelfCatchVerb("+1 虹鳟"))
        assertFalse(FriendToastFilter.hasSelfCatchVerb("虹鳟"))
        assertTrue(FriendToastFilter.isBenignSubline("×2"))
        assertTrue(FriendToastFilter.isBenignSubline("焕彩"))
        assertTrue(FriendToastFilter.isBenignSubline("新图鉴"))
        assertFalse(FriendToastFilter.isBenignSubline("尺寸 32cm"))
        assertTrue(FriendToastFilter.looksLikeNicknameSubline("小橘"))
        assertTrue(FriendToastFilter.looksLikeNicknameSubline("一二三四五六七八九十一二三四五六七八"))
        assertTrue(FriendToastFilter.looksLikeNicknameSubline("虹鳟"))
    }

    @Test
    fun friendMarkerSublineDropsWholeSlotIncludingMainSpecies() {
        val rows = listOf(
            FriendToastFilter.RowGeo("盘鲍", 22f, 80f, 170f, 101f),
            FriendToastFilter.RowGeo("好友小明钓获", 18f, 82f, 212f, 129f),
        )
        val res = FriendToastFilter.findFriendSlotDrops(rows, listOf(true, false), emptyList())
        assertEquals(setOf(0, 1), res.drop)
        assertEquals(1, res.hits.size)
        assertEquals("盘鲍", res.hits.first().first)
    }

    @Test
    fun extraSkipNicknameMatchesInsideFriendSublineAndDropsSlot() {
        val rows = listOf(
            FriendToastFilter.RowGeo("盘鲍", 22f, 80f, 170f, 101f),
            FriendToastFilter.RowGeo("好友小明钓获", 18f, 82f, 212f, 129f),
        )
        val res = FriendToastFilter.findFriendSlotDrops(rows, listOf(true, false), listOf("小明"))
        assertEquals(setOf(0, 1), res.drop)
        val noMarker = listOf(
            FriendToastFilter.RowGeo("盘鲍", 22f, 80f, 170f, 101f),
            FriendToastFilter.RowGeo("小明钓获", 18f, 82f, 152f, 129f),
        )
        val res2 = FriendToastFilter.findFriendSlotDrops(noMarker, listOf(true, false), listOf("小明"))
        assertEquals(setOf(0, 1), res2.drop)
    }

    @Test
    fun friendSlotFilterKeepsNearbyOwnToastAndBenignQtySubline() {
        val mixed = listOf(
            FriendToastFilter.RowGeo("盘鲍", 22f, 80f, 170f, 340f),
            FriendToastFilter.RowGeo("队友钓获", 18f, 82f, 172f, 366f),
            FriendToastFilter.RowGeo("兰花螳螂 x1", 22f, 80f, 200f, 405f),
        )
        val res = FriendToastFilter.findFriendSlotDrops(mixed, listOf(true, false, true), emptyList())
        assertEquals(setOf(0, 1), res.drop)
        assertFalse(2 in res.drop)
        val own = listOf(
            FriendToastFilter.RowGeo("盘鲍", 22f, 80f, 170f, 300f),
            FriendToastFilter.RowGeo("×2", 14f, 80f, 120f, 322f),
        )
        val ownRes = FriendToastFilter.findFriendSlotDrops(own, listOf(true, false), emptyList())
        assertTrue(ownRes.drop.isEmpty(), "benign own qty subline must not be treated as friend")
    }

    @Test
    fun friendMarkerKeepsOriginalVocabularyAndSkipPairsLongNickname() {
        assertTrue(FriendToastFilter.hasFriendMarker("好友小明钓获"))
        assertFalse(FriendToastFilter.hasFriendMarker("朋友钓到了虹鳟"))
        assertTrue(FriendToastFilter.looksLikeNicknameSubline("小明：星野"))
        val rows = listOf(
            FriendToastFilter.RowGeo("盘鲍", 22f, 80f, 170f, 101f),
            FriendToastFilter.RowGeo("一二三四五六七八九十一二三四五六七八", 18f, 82f, 260f, 129f),
        )
        val res = FriendToastFilter.findFriendSlotDrops(rows, listOf(true, false), listOf("一二三四"))
        assertEquals(setOf(0, 1), res.drop)
        val punctuated = listOf(
            FriendToastFilter.RowGeo("盘鲍", 22f, 80f, 170f, 101f),
            FriendToastFilter.RowGeo("小明：星野", 18f, 82f, 170f, 129f),
        )
        val res2 = FriendToastFilter.findFriendSlotDrops(punctuated, listOf(true, false), listOf("小明"))
        assertEquals(setOf(0, 1), res2.drop)
    }

    @Test
    fun friendNameSublineUnderOriginalToastDropsWholeSlot() {
        val rows = listOf(
            FriendToastFilter.RowGeo("获得了海胆 x1", 22f, 80f, 190f, 101f),
            FriendToastFilter.RowGeo("小明", 18f, 82f, 116f, 129f),
        )
        val res = FriendToastFilter.findFriendSlotDrops(rows, listOf(true, false), emptyList())
        assertEquals(setOf(0, 1), res.drop)
        val longName = listOf(
            FriendToastFilter.RowGeo("获得了海胆 x1", 22f, 80f, 190f, 101f),
            FriendToastFilter.RowGeo("一二三四五六七八九十一二三四五六七八", 18f, 82f, 260f, 129f),
        )
        assertEquals(setOf(0, 1), FriendToastFilter.findFriendSlotDrops(longName, listOf(true, false), emptyList()).drop)
        val punctuated = listOf(
            FriendToastFilter.RowGeo("获得了海胆 x1", 22f, 80f, 190f, 101f),
            FriendToastFilter.RowGeo("小明：星野", 18f, 82f, 150f, 129f),
        )
        assertEquals(setOf(0, 1), FriendToastFilter.findFriendSlotDrops(punctuated, listOf(true, false), emptyList()).drop)
        val own = listOf(
            FriendToastFilter.RowGeo("获得了海胆 x1", 22f, 80f, 190f, 101f),
            FriendToastFilter.RowGeo("×2", 14f, 82f, 120f, 129f),
        )
        assertTrue(FriendToastFilter.findFriendSlotDrops(own, listOf(true, false), emptyList()).drop.isEmpty())
    }

    @Test
    fun friendPotentialLineKeepsOwnNewCatchSubline() {
        val own = listOf(
            FriendToastFilter.RowGeo("虹鳟", 22f, 80f, 170f, 300f),
            FriendToastFilter.RowGeo("新图鉴", 14f, 80f, 170f, 322f),
        )
        val res = FriendToastFilter.findFriendSlotDrops(own, listOf(true, false), emptyList())
        assertTrue(res.drop.isEmpty())
    }

    @Test
    fun selfNicknameAllowsCommonWordsInsideName() {
        assertEquals("钓鱼脑", SelfNicknameReader.parse(listOf("钓鱼脑" to 0.98f)))
        assertEquals("豆腐脑", SelfNicknameReader.parse(listOf("豆腐脑" to 0.98f)))
        assertNull(SelfNicknameReader.parse(listOf("钓鱼" to 0.99f)))
        assertNull(SelfNicknameReader.parse(listOf("钓鱼中" to 0.99f)))
        assertNull(SelfNicknameReader.parse(listOf("地图" to 0.99f)))
    }

    @Test
    fun rareSpeciesOcrTyposAreFixed() {
        assertEquals("彩石鳑鲏", io.github.kouseki224.petitdiary.util.ToastText.fixOcrTypos("彩石螃鲏"))
        assertEquals("螳螂", io.github.kouseki224.petitdiary.util.ToastText.fixOcrTypos("螗螂"))
        assertEquals("银目天蚕蛾", io.github.kouseki224.petitdiary.util.ToastText.fixOcrTypos("银目天蚕娥"))
    }

    @Test
    fun auxiliaryModelAndTemplateAssetsExist() {
        listOf(
            "src/main/assets/model/beach/beachcombing_det_int8.onnx",
            "src/main/assets/model/beach/NOTICE.txt",
        ).forEach { path ->
            val f = File(path)
            assertTrue(f.exists() && f.length() > 0, "missing asset $path")
        }
    }
}
