package com.mandarin.bcu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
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
import common.util.anim.MaAnim
import common.util.anim.PadMotion
import common.util.unit.Enemy
import common.util.unit.Form
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

private val MOTIONS = mapOf(AnimU.UType.WALK to "걷기", AnimU.UType.IDLE to "대기", AnimU.UType.ATK to "공격", AnimU.UType.HB to "넉백", AnimU.UType.ENTER to "등장",
    AnimU.UType.BURROW_DOWN to "땅속으로", AnimU.UType.BURROW_MOVE to "땅속 이동", AnimU.UType.BURROW_UP to "땅 위로", AnimU.UType.SOUL to "영혼")

/** 몸 편집 판. 부위를 눌러 고르고, 끌어서 옮기고, 두 손가락으로 크기와 기울기를 바꿈. lock이면 고르기만 함 */
class BodyView(c: Context, val a: AnimU<*>, private val lock: Boolean) : View(c) {
    /** 화면에 놓인 부위 하나 */
    private class Spot(val i: Int, val cut: Int, val m: Matrix, val r: RectF, val img: FIBM)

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
    var onFrame: (() -> Unit)? = null

    /** 한 번만 쓰는 부위 고르기 */
    var onTake: ((Int) -> Unit)? = null

    /** 함께 표시할 부위들 */
    var marks: (() -> BooleanArray?)? = null

    /** 켜면 움직인 것이 지금 프레임의 동작으로 저장됨 */
    var record = false
        set(v) { field = v; if (v) play = false; invalidate() }
    var play = false
        set(v) { field = v; last = 0L; refresh() }
    var type = 0
        set(v) { field = v; frame = 0; refresh(); onFrame?.invoke() }
    var frame = 0
        set(v) { field = v.coerceIn(0, motion.max); refresh(); onFrame?.invoke() }

    val motion: MaAnim get() = a.also { it.check() }.anims[type.coerceIn(0, a.anims.size - 1)]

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

    private fun make() = a.also { it.check() }.getEAnim(a.types[type.coerceIn(0, a.types.size - 1)]).also { it.setTime(frame.coerceIn(0, motion.max).toFloat()) }

    fun refresh() { anim = make(); invalidate() }

