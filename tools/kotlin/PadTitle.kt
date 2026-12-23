package com.mandarin.bcu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.mandarin.bcu.androidutil.StaticStore
import common.battle.BasisSet
import common.pack.UserProfile
import kotlin.concurrent.thread
import kotlin.math.sin

/** 시작 화면: 노을 하늘, 큰 제목, 아래에 모인 캐릭터들. 캐릭터는 편성한 고양이와 직접 만든 캐릭터 */
class PadTitle @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    @Volatile private var crowd: List<Bitmap> = emptyList()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!StaticStore.init) return
        thread {
            try {
                val own = PadDex.mine().map { it.anim }.takeLast(6)
                val line = try { BasisSet.current().sele.lu.fs.flatMap { it.toList() }.filterNotNull().map { it.anim } } catch (e: Exception) { emptyList() }
                val base = if (own.size + line.size >= 5) emptyList() else (0..4).mapNotNull { UserProfile.getBCData().units.get(it)?.forms?.get(0)?.anim }
                crowd = (own + line + base).take(12).mapNotNull { PadArt.portrait(it) }
            } catch (e: Exception) { e.printStackTrace() }
            postInvalidate()
        }
    }

    private fun cloud(c: Canvas, x: Float, y: Float, r: Float) {
        val parts = listOf(-1.5f to 0.15f, -0.6f to -0.35f, 0.5f to -0.2f, 1.4f to 0.2f, 0f to 0.3f)
        p.style = Paint.Style.STROKE
        p.strokeWidth = r * 0.14f
        p.color = 0xFF4F8FA8.toInt()
        parts.forEach { (a, b) -> c.drawCircle(x + a * r, y + b * r, r, p) }
        p.style = Paint.Style.FILL
        p.color = 0xFFBFE6EE.toInt()
        parts.forEach { (a, b) -> c.drawCircle(x + a * r, y + b * r, r, p) }
    }

    /** 성과 산의 금빛 그림자 */
    private fun town(c: Canvas, w: Float, h: Float) {
        val u = h / 100f
        fun shape(fill: Int, d: Path) {
            p.style = Paint.Style.FILL; p.color = fill; c.drawPath(d, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 0.7f * u; p.color = 0xFF8A4A08.toInt(); p.strokeJoin = Paint.Join.ROUND; c.drawPath(d, p)
        }
        shape(0xFFE79A1C.toInt(), Path().apply { moveTo(-5 * u, 90 * u); lineTo(w * 0.16f, 40 * u); lineTo(w * 0.24f, 52 * u); lineTo(w * 0.33f, 36 * u); lineTo(w * 0.52f, 90 * u); close() })
        shape(0xFFE79A1C.toInt(), Path().apply { moveTo(w * 0.5f, 90 * u); lineTo(w * 0.7f, 42 * u); lineTo(w * 0.78f, 54 * u); lineTo(w * 0.87f, 38 * u); lineTo(w + 5 * u, 90 * u); close() })
        for (s in listOf(-1, 1)) {
            val x = if (s < 0) w * 0.09f else w * 0.91f
            // 귀가 달린 탑
            for ((k, y) in listOf(13f to 60f, 10f to 42f, 7f to 26f)) {
                shape(0xFFF6B42C.toInt(), Path().apply { addRect(x - k * 0.7f * u, y * u, x + k * 0.7f * u, (y + 18) * u, Path.Direction.CW) })
                shape(0xFFC8571B.toInt(), Path().apply { moveTo(x - k * 1.25f * u, (y + 2) * u); lineTo(x - k * 0.9f * u, (y - 5) * u); lineTo(x - k * 0.5f * u, (y - 2) * u); lineTo(x + k * 0.5f * u, (y - 2) * u); lineTo(x + k * 0.9f * u, (y - 5) * u); lineTo(x + k * 1.25f * u, (y + 2) * u); close() })
            }
        }
    }

    private fun word(c: Canvas, s: String, x: Float, y: Float, size: Float, top: Int, bottom: Int, line: Int, tilt: Float) {
        p.typeface = Typeface.DEFAULT_BOLD
        p.textAlign = Paint.Align.CENTER
        p.textSize = size
        p.textScaleX = 1.08f
        p.strokeJoin = Paint.Join.ROUND
        c.save()
        c.rotate(tilt, x, y)
        for ((k, col, d) in listOf(Triple(0.42f, 0xFF1B1B1B.toInt(), 0.09f), Triple(0.32f, -1, 0f), Triple(0.2f, line, 0.05f), Triple(0.09f, line, 0f))) {
            p.style = Paint.Style.FILL_AND_STROKE
            p.strokeWidth = size * k
            p.color = col
            c.drawText(s, x, y + size * d, p)
        }
        p.style = Paint.Style.FILL_AND_STROKE
        p.strokeWidth = size * 0.035f
        p.color = top
        c.drawText(s, x, y, p)
        // 글자 아래쪽 절반은 다른 단색
        c.clipRect(x - size * 6, y - size * 0.34f, x + size * 6, y + size)
        p.color = bottom
        c.drawText(s, x, y, p)
        c.restore()
        p.textScaleX = 1f
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val u = minOf(h, w * 0.75f) / 112f
        val t = SystemClock.uptimeMillis() / 1000f
        p.shader = LinearGradient(0f, 0f, 0f, h * 0.7f, 0xFFF26A12.toInt(), 0xFFFFD257.toInt(), Shader.TileMode.CLAMP)
        p.style = Paint.Style.FILL
        c.drawRect(0f, 0f, w, h, p)
        p.shader = null
        town(c, w, h)
        cloud(c, w * 0.05f, h * 0.72f, 9 * h / 100)
        cloud(c, w * 0.95f, h * 0.72f, 9 * h / 100)

        val cy = h * 0.235f
        word(c, "냥시뮬", w / 2 - 9 * u, cy, 23 * u, 0xFFFFF3B0.toInt(), 0xFFFFD43B.toInt(), 0xFFC22F2F.toInt(), -4f)
        word(c, "패드", w / 2 + 20 * u, cy + 23 * u, 23 * u, 0xFFD9FBFF.toInt(), 0xFF66DDF2.toInt(), 0xFF1D4E9E.toInt(), 3f)
        pad(c, w / 2 - 21 * u, cy + 15 * u, u)

        val all = crowd
        if (all.isNotEmpty()) for (row in 0..2) {
            val size = h * (0.13f + row * 0.035f)
            val y = h * (0.86f + row * 0.09f)
            val gap = size * 1.02f
            val n = (w / gap).toInt() + 2
            for (i in 0 until n) {
                val b = all[(i * 5 + row * 3) % all.size]
                val s = minOf(size * 1.25f / b.width, size * 1.15f / b.height)
                val x = i * gap - (if (row % 2 == 0) 0f else gap / 2)
                val hop = maxOf(0f, sin(t * 3.2f + i * 1.7f + row * 2.1f)) * size * 0.07f
                c.drawBitmap(b, null, RectF(x - b.width * s / 2, y - b.height * s - hop, x + b.width * s / 2, y - hop), p)
            }
        }
        if (isShown) postInvalidateDelayed(33)
    }

    /** 제목 옆 게임패드 */
    private fun pad(c: Canvas, x: Float, y: Float, u: Float) {
        c.save()
        c.rotate(-8f, x, y)
        val r = RectF(x - 13 * u, y - 7 * u, x + 13 * u, y + 7 * u)
        p.style = Paint.Style.FILL_AND_STROKE
        for ((k, col) in listOf(5f to 0xFF1B1B1B.toInt(), 3f to -1, 0.2f to 0xFF1B1B1B.toInt())) { p.strokeWidth = k * u; p.color = col; c.drawRoundRect(r, 7 * u, 7 * u, p) }
        p.style = Paint.Style.FILL
        p.color = -1
        c.drawRect(x - 9.5f * u, y - 1.2f * u, x - 2.5f * u, y + 1.2f * u, p)
        c.drawRect(x - 7.2f * u, y - 3.5f * u, x - 4.8f * u, y + 3.5f * u, p)
        p.color = 0xFFFFD43B.toInt()
        c.drawCircle(x + 4.5f * u, y + 1.8f * u, 2 * u, p)
        p.color = 0xFFFF8FB8.toInt()
        c.drawCircle(x + 8.8f * u, y - 1.8f * u, 2 * u, p)
        c.restore()
    }
}
