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

    /** 사진 가장자리에서 이어지는 비슷한 색을 지움. 이미 투명하거나 배경이 고르지 않으면 null */
    fun cutBack(src: Bitmap): Bitmap? {
        val w = src.width
        val h = src.height
        if (w < 8 || h < 8) return null
        val d = IntArray(w * h)
        src.getPixels(d, 0, w, 0, 0, w, h)
        val edge = ArrayList<Int>()
        for (x in 0 until w) { edge += x; edge += (h - 1) * w + x }
        for (y in 1 until h - 1) { edge += y * w; edge += y * w + w - 1 }
        if (edge.any { d[it] ushr 24 < 250 }) return null
        fun mid(s: Int) = edge.map { d[it] shr s and 255 }.sorted()[edge.size / 2]
        val r = mid(16)
        val g = mid(8)
        val b = mid(0)
        fun near(c: Int) = maxOf(Math.abs((c shr 16 and 255) - r), Math.abs((c shr 8 and 255) - g), Math.abs((c and 255) - b)) < 34
        val start = edge.filter { near(d[it]) }
        if (start.size < edge.size * 0.6) return null
        val gone = BooleanArray(w * h)
        val q = IntArray(w * h)
        var n = 0
        for (i in start) if (!gone[i]) { gone[i] = true; q[n++] = i }
        var k = 0
        while (k < n) {
            val i = q[k++]
            val x = i % w
            fun go(j: Int) { if (!gone[j] && near(d[j])) { gone[j] = true; q[n++] = j } }
            if (x > 0) go(i - 1)
            if (x < w - 1) go(i + 1)
            if (i >= w) go(i - w)
            if (i < w * (h - 1)) go(i + w)
        }
        if (n > w * h * 0.985) return null
        var x0 = w; var y0 = h; var x1 = 0; var y1 = 0
        for (i in d.indices) if (gone[i]) d[i] = 0 else {
            x0 = minOf(x0, i % w); x1 = maxOf(x1, i % w); y0 = minOf(y0, i / w); y1 = maxOf(y1, i / w)
        }
        return Bitmap.createBitmap(d, y0 * w + x0, w, x1 - x0 + 1, y1 - y0 + 1, Bitmap.Config.ARGB_8888)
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
        try {
            // 영혼은 움직임이 하나뿐이고, 처음에는 안 보일 수 있어서 조금 지난 모습을 씀
            val e = if (a.anims.size == 1) a.getEAnim(AnimU.UType.SOUL).also { it.setTime(it.len() / 3f) } else a.getEAnim(AnimU.UType.WALK)
            e.draw(cv, P(300f, 500f), siz)
        } finally { cfg.ref = ref }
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
        // 한쪽으로 치우친 큰 캐릭터도 판 밖으로 잘리지 않게 함
        val s = minOf(440f / maxOf(f.height(), f.width()), 280f / maxOf(-f.left, f.right, 1f), 480f / maxOf(-f.top, 1f)).coerceAtMost(2f)
        val b = shot(a, s) ?: return null
        val r = opaque(b) ?: return null
        return Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height())
    }
}