    fun fit() {
        if (width == 0) return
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
        val out = ArrayList<Spot>()
        for (q: EPart in e.getOrder()) {
            val g = Rec(CVGraphics(Canvas(), Paint(), Paint(), false))
            g.translate(cx, cy)
            q.drawPart(g, P(z, z))
            val at = g.at ?: continue
            out.add(0, Spot(q.ind, q.getValRaw(2).toInt(), at.first, at.second, g.img ?: continue))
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

    /** 고른 부위가 지금 프레임에서 쓰는 그림 번호 */
    fun cutNow(i: Int = sel) = anim.ent[i].getValRaw(2).toInt().coerceIn(0, a.imgcut.n - 1)

    /** 부위가 놓인 점(돌리기의 중심). 그림이 없는 부위도 구함 */
    private fun origin(i: Int): FloatArray? {
        val q = a.mamodel.parts[i]
        val keep = q.clone()
        q[1] = 0
        q[11] = a.mamodel.ints[2]
        var up = q[0]
        val ups = ArrayList<Pair<IntArray, Int>>()
        while (up in 0 until a.mamodel.n && ups.size < 100) { val r = a.mamodel.parts[up]; ups.add(r to r[11]); r[11] = a.mamodel.ints[2]; up = r[0] }
        try {
            val e = make()
            val g = Rec(CVGraphics(Canvas(), Paint(), Paint(), false))
            g.translate(cx, cy)
            e.ent[i].let { if (it.opa() < 0.05f) it.alter(12, a.mamodel.ints[2].toFloat()) }
            e.ent[i].drawPart(g, P(z, z))
            return g.at?.let { (m, _) -> floatArrayOf(0f, 0f).also { m.mapPoints(it) } }
        } finally {
            keep.copyInto(q)
            ups.forEach { (r, v) -> r[11] = v }
        }
    }

    /** 고른 부위의 자리 1칸이 화면에서 얼마나 움직이는지 재서, 손가락 움직임을 자리 값으로 바꾸는 행렬 */
    private fun lever(i: Int): Matrix? {
        val q = a.mamodel.parts[i]
        val o = origin(i) ?: return null
        q[4] += 100
        val x = origin(i)
        q[4] -= 100
        q[5] += 100
        val y = origin(i)
        q[5] -= 100
        if (x == null || y == null) return null
        val m = Matrix()
        m.setValues(floatArrayOf((x[0] - o[0]) / 100, (y[0] - o[0]) / 100, 0f, (x[1] - o[1]) / 100, (y[1] - o[1]) / 100, 0f, 0f, 0f, 1f))
        val b = Matrix()
        return if (m.invert(b)) b else null
    }

    /** 부위와 거기 이어진 것들의 화면 가운데 */
    fun center(i: Int): FloatArray? {
        refresh()
        val f = PadMotion.family(a.mamodel, i, true)
        val b = RectF()
        spots(anim).filter { f[it.i] }.forEach { s -> b.union(RectF(s.r).also { s.m.mapRect(it) }) }
        return if (b.isEmpty) origin(i) else floatArrayOf(b.centerX(), b.centerY())
    }

    /** f를 하고 나서도 i 부위가 화면의 같은 자리(또는 to)에 있게 함 */
    fun hold(i: Int, to: FloatArray? = null, f: () -> Unit) {
        val o = to ?: origin(i)
        f()
        val n = (if (to == null) origin(i) else center(i)) ?: return
        val v = floatArrayOf((o ?: return)[0] - n[0], o[1] - n[1])
        (lever(i) ?: return).mapVectors(v)
        a.mamodel.parts[i][4] += Math.round(v[0])
        a.mamodel.parts[i][5] += Math.round(v[1])
        refresh()
    }

    /** 중심점(6, 7번 값)을 바꿔도 그림이 같은 자리에 있게 함 */
    fun hold2(i: Int, f: () -> Unit) {
        val o = center(i)
        f()
        val n = center(i) ?: return
        val v = floatArrayOf((o ?: return)[0] - n[0], o[1] - n[1])
        (lever(i) ?: return).mapVectors(v)
        a.mamodel.parts[i][4] += Math.round(v[0])
        a.mamodel.parts[i][5] += Math.round(v[1])
        refresh()
    }

    /** 지금 프레임의 동작 값 */
    fun value(m: Int) = PadMotion.sample(a, motion, sel, m).let { it[frame.coerceIn(0, it.size - 1)] }

    /** 지금 프레임에 저장. 되풀이되는 동작은 처음과 끝이 이어지게 함께 바꿈 */
    fun write(m: Int, v: Int) {
        val vs = PadMotion.sample(a, motion, sel, m)
        val end = vs.size - 1
        val loop = a.types[type] == AnimU.UType.WALK || a.types[type] == AnimU.UType.IDLE
        val both = loop && (frame == 0 || frame == end) && vs[0] == vs[end]
        PadMotion.setKey(a, motion, sel, m, frame, v)
        if (both) { PadMotion.setKey(a, motion, sel, m, 0, v); PadMotion.setKey(a, motion, sel, m, motion.max, v) }
    }

    private fun mirrored(m: Matrix?): Boolean {
        val v = FloatArray(9)
        (m ?: return false).getValues(v)
        return v[0] * v[4] - v[1] * v[3] < 0
    }

    /** 손을 대기 전의 값: 자리, 크기, 기울기 */
    private fun start() {
        old = if (record) intArrayOf(value(PadMotion.X), value(PadMotion.Y), value(PadMotion.SCALE), 0, value(PadMotion.ANGLE))
        else a.mamodel.parts[sel].let { intArrayOf(it[4], it[5], it[8], it[9], it[10]) }
    }

    private fun begin2(e: MotionEvent) {
        d0 = hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0)).coerceAtLeast(1f)
        a0 = atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0))
        z0 = z
        if (sel > 0) start()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        val hold = sel > 0 && !lock
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = e.x; y0 = e.y
                moved = false
                if (play) { play = false; onFrame?.invoke() }
                val h = hit(x0, y0)
                onTake?.let { f -> if (h > 0) { onTake = null; f(h) }; x0 = Float.NaN; return true }
                if (h > 0 && sel != h) sel = h else if (h <= 0) sel = -1
                if (sel > 0 && !lock) { start(); inv = lever(sel) }
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (e.pointerCount == 2) {
                // 고른 부위가 있으면 부위를, 없으면 화면을 키움
                if (hold && !moved) { onBefore?.invoke(); moved = true }
                begin2(e)
            }
            MotionEvent.ACTION_POINTER_UP -> { x0 = Float.NaN }
            MotionEvent.ACTION_MOVE -> if (e.pointerCount > 1) {
                val k = hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0)) / d0
                if (hold) {
                    var t = Math.toDegrees((atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0)) - a0).toDouble())
                    if (t > 180) t -= 360.0
                    if (t < -180) t += 360.0
                    val ang = old[4] + Math.round(t * a.mamodel.ints[1] / 360 * (if (mirrored(inv)) -1 else 1)).toInt()
                    if (record) { write(PadMotion.SCALE, Math.round(old[2] * k)); write(PadMotion.ANGLE, ang) }
                    else a.mamodel.parts[sel].let { it[8] = Math.round(old[2] * k); it[9] = Math.round(old[3] * k); it[10] = ang }
                    refresh()
                } else {
                    val n = (z0 * k).coerceIn(0.05f, 40f)
                    cx = width / 2f - (width / 2f - cx) * n / z
                    cy = height / 2f - (height / 2f - cy) * n / z
                    z = n
                }
            } else if (!x0.isNaN() && (moved || hypot(e.x - x0, e.y - y0) > slop)) {
                if (hold) {
                    if (!moved) onBefore?.invoke()
                    val v = floatArrayOf(e.x - x0, e.y - y0)
                    inv?.mapVectors(v)
                    val x = old[0] + Math.round(v[0])
                    val y = old[1] + Math.round(v[1])
                    if (record) { write(PadMotion.X, x); write(PadMotion.Y, y) } else { a.mamodel.parts[sel][4] = x; a.mamodel.parts[sel][5] = y }
                    refresh()
                } else { cx += e.x - x0; cy += e.y - y0; x0 = e.x; y0 = e.y }
                moved = true
            }
            MotionEvent.ACTION_UP -> if (moved) { onSelect?.invoke(); onFrame?.invoke() }
        }
        invalidate()
        return true
    }

    override fun onDraw(c: Canvas) {
        c.save()
        c.clipRect(0, 0, width, height)
        c.drawColor(if (record) 0xFFFFE4DC.toInt() else 0xFFDFF3FF.toInt())
        p.style = Paint.Style.FILL
        p.color = 0xFFBFE85B.toInt()
        c.drawRect(0f, cy, width.toFloat(), height.toFloat(), p)
        val now = SystemClock.uptimeMillis()
        if (play && now - last >= 33) {
            last = now
            anim.update(true)
            val f = anim.ind().toInt() % (motion.max + 1)
            if (f != frame) frameQuiet(f)
        }
        try {
            cv.setCanvas(c)
            clean { anim.draw(cv, P(cx, cy), z) }
        } catch (e: Exception) { e.printStackTrace() }
        c.restore()
        if (!play) {
            val on = marks?.invoke()
            spots(anim).forEach { s -> if (s.i == sel || on != null && on.getOrElse(s.i) { false }) box(c, s, s.i == sel) }
        }
        if (play) postInvalidateDelayed(16)
    }

    /** 재생 중에는 자세를 새로 만들지 않고 번호만 바꿈 */
    private fun frameQuiet(f: Int) { val e = anim; frame = f; anim = e }

    private fun box(c: Canvas, s: Spot, main: Boolean) {
        val q = floatArrayOf(s.r.left, s.r.top, s.r.right, s.r.top, s.r.right, s.r.bottom, s.r.left, s.r.bottom)
        s.m.mapPoints(q)
        val o = floatArrayOf(0f, 0f).also { s.m.mapPoints(it) }
        val d = resources.displayMetrics.density
        for ((w, col) in if (main) listOf(6f to -1, 3f to 0xFFF2742B.toInt()) else listOf(2f to 0xFF3B78E7.toInt())) {
            p.strokeWidth = w * d
            p.color = col
            for (k in 0 until 4) c.drawLine(q[k * 2], q[k * 2 + 1], q[(k * 2 + 2) % 8], q[(k * 2 + 3) % 8], p)
        }
        if (main) c.drawCircle(o[0], o[1], 6 * d, p)
    }
}

