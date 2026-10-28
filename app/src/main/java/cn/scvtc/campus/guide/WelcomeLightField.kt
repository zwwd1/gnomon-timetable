package cn.scvtc.campus.guide

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import kotlin.math.ceil

/**
 * A small, isolated render surface: only the welcome background runs at 20% resolution.
 * Text and controls remain native at full resolution. The ticker stops with this window.
 * Original field/ring shader; HyperCeiler's provisioning architecture was studied as a reference.
 */
internal class WelcomeLightField(context: Context) : ViewGroup(context) {
    private val light = Field(context)
    init {
        clipChildren = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(light)
    }
    fun configure(warm: Boolean, dark: Boolean, motion: Boolean) = light.configure(warm, dark, motion)
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        light.measure(MeasureSpec.makeMeasureSpec(ceil(w * .2).toInt().coerceAtLeast(1), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(ceil(h * .2).toInt().coerceAtLeast(1), MeasureSpec.EXACTLY))
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = light.measuredWidth
        val h = light.measuredHeight
        val x = (width - w) / 2
        val y = (height - h) / 2
        light.layout(x, y, x + w, y + h)
        light.pivotX = w / 2f
        light.pivotY = h / 2f
        light.scaleX = width.toFloat() / w
        light.scaleY = height.toFloat() / h
    }

    private class Field(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        // Keep a static fallback if this device's shader compiler rejects the field.
        private val shader = runCatching { RuntimeShader(FIELD_SHADER) }.getOrNull()
        private var warm = false
        private var dark = true
        private var motion = false
        private var startedAt = SystemClock.uptimeMillis()
        private var age = 3f
        private val tick = object : Runnable {
            override fun run() {
                if (!isAttachedToWindow || windowVisibility != VISIBLE || !motion) return
                age = (SystemClock.uptimeMillis() - startedAt) / 1000f
                invalidate()
                postDelayed(this, 33L)
            }
        }
        fun configure(newWarm: Boolean, newDark: Boolean, newMotion: Boolean) {
            val changed = warm != newWarm || dark != newDark
            warm = newWarm
            dark = newDark
            val animate = newMotion && ValueAnimator.areAnimatorsEnabled() && shader != null
            if (motion != animate) {
                motion = animate
                startedAt = SystemClock.uptimeMillis()
                age = if (motion) 0f else 3f
                updateTicker()
            }
            if (changed) staticPaint()
            invalidate()
        }
        private fun staticPaint() {
            val top = if (dark) 0xff111525.toInt() else 0xfff8f8fc.toInt()
            val bottom = if (warm) {
                if (dark) 0xff443329.toInt() else 0xfff1e4d7.toInt()
            } else if (dark) 0xff292a56.toInt() else 0xffdbe3fc.toInt()
            paint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        }
        private fun updateTicker() {
            removeCallbacks(tick)
            if (isAttachedToWindow && windowVisibility == VISIBLE && motion) post(tick)
        }
        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            // Rasterize at the child's measured size before its parent scales the texture.
            // A transformed display list alone would still shade the full-screen pixel area.
            setLayerType(LAYER_TYPE_HARDWARE, null)
            updateTicker()
        }
        override fun onDetachedFromWindow() {
            removeCallbacks(tick)
            setLayerType(LAYER_TYPE_NONE, null)
            super.onDetachedFromWindow()
        }
        override fun onWindowVisibilityChanged(visibility: Int) {
            super.onWindowVisibilityChanged(visibility)
            updateTicker()
        }
        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { staticPaint() }
        override fun onDraw(canvas: Canvas) {
            if (canvas.isHardwareAccelerated && shader != null) shader.let {
                it.setFloatUniform("extent", width.toFloat(), height.toFloat())
                it.setFloatUniform("age", age)
                it.setFloatUniform("warm", if (warm) 1f else 0f)
                it.setFloatUniform("night", if (dark) 1f else 0f)
                paint.shader = it
            } else staticPaint()
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
    }
}

private const val FIELD_SHADER = """
uniform float2 extent;
uniform float age;
uniform float warm;
uniform float night;
half4 main(float2 xy) {
    float2 uv = xy / max(extent, float2(1.0));
    float2 aspect = float2(extent.x / max(extent.y, 1.0), 1.0);
    float t = age * 0.16;
    float2 drift = float2(sin(t), cos(t * 0.83));
    float2 p = uv + 0.06 * float2(sin(uv.y * 5.0 + t), cos(uv.x * 4.0 - t));
    float a = exp(-7.0 * dot(p - float2(0.25, 0.32) - drift * 0.11, p - float2(0.25, 0.32) - drift * 0.11));
    float b = exp(-9.0 * dot(p - float2(0.81, 0.63) + drift * 0.12, p - float2(0.81, 0.63) + drift * 0.12));
    float c = exp(-6.0 * dot(p - float2(0.35, 0.88) + drift * 0.08, p - float2(0.35, 0.88) + drift * 0.08));
    float3 one = mix(float3(0.20, 0.42, 0.94), float3(0.94, 0.57, 0.25), warm);
    float3 two = mix(float3(0.59, 0.32, 0.89), float3(0.86, 0.35, 0.29), warm);
    float3 three = mix(float3(0.18, 0.67, 0.74), float3(0.27, 0.51, 0.68), warm);
    float3 field = one * a + two * b + three * c;
    float d = length((uv - float2(0.5, 0.39)) * aspect);
    float radius = 0.04 + min(age / 1.6, 1.0) * 0.92;
    float ring = exp(-pow((d - radius) / 0.065, 2.0)) * (1.0 - smoothstep(0.9, 1.6, age));
    float3 darkBase = float3(0.038, 0.048, 0.075) + field * 0.48;
    float3 lightBase = float3(0.974, 0.977, 0.992) - (float3(1.0) - field * 0.5) * min((a+b+c) * 0.055, 0.14);
    float3 color = mix(lightBase, darkBase, night);
    color += ring * mix(float3(0.48, 0.65, 1.0), float3(1.0, 0.76, 0.45), warm) * mix(0.13, 0.38, night);
    return half4(half3(clamp(color, 0.0, 1.0)), 1.0);
}
"""
