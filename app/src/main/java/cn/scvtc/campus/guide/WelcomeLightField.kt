package cn.scvtc.campus.guide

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

/** Independent low-resolution colour field. Foreground marks and text stay at native resolution. */
internal class WelcomeLightField(context: Context) : ViewGroup(context) {
    private val field = Field(context)
    init { clipChildren = true; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS; addView(field) }
    fun configure(gnomon: Boolean, active: Boolean, reduced: Boolean, originY: Float) = field.configure(gnomon, active, reduced, originY)
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec); val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        field.measure(MeasureSpec.makeMeasureSpec(ceil(w * .2).toInt().coerceAtLeast(1), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(ceil(h * .2).toInt().coerceAtLeast(1), MeasureSpec.EXACTLY))
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = field.measuredWidth; val h = field.measuredHeight
        field.layout((width-w)/2, (height-h)/2, (width+w)/2, (height+h)/2)
        field.pivotX = w/2f; field.pivotY = h/2f
        field.scaleX = width.toFloat()/w; field.scaleY = height.toFloat()/h
    }
    private class Field(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val shader = runCatching { RuntimeShader(FIELD_SHADER) }.getOrNull()
        private var gnomon = true
        private var active = false
        private var reduced = false
        private var originY = .43f
        private var time = 0f
        private var lastTick = 0L
        private val ticker = object : Runnable {
            override fun run() {
                if (!active || reduced || !isAttachedToWindow || windowVisibility != VISIBLE) return
                val now = SystemClock.uptimeMillis()
                time += ((now-lastTick).coerceIn(0, 80))/1000f
                lastTick = now
                invalidate()
                postDelayed(this, if (time < 1.9f) 16L else 33L)
            }
        }
        fun configure(g: Boolean, running: Boolean, reduce: Boolean, y: Float) {
            gnomon = g; originY = y.coerceIn(.15f, .8f)
            val changed = active != running || reduced != reduce
            active = running; reduced = reduce
            if (reduced) time = 2f
            if (changed) updateTicker()
            invalidate()
        }
        private fun updateTicker() {
            removeCallbacks(ticker); lastTick = SystemClock.uptimeMillis()
            if (active && !reduced && shader != null && isAttachedToWindow && windowVisibility == VISIBLE) post(ticker)
        }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); setLayerType(LAYER_TYPE_HARDWARE, null); updateTicker() }
        override fun onDetachedFromWindow() { removeCallbacks(ticker); setLayerType(LAYER_TYPE_NONE, null); super.onDetachedFromWindow() }
        override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); updateTicker() }
        override fun onDraw(canvas: Canvas) {
            if (canvas.isHardwareAccelerated && shader != null) {
                shader.setFloatUniform("extent", width.toFloat(), height.toFloat())
                shader.setFloatUniform("time", if (reduced) 2f else time)
                shader.setFloatUniform("gnomon", if (gnomon) 1f else 0f)
                shader.setFloatUniform("originY", originY)
                paint.shader = shader
            } else paint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(),
                if (gnomon) 0xff396bb9.toInt() else 0xff1b665d.toInt(), 0xffaaa9df.toInt(), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
    }
}

/** Original value-noise field; the reference's shader or artwork is not embedded. */
private const val FIELD_SHADER = """
uniform float2 extent;
uniform float time;
uniform float gnomon;
uniform float originY;
float hash(float2 p) { return fract(sin(dot(p,float2(127.1,311.7)))*43758.5453); }
float noise(float2 p) {
    float2 i=floor(p); float2 f=fract(p); float2 u=f*f*(3.0-2.0*f);
    return mix(mix(hash(i),hash(i+float2(1,0)),u.x),mix(hash(i+float2(0,1)),hash(i+float2(1,1)),u.x),u.y);
}
half4 main(float2 xy) {
    float2 uv=xy/max(extent,float2(1));
    float2 aspect=float2(extent.x/max(extent.y,1.0),1.0);
    float2 p=uv*float2(1.7,2.1)+float2(time*.055,-time*.038);
    float n=noise(p)+.30*noise(p*2.05+float2(4.1,time*.065));
    float bright=noise(uv*2.3+float2(-time*.035,time*.045));
    float3 low=mix(float3(.04,.16,.24),float3(.04,.10,.30),gnomon);
    float3 mid=mix(float3(.14,.52,.48),float3(.18,.44,.88),gnomon);
    float3 high=mix(float3(.54,.68,.84),float3(.64,.68,.96),gnomon);
    float3 field=mix(low,mid,smoothstep(.12,.72,n));
    field=mix(field,high,smoothstep(.58,1.15,n));
    field=1.0-(1.0-field)*(1.0-bright*.28);
    float d=length((uv-float2(.5,originY))*aspect);
    float halo=exp(-d*2.75)*.26;
    field+=mix(float3(.18,.45,.48),float3(.26,.48,.96),gnomon)*halo;
    float vignette=smoothstep(1.35,.22,length((uv-float2(.5,.48))*aspect));
    field*=mix(.58,1.0,vignette);
    float a=clamp(time*1.35,0.0,1.0); a=a/(1.35-a*.35);
    float front=1.0-smoothstep(.05,.30,abs(d-a));
    float3 spectral=.55+.45*cos(float3(.1,.8,1.7)+(d-a)*9.5);
    field=1.0-(1.0-field)*(1.0-spectral*front*(1.0-smoothstep(.70,1.15,time))*.55);
    float radius=clamp(time*1.35-.15,0.0,1.0); radius=1.0-(1.0-radius)*(1.0-radius);
    float reveal=1.0-smoothstep(radius-.24,radius+.24,d);
    float3 baseGlow=mix(float3(.03,.06,.12),float3(.04,.07,.16),gnomon);
    return half4(half3(mix(baseGlow,field,reveal)),1);
}
"""