/** 동작의 프레임 줄. 끌어서 프레임을 고름. 주황 점은 고른 부위의 키, 빨간 선은 공격이 맞는 순간 */
class TimeView(c: Context, private val v: BodyView, private val hits: List<Int>) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    var ink = 0

    private fun x(f: Int) = 20 * d + (width - 40 * d) * f / maxOf(1, v.motion.max)

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        if (v.play) v.play = false
        v.frame = Math.round((e.x - 20 * d) / (width - 40 * d) * v.motion.max)
        return true
    }

    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        val n = v.motion.max
        p.color = 0x22808CA5
        p.style = Paint.Style.FILL
        c.drawRoundRect(RectF(8 * d, 6 * d, width - 8 * d, h - 6 * d), 14 * d, 14 * d, p)
        val gap = listOf(1, 2, 5, 10, 20, 50, 100, 200, 500).firstOrNull { (width - 40 * d) * it / maxOf(1, n) > 34 * d } ?: 1000
        p.textSize = 11 * d
        p.textAlign = Paint.Align.CENTER
        p.color = ink
        for (f in 0..n step gap) {
            p.strokeWidth = d
            c.drawLine(x(f), h - 24 * d, x(f), h - 18 * d, p)
            c.drawText("$f", x(f), h - 9 * d, p)
        }
        if (v.a.types[v.type] == AnimU.UType.ATK) {
            p.color = 0xFFDB4C4C.toInt()
            p.strokeWidth = 3 * d
            hits.filter { it <= n }.forEach { c.drawLine(x(it), 10 * d, x(it), h - 18 * d, p) }
        }
        if (v.sel > 0) PadMotion.keys(v.motion, v.sel).forEach {
            p.color = 0xFF1B1B1B.toInt()
            c.drawCircle(x(it), h * 0.36f, 7 * d, p)
            p.color = 0xFFF2742B.toInt()
            c.drawCircle(x(it), h * 0.36f, 5 * d, p)
        }
        p.color = 0xFF3B78E7.toInt()
        p.strokeWidth = 3 * d
        c.drawLine(x(v.frame), 4 * d, x(v.frame), h - 18 * d, p)
        c.drawCircle(x(v.frame), 10 * d, 7 * d, p)
    }
}

