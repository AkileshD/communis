package io.github.akileshd.communis.core.designsystem.color

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Colour maths on plain ARGB ints (no Android or Compose types), so it runs in JVM tests:
 * WCAG contrast, OKLab/OKLCh conversion, and the entry view's field colour (DECISIONS.md #83).
 */
object ColorMath {
    /** WCAG 2.x relative luminance of an ARGB colour (alpha ignored). */
    fun luminance(argb: Int): Double {
        val r = linear((argb shr 16) and 0xFF)
        val g = linear((argb shr 8) and 0xFF)
        val b = linear(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** WCAG contrast ratio between two opaque colours, 1.0–21.0. */
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + WCAG_FLARE) / (lo + WCAG_FLARE)
    }

    /** [top] composited over opaque [bottom] at [alpha] (0–1). */
    fun over(top: Int, alpha: Float, bottom: Int): Int {
        fun ch(shift: Int): Int {
            val t = (top shr shift) and 0xFF
            val b = (bottom shr shift) and 0xFF
            return (t * alpha + b * (1 - alpha)).roundToInt().coerceIn(0, 0xFF)
        }
        return OPAQUE or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /**
     * The lightest scrim (in steps of 1%) that keeps light [ink] at [minContrast] over **any** picture
     * (DECISIONS.md #144). White is the worst case for light ink: every other pixel under the same
     * scrim comes out darker.
     */
    fun scrimAlpha(ink: Int, scrim: Int, minContrast: Double = SCRIM_MIN_CONTRAST): Float {
        for (percent in 0..100) {
            val alpha = percent / 100f
            if (contrast(ink, over(scrim, alpha, WHITE)) >= minContrast) return alpha
        }
        return 1f
    }

    /** OKLCh: lightness 0–1, chroma ≥ 0, hue in radians. */
    data class Lch(val l: Double, val c: Double, val h: Double)

    fun toOklch(argb: Int): Lch {
        val r = linear((argb shr 16) and 0xFF)
        val g = linear((argb shr 8) and 0xFF)
        val b = linear(argb and 0xFF)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        val okL = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
        val okA = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val okB = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        return Lch(okL, sqrt(okA * okA + okB * okB), atan2(okB, okA))
    }

    /** OKLCh to opaque ARGB. Chroma is reduced (hue and lightness kept) until the colour fits sRGB. */
    fun fromOklch(lch: Lch): Int {
        var c = lch.c
        repeat(MAX_GAMUT_STEPS) {
            val rgb = oklchToLinear(lch.l, c, lch.h)
            if (rgb.all { it in -GAMUT_EPS..1 + GAMUT_EPS }) return pack(rgb)
            c *= GAMUT_SHRINK
        }
        return pack(oklchToLinear(lch.l, 0.0, lch.h))
    }

    /**
     * The entry view's flat field (DECISIONS.md #83): [accent] darkened in OKLab lightness, hue kept,
     * until [ink] on it reaches [minContrast]. A colour that already passes is returned unchanged.
     */
    fun fieldColor(accent: Int, ink: Int, minContrast: Double = FIELD_MIN_CONTRAST): Int {
        val start = accent or OPAQUE
        if (contrast(ink, start) >= minContrast) return start
        val lch = toOklch(start)
        var l = lch.l
        while (l > 0) {
            l -= LIGHTNESS_STEP
            val candidate = fromOklch(lch.copy(l = l.coerceAtLeast(0.0)))
            if (contrast(ink, candidate) >= minContrast) return candidate
        }
        return OPAQUE
    }

    /**
     * A lighter tint of [field] for small labels on it (the "YOUR HIGHLIGHT" caption): [ink] mixed
     * into the field, as little as possible but at least [minMix], reaching [minContrast].
     */
    fun labelTint(field: Int, ink: Int, minMix: Float = LABEL_MIN_MIX, minContrast: Double = LABEL_MIN_CONTRAST): Int {
        var mix = minMix
        while (mix < 1f) {
            val tint = over(ink, mix, field)
            if (contrast(tint, field) >= minContrast) return tint
            mix += MIX_STEP
        }
        return ink or OPAQUE
    }

    private fun oklchToLinear(l: Double, c: Double, h: Double): DoubleArray {
        val a = c * cos(h)
        val b = c * sin(h)
        val l1 = (l + 0.3963377774 * a + 0.2158037573 * b).pow(3)
        val m1 = (l - 0.1055613458 * a - 0.0638541728 * b).pow(3)
        val s1 = (l - 0.0894841775 * a - 1.2914855480 * b).pow(3)
        return doubleArrayOf(
            4.0767416621 * l1 - 3.3077115913 * m1 + 0.2309699292 * s1,
            -1.2684380046 * l1 + 2.6097574011 * m1 - 0.3413193965 * s1,
            -0.0041960863 * l1 - 0.7034186147 * m1 + 1.7076147010 * s1,
        )
    }

    private fun pack(linearRgb: DoubleArray): Int {
        val (r, g, b) = linearRgb.map { encode(it.coerceIn(0.0, 1.0)) }
        return OPAQUE or (r shl 16) or (g shl 8) or b
    }

    private fun linear(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun encode(linear: Double): Int {
        val c = if (linear <= 0.0031308) linear * 12.92 else 1.055 * linear.pow(1 / 2.4) - 0.055
        return (c * 255).roundToInt().coerceIn(0, 0xFF)
    }

    /** Hue difference in radians, wrapped to 0–π (for tests). */
    fun hueDistance(a: Double, b: Double): Double {
        val d = abs(a - b) % (2 * Math.PI)
        return if (d > Math.PI) 2 * Math.PI - d else d
    }

    const val FIELD_MIN_CONTRAST = 7.0
    const val LABEL_MIN_CONTRAST = 4.6
    private const val LABEL_MIN_MIX = 0.55f
    private const val MIX_STEP = 0.01f
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val SCRIM_MIN_CONTRAST = 4.5
    private const val WCAG_FLARE = 0.05
    private const val OPAQUE = 0xFF shl 24
    private const val LIGHTNESS_STEP = 0.005
    private const val GAMUT_SHRINK = 0.95
    private const val GAMUT_EPS = 1e-6
    private const val MAX_GAMUT_STEPS = 120
}
