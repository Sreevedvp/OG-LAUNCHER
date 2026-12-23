package app.oglauncher.core.domain.motion

import kotlin.math.exp

/** The exponential curve used by most Windows Phone transitions. */
class ExponentialEase(private val exponent: Double = 6.0) {
    init {
        require(exponent > 0) { "exponent must be positive" }
    }

    fun easeIn(fraction: Float): Float {
        val t = fraction.coerceIn(0f, 1f)
        return ((exp(exponent * t) - 1) / (exp(exponent) - 1)).toFloat()
    }

    fun easeOut(fraction: Float): Float = 1f - easeIn(1f - fraction.coerceIn(0f, 1f))
}
