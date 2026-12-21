package com.fluence.android.ui

import com.fluence.android.data.api.TokenGloss
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossedTextTest {
    @Test fun matchesWholeTokensAndConsumesRepeatedGlossesInOrder() {
        val text = "커피콩, 커피! 커피? 커피."
        val first = TokenGloss("커피", "first")
        val second = TokenGloss("커피", "second")
        val matches = matchGlosses(text, listOf(first, second, TokenGloss("차", "tea")))
        assertEquals(listOf(5..6 to first, 9..10 to second), matches)
    }

    @Test fun keepsPunctuationAndMatchesHangulNextToOtherScripts() {
        val text = "☕3잔 (café)"
        val cup = TokenGloss("잔", "cup")
        val coffee = TokenGloss("café", "coffee")
        assertEquals(listOf(2..2 to cup, 5..8 to coffee), matchGlosses(text, listOf(coffee, cup)))
        assertTrue(matchGlosses(text, emptyList()).isEmpty())
    }
}
