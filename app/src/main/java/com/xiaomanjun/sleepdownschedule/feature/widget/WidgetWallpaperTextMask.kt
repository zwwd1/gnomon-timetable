package com.xiaomanjun.sleepdownschedule.feature.widget

import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 所有坐标都是背景位图像素，右边和下边不包含在文字区内。 */
internal data class WidgetTextRegion(val left: Int, val top: Int, val right: Int, val bottom: Int)

private const val MinimumTextContrast = 4.5
private val linearChannels = DoubleArray(256) { raw ->
    val value = raw / 255.0
    if (value <= 0.04045) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
}

internal fun widgetRelativeLuminance(color: Int): Double =
    0.2126 * linearChannels[color ushr 16 and 255] +
        0.7152 * linearChannels[color ushr 8 and 255] +
        0.0722 * linearChannels[color and 255]

internal fun widgetTextContrast(foreground: Int, background: Int): Double {
    val text = widgetRelativeLuminance(compositeWidgetPixel(foreground, background, foreground ushr 24))
    val surface = widgetRelativeLuminance(background)
    return (maxOf(text, surface) + 0.05) / (minOf(text, surface) + 0.05)
}

private fun compositeWidgetPixel(color: Int, background: Int, alpha: Int): Int {
    val inverse = 255 - alpha
    fun blend(shift: Int): Int =
        (((color ushr shift and 255) * alpha + (background ushr shift and 255) * inverse + 127) / 255) shl shift
    return (background and 0xFF000000.toInt()) or blend(16) or blend(8) or blend(0)
}

/**
 * 原地绘制文字区遮罩。按局部像素中最难读的落点定强度，底色合适时直接保留。
 * 羽化在文字区之外衰减，文字覆盖范围内维持足够的对比度。
 */
internal fun maskWidgetTextPixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    region: WidgetTextRegion,
    feather: Int,
    darken: Boolean,
    textColors: IntArray
): Boolean {
    val tint = if (darken) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    var alpha = 0
    for (y in region.top until region.bottom) {
        for (x in region.left until region.right) {
            val pixel = pixels[y * width + x]
            while (alpha < 255) {
                val masked = compositeWidgetPixel(tint, pixel, alpha)
                if (textColors.all { widgetTextContrast(it, masked) >= MinimumTextContrast }) break
                alpha++
            }
        }
    }
    if (alpha == 0) return false

    for (y in 0 until height) {
        val dy = maxOf(region.top - y, y - region.bottom + 1, 0)
        for (x in 0 until width) {
            val dx = maxOf(region.left - x, x - region.right + 1, 0)
            val distance = if (dx == 0) dy.toFloat() else if (dy == 0) dx.toFloat() else
                sqrt((dx * dx + dy * dy).toFloat())
            val strength = (1f - distance / feather).coerceAtLeast(0f)
            val localAlpha = (alpha * strength * strength * (3f - 2f * strength)).roundToInt()
            if (localAlpha != 0) {
                val index = y * width + x
                pixels[index] = compositeWidgetPixel(tint, pixels[index], localAlpha)
            }
        }
    }
    return true
}
