package com.mandarin.bcu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import com.mandarin.bcu.androidutil.fakeandroid.CVGraphics
import common.system.P
import common.util.anim.AnimU

/** 캐릭터 그림 도구 */
object PadArt {
    val COLORS = listOf("빨강" to 0xFFFF6B5E, "주황" to 0xFFFFA64D, "노랑" to 0xFFFFE066, "초록" to 0xFF7EDB72, "하늘" to 0xFF7FD6FF, "파랑" to 0xFF6C95FF,
        "보라" to 0xFFB58CFF, "분홍" to 0xFFFFA3CB, "갈색" to 0xFFC08A5B, "회색" to 0xFFA8B0BF, "금색" to 0xFFFFCB3D, "그림자" to 0xFF50556B).map { it.first to it.second.toInt() }

    /** 흰 곳은 고른 색이 되고 검은 선은 그대로 남음 */
    fun tint(c: Canvas, src: Bitmap, r: Rect, color: Int) {
        val p = Paint()
        p.xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.SRC)
        if (color != 0) p.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY)
        c.drawBitmap(src, r, r, p)
    }

    /** 캐릭터가 서 있는 모습의 크기. siz 1 기준, 발 위치가 (0, 0) */
    fun bounds(a: AnimU<*>): RectF? {
        val b = shot(a, 0.25f) ?: return null
        val r = opaque(b) ?: return null
        return RectF((r.left - 300) * 4f, (r.top - 500) * 4f, (r.right - 300) * 4f, (r.bottom - 500) * 4f)
    }

    private fun shot(a: AnimU<*>, siz: Float): Bitmap? = try {
        a.check()
        val b = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        val cv = CVGraphics(Canvas(b), Paint().apply { isFilterBitmap = true }, Paint(), false)
        val cfg = common.CommonStatic.getConfig()
        val ref = cfg.ref
        cfg.ref = false
        try { a.getEAnim(AnimU.UType.WALK).draw(cv, P(300f, 500f), siz) } finally { cfg.ref = ref }
        b
    } catch (e: Exception) { e.printStackTrace(); null }

    private fun opaque(b: Bitmap): Rect? {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        val r = Rect(b.width, b.height, 0, 0)
        for (i in px.indices) if (px[i] ushr 24 > 40) {
            val x = i % b.width
            val y = i / b.width
            if (x < r.left) r.left = x
            if (x >= r.right) r.right = x + 1
            if (y < r.top) r.top = y
            if (y >= r.bottom) r.bottom = y + 1
        }
        return if (r.left >= r.right) null else r
    }

    /** 지금 모습을 잘라낸 그림. 목록과 출격 칸 그림에 씀 */
    fun portrait(a: AnimU<*>): Bitmap? {
        val f = bounds(a) ?: return null
        val s = (440f / maxOf(f.height(), f.width())).coerceAtMost(2f)
        val b = shot(a, s) ?: return null
        val r = opaque(b) ?: return null
        return Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height())
    }
}
