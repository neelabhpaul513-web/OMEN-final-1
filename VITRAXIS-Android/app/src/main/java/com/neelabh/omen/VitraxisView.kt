package com.neelabh.omen

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The face of Vitraxis. compact = small floating face for the overlay; transparentBg = wind video plays behind it. */
class VitraxisView(c: Context) : View(c) {
    @Volatile var state = "idle"
    @Volatile var compact = false
    @Volatile var transparentBg = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val eye = Path()
    private var t = 0f
    private var last = 0L
    private var bg: Shader? = null
    private val rnd = java.util.Random(7)
    private val dots = List(14) { floatArrayOf(rnd.nextFloat(), rnd.nextFloat(), 0.3f + rnd.nextFloat() * 0.9f, 3f + rnd.nextFloat() * 6f) }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        bg = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0xFF0A0A0F.toInt(), 0xFF171024.toInt(), 0xFF0A0A0F.toInt()), null, Shader.TileMode.CLAMP)
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val now = System.nanoTime()
        val dt = if (last == 0L) 0.016f else min(0.05f, (now - last) / 1e9f)
        last = now
        val speed = when (state) { "idle" -> 0.5f; "listening" -> 1.1f; "thinking" -> 2.0f; else -> 1.5f }
        t += dt * speed

        if (!compact && !transparentBg) {
            // The chat background is selected by the user; the default is clean obsidian black.
            cv.drawColor(0xFF0A0A0F.toInt())
        }

        val cx = w / 2
        val cy = if (compact) h / 2 else h * 0.30f
        val pulse = 1f + 0.06f * sin(t * 3f) * (if (state == "idle") 0.4f else 1.4f)
        val r = (if (compact) min(w, h) * 0.30f else w * 0.20f) * pulse
        val acc = when (state) { "listening" -> 0xFFD4AF37.toInt(); "thinking" -> 0xFFC79CFF.toInt(); "speaking" -> 0xFFFFFFFF.toInt(); else -> 0xFF8A2BE2.toInt() }
        p.style = Paint.Style.FILL
        for (k in 8 downTo 1) {
            p.color = Color.argb(8, Color.red(acc), Color.green(acc), Color.blue(acc))
            cv.drawCircle(cx, cy, r * (1f + k * 0.17f), p)
        }
        p.color = 0xFF04040A.toInt(); cv.drawCircle(cx, cy, r, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = acc; p.alpha = 170; cv.drawCircle(cx, cy, r, p)
        p.style = Paint.Style.FILL; p.color = acc; p.alpha = 255
        for (s in intArrayOf(-1, 1)) {
            eye.reset(); val ex = cx + s * r * 0.38f
            eye.moveTo(ex - s * r * 0.28f, cy - r * 0.02f)
            eye.lineTo(ex + s * r * 0.28f, cy - r * 0.14f)
            eye.lineTo(ex + s * r * 0.24f, cy + r * 0.06f)
            eye.close(); cv.drawPath(eye, p)
        }
        if (state == "idle") postInvalidateDelayed(33) else postInvalidateOnAnimation()
    }
}
