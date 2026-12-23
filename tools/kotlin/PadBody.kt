package com.mandarin.bcu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import com.mandarin.bcu.androidutil.StaticStore
import com.mandarin.bcu.androidutil.fakeandroid.CVGraphics
import com.mandarin.bcu.androidutil.fakeandroid.FIBM
import common.system.P
import common.system.fake.FakeGraphics
import common.system.fake.FakeImage
import common.util.anim.AnimCE
import common.util.anim.AnimU
import common.util.anim.EAnimU
import common.util.anim.EPart
import java.util.TreeMap
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** 몸 편집 판. 부위를 눌러 고르고, 끌어서 옮기고, 두 손가락으로 크기와 기울기를 바꿈 */
class BodyView(s: PadScreen, val a: AnimCE) : View(s) {
    /** 화면에 놓인 부위 하나 */
    private class Spot(val i: Int, val m: Matrix, val r: RectF, val img: FIBM)

    /** 엔진이 부위를 그리는 자리를 그대로 받아 적음 */
    private class Rec(val cv: CVGraphics) : FakeGraphics by cv {
        var at: Pair<Matrix, RectF>? = null
        var img: FIBM? = null
        override fun drawImage(b: FakeImage, x: Float, y: Float, d: Float, e: Float) {
            at = Matrix(cv.transform.at as Matrix) to RectF(minOf(x, x + d), minOf(y, y + e), maxOf(x, x + d), maxOf(y, y + e))
            img = b as? FIBM
        }
    }

    var sel = -1
        set(v) { field = v; onSelect?.invoke(); invalidate() }
    var onSelect: (() -> Unit)? = null
    var onBefore: (() -> Unit)? = null
    var play = false
        set(v) { field = v; refresh() }

    private var anim: EAnimU = make()
    private val cv = CVGraphics(Canvas(), Paint(), Paint(), false)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var z = 0f
    private var cx = 0f
    private var cy = 0f
    private var last = 0L

    private var x0 = 0f
    private var y0 = 0f
    private var moved = false
    private var old = IntArray(0)
    private var inv: Matrix? = null
    private var d0 = 0f
    private var a0 = 0f
    private var z0 = 0f
    private val slop = 8 * resources.displayMetrics.density

    private fun make() = a.also { it.check() }.getEAnim(AnimU.UType.WALK)

    fun refresh() { anim = make(); invalidate() }