/** 몸과 동작 편집 창 */
class PadBody(private val s: CustomStudio, private val a: AnimCE, private val ally: Boolean, private val hits: List<Int>, private val done: () -> Unit) {
    private class Shot(val parts: Array<IntArray>, val names: Array<String>, val cuts: Array<IntArray>, val cutNames: Array<String>, val anims: Array<MaAnim>, val look: Pair<ByteArray, String>)

    private val look = PadLook(s, a)
    private val undo = ArrayDeque<Shot>()
    private val v = BodyView(s, a, false)
    private val time = TimeView(s, v, hits).apply { ink = s.attr(R.attr.TextPrimary) }

    private fun keep() {
        undo.addLast(Shot(a.mamodel.parts.map { it.clone() }.toTypedArray(), a.mamodel.strs0.clone(), a.imgcut.cuts.map { it.clone() }.toTypedArray(), a.imgcut.strs.clone(), a.anims.map { it.clone() }.toTypedArray(), look.snapshot()))
        if (undo.size > 40) undo.removeFirst()
    }

    private fun back() {
        val u = undo.removeLastOrNull() ?: return tell("되돌릴 것이 없어요")
        a.mamodel.parts = u.parts
        a.mamodel.n = u.parts.size
        a.mamodel.strs0 = u.names
        a.imgcut.cuts = u.cuts
        a.imgcut.n = u.cuts.size
        a.imgcut.strs = u.cutNames
        a.anims = u.anims
        look.restore(u.look)
        if (v.sel >= a.mamodel.n) v.sel = -1
        v.frame = v.frame
        v.onSelect?.invoke()
    }

    private fun tell(t: String) = StaticStore.showShortMessage(s, t)

    private fun edit(f: () -> Unit) {
        keep()
        try { f() } catch (e: Exception) { e.printStackTrace(); tell("바꾸지 못했어요: ${e.message}") }
        v.frame = v.frame
        v.onSelect?.invoke()
    }

    /** 고른 부위가 있을 때만 */
    private fun part(f: (IntArray) -> Unit) {
        if (v.sel <= 0) tell("먼저 부위를 눌러 골라 주세요") else edit { f(a.mamodel.parts[v.sel]) }
    }

    private fun shift(x: Int, y: Int) = part {
        if (v.record) { if (x != 0) v.write(PadMotion.X, v.value(PadMotion.X) + x); if (y != 0) v.write(PadMotion.Y, v.value(PadMotion.Y) + y) }
        else { it[4] += x; it[5] += y }
    }

    private fun turn(k: Int) = part { val n = k * a.mamodel.ints[1] / 72; if (v.record) v.write(PadMotion.ANGLE, v.value(PadMotion.ANGLE) + n) else it[10] += n }

    private fun scale(k: Float, x: Boolean, y: Boolean) {
        if (v.record && !(x && y)) return tell("동작에서는 크게와 작게만 쓸 수 있어요")
        part { if (v.record) v.write(PadMotion.SCALE, grow(v.value(PadMotion.SCALE), k)) else { if (x) it[8] = grow(it[8], k); if (y) it[9] = grow(it[9], k) } }
    }

    private fun name(i: Int) = a.mamodel.strs0[i].ifBlank { "부위 $i" }

