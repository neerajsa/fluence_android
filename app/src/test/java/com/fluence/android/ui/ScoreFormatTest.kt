package com.fluence.android.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ScoreFormatTest {
    @Test fun roundsFeedbackToAtMostOneDecimal() {
        assertEquals("7.4", formatScore(7.416666666666667))
        assertEquals("7.5", formatScore(7.45))
        assertEquals("8", formatScore(8.0))
        assertEquals("10", formatScore(9.96))
    }

    @Test fun matchesWebWholeNumberReportDisplayWithoutRescaling() {
        assertEquals("8", formatScore(8.0, decimalPlaces = 0))
        assertEquals("41", formatScore(41.49, decimalPlaces = 0))
        assertEquals("42", formatScore(41.5, decimalPlaces = 0))
        assertEquals("100", formatScore(100.0, decimalPlaces = 0))
    }
}
