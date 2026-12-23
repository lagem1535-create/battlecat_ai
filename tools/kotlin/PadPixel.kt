package com.mandarin.bcu

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.mandarin.bcu.androidutil.StaticStore
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max

/** 왼쪽은 그림, 오른쪽(세로 화면은 아래)은 도구가 있는 전체 화면 편집 창 */
class PadEditor(private val s: PadScreen, title: String, canvas: View, below: View? = null) : Dialog(s, if (PadPrefs.light(s)) android.R.style.Theme_DeviceDefault_Light_NoActionBar else android.R.style.Theme_DeviceDefault_NoActionBar) {
    private val panel = LinearLayout(s).apply { orientation = LinearLayout.VERTICAL; setPadding(s.px(12f), 0, s.px(12f), s.px(24f)) }
    private val bar = LinearLayout(s).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(s.px(16f), s.px(8f), s.px(16f), s.px(8f)) }
    private var grid: GridLayout? = null

    init {
        val wide = s.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val body = LinearLayout(s).apply { orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL }
        val left = if (below == null) canvas else LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            addView(canvas, LinearLayout.LayoutParams(MATCH, 0, 1f))
            addView(below, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        body.addView(left, if (wide) LinearLayout.LayoutParams(0, MATCH, 1f) else LinearLayout.LayoutParams(MATCH, 0, 1.2f))
        val sc = ScrollView(s).apply { addView(panel) }
        body.addView(sc, if (wide) LinearLayout.LayoutParams(s.px(348f), MATCH) else LinearLayout.LayoutParams(MATCH, 0, 1f))
        bar.addView(s.text(title, 24f, s.attr(R.attr.TextPrimary), true), LinearLayout.LayoutParams(0, WRAP, 1f))
        setContentView(LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(s.attr(R.attr.backgroundPrimary))
            addView(bar, LinearLayout.LayoutParams(MATCH, s.px(76f)))
            addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f))
        })
        window?.setLayout(MATCH, MATCH)
    }

    fun top(label: String, main: Boolean, click: () -> Unit) = bar.addView(s.text(label, 18f, INK, true).apply {
        gravity = Gravity.CENTER
        setBackgroundResource(if (main) R.drawable.pad_btn_yellow else R.drawable.pad_btn_white)
        setPadding(s.px(20f), 0, s.px(20f), s.px(6f))
        isFocusable = true
        setOnClickListener { click() }
    }, LinearLayout.LayoutParams(WRAP, s.px(58f)).apply { marginStart = s.px(8f) })

    fun head(t: String): TextView {
        val v = s.text(t, 16f, s.orange, true).apply { setPadding(s.px(4f), s.px(14f), 0, s.px(6f)) }
        panel.addView(v)
        grid = GridLayout(s).apply { columnCount = 3 }
        panel.addView(grid)
        return v
    }

    fun add(v: View, h: Int = WRAP) = panel.addView(v, LinearLayout.LayoutParams(MATCH, h))

    /** 아이콘과 짧은 이름이 있는 네모 버튼 */
    fun tool(icon: Int, label: String, click: (View) -> Unit): View {
        val v = LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.pad_card_bg)
            isFocusable = true
            contentDescription = label
            addView(ImageView(s).apply { setImageResource(icon); imageTintList = ColorStateList.valueOf(s.attr(R.attr.TextPrimary)) }, LinearLayout.LayoutParams(s.px(28f), s.px(28f)))
            addView(s.text(label, 13f, s.attr(R.attr.TextPrimary), true).apply { maxLines = 1; gravity = Gravity.CENTER })
            setOnClickListener { click(this) }
        }
        grid!!.addView(v, GridLayout.LayoutParams().apply { width = s.px(102f); height = s.px(72f); setMargins(s.px(3f), s.px(3f), s.px(3f), s.px(3f)) })
        return v
    }

    fun mark(v: View, on: Boolean) {
        v.setBackgroundResource(if (on) R.drawable.pad_btn_yellow else R.drawable.pad_card_bg)
        ((v as LinearLayout).getChildAt(0) as ImageView).imageTintList = ColorStateList.valueOf(if (on) INK else s.attr(R.attr.TextPrimary))
        (v.getChildAt(1) as TextView).setTextColor(if (on) INK else s.attr(R.attr.TextPrimary))
    }

    fun swatch(color: Int, name: String, click: () -> Unit) {
        grid!!.columnCount = 6
        grid!!.addView(object : View(s) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: Canvas) {
                p.color = INK
                c.drawCircle(width / 2f, height / 2f, width * 0.44f, p)
                p.color = color
                c.drawCircle(width / 2f, height / 2f, width * 0.37f, p)
            }
        }.apply { contentDescription = name; isFocusable = true; setOnClickListener { click() } },
            GridLayout.LayoutParams().apply { width = s.px(50f); height = s.px(50f); setMargins(s.px(2f), s.px(2f), s.px(2f), s.px(2f)) })
    }

    fun bar(label: String, value: Int, min: Int, max: Int, set: (Int) -> Unit): SeekBar {
        val t = s.text("$label $value", 15f, s.attr(R.attr.TextPrimary), true)
        val b = SeekBar(s).apply {
            this.max = max - min
            progress = value - min
            contentDescription = label
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(x: SeekBar?, p: Int, user: Boolean) { t.text = "$label ${p + min}"; if (user) set(p + min) }
                override fun onStartTrackingTouch(x: SeekBar?) {}
                override fun onStopTrackingTouch(x: SeekBar?) {}
            })
        }
        add(t)
        add(b, s.px(44f))
        return b
    }

    companion object {
        const val INK = 0xFF1B1B1B.toInt()
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}