    fun open(type: AnimU.UType? = null) {
        look.snapshot()
        PadCustom.visibleParts(a).forEach { PadCustom.centerPivot(a, it) }

        // 그림 아래: 동작 이름, 재생, 프레임 줄
        val now = s.text("", 16f, s.attr(R.attr.TextPrimary), true).apply { gravity = Gravity.CENTER }
        val kind = s.text("", 18f, 0xFF1B1B1B.toInt(), true).apply { gravity = Gravity.CENTER; setBackgroundResource(R.drawable.pad_btn_blue); setPadding(s.px(18f), 0, s.px(18f), s.px(6f)); isFocusable = true }
        val row = LinearLayout(s).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(s.px(8f), s.px(6f), s.px(8f), 0) }
        row.addView(kind, LinearLayout.LayoutParams(PadEditor.WRAP, s.px(54f)))
        fun icon(i: Int, n: String, f: () -> Unit) = android.widget.ImageView(s).apply {
            setImageResource(i)
            contentDescription = n
            isFocusable = true
            setBackgroundResource(R.drawable.pad_card_bg)
            imageTintList = android.content.res.ColorStateList.valueOf(s.attr(R.attr.TextPrimary))
            setPadding(s.px(13f), s.px(13f), s.px(13f), s.px(13f))
            setOnClickListener { f() }
            row.addView(this, LinearLayout.LayoutParams(s.px(56f), s.px(52f)).apply { marginStart = s.px(6f) })
        }
        icon(R.drawable.pad_left, "앞 프레임") { v.play = false; v.frame = if (v.frame == 0) v.motion.max else v.frame - 1 }
        val go = icon(R.drawable.pad_play, "재생") { if (!v.play) v.record = false; v.play = !v.play; v.onFrame?.invoke(); v.onSelect?.invoke() }
        icon(R.drawable.pad_right, "다음 프레임") { v.play = false; v.frame = if (v.frame >= v.motion.max) 0 else v.frame + 1 }
        row.addView(now, LinearLayout.LayoutParams(0, PadEditor.WRAP, 1f))
        val below = LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            addView(row)
            addView(time, LinearLayout.LayoutParams(PadEditor.MATCH, s.px(84f)))
        }

        val d = PadEditor(s, "몸과 동작 편집", v, below)
        d.top("되돌리기", false) { back() }
        d.top("완료", true) { d.dismiss() }
        d.setOnDismissListener { done() }
        v.onBefore = { keep() }

        val head = d.head("부위를 눌러 고르세요")
        var rec: View? = null
        v.onSelect = {
            val i = v.sel
            head.text = if (i <= 0) "부위를 눌러 고르세요" else a.mamodel.parts[i].let { q ->
                val z = a.mamodel.ints
                if (v.record) "${name(i)}  ${v.frame}프레임 동작\n옮김 ${v.value(PadMotion.X)}, ${-v.value(PadMotion.Y)}  크기 ${v.value(PadMotion.SCALE) * 100 / z[0]}%  기울기 ${v.value(PadMotion.ANGLE) * 360 / z[1]}도"
                else "${name(i)}\n자리 ${q[4]}, ${-q[5]}  크기 ${abs(q[8]) * 100 / z[0]}%  기울기 ${q[10] * 360 / z[1]}도"
            }
            rec?.let { d.mark(it, v.record) }
            time.invalidate()
        }
        v.onFrame = {
            kind.text = MOTIONS[a.types[v.type]]
            now.text = "${v.frame} / ${v.motion.max} 프레임"
            go.setImageResource(if (v.play) R.drawable.pad_pause else R.drawable.pad_play)
            time.invalidate()
            if (v.record) v.onSelect?.invoke()
        }
        kind.setOnClickListener {
            val n = minOf(a.types.size, a.anims.size)
            s.dialog().setTitle("동작 고르기").setItems(Array(n) { MOTIONS[a.types[it]] ?: a.types[it].name }) { _, k -> v.type = k; v.onSelect?.invoke() }.show()
        }

        d.tool(R.drawable.pad_bring, "가져오기") { bring() }
        d.tool(R.drawable.pad_number, "숫자로") { numbers() }
        d.tool(R.drawable.pad_joint, "붙일 곳") {
            val i = v.sel
            if (i <= 0) tell("먼저 부위를 눌러 골라 주세요") else {
                tell("${name(i)}을(를) 붙일 부위를 눌러 주세요")
                v.onTake = { to -> if (PadMotion.under(a.mamodel, to, i)) tell("자기에게 이어진 부위에는 붙일 수 없어요") else edit { v.hold(i) { PadMotion.reparent(a.mamodel, i, to) } } }
            }
        }
        d.tool(R.drawable.pad_trash, "지우기") { part { it[1] = -1; v.sel = -1 } }

        d.head("동작")
        rec = d.tool(R.drawable.pad_rec, "동작 기록") {
            v.record = !v.record
            v.onFrame?.invoke()
            v.onSelect?.invoke()
            if (v.record) tell("부위를 움직이면 ${v.frame}프레임에 저장돼요. 프레임을 옮겨 가며 자세를 만들어요")
        }
        d.tool(R.drawable.pad_minus, "키 지우기") { if (v.sel <= 0) part { } else edit { if (!PadMotion.removeKey(v.motion, v.sel, v.frame)) tell("이 프레임에는 지울 키가 없어요") } }
        d.tool(R.drawable.pad_erase, "동작 비우기") { part { PadMotion.clear(a, v.motion, v.sel) } }
        d.tool(R.drawable.pad_wide, "길이") { s.askNumber("${MOTIONS[a.types[v.type]]} 길이 (프레임, 30이 1초)", v.motion.max, 2, 3000) { n -> edit { PadMotion.setLength(v.motion, n); v.frame = v.frame } } }

        d.head("그림")
        fun cut(f: (Int, Int) -> Unit) { if (v.sel <= 0) tell("먼저 부위를 눌러 골라 주세요") else { v.play = false; f(v.sel, v.cutNow()) } }
        d.tool(R.drawable.pad_studio, "픽셀 편집") { cut { _, c -> look.pixels(c)?.let { b -> PixelView.open(s, "픽셀 편집", b, false) { n -> edit { look.setPixels(c, n) } } } } }
        d.tool(R.drawable.pad_cut, "떼어내기") { cut { i, c -> look.pixels(c)?.let { b -> PixelView.cutOut(s, b) { m, erase -> edit { v.sel = look.split(i, c, m, erase, ally) } } } } }
        d.tool(R.drawable.pad_fill, "색") { if (v.sel > 0) cut { _, c -> s.askColor { x -> edit { look.part(c, x) } } } else s.askColor { x -> edit { look.body(x) } } }
        d.tool(R.drawable.pad_image, "내 그림") { cut { _, c -> s.pickImage { b -> edit { look.replace(c, b) } } } }
        d.tool(R.drawable.pad_plus, "직접 그리기") {
            PixelView.open(s, "새 부위 그리기", Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888), true) { b ->
                edit { v.sel = look.add(b, 4, "그린 부위", if (v.sel > 0) v.sel else PadCustom.mainPart(a), 0.5f, ally) }
            }
        }
        d.tool(R.drawable.pad_lineup, "복제") {
            val i = v.sel
            if (i <= 0) part { } else edit {
                val to = v.center(i)
                val n = graft(a, i, true, a.mamodel.parts[i][0].coerceAtLeast(0), "${name(i)} 복제")
                if (to != null) v.hold(n, floatArrayOf(to[0] + 24, to[1])) { }
                v.sel = n
            }
        }

        d.head("1픽셀씩 옮기기")
        d.tool(R.drawable.pad_left, "왼쪽") { shift(-1, 0) }
        d.tool(R.drawable.pad_right, "오른쪽") { shift(1, 0) }
        d.tool(R.drawable.pad_up, "위") { shift(0, -1) }
        d.tool(R.drawable.pad_down, "아래") { shift(0, 1) }

        d.head("크기, 회전, 순서")
        d.tool(R.drawable.pad_plus, "크게") { scale(1.05f, true, true) }
        d.tool(R.drawable.pad_minus, "작게") { scale(0.95f, true, true) }
        d.tool(R.drawable.pad_wide, "넓게") { scale(1.05f, true, false) }
        d.tool(R.drawable.pad_tall, "길게") { scale(1.05f, false, true) }
        d.tool(R.drawable.pad_turnl, "왼쪽 회전") { turn(-1) }
        d.tool(R.drawable.pad_turnr, "오른쪽 회전") { turn(1) }
        d.tool(R.drawable.pad_front, "앞으로") { part { it[3] += 1 } }
        d.tool(R.drawable.pad_rear, "뒤로") { part { it[3] -= 1 } }
        d.tool(R.drawable.pad_mirror, "뒤집기") { part { it[8] = -it[8] } }
        d.tool(R.drawable.pad_dex, "부위 목록") { parts() }
        d.tool(R.drawable.pad_box, "화면 맞춤") { v.fit() }

        d.add(s.text("한 손가락: 부위 고르고 옮기기\n두 손가락: 부위 크기와 기울기\n빈 곳을 누르고 두 손가락: 화면 확대\n주황 점: 고른 부위의 키\n빨간 선: 공격이 맞는 순간", 14f, s.attr(R.attr.HintPrimary)).apply { setPadding(s.px(4f), s.px(12f), 0, 0) })
        v.onFrame?.invoke()
        if (type != null) v.type = a.types.indexOf(type).coerceAtLeast(0)
        d.show()
    }

    /** src의 부위를 내 캐릭터에 붙임 */
    private fun graft(src: AnimU<*>, root: Int, deep: Boolean, parent: Int, name: String, motion: Boolean = true): Int {
        val fam = PadMotion.family(src.mamodel, root, deep)
        val cuts = PadMotion.cuts(src, fam, motion)
        val first = look.bring(src, cuts)
        return PadMotion.graft(a, src, root, fam, cuts, first, parent, motion, name).also { a.ICedited() }
    }

    /** 진짜 캐릭터를 골라 부위를 가져옴 */
    private fun bring() = s.chooseBase("누구의 부위를 가져올까요?") { who ->
        val src = if (who is Enemy) who.anim else (who as Form).anim
        src.check()
        val w = BodyView(s, src, true)
        val d = PadEditor(s, "부위 가져오기", w)
        var how = 1
        var motion = true
        val head = d.head("가져올 부위를 누르세요")
        fun fam() = if (how == 2) PadMotion.family(src.mamodel, 0, true) else if (w.sel > 0) PadMotion.family(src.mamodel, w.sel, how == 1) else null
        w.marks = { fam() }
        w.onSelect = { head.text = if (how == 2) "캐릭터 전체를 가져와요" else if (w.sel <= 0) "가져올 부위를 누르세요" else "고른 부위 ${fam()!!.count { it }}개를 가져와요" }
        val modes = ArrayList<View>()
        fun use(k: Int) { how = k; modes.forEachIndexed { i, x -> d.mark(x, i == k) }; w.onSelect?.invoke(); w.invalidate() }
        modes += d.tool(R.drawable.pad_box, "이 부위만") { use(0) }
        modes += d.tool(R.drawable.pad_joint, "이어진 곳도") { use(1) }
        modes += d.tool(R.drawable.pad_cat, "캐릭터 전체") { use(2) }
        use(1)
        d.tool(R.drawable.pad_cut, "둘러서 떼기") {
            if (w.sel <= 0) return@tool tell("먼저 떼어낼 부위를 눌러 주세요")
            w.play = false
            val i = w.sel
            val cut = src.imgcut.cuts[w.cutNow()]
            val from = src.num.bimg() as Bitmap
            val x = cut[0].coerceIn(0, from.width - 1)
            val y = cut[1].coerceIn(0, from.height - 1)
            val b = Bitmap.createBitmap(from, x, y, cut[2].coerceIn(1, from.width - x), cut[3].coerceIn(1, from.height - y))
            PixelView.cutOut(s, b) { m, _ ->
                val piece = PadLook.crop(b, m)
                if (piece == null) tell("둘러 그린 곳에 그림이 없어요") else {
                    d.dismiss()
                    edit {
                        val parent = if (v.sel > 0) v.sel else PadCustom.mainPart(a)
                        val to = v.center(parent)
                        val n = look.add(piece, 1, "가져온 조각", parent, 1f, ally)
                        val q = a.mamodel.parts[n]
                        // 원래 캐릭터에서 보이던 크기 그대로
                        val ws = PadMotion.world(src.mamodel, i)
                        val wd = PadMotion.world(a.mamodel, parent)
                        val turn = if ((who is Form) != ally) -1 else 1
                        q[8] = Math.round(turn * ws[0] / wd[0] * a.mamodel.ints[0]).toInt().let { if (it == 0) 1 else it }
                        q[9] = Math.round(ws[1] / wd[1] * a.mamodel.ints[0]).toInt().let { if (it == 0) 1 else it }
                        if (to != null) v.hold(n, to) { }
                        v.sel = n
                    }
                }
            }
        }
        d.head("동작")
        d.mark(d.tool(R.drawable.pad_play, "동작도 함께") { motion = !motion; d.mark(it, motion) }, true)
        d.tool(R.drawable.pad_pause, "움직여 보기") { w.play = !w.play; d.mark(it, w.play) }
        d.tool(R.drawable.pad_right, "다음 동작") { w.type = (w.type + 1) % minOf(src.types.size, src.anims.size); tell(MOTIONS[src.types[w.type]] ?: "") }
        d.tool(R.drawable.pad_box, "화면 맞춤") { w.fit() }
        d.add(s.text("파란 테두리가 함께 가져올 부위예요.\n\n동작도 함께 켜 두면 원래 캐릭터가 걷고 공격하던 움직임까지 따라와요. 내 캐릭터의 동작 길이에 맞춰 저절로 빨라지거나 느려져요.\n\n몸이 그림 한 장인 캐릭터는 둘러서 떼기로 머리나 꼬리만 가져올 수 있어요.\n\n고른 부위가 있으면 그 부위에, 없으면 몸에 붙어요.", 15f, s.attr(R.attr.TextPrimary)).apply { setPadding(s.px(4f), s.px(12f), 0, 0) })
        d.top("닫기", false) { d.dismiss() }
        d.top("가져오기", true) {
            if (how != 2 && w.sel <= 0) return@top tell("가져올 부위를 먼저 눌러 주세요")
            val root = if (how == 2) 0 else w.sel
            d.dismiss()
            edit {
                val parent = if (v.sel > 0) v.sel else if (how == 2) 0 else PadCustom.mainPart(a)
                val to = v.center(if (v.sel > 0) v.sel else PadCustom.mainPart(a))
                val n = graft(src, root, how != 0, parent, "가져온 부위", motion)
                // 아군과 적은 보는 방향이 반대라 뒤집어 줌
                if ((who is Form) != ally) a.mamodel.parts[n][8] *= -1
                if (to != null) v.hold(n, to) { }
                v.sel = n
            }
        }
        d.show()
    }

    /** 고른 부위의 값을 숫자로 정함 */
    private fun numbers() {
        val i = v.sel
        if (i <= 0) return tell("먼저 부위를 눌러 골라 주세요")
        val q = a.mamodel.parts[i]
        val z = a.mamodel.ints
        val r = v.record
        val all = listOf<Triple<String, Int, (Int) -> Unit>>(
            Triple("좌우 (픽셀)", if (r) v.value(PadMotion.X) else q[4]) { n -> if (r) v.write(PadMotion.X, n) else q[4] = n },
            Triple("위아래 (픽셀, 클수록 위)", -(if (r) v.value(PadMotion.Y) else q[5])) { n -> if (r) v.write(PadMotion.Y, -n) else q[5] = -n },
            Triple("크기 (%)", (if (r) v.value(PadMotion.SCALE) else abs(q[8])) * 100 / z[0]) { n ->
                val k = n * z[0] / 100
                if (r) v.write(PadMotion.SCALE, k) else { val b = if (q[8] == 0) 1f else abs(q[9] * 1f / q[8]); q[9] = Math.round(k * b) * (if (q[9] < 0) -1 else 1); q[8] = k * (if (q[8] < 0) -1 else 1) }
            },
            Triple("기울기 (도)", (if (r) v.value(PadMotion.ANGLE) else q[10]) * 360 / z[1]) { n -> if (r) v.write(PadMotion.ANGLE, n * z[1] / 360) else q[10] = n * z[1] / 360 },
            Triple("진하기 (%)", (if (r) v.value(PadMotion.OPACITY) else q[11]) * 100 / z[2]) { n -> val k = n.coerceIn(0, 100) * z[2] / 100; if (r) v.write(PadMotion.OPACITY, k) else q[11] = k },
            Triple("돌리는 중심 좌우", q[6]) { n -> v.hold2(i) { q[6] = n } },
            Triple("돌리는 중심 위아래", q[7]) { n -> v.hold2(i) { q[7] = n } })
        val show = if (r) all.take(5) else all
        s.dialog().setTitle(if (r) "${name(i)}, ${v.frame}프레임" else name(i)).setItems(show.map { "${it.first}   ${it.second}" }.toTypedArray()) { _, k ->
            s.askNumber(show[k].first, show[k].second, -10000, 10000) { n -> edit { show[k].third(n) } }
        }.show()
    }

    /** 작거나 가려진 부위도 고를 수 있는 목록 */
    private fun parts() {
        val all = (1 until a.mamodel.n).filter { a.mamodel.parts[it][2] in 0 until a.imgcut.n && a.imgcut.cuts[a.mamodel.parts[it][2]].let { c -> c[2] > 3 && c[3] > 3 } }
        s.grid("부위 고르기", all.map { i -> CustomStudio.Pick(name(i) + if (a.mamodel.parts[i][1] < 0) "\n지운 부위" else "", { look.cut(a.mamodel.parts[i][2]) }, i) }) { x ->
            val i = x as Int
            if (a.mamodel.parts[i][1] < 0) s.ask("지운 부위예요. 다시 보이게 할까요?", "되살리기") { edit { a.mamodel.parts[i][1] = 0; v.sel = i } } else v.sel = i
        }
    }

    private fun grow(x: Int, k: Float): Int {
        val n = Math.round(x * k)
        return if (n != x) n else if (k > 1) x + (if (x < 0) -1 else 1) else if (abs(x) > 1) x - (if (x < 0) -1 else 1) else x
    }
}