    fun fit() {
        val r = PadArt.bounds(a) ?: RectF(-150f, -300f, 150f, 0f)
        z = minOf(width * 0.62f / maxOf(r.width(), 1f), height * 0.62f / maxOf(r.height(), 1f))
        cx = width / 2f - r.centerX() * z
        cy = height / 2f - r.centerY() * z
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { if (w > 0) fit() }

    private fun <T> clean(f: () -> T): T {
        val cfg = common.CommonStatic.getConfig()
        val ref = cfg.ref
        cfg.ref = false
        try { return f() } finally { cfg.ref = ref }
    }

    /** 앞에 있는 것부터 */
    private fun spots(e: EAnimU): List<Spot> {
        // draw가 첫 프레임 자세를 만들어 줌
        clean { e.draw(CVGraphics(Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)), Paint(), Paint(), false), P(0f, 0f), 1f) }
        val out = ArrayList<Spot>()
        for (q: EPart in e.getOrder()) {
            val g = Rec(CVGraphics(Canvas(), Paint(), Paint(), false))
            g.translate(cx, cy)
            q.drawPart(g, P(z, z))
            val at = g.at ?: continue
            out.add(0, Spot(q.ind, at.first, at.second, g.img ?: continue))
        }
        return out
    }

    private fun hit(x: Float, y: Float): Int {
        var near = -1
        var best = 24 * resources.displayMetrics.density
        for (s in spots(anim)) {
            val b = Matrix()
            if (!s.m.invert(b)) continue
            val pt = floatArrayOf(x, y).also { b.mapPoints(it) }
            if (s.r.contains(pt[0], pt[1])) {
                val u = ((pt[0] - s.r.left) / s.r.width() * s.img.width).toInt().coerceIn(0, s.img.width - 1)
                val v = ((pt[1] - s.r.top) / s.r.height() * s.img.height).toInt().coerceIn(0, s.img.height - 1)
                if (s.img.getRGB(u + s.img.offsetLeft, v + s.img.offsetTop) ushr 24 > 40) return s.i
            }
            // 얇은 부위도 고르기 쉽게 가까운 것을 기억해 둠
            val c = floatArrayOf(s.r.centerX(), s.r.centerY()).also { s.m.mapPoints(it) }
            val d = hypot(c[0] - x, c[1] - y)
            if (d < best) { best = d; near = s.i }
        }
        return near
    }

    /** 고른 부위의 자리 1칸이 화면에서 얼마나 움직이는지 재서, 손가락 움직임을 자리 값으로 바꾸는 행렬 */
    private fun lever(i: Int): Matrix? {
        val q = a.mamodel.parts[i]
        fun org(): FloatArray? {
            val s = spots(make()).firstOrNull { it.i == i } ?: return null
            return floatArrayOf(0f, 0f).also { s.m.mapPoints(it) }
        }
        val o = org() ?: return null
        q[4] += 100
        val x = org()
        q[4] -= 100
        q[5] += 100
        val y = org()
        q[5] -= 100
        if (x == null || y == null) return null
        val m = Matrix()
        m.setValues(floatArrayOf((x[0] - o[0]) / 100, (y[0] - o[0]) / 100, 0f, (x[1] - o[1]) / 100, (y[1] - o[1]) / 100, 0f, 0f, 0f, 1f))
        val b = Matrix()
        return if (m.invert(b)) b else null
    }

    private fun mirrored(m: Matrix?): Boolean {
        val v = FloatArray(9)
        (m ?: return false).getValues(v)
        return v[0] * v[4] - v[1] * v[3] < 0
    }

    private fun begin2(e: MotionEvent) {
        d0 = hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0)).coerceAtLeast(1f)
        a0 = atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0))
        z0 = z
        if (sel > 0) old = a.mamodel.parts[sel].clone()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = e.x; y0 = e.y
                moved = false
                if (play) play = false
                val h = hit(x0, y0)
                if (h > 0 && sel != h) sel = h else if (h <= 0) sel = -1
                if (sel > 0) { old = a.mamodel.parts[sel].clone(); inv = lever(sel) }
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (e.pointerCount == 2) {
                // 고른 부위가 있으면 부위를, 없으면 화면을 키움
                if (sel > 0 && !moved) { onBefore?.invoke(); moved = true }
                begin2(e)
            }
            MotionEvent.ACTION_POINTER_UP -> { x0 = Float.NaN }
            MotionEvent.ACTION_MOVE -> if (e.pointerCount > 1) {
                val k = hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0)) / d0
                if (sel > 0) {
                    val q = a.mamodel.parts[sel]
                    var t = Math.toDegrees((atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0)) - a0).toDouble())
                    if (t > 180) t -= 360.0
                    if (t < -180) t += 360.0
                    q[8] = Math.round(old[8] * k)
                    q[9] = Math.round(old[9] * k)
                    q[10] = old[10] + Math.round(t * a.mamodel.ints[1] / 360 * (if (mirrored(inv)) -1 else 1)).toInt()
                    refresh()
                } else {
                    val n = (z0 * k).coerceIn(0.05f, 40f)
                    cx = width / 2f - (width / 2f - cx) * n / z
                    cy = height / 2f - (height / 2f - cy) * n / z
                    z = n
                }
            } else if (!x0.isNaN() && (moved || hypot(e.x - x0, e.y - y0) > slop)) {
                if (sel > 0) {
                    if (!moved) onBefore?.invoke()
                    val v = floatArrayOf(e.x - x0, e.y - y0)
                    inv?.mapVectors(v)
                    a.mamodel.parts[sel][4] = old[4] + Math.round(v[0])
                    a.mamodel.parts[sel][5] = old[5] + Math.round(v[1])
                    refresh()
                } else { cx += e.x - x0; cy += e.y - y0; x0 = e.x; y0 = e.y }
                moved = true
            }
            MotionEvent.ACTION_UP -> { if (moved) onSelect?.invoke() }
        }
        invalidate()
        return true
    }

    override fun onDraw(c: Canvas) {
        c.save()
        c.clipRect(0, 0, width, height)
        c.drawColor(0xFFDFF3FF.toInt())
        p.style = Paint.Style.FILL
        p.color = 0xFFBFE85B.toInt()
        c.drawRect(0f, cy, width.toFloat(), height.toFloat(), p)
        val now = SystemClock.uptimeMillis()
        if (play && now - last >= 33) { anim.update(true); last = now }
        try {
            cv.setCanvas(c)
            clean { anim.draw(cv, P(cx, cy), z) }
        } catch (e: Exception) { e.printStackTrace() }
        c.restore()
        if (sel > 0 && !play) spots(anim).firstOrNull { it.i == sel }?.let { s ->
            val q = floatArrayOf(s.r.left, s.r.top, s.r.right, s.r.top, s.r.right, s.r.bottom, s.r.left, s.r.bottom)
            s.m.mapPoints(q)
            val o = floatArrayOf(0f, 0f).also { s.m.mapPoints(it) }
            val d = resources.displayMetrics.density
            for ((w, col) in listOf(6f to -1, 3f to 0xFFF2742B.toInt())) {
                p.strokeWidth = w * d
                p.color = col
                for (k in 0 until 4) c.drawLine(q[k * 2], q[k * 2 + 1], q[(k * 2 + 2) % 8], q[(k * 2 + 3) % 8], p)
            }
            c.drawCircle(o[0], o[1], 6 * d, p)
        }
        if (play) postInvalidateDelayed(16)
    }
}

