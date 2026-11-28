package com.xiaomanjun.sleepdownschedule.feature.widget

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetWallpaperTextMaskTest {
    private val width = 40
    private val height = 60
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()
    private val lightText = intArrayOf(white, 0xC8FFFFFF.toInt())
    private val darkText = intArrayOf(0xFF111111.toInt(), 0xAA000000.toInt())

    @Test
    fun brightHeadingOnMostlyDarkWallpaperGetsFeatheredWithoutDimmingBody() {
        val heading = WidgetTextRegion(4, 3, 36, 13)
        val wallpaper = IntArray(width * height) { if (it / width < 22) white else black }

        assertTrue(widgetTextContrast(lightText.last(), white) < 4.5)
        assertTrue(maskWidgetTextPixels(wallpaper, width, height, heading, 8, true, lightText))

        assertReadable(wallpaper, heading, lightText)
        val textPixel = wallpaper[12 * width + 20]
        val featherPixel = wallpaper[16 * width + 20]
        assertTrue(widgetRelativeLuminance(textPixel) < widgetRelativeLuminance(featherPixel))
        assertTrue(widgetRelativeLuminance(featherPixel) < widgetRelativeLuminance(white))
        assertEquals(white, wallpaper[21 * width + 20])
        assertEquals(black, wallpaper[30 * width + 20])
    }

    @Test
    fun darkAndBrightWallpaperDetailsUnderBodyTextAreBothReadableAfterLightening() {
        val body = WidgetTextRegion(8, 31, 32, 45)
        val wallpaper = IntArray(width * height) { white }
        for (y in body.top until body.bottom) {
            for (x in body.left until body.right) {
                if ((x + y) % 7 == 0) wallpaper[y * width + x] = 0xFF0A0F35.toInt()
            }
        }
        val original = wallpaper.copyOf()

        assertTrue(widgetTextContrast(darkText.last(), wallpaper[31 * width + 11]) < 4.5)
        assertTrue(maskWidgetTextPixels(wallpaper, width, height, body, 6, false, darkText))

        assertReadable(wallpaper, body, darkText)
        assertEquals(white, wallpaper[31 * width + 12])
        assertTrue(wallpaper[31 * width + 11] != original[31 * width + 11])
        assertEquals(original[9 * width + 20], wallpaper[9 * width + 20])
    }

    @Test
    fun readableHeadingAndEmptyStateKeepTheirOriginalWallpaperPixels() {
        val title = WidgetTextRegion(4, 3, 36, 14)
        val empty = WidgetTextRegion(4, 29, 36, 49)
        val wallpaper = IntArray(width * height) { 0xFF141D2F.toInt() }
        val original = wallpaper.copyOf()

        assertFalse(maskWidgetTextPixels(wallpaper, width, height, title, 8, true, lightText))
        assertFalse(maskWidgetTextPixels(wallpaper, width, height, empty, 8, true, lightText))
        assertArrayEquals(original, wallpaper)
    }

    private fun assertReadable(pixels: IntArray, region: WidgetTextRegion, textColors: IntArray) {
        for (y in region.top until region.bottom) {
            for (x in region.left until region.right) {
                for (text in textColors) {
                    assertTrue(
                        "像素 ($x, $y) 上的文字对比度低于 4.5",
                        widgetTextContrast(text, pixels[y * width + x]) >= 4.5
                    )
                }
            }
        }
    }
}
