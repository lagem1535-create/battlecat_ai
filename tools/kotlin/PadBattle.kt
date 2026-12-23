package com.mandarin.bcu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.mandarin.bcu.androidutil.fakeandroid.CVGraphics
import common.battle.BasisLU
import common.system.fake.FakeGraphics
import common.util.unit.Form

/** 시험 전투. 만든 아군을 편성 첫 칸에 잠깐 넣고, 저장된 편성은 바꾸지 않음 */
object PadTrial {
    private var form: Form? = null

    fun next(f: Form?) { form = f }

    @JvmStatic
    fun apply(b: BasisLU) {
        val f = form ?: return
        form = null
        val fs = b.lu.fs
        for (r in fs) for (i in r.indices) if (r[i]?.unit === f.unit) r[i] = null
        if (fs[0][0] != null) {
            // 원래 첫 칸은 빈 곳이 있으면 옮김
            val old = fs[0][0]
            loop@ for (r in fs) for (i in r.indices) if (r[i] == null) { r[i] = old; break@loop }
        }
        fs[0][0] = f
        b.lu.renew()
    }
}

/** 전투 장면을 작게 그린 뒤 큰 점으로 키워 픽셀 게임처럼 보여 줌. 버튼과 글자는 원래 크기로 그림 */
class PixelBattle(private val size: Int) {
    private var bit: Bitmap? = null
    private var px = IntArray(0)
    private var k = 1
    private val paint = Paint()
    private val low = CVGraphics(Canvas(), Paint(), paint, Paint(), true)

    init {
        // 배경 조각이 만나는 곳에 줄이 생기지 않게 함
        paint.isAntiAlias = false
    }

    fun begin(w: Int, h: Int, full: FakeGraphics): FakeGraphics {
        k = maxOf(2, Math.round(minOf(w, h) * size / 800f))
        val lw = (w + k - 1) / k
        val lh = (h + k - 1) / k
        val b = bit?.takeIf { it.width == lw && it.height == lh } ?: Bitmap.createBitmap(lw, lh, Bitmap.Config.ARGB_8888).also { bit = it; px = IntArray(lw * lh) }
        b.eraseColor(0xFF000000.toInt())
        low.neg = (full as CVGraphics).neg
        low.setCanvas(Canvas(b), 1f / k)
        return low
    }

    fun end(full: FakeGraphics) {
        val b = bit ?: return
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        crisp(px)
        b.setPixels(px, 0, b.width, 0, 0, b.width, b.height)
        full as CVGraphics
        full.neg = low.neg
        full.setComposite(FakeGraphics.DEF, 0, 0)
        full.drawPixels(b, k)
    }

    private companion object {
        /** 색을 묶고, 어두운 선을 또렷하게 함 */
        fun crisp(d: IntArray) {
            for (i in d.indices) {
                val c = d[i]
                val r = c shr 16 and 255
                val g = c shr 8 and 255
                val b = c and 255
                val hi = maxOf(r, g, b)
                val lo = minOf(r, g, b)
                d[i] = if (hi < 96 && hi - lo < 28) 0xFF1B1418.toInt()
                else if (lo > 214) -1
                else 0xFF000000.toInt() or (step(r) shl 16) or (step(g) shl 8) or step(b)
            }
        }

        private fun step(v: Int) = minOf(255, (v + 10) / 20 * 20)
    }
}