/** 몸 편집 창 */
class PadBody(private val s: PadScreen, private val a: AnimCE, private val ally: Boolean, private val image: ((Bitmap) -> Unit) -> Unit,
              private val color: ((Int) -> Unit) -> Unit, private val decos: ((PadArt.Deco) -> Unit) -> Unit, private val done: () -> Unit) {
    private class Shot(val parts: Array<IntArray>, val names: Array<String>, val cuts: Array<IntArray>, val cutNames: Array<String>, val anims: Array<common.util.anim.MaAnim>, val look: Pair<ByteArray, String>)

    private val look = PadLook(s, a)
    private val undo = ArrayDeque<Shot>()
    private val v = BodyView(s, a)

    private fun shot() = Shot(a.mamodel.parts.map { it.clone() }.toTypedArray(), a.mamodel.strs0.clone(), a.imgcut.cuts.map { it.clone() }.toTypedArray(), a.imgcut.strs.clone(), a.anims.map { it.clone() }.toTypedArray(), look.snapshot())

    private fun keep() {
        undo.addLast(shot())
        if (undo.size > 40) undo.removeFirst()
    }

    private fun back() {
        val u = undo.removeLastOrNull() ?: return StaticStore.showShortMessage(s, "되돌릴 것이 없어요")
        a.mamodel.parts = u.parts
        a.mamodel.n = u.parts.size
        a.mamodel.strs0 = u.names
        a.imgcut.cuts = u.cuts
        a.imgcut.n = u.cuts.size
        a.imgcut.strs = u.cutNames
        a.anims = u.anims
        look.restore(u.look)
        if (v.sel >= a.mamodel.n) v.sel = -1
        v.refresh()
    }

    private fun edit(f: () -> Unit) {
        keep()
        try { f() } catch (e: Exception) { e.printStackTrace(); StaticStore.showShortMessage(s, "바꾸지 못했어요: ${e.message}") }
        v.refresh()
        v.onSelect?.invoke()
    }

    /** 고른 부위가 있을 때만 */
    private fun part(f: (IntArray) -> Unit) {
        if (v.sel <= 0) StaticStore.showShortMessage(s, "먼저 부위를 눌러 골라 주세요") else edit { f(a.mamodel.parts[v.sel]) }
    }

    fun open() {
        look.snapshot()
        PadCustom.visibleParts(a).forEach { PadCustom.centerPivot(a, it) }
        val d = PadEditor(s, "몸 편집", v)
        d.top("되돌리기", false) { back() }
        d.top("완료", true) { d.dismiss() }
        d.setOnDismissListener { done() }
        v.onBefore = { keep() }

        val head = d.head("부위를 눌러 고르세요")
        v.onSelect = {
            head.text = if (v.sel <= 0) "부위를 눌러 고르세요" else a.mamodel.parts[v.sel].let { q ->
                "고른 부위  자리 ${q[4]}, ${-q[5]}\n크기 ${abs(q[8]) * 100 / a.mamodel.ints[0]}%  기울기 ${q[10] * 360 / a.mamodel.ints[1]}도"
            }
        }
        d.tool(R.drawable.pad_studio, "픽셀 편집") {
            val i = v.sel
            if (i <= 0) StaticStore.showShortMessage(s, "먼저 부위를 눌러 골라 주세요")
            else look.pixels(i)?.let { b -> PixelView.open(s, "픽셀 편집", b, false) { n -> edit { look.setPixels(i, n) } } }
        }
        d.tool(R.drawable.pad_fill, "색") { if (v.sel > 0) color { c -> part { look.part(v.sel, c) } } else color { c -> edit { look.body(c) } } }
        d.tool(R.drawable.pad_image, "내 그림") { if (v.sel > 0) image { b -> part { look.replace(v.sel, b) } } else part { } }
        d.tool(R.drawable.pad_trash, "지우기") { part { it[11] = 0; v.sel = -1 } }

        d.tool(R.drawable.pad_cut, "떼어내기") {
            val i = v.sel
            if (i <= 0) StaticStore.showShortMessage(s, "먼저 부위를 눌러 골라 주세요")
            else {
                fun go() { look.pixels(i)?.let { b -> PixelView.cutOut(s, b) { m, erase -> edit {
                    if (PadCustom.swaps(a, i)) { PadCustom.freeze(a, i, if (ally) -1 else 1); PadCustom.centerPivot(a, i) }
                    v.sel = look.split(i, m, erase, ally)
                } } } }
                if (PadCustom.swaps(a, i)) s.ask("이 부위는 동작마다 다른 그림을 써요. 떼어내면 모든 동작에서 지금 그림을 쓰고, 공격은 앞으로 부딪히는 움직임으로 바뀌어요.", "계속") { go() } else go()
            }
        }

        d.head("1픽셀씩 옮기기")
        d.tool(R.drawable.pad_left, "왼쪽") { part { it[4] -= 1 } }
        d.tool(R.drawable.pad_right, "오른쪽") { part { it[4] += 1 } }
        d.tool(R.drawable.pad_up, "위") { part { it[5] -= 1 } }
        d.tool(R.drawable.pad_down, "아래") { part { it[5] += 1 } }

        d.head("크기와 순서")
        fun scale(k: Float, x: Boolean, y: Boolean) = part { if (x) it[8] = grow(it[8], k); if (y) it[9] = grow(it[9], k) }
        d.tool(R.drawable.pad_plus, "크게") { scale(1.05f, true, true) }
        d.tool(R.drawable.pad_minus, "작게") { scale(0.95f, true, true) }
        d.tool(R.drawable.pad_wide, "넓게") { scale(1.05f, true, false) }
        d.tool(R.drawable.pad_tall, "길게") { scale(1.05f, false, true) }
        d.tool(R.drawable.pad_turnl, "왼쪽 회전") { part { it[10] -= a.mamodel.ints[1] / 72 } }
        d.tool(R.drawable.pad_turnr, "오른쪽 회전") { part { it[10] += a.mamodel.ints[1] / 72 } }
        d.tool(R.drawable.pad_front, "앞으로") { part { it[3] += 1 } }
        d.tool(R.drawable.pad_rear, "뒤로") { part { it[3] -= 1 } }
        d.tool(R.drawable.pad_mirror, "뒤집기") { part { it[8] = -it[8] } }

        d.head("새 부위")
        d.tool(R.drawable.pad_plus, "직접 그리기") {
            PixelView.open(s, "새 부위 그리기", Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888), true) { b ->
                edit { v.sel = look.add(b, 4, "새 부위", if (v.sel > 0) v.sel else PadCustom.mainPart(a), 0.5f, ally) }
            }
        }
        d.tool(R.drawable.pad_lineup, "복제") {
            val i = v.sel
            if (i <= 0) part { } else edit {
                look.pixels(i)?.let { b ->
                    val q = a.mamodel.parts[i].clone()
                    val n = look.add(b, look.unit(i), "복제한 부위", i, 1f, ally)
                    val cut = a.mamodel.parts[n][2]
                    q[2] = cut
                    q[4] += 15
                    a.mamodel.parts[n] = q
                    v.sel = n
                }
            }
        }
        d.tool(R.drawable.pad_effect, "장식") { decos { x -> edit { v.sel = look.deco(x, ally) } } }
        d.tool(R.drawable.pad_cat, "모두 보이기") { edit { PadCustom.visibleParts(a).forEach { if (a.mamodel.parts[it][11] == 0) PadCustom.hidePart(a, it, false) } } }

        d.head("보기")
        d.tool(R.drawable.pad_play, "움직이기") { v.play = !v.play; d.mark(it, v.play) }
        d.tool(R.drawable.pad_box, "화면 맞춤") { v.fit() }
        d.add(s.text("한 손가락: 부위 고르고 옮기기\n두 손가락: 부위 크기와 기울기\n빈 곳을 누르고 두 손가락: 화면 확대", 14f, s.attr(R.attr.HintPrimary)).apply { setPadding(s.px(4f), s.px(12f), 0, 0) })
        d.show()
    }

    private fun grow(x: Int, k: Float): Int {
        val n = Math.round(x * k)
        return if (n != x) n else if (k > 1) x + (if (x < 0) -1 else 1) else if (abs(x) > 1) x - (if (x < 0) -1 else 1) else x
    }
}
