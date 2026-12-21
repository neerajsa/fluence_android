package com.fluence.android.ui

import java.math.BigDecimal
import java.math.RoundingMode

internal fun formatScore(score: Double, decimalPlaces: Int = 1): String =
    BigDecimal.valueOf(score)
        .setScale(decimalPlaces, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
