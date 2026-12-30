package com.matedroid.ui.screens.charges

import kotlin.math.roundToInt

/**
 * The whole battery level under a 0..1 position on the SoC bar, limited to the levels the
 * ongoing charge can still reach. Requires [targetLevel] >= [currentLevel].
 */
internal fun barFractionToUnplugLevel(fraction: Float, currentLevel: Int, targetLevel: Int): Int =
    (fraction * 100).roundToInt().coerceIn(currentLevel, targetLevel)

/**
 * Hours until the charge reaches [level], spreading the car's own estimate for reaching
 * [targetLevel] evenly over the levels left. At [targetLevel] it is exactly [hoursToTarget],
 * so the preview always agrees with the estimated end.
 */
internal fun hoursUntilLevel(
    level: Int,
    currentLevel: Int,
    targetLevel: Int,
    hoursToTarget: Double
): Double {
    if (targetLevel <= currentLevel) return 0.0
    val share = (level - currentLevel).toDouble() / (targetLevel - currentLevel)
    return hoursToTarget * share.coerceIn(0.0, 1.0)
}
