package com.delaynore.fitty.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextLimitsTest {
    @Test
    fun countsGraphemeClustersAcrossCyrillicLatinAndCompositeEmoji() {
        val familyEmoji = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67" // 👨‍👩‍👧
        val flagEmoji = "\uD83C\uDDF7\uD83C\uDDFA" // 🇷🇺
        assertEquals(1, familyEmoji.graphemeCount())
        assertEquals(1, flagEmoji.graphemeCount())
        assertEquals(6, "  Жим $familyEmoji$flagEmoji  ".trimmedGraphemeCount())
    }

    @Test
    fun counterVisibilityFollowsEightyPercentThresholdAndAlwaysShowRule() {
        val below60 = evaluateTextLimit("a".repeat(47), PROGRAM_NAME_MAX_GRAPHEMES)
        assertFalse(below60.showCounter)
        assertFalse(below60.isOverLimit)

        val at80Percent60 = evaluateTextLimit("a".repeat(48), PROGRAM_NAME_MAX_GRAPHEMES)
        assertTrue(at80Percent60.showCounter)
        assertEquals("48 / 60", at80Percent60.counterText)
        assertFalse(at80Percent60.isOverLimit)

        val below40 = evaluateTextLimit("б".repeat(31), DAY_NAME_MAX_GRAPHEMES)
        assertFalse(below40.showCounter)

        val at80Percent40 = evaluateTextLimit("б".repeat(32), DAY_NAME_MAX_GRAPHEMES)
        assertTrue(at80Percent40.showCounter)
        assertEquals("32 / 40", at80Percent40.counterText)

        val overflow = evaluateTextLimit("в".repeat(61), EXERCISE_NAME_MAX_GRAPHEMES)
        assertTrue(overflow.showCounter)
        assertTrue(overflow.isOverLimit)
        assertEquals("61 / 60", overflow.counterText)

        val emptyTechnique = evaluateTextLimit("", TECHNIQUE_MAX_GRAPHEMES, alwaysShowCounter = true)
        assertTrue(emptyTechnique.showCounter)
        assertEquals("0 / 500", emptyTechnique.counterText)
        assertFalse(emptyTechnique.isOverLimit)
    }

    @Test
    fun normalizesNewlinesAndCapsSearchWithoutSplittingGraphemes() {
        assertEquals("День А Сила", "День А\r\nСила".normalizeSingleLineInput())
        assertEquals("День Б", "День\nБ".normalizeSingleLineInput())

        val familyEmoji = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
        val overCeiling = "a".repeat(99) + familyEmoji + "xyz"
        val capped = overCeiling.capGraphemes(CATALOG_SEARCH_MAX_GRAPHEMES)
        assertEquals(CATALOG_SEARCH_MAX_GRAPHEMES, capped.graphemeCount())
        assertTrue(capped.endsWith(familyEmoji))
    }
}