/** 점 하나씩 그리는 판. 한 손가락은 그리기, 두 손가락은 확대와 이동 */
class PixelView(c: Context, src: Bitmap) : View(c) {
    enum class Tool { PEN, ERASE, FILL, PICK, LINE, BOX, LASSO }

    var bit: Bitmap = src.copy(Bitmap.Config.ARGB_8888, true)
        private set
    var tool = Tool.PEN
    var color = 0xFF1B1B1B.toInt()
    var size = 1
    var mirror = false
        set(v) { field = v; invalidate() }
    var grid = true
        set(v) { field = v; invalidate() }
    var onPick: ((Int) -> Unit)? = null

    /** 둘러 그린 선 */
    val lasso = android.graphics.Path()
    var hasLasso = false
        private set
    private val undo = ArrayDeque<Bitmap>()
    private val redo = ArrayDeque<Bitmap>()
    private var zoom = 0f
    private var ox = 0f
    private var oy = 0f
    private val p = Paint()
    private var lx = 0
    private var ly = 0
    private var sx = 0
    private var sy = 0
    private var drawing = false
    private var pinch = 0f
    private var mx = 0f
    private var my = 0f

    fun fit() {
        if (width == 0) return
        zoom = minOf(width * 0.9f / bit.width, height * 0.9f / bit.height)
        ox = (width - bit.width * zoom) / 2
        oy = (height - bit.height * zoom) / 2
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, a: Int, b: Int) = fit()

    private fun keep() {
        undo.addLast(bit.copy(Bitmap.Config.ARGB_8888, true))
        if (undo.size > 60) undo.removeFirst()
        redo.clear()
    }

    private fun swap(from: ArrayDeque<Bitmap>, to: ArrayDeque<Bitmap>) {
        val b = from.removeLastOrNull() ?: return
        to.addLast(bit)
        val same = b.width == bit.width && b.height == bit.height
        bit = b
        if (same) invalidate() else fit()
    }

    fun undo() = swap(undo, redo)
    fun redo() = swap(redo, undo)

    fun change(f: (Bitmap) -> Bitmap) {
        keep()
        val b = f(bit)
        val same = b.width == bit.width && b.height == bit.height
        bit = b
        if (same) invalidate() else fit()
    }

    private fun dot(x: Int, y: Int) {
        val c = if (tool == Tool.ERASE) 0 else color
        val from = -(size - 1) / 2
        for (j in 0 until size) for (i in 0 until size) {
            val a = x + from + i
            val b = y + from + j
            if (b !in 0 until bit.height) continue
            if (a in 0 until bit.width) bit.setPixel(a, b, c)
            val m = bit.width - 1 - a
            if (mirror && m in 0 until bit.width) bit.setPixel(m, b, c)
        }
    }

    private fun line(x0: Int, y0: Int, x1: Int, y1: Int) {
        val n = max(abs(x1 - x0), abs(y1 - y0))
        for (i in 0..n) dot(if (n == 0) x0 else Math.round(x0 + (x1 - x0) * i / n.toFloat()), if (n == 0) y0 else Math.round(y0 + (y1 - y0) * i / n.toFloat()))
    }

