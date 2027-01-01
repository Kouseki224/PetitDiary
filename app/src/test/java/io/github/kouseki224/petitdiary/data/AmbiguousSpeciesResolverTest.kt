package io.github.kouseki224.petitdiary.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AmbiguousSpeciesResolverTest {
    private fun sp(id: String, name: String, quality: String) = Species(
        id = id,
        name = name,
        category = Category.SHORE,
        aliases = emptyList(),
        iconPath = null,
        quality = quality,
        location = null,
        season = null,
        time = null,
        weather = null,
        collection = null,
        source = "test",
    )

    private val seaUrchin = sp("43014", "海胆", Quality.GRAY)
    private val seaUrchinPurple = sp("43023", "蓝礼服海胆", Quality.PURPLE)
    private val seaUrchinPurple2 = sp("43025", "绿海胆", Quality.PURPLE)
    private val seaUrchinGold = sp("43032", "火焰海胆", Quality.GOLD)
    private val seaUrchinGray = sp("43114", "斑蘑海胆", Quality.GRAY)
    private val hermitCrab = sp("43007", "寄居蟹", Quality.GRAY)
    private val hermitCrabPurple = sp("43037", "红纹寄居蟹", Quality.PURPLE)
    private val lobster = sp("43080", "海螯虾", Quality.PURPLE)
    private val lobsterGold = sp("43030", "海神后海螯虾", Quality.GOLD)
    private val lobsterPurple = sp("43118", "拟海螯虾", Quality.PURPLE)
    private val crabGold = sp("43064", "招潮蟹", Quality.GOLD)
    private val crabPurple = sp("43095", "清白招潮蟹", Quality.PURPLE)
    private val crabGray = sp("43113", "丑招潮蟹", Quality.GRAY)

    @Test
    fun baseSpeciesKeptWhenQualityMatchesEvenWithoutConfidentIcon() {
        val urchin = AmbiguousSpeciesResolver.resolve(
            ocrBase = seaUrchin,
            family = listOf(seaUrchin, seaUrchinPurple, seaUrchinPurple2, seaUrchinGold, seaUrchinGray),
            iconCandidate = null,
            iconConfident = false,
            observedQuality = Quality.GRAY,
            observedQualityConfidence = 0.7f,
        )
        assertEquals("43014", urchin.species?.id)
        assertEquals("ocr-ambiguous-quality", urchin.consensus)

        val crab = AmbiguousSpeciesResolver.resolve(
            ocrBase = hermitCrab,
            family = listOf(hermitCrab, hermitCrabPurple),
            iconCandidate = null,
            iconConfident = false,
            observedQuality = Quality.GRAY,
            observedQualityConfidence = 0.7f,
        )
        assertEquals("43007", crab.species?.id)

        val lobsterResult = AmbiguousSpeciesResolver.resolve(
            ocrBase = lobster,
            family = listOf(lobster, lobsterGold, lobsterPurple),
            iconCandidate = null,
            iconConfident = false,
            observedQuality = Quality.PURPLE,
            observedQualityConfidence = 0.7f,
        )
        assertEquals("43080", lobsterResult.species?.id)
    }

    @Test
    fun truncatedCrabNameCorrectedByObservedQuality() {
        val resolved = AmbiguousSpeciesResolver.resolve(
            ocrBase = crabGold,
            family = listOf(crabGold, crabPurple, crabGray),
            iconCandidate = null,
            iconConfident = false,
            observedQuality = Quality.PURPLE,
            observedQualityConfidence = 0.8f,
        )
        assertEquals("43095", resolved.species?.id)
        assertEquals("ocr-ambiguous-quality", resolved.consensus)
    }

    @Test
    fun confidentIconVariantWinsWhenQualityAgrees() {
        val resolved = AmbiguousSpeciesResolver.resolve(
            ocrBase = crabGold,
            family = listOf(crabGold, crabPurple, crabGray),
            iconCandidate = crabPurple,
            iconConfident = true,
            observedQuality = Quality.PURPLE,
            observedQualityConfidence = 0.8f,
        )
        assertEquals("43095", resolved.species?.id)
        assertEquals("ocr-ambiguous-icon", resolved.consensus)
    }

    @Test
    fun qualityOverridesConfidentIconPointingToWrongCandidate() {
        val resolved = AmbiguousSpeciesResolver.resolve(
            ocrBase = crabGold,
            family = listOf(crabGold, crabPurple, crabGray),
            iconCandidate = crabGold,
            iconConfident = true,
            observedQuality = Quality.PURPLE,
            observedQualityConfidence = 0.8f,
        )
        assertEquals("43095", resolved.species?.id)
        assertEquals("ocr-ambiguous-quality", resolved.consensus)
    }

    @Test
    fun multipleVariantsMatchingQualityGoToPending() {
        val resolved = AmbiguousSpeciesResolver.resolve(
            ocrBase = seaUrchin,
            family = listOf(seaUrchin, seaUrchinPurple, seaUrchinPurple2, seaUrchinGold),
            iconCandidate = seaUrchinPurple,
            iconConfident = false,
            observedQuality = Quality.PURPLE,
            observedQualityConfidence = 0.8f,
            ocrConfident = false,
        )
        assertNull(resolved.species)
        assertEquals("ocr-ambiguous", resolved.consensus)
        assertEquals(setOf("43023", "43025"), resolved.candidates.map { it.id }.toSet())
    }

    @Test
    fun confidentOcrBaseFallsBackInsteadOfPendingWhenQualityIsAmbiguous() {
        val resolved = AmbiguousSpeciesResolver.resolve(
            ocrBase = seaUrchin,
            family = listOf(seaUrchin, seaUrchinPurple, seaUrchinPurple2, seaUrchinGold),
            iconCandidate = seaUrchinPurple,
            iconConfident = false,
            observedQuality = Quality.PURPLE,
            observedQualityConfidence = 0.8f,
            ocrConfident = true,
        )
        assertEquals("43014", resolved.species?.id)
        assertEquals("ocr-ambiguous-fallback", resolved.consensus)
    }

    @Test
    fun categoryHintNarrowsSameQualityCandidates() {
        val bee = sp("44058", "蜜蜂", Quality.PURPLE).copy(category = Category.INSECT)
        val beeShrimp = sp("43031", "蜜蜂虾", Quality.PURPLE).copy(category = Category.SHORE)
        val cornerBee = sp("44089", "海角蜜蜂", Quality.GRAY).copy(category = Category.INSECT)
        val asShore = AmbiguousSpeciesResolver.resolve(
            ocrBase = bee,
            family = listOf(bee, beeShrimp, cornerBee),
            iconCandidate = null,
            iconConfident = false,
            observedQuality = Quality.PURPLE,
            observedQualityConfidence = 0.8f,
            ocrConfident = true,
            categoryHint = Category.SHORE,
        )
        assertEquals("43031", asShore.species?.id)
        val asInsect = AmbiguousSpeciesResolver.resolve(
            ocrBase = bee,
            family = listOf(bee, beeShrimp, cornerBee),
            iconCandidate = null,
            iconConfident = false,
            observedQuality = Quality.PURPLE,
            observedQualityConfidence = 0.8f,
            ocrConfident = true,
            categoryHint = Category.INSECT,
        )
        assertEquals("44058", asInsect.species?.id)
    }

    @Test
    fun noIconEvidenceFallsBackToHighConfidenceOcrBase() {
        val resolved = AmbiguousSpeciesResolver.resolve(
            ocrBase = seaUrchin,
            family = listOf(seaUrchin, seaUrchinPurple, seaUrchinPurple2, seaUrchinGold),
            iconCandidate = null,
            iconConfident = false,
            observedQuality = null,
            observedQualityConfidence = 0f,
        )
        assertEquals("43014", resolved.species?.id)
        assertEquals("ocr-ambiguous-fallback", resolved.consensus)
        assertTrue(resolved.candidates.isEmpty())
    }
}