    private fun fill(x: Int, y: Int) {
        val w = bit.width
        val h = bit.height
        if (x !in 0 until w || y !in 0 until h) return
        val px = IntArray(w * h)
        bit.getPixels(px, 0, w, 0, 0, w, h)
        val old = px[y * w + x]
        if (old == color) return
        fun near(v: Int) = if (old ushr 24 < 16) v ushr 24 < 16 else abs(Color.alpha(v) - Color.alpha(old)) + abs(Color.red(v) - Color.red(old)) + abs(Color.green(v) - Color.green(old)) + abs(Color.blue(v) - Color.blue(old)) < 72
        val seen = BooleanArray(w * h)
        val q = IntArray(w * h)
        var a = 0
        var b = 1
        q[0] = y * w + x
        seen[q[0]] = true
        while (a < b) {
            val i = q[a++]
            px[i] = color
            val cx = i % w
            fun go(k: Int, ok: Boolean) { if (ok && !seen[k] && near(px[k])) { seen[k] = true; q[b++] = k } }
            go(i - 1, cx > 0); go(i + 1, cx < w - 1); go(i - w, i >= w); go(i + w, i < w * (h - 1))
        }
        bit.setPixels(px, 0, w, 0, 0, w, h)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = floor((e.x - ox) / zoom).toInt()
        val y = floor((e.y - oy) / zoom).toInt()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (tool == Tool.PICK) {
                    if (x in 0 until bit.width && y in 0 until bit.height) bit.getPixel(x, y).let { if (it ushr 24 > 0) onPick?.invoke(it) }
                    return true
                }
                if (tool == Tool.LASSO) {
                    lasso.reset()
                    lasso.moveTo((e.x - ox) / zoom, (e.y - oy) / zoom)
                    hasLasso = true
                    drawing = true
                    invalidate()
                    return true
                }
                keep()
                drawing = true
                lx = x; ly = y; sx = x; sy = y
                if (tool == Tool.FILL) { fill(x, y); drawing = false } else if (tool != Tool.LINE && tool != Tool.BOX) dot(x, y)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // 두 번째 손가락이 닿으면 그리던 것을 취소하고 화면을 옮김
                if (drawing && tool == Tool.LASSO) { lasso.reset(); hasLasso = false; drawing = false }
                if (drawing) { undo.removeLastOrNull()?.let { bit = it }; drawing = false }
                start2(e)
            }
            MotionEvent.ACTION_MOVE -> if (e.pointerCount > 1) {
                val d = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)).coerceAtLeast(1f)
                val cx = (e.getX(0) + e.getX(1)) / 2
                val cy = (e.getY(0) + e.getY(1)) / 2
                val z = (zoom * d / pinch).coerceIn(0.2f, 200f)
                ox = cx - (mx - ox) * z / zoom
                oy = cy - (my - oy) * z / zoom
                zoom = z; pinch = d; mx = cx; my = cy
            } else if (drawing && tool == Tool.LASSO) {
                for (k in 0 until e.historySize) lasso.lineTo((e.getHistoricalX(k) - ox) / zoom, (e.getHistoricalY(k) - oy) / zoom)
                lasso.lineTo((e.x - ox) / zoom, (e.y - oy) / zoom)
            } else if (drawing) {
                if (tool == Tool.PEN || tool == Tool.ERASE) line(lx, ly, x, y)
                lx = x; ly = y
            }
            MotionEvent.ACTION_UP -> if (drawing) {
                if (tool == Tool.LINE) line(sx, sy, x, y)
                if (tool == Tool.BOX) { line(sx, sy, x, sy); line(x, sy, x, y); line(x, y, sx, y); line(sx, y, sx, sy) }
                drawing = false
            }
            MotionEvent.ACTION_CANCEL -> drawing = false
        }
        invalidate()
        return true
    }

    private fun start2(e: MotionEvent) {
        pinch = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)).coerceAtLeast(1f)
        mx = (e.getX(0) + e.getX(1)) / 2
        my = (e.getY(0) + e.getY(1)) / 2
    }

    override fun onDraw(c: Canvas) {
        val r = RectF(ox, oy, ox + bit.width * zoom, oy + bit.height * zoom)
        c.save()
        c.clipRect(0, 0, width, height)
        p.color = 0xFFFFFFFF.toInt()
        c.drawRect(r, p)
        c.save()
        c.clipRect(r)
        // 투명한 곳은 바둑판으로 보임
        val k = 12f * resources.displayMetrics.density
        p.color = 0xFFDDE2EC.toInt()
        var j = 0
        var yy = maxOf(r.top, -k)
        while (yy < minOf(r.bottom, height.toFloat())) {
            var xx = r.left + (j % 2) * k
            while (xx < r.right) { c.drawRect(xx, yy, xx + k, yy + k, p); xx += 2 * k }
            yy += k; j++
        }
        c.restore()
        p.isFilterBitmap = false
        p.color = Color.BLACK
        c.drawBitmap(bit, Rect(0, 0, bit.width, bit.height), r, p)
        p.strokeWidth = 1f
        if (grid && zoom >= 7f * resources.displayMetrics.density) {
            p.color = 0x44505A70
            for (i in 0..bit.width) c.drawLine(ox + i * zoom, r.top, ox + i * zoom, r.bottom, p)
            for (i in 0..bit.height) c.drawLine(r.left, oy + i * zoom, r.right, oy + i * zoom, p)
        }
        p.color = 0xFFF2742B.toInt()
        p.strokeWidth = 2f * resources.displayMetrics.density
        if (mirror) c.drawLine(r.centerX(), r.top, r.centerX(), r.bottom, p)
        if (drawing && tool == Tool.LINE) c.drawLine(ox + (sx + .5f) * zoom, oy + (sy + .5f) * zoom, ox + (lx + .5f) * zoom, oy + (ly + .5f) * zoom, p)
        p.style = Paint.Style.STROKE
        if (drawing && tool == Tool.BOX) c.drawRect(ox + (minOf(sx, lx)) * zoom, oy + minOf(sy, ly) * zoom, ox + (maxOf(sx, lx) + 1) * zoom, oy + (maxOf(sy, ly) + 1) * zoom, p)
        c.drawRect(r, p)
        if (hasLasso) {
            val m = android.graphics.Matrix().apply { setScale(zoom, zoom); postTranslate(ox, oy) }
            val q = android.graphics.Path(lasso).apply { if (!drawing) close(); transform(m) }
            if (!drawing) { p.style = Paint.Style.FILL; p.color = 0x55F2742B; c.drawPath(q, p); p.style = Paint.Style.STROKE; p.color = 0xFFF2742B.toInt() }
            c.drawPath(q, p)
        }
        p.style = Paint.Style.FILL
        c.restore()
    }

    private fun mask(): Bitmap = Bitmap.createBitmap(bit.width, bit.height, Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawPath(android.graphics.Path(lasso).apply { close() }, Paint().apply { color = Color.BLACK })
    }

    companion object {
        /** 부위의 한 곳을 둘러 그려 떼어냄. done(둘러 그린 곳, 원래 자리에서 지울지) */
        fun cutOut(s: PadScreen, src: Bitmap, done: (Bitmap, Boolean) -> Unit) {
            val v = PixelView(s, src)
            v.tool = Tool.LASSO
            v.grid = false
            val d = PadEditor(s, "떼어내기", v)
            fun go(erase: Boolean) {
                if (!v.hasLasso) return StaticStore.showShortMessage(s, "떼어낼 곳을 손가락으로 둘러 그려 주세요")
                d.dismiss()
                done(v.mask(), erase)
            }
            d.top("닫기", false) { d.dismiss() }
            d.head("떼어낼 곳을 둘러 그리세요")
            d.tool(R.drawable.pad_cut, "떼어내기") { go(true) }
            d.tool(R.drawable.pad_front, "복사하기") { go(false) }
            d.tool(R.drawable.pad_box, "화면 맞춤") { v.fit() }
            d.add(s.text("귀, 꼬리, 눈처럼 따로 움직이고 싶은 곳을 한 바퀴 두르면 돼요.\n\n떼어내기: 원래 자리는 비워져요\n복사하기: 원래 그림은 그대로 두고 하나 더 만들어요\n\n두 손가락으로 화면을 키울 수 있어요", 15f, s.attr(R.attr.TextPrimary)).apply { setPadding(s.px(4f), s.px(12f), 0, 0) })
            d.show()
        }

        /** 픽셀 그림판을 엶. 크기를 바꿀 수 있는 것은 새 그림뿐 */
        fun open(s: PadScreen, title: String, src: Bitmap, sizable: Boolean, done: (Bitmap) -> Unit) {
            val v = PixelView(s, src)
            val d = PadEditor(s, title, v)
            d.top("되돌리기", false) { v.undo() }
            d.top("다시 하기", false) { v.redo() }
            d.top("완료", true) { d.dismiss(); done(v.bit) }

            d.head("도구")
            val tools = HashMap<Tool, View>()
            fun use(t: Tool) { v.tool = t; tools.forEach { (k, x) -> d.mark(x, k == t) } }
            listOf(Triple(Tool.PEN, R.drawable.pad_studio, "펜"), Triple(Tool.ERASE, R.drawable.pad_erase, "지우개"), Triple(Tool.FILL, R.drawable.pad_fill, "채우기"), Triple(Tool.PICK, R.drawable.pad_pick, "색 뽑기"),
                Triple(Tool.LINE, R.drawable.pad_line, "직선"), Triple(Tool.BOX, R.drawable.pad_box, "네모")).forEach { (t, i, n) -> tools[t] = d.tool(i, n) { use(t) } }
            d.tool(R.drawable.pad_mirror, "대칭") { v.mirror = !v.mirror; d.mark(it, v.mirror) }
            d.mark(d.tool(R.drawable.pad_lineup, "눈금") { v.grid = !v.grid; d.mark(it, v.grid) }, true)
            use(Tool.PEN)
            d.bar("펜 크기", 1, 1, 24) { v.size = it }

            val head = d.head("색")
            val hsv = floatArrayOf(0f, 0f, 0f)
            val bars = ArrayList<SeekBar>()
            fun show() { head.setBackgroundColor(v.color); head.setTextColor(if (Color.luminance(v.color) > 0.45f) Color.BLACK else Color.WHITE); head.text = String.format("지금 색  #%06X", v.color and 0xFFFFFF) }
            fun set(c: Int, move: Boolean = true) {
                v.color = c or (0xFF shl 24)
                if (move) {
                    Color.colorToHSV(c, hsv)
                    bars.forEachIndexed { i, b -> b.progress = if (i == 0) hsv[0].toInt() else (hsv[i] * 100).toInt() }
                }
                show()
                if (v.tool == Tool.ERASE || v.tool == Tool.PICK) use(Tool.PEN)
            }
            (listOf("검정" to 0xFF1B1B1B.toInt(), "하양" to -1, "진한 빨강" to 0xFFE2483D.toInt(), "진한 노랑" to 0xFFFFD43B.toInt(), "진한 초록" to 0xFF2E9E6B.toInt(), "진한 파랑" to 0xFF3B78E7.toInt()) + PadArt.COLORS)
                .forEach { (n, c) -> d.swatch(c, n) { set(c) } }
            bars += d.bar("색깔", 0, 0, 359) { hsv[0] = it.toFloat(); set(Color.HSVToColor(hsv), false) }
            bars += d.bar("진하기", 0, 0, 100) { hsv[1] = it / 100f; set(Color.HSVToColor(hsv), false) }
            bars += d.bar("밝기", 10, 0, 100) { hsv[2] = it / 100f; set(Color.HSVToColor(hsv), false) }
            v.onPick = { set(it) }
            set(v.color)

            d.head("그림 전체")
            fun draw(m: android.graphics.Matrix) = v.change { b -> Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(b, m, null) } }
            d.tool(R.drawable.pad_mirror, "뒤집기") { draw(android.graphics.Matrix().apply { setScale(-1f, 1f, v.bit.width / 2f, 0f) }) }
            d.tool(R.drawable.pad_left, "왼쪽 1칸") { draw(android.graphics.Matrix().apply { setTranslate(-1f, 0f) }) }
            d.tool(R.drawable.pad_right, "오른쪽 1칸") { draw(android.graphics.Matrix().apply { setTranslate(1f, 0f) }) }
            d.tool(R.drawable.pad_trash, "모두 지우기") { v.change { b -> Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888) } }
            d.tool(R.drawable.pad_up, "위 1칸") { draw(android.graphics.Matrix().apply { setTranslate(0f, -1f) }) }
            d.tool(R.drawable.pad_down, "아래 1칸") { draw(android.graphics.Matrix().apply { setTranslate(0f, 1f) }) }
            d.tool(R.drawable.pad_box, "화면 맞춤") { v.fit() }
            if (sizable) d.tool(R.drawable.pad_more, "크기") {
                s.askNumber("가로 픽셀", v.bit.width, 4, 256) { w -> s.askNumber("세로 픽셀", v.bit.height, 4, 256) { h ->
                    v.change { b -> Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(b, (w - b.width) / 2f, (h - b.height).toFloat(), null) } }
                } }
            }
            d.setCancelable(false)
            d.top("닫기", false) { s.ask("그린 것을 저장하지 않고 닫을까요?", "닫기") { d.dismiss() } }
            d.show()
        }
    }
}
