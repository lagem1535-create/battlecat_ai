package com.mandarin.bcu

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mandarin.bcu.androidutil.StaticStore
import common.battle.data.CustomEntity
import common.pack.PackData.UserPack
import common.pack.Source.Workspace
import common.pack.UserProfile
import common.util.Data
import common.util.anim.AnimU
import common.util.lang.MultiLangCont
import common.util.unit.Enemy
import common.util.unit.Form
import kotlin.random.Random

/** 도감과 뽑기가 함께 쓰는 캐릭터 목록과 기록 */
class PadDex(c: Context) {
    /** value는 Enemy 또는 Form. rank 6은 내가 만든 캐릭터 */
    class Item(val key: String, val name: String, val value: Any, val rank: Int) {
        val anim: AnimU<*> get() = if (value is Enemy) value.anim else (value as Form).anim
        val icon: Bitmap? get() = try {
            ((if (value is Enemy) anim.edi else anim.uni)?.img?.bimg() as? Bitmap)?.takeIf { !it.isRecycled }
        } catch (e: Exception) { null }
    }

    private val sp = c.getSharedPreferences("pad_dex", Context.MODE_PRIVATE)

    fun count(i: Item) = sp.getInt(i.key, 0)
    fun owned(i: Item) = i.rank == MINE || count(i) > 0
    fun reset() = sp.edit().clear().apply()

    /** 뽑기에서 내 캐릭터가 나올 확률(%) */
    var mineRate: Int
        get() = sp.getInt("rate", 30)
        set(v) = sp.edit().putInt("rate", v).apply()

    /** n번 뽑고 도감에 기록함. 두 번째 값은 처음 나왔는지 */
    fun draw(n: Int, onlyMine: Boolean): List<Pair<Item, Boolean>> {
        val own = mine()
        val base = base()
        val e = sp.edit()
        val seen = HashMap<String, Int>()
        val ans = List(n) {
            val i = if (own.isNotEmpty() && (onlyMine || Random.nextInt(100) < mineRate)) own.random()
            else {
                var r = Random.nextInt(100)
                val rank = RATES.first { r -= it.second; r < 0 }.first
                base.filter { it.rank == rank }.ifEmpty { base }.random()
            }
            val old = seen[i.key] ?: count(i)
            seen[i.key] = old + 1
            e.putInt(i.key, old + 1)
            i to (old == 0)
        }
        e.apply()
        return ans
    }

    companion object {
        const val MINE = 6
        val RANKS = listOf(2 to "레어", 3 to "슈퍼레어", 4 to "울트라슈퍼레어", 5 to "레전드레어", MINE to "내가 만든 캐릭터")
        val RATES = listOf(2 to 69, 3 to 25, 4 to 5, 5 to 1)
        fun rankName(r: Int) = RANKS.firstOrNull { it.first == r }?.second ?: ""
        fun rankColor(r: Int) = when (r) { 2 -> 0xFF5CC4F5; 3 -> 0xFFFF9438; 4 -> 0xFFE2483D; 5 -> 0xFFB58CFF; else -> 0xFF7ED957 }.toInt()

        private fun item(e: Enemy) = Item("e/${e.id.pack}/${e.id.id}", (MultiLangCont.get(e) ?: e.names.toString()).ifBlank { "적 ${e.id.id}" }, e, MINE)
        private fun item(f: Form, rank: Int) = Item("u/${f.uid.pack}/${f.uid.id}", (MultiLangCont.get(f) ?: f.names.toString()).ifBlank { "아군 ${Data.trio(f.uid.id)}" }, f, rank)

        private fun packs(): List<UserPack> = UserProfile.getUserPacks().filter { it.editable && it.source is Workspace }

        /** 내가 만든 적과 아군 */
        fun mine() = packs().flatMap { p -> p.units.list.map { item(it.forms[0], MINE) } + p.enemies.list.map { item(it) } }

        /** 원래 있던 아군 가운데 뽑기 등급이 있는 것 */
        fun base() = UserProfile.getBCData().units.list.filter { it.rarity in 2..5 }.map { item(it.forms[0], it.rarity) }

        fun find(key: String?): Item? = if (key == null) null else (mine() + base()).firstOrNull { it.key == key }
    }
}

/** 내 도감 */
class DexScreen : PadScreen() {
    private lateinit var dex: PadDex
    private var tab = PadDex.MINE

    override fun goBack() = finish()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dex = PadDex(this)
        setHead("내 도감")
        loadGame { build() }
    }

    override fun onRestart() {
        super.onRestart()
        if (StaticStore.init) build()
    }

    private fun build() {
        list.removeAllViews()
        val all = PadDex.mine() + PadDex.base()
        val got = all.count { dex.owned(it) }
        setHead("내 도감  $got / ${all.size}")

        val tabs = LinearLayout(this).apply { setPadding(0, px(8f), 0, px(12f)) }
        (listOf(PadDex.RANKS.last()) + PadDex.RANKS.dropLast(1)).forEach { (r, n) ->
            val some = all.filter { it.rank == r }
            tabs.addView(text("${n.removePrefix("내가 ").replace("울트라슈퍼레어", "울트라").replace("레전드레어", "레전드")}\n${some.count { dex.owned(it) }} / ${some.size}", 16f, if (r == tab) 0xFF1B1B1B.toInt() else attr(R.attr.TextPrimary), true).apply {
                gravity = Gravity.CENTER
                if (r == tab) setBackgroundResource(R.drawable.pad_btn_yellow) else setBackgroundResource(R.drawable.pad_card_bg)
                setPadding(0, px(8f), 0, px(14f))
                isFocusable = true
                setOnClickListener { tab = r; build() }
            }, LinearLayout.LayoutParams(0, px(76f), 1f).apply { marginStart = px(4f); marginEnd = px(4f) })
        }
        list.addView(tabs)

        val items = all.filter { it.rank == tab }
        if (items.isEmpty()) {
            section("아직 비어 있어요")
            row("커스텀 공방으로 가기", "캐릭터를 만들면 여기에 바로 들어와요", R.drawable.pad_studio) { startActivity(Intent(this, CustomStudio::class.java)) }
            return
        }
        val g = GridView(this).apply {
            numColumns = GridView.AUTO_FIT
            columnWidth = px(140f)
            verticalSpacing = px(8f)
            horizontalSpacing = px(8f)
        }
        g.adapter = object : BaseAdapter() {
            override fun getCount() = items.size
            override fun getItem(p: Int) = items[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, old: View?, parent: ViewGroup): View {
                val box = old as? LinearLayout ?: LinearLayout(this@DexScreen).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.pad_card_bg)
                    setPadding(px(8f), px(10f), px(8f), px(10f))
                    addView(ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }, LinearLayout.LayoutParams(px(110f), px(72f)))
                    addView(text("", 14f, this@DexScreen.attr(R.attr.TextPrimary), true).apply {
                        gravity = Gravity.CENTER
                        setLines(2)
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
                val i = items[p]
                val on = dex.owned(i)
                (box.getChildAt(0) as ImageView).apply {
                    setImageBitmap(i.icon)
                    // 아직 못 뽑은 캐릭터는 그림자로만 보여 줌
                    if (on) clearColorFilter() else setColorFilter(0xFF9AA3B5.toInt())
                }
                (box.getChildAt(1) as TextView).text = if (on) i.name else "?"
                return box
            }
        }
        g.setOnItemClickListener { _, _, p, _ -> if (dex.owned(items[p])) detail(items[p]) else StaticStore.showShortMessage(this, "뽑기에서 만날 수 있어요") }
        // 화면의 남은 높이를 모두 써서 목록만 스크롤
        val h = resources.displayMetrics.heightPixels - px(72f + 96f + 40f)
        list.addView(g, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h))
    }

    private fun detail(i: PadDex.Item) {
        val d = if (i.value is Enemy) i.value.de else (i.value as Form).du
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20f), px(8f), px(20f), 0)
            addView(PadPreview(context, i.anim), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(220f)))
            val n = dex.count(i)
            addView(text("${PadDex.rankName(i.rank)}${if (n > 0) ", ${n}번 뽑음" else ""}\n체력 ${d.hp}, 사거리 ${d.range}, 속도 ${d.speed}", 16f, this@DexScreen.attr(R.attr.TextPrimary)).apply { gravity = Gravity.CENTER })
        }
        val b: AlertDialog.Builder = dialog().setTitle(i.name).setView(box).setNegativeButton("닫기", null)
            .setPositiveButton("이걸로 새로 만들기") { _, _ -> startActivity(Intent(this, CustomStudio::class.java).putExtra("base", i.key)) }
        if (d is CustomEntity) b.setNeutralButton("고치기") { _, _ -> startActivity(Intent(this, CustomStudio::class.java).putExtra("open", i.key)) }
        b.show()
    }
}

/** 뽑기. 진짜 돈이나 재화는 쓰지 않음 */
class GachaScreen : PadScreen() {
    private lateinit var dex: PadDex
    private lateinit var stage: CapsuleView
    private var onlyMine = false

    override fun goBack() = finish()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dex = PadDex(this)
        setHead("뽑기")
        loadGame { build() }
    }

    private fun build() {
        list.removeAllViews()
        stage = CapsuleView(this)
        val h = (resources.displayMetrics.heightPixels - px(72f + 100f + 60f)).coerceIn(px(240f), px(520f))
        list.addView(stage, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h))

        val bar = LinearLayout(this)
        fun button(t: String, bg: Int, n: Int) = bar.addView(text(t, 24f, 0xFF1B1B1B.toInt(), true).apply {
            gravity = Gravity.CENTER
            setBackgroundResource(bg)
            setPadding(0, 0, 0, px(8f))
            isFocusable = true
            setOnClickListener {
                if (stage.busy) return@setOnClickListener
                if (onlyMine && PadDex.mine().isEmpty()) StaticStore.showShortMessage(context, "먼저 커스텀 공방에서 캐릭터를 만들어 주세요")
                else stage.play(dex.draw(n, onlyMine))
            }
        }, LinearLayout.LayoutParams(0, px(84f), 1f).apply { setMargins(px(6f), px(12f), px(6f), 0) })
        button("1번 뽑기", R.drawable.pad_btn_yellow, 1)
        button("10번 뽑기", R.drawable.pad_btn_pink, 10)
        list.addView(bar)

        section("뽑기 설정")
        switch("내가 만든 캐릭터만", "공방에서 만든 적과 아군만 나와요", onlyMine) { onlyMine = it }
        slide("내 캐릭터가 나올 확률", "만든 캐릭터가 없으면 적용되지 않아요", dex.mineRate, 0, 100, "%") { dex.mineRate = it }
        row("내 도감 보기", "뽑은 캐릭터가 모여 있어요", R.drawable.pad_dex) { startActivity(Intent(this, DexScreen::class.java)) }

        section("원래 캐릭터 확률")
        PadDex.RATES.forEach { (r, p) -> row(PadDex.rankName(r), "").text = "$p%" }

        section("안내")
        row("무료 뽑기예요", "진짜 돈이나 통조림을 쓰지 않아요. 뽑지 않은 캐릭터도 편성할 수 있어요")
        row("뽑기 기록 지우기", "도감에서 뽑은 기록만 지워요. 만든 캐릭터는 그대로 있어요") {
            ask("뽑기 기록을 모두 지울까요?", "지우기") { dex.reset(); build() }
        }
    }
}

/** 캡슐이 떨어져 흔들리다가 열리는 화면. 누르면 바로 결과로 넘어감 */
class CapsuleView(c: Context) : View(c) {
    private var got: List<Pair<PadDex.Item, Boolean>> = emptyList()
    private var icons: List<Bitmap?> = emptyList()
    private var start = 0L
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val d = resources.displayMetrics.density
    val busy get() = start != 0L && SystemClock.uptimeMillis() - start < OPEN

    fun play(items: List<Pair<PadDex.Item, Boolean>>) {
        got = items
        icons = items.map { (i, _) -> if (items.size == 1) PadArt.portrait(i.anim) ?: i.icon else i.icon }
        start = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!busy) return super.onTouchEvent(e)
        if (e.action == MotionEvent.ACTION_UP) { start = SystemClock.uptimeMillis() - OPEN; invalidate() }
        return true
    }

    private fun box(c: Canvas, r: RectF, round: Float, fill: Int, line: Float = 5f) {
        p.style = Paint.Style.FILL
        p.color = fill
        c.drawRoundRect(r, round, round, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = line * d
        p.color = INK
        c.drawRoundRect(r, round, round, p)
    }

    /** 위아래로 나뉜 캡슐. gap만큼 벌어짐 */
    private fun capsule(c: Canvas, x: Float, y: Float, r: Float, color: Int, gap: Float = 0f) {
        for (up in listOf(false, true)) {
            val o = RectF(x - r, y - r + (if (up) -gap else gap), x + r, y + r + (if (up) -gap else gap))
            p.style = Paint.Style.FILL
            p.color = if (up) color else Color.WHITE
            c.drawArc(o, if (up) 180f else 0f, 180f, true, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = maxOf(2f, r * 0.09f)
            p.color = INK
            c.drawArc(o, if (up) 180f else 0f, 180f, true, p)
        }
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, max: Float) {
        p.textSize = size
        p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        p.textAlign = Paint.Align.CENTER
        if (p.measureText(s) > max) p.textSize = size * max / p.measureText(s)
        p.strokeJoin = Paint.Join.ROUND
        p.style = Paint.Style.STROKE
        p.strokeWidth = p.textSize * 0.22f
        p.color = INK
        c.drawText(s, x, y, p)
        p.style = Paint.Style.FILL
        p.color = color
        c.drawText(s, x, y, p)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = SystemClock.uptimeMillis() - start
        val in3 = 3f * d
        box(c, RectF(in3, in3, w - in3, h - in3), 24f * d, 0xFF8FDDFF.toInt())
        c.save()
        c.clipRect(in3 * 2, in3 * 2, w - in3 * 2, h - in3 * 2)
        p.style = Paint.Style.FILL
        p.color = 0xFFBFE85B.toInt()
        c.drawRect(0f, h * 0.8f, w, h, p)
        if (start == 0L || t < OPEN) machine(c, w, h, if (start == 0L) -1L else t) else result(c, w, h, t - OPEN)
        c.restore()
        if (start != 0L && t < OPEN + 700) postInvalidateOnAnimation()
    }

    private fun machine(c: Canvas, w: Float, h: Float, t: Long) {
        val u = h / 106f
        val x = w * 0.5f
        val shake = if (t in 0..500) (Math.sin(t / 22.0) * u).toFloat() else 0f
        c.save()
        c.translate(shake - (if (t >= 0) 26 * u else 0f), 0f)
        // 귀가 달린 뽑기 기계
        val ear = android.graphics.Path().apply {
            moveTo(x - 24 * u, 20 * u); lineTo(x - 20 * u, 4 * u); lineTo(x - 7 * u, 14 * u)
            moveTo(x + 24 * u, 20 * u); lineTo(x + 20 * u, 4 * u); lineTo(x + 7 * u, 14 * u)
        }
        p.style = Paint.Style.FILL; p.color = 0xFFFFD43B.toInt(); c.drawPath(ear, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * u; p.strokeJoin = Paint.Join.ROUND; p.color = INK; c.drawPath(ear, p)
        box(c, RectF(x - 26 * u, 12 * u, x + 26 * u, 58 * u), 14 * u, 0xFFEAF8FF.toInt())
        CAPS.forEachIndexed { i, (cx, cy) -> capsule(c, x + cx * u, cy * u, 6f * u, PadDex.rankColor(2 + i % 5)) }
        box(c, RectF(x - 28 * u, 54 * u, x + 28 * u, 92 * u), 5 * u, 0xFFFFD43B.toInt())
        c.save()
        c.rotate(if (t in 0..500) t * 0.72f else 0f, x - 12 * u, 72 * u)
        box(c, RectF(x - 19 * u, 70 * u, x - 5 * u, 74 * u), 2 * u, Color.WHITE)
        c.restore()
        box(c, RectF(x + 4 * u, 64 * u, x + 22 * u, 86 * u), 3 * u, 0xFF4A3A20.toInt())
        c.restore()
        if (t < 0) {
            label(c, "무엇이 나올까요?", w * 0.5f, 101 * u, 6 * u, Color.WHITE, w * 0.8f)
            return
        }
        if (t < 500) return
        val best = got.maxOf { it.first.rank }
        val a = (t - 500) / 600f
        val big = 16 * u
        val cx = x + 32 * u
        if (a < 1f) {
            // 두 번 튀기며 떨어짐
            val y = if (a < 0.6f) -big + (72 * u + big) * (a / 0.6f) * (a / 0.6f) else 72 * u - Math.abs(Math.sin((a - 0.6) / 0.4 * Math.PI)).toFloat() * 14 * u
            capsule(c, cx, y, big, PadDex.rankColor(best))
        } else {
            val s = (t - 1100) / 700f
            c.save()
            c.rotate((Math.sin(s * 18.0) * 12 * (0.4 + s)).toFloat(), cx, 72 * u + big)
            capsule(c, cx, 72 * u, big, PadDex.rankColor(best), if (s > 0.8f) (s - 0.8f) * 5 * 6 * u else 0f)
            c.restore()
        }
    }

    private fun result(c: Canvas, w: Float, h: Float, t: Long) {
        val grow = (t / 350f).coerceAtMost(1f).let { 1 - (1 - it) * (1 - it) }
        val best = got.maxOf { it.first.rank }
        // 햇살 무늬
        p.style = Paint.Style.FILL
        p.color = PadDex.rankColor(best)
        c.drawColor(Color.WHITE)
        val o = RectF(w / 2 - w, h / 2 - w, w / 2 + w, h / 2 + w)
        for (i in 0 until 12) c.drawArc(o, i * 30f + t.coerceAtMost(700) * 0.02f, 15f, true, p)
        if (got.size == 1) {
            val (i, new) = got[0]
            icons[0]?.let { b ->
                val s = minOf(w * 0.6f / b.width, h * 0.52f / b.height) * grow
                c.drawBitmap(b, null, RectF(w / 2 - b.width * s / 2, h * 0.38f - b.height * s / 2, w / 2 + b.width * s / 2, h * 0.38f + b.height * s / 2), p)
            }
            label(c, i.name, w / 2, h * 0.8f, h * 0.1f, 0xFFFFD43B.toInt(), w * 0.9f)
            label(c, PadDex.rankName(i.rank) + if (new) ", 처음 나왔어요" else "", w / 2, h * 0.92f, h * 0.06f, Color.WHITE, w * 0.9f)
            return
        }
        val cols = 5
        val cw = w / cols * 0.94f
        val ch = h / 2 * 0.92f
        got.forEachIndexed { k, (i, new) ->
            val g = ((t - k * 40) / 250f).coerceIn(0f, 1f)
            if (g == 0f) return@forEachIndexed
            val x = w * 0.03f + cw * (k % cols + 0.5f)
            val y = h * 0.04f + ch * (k / cols + 0.5f)
            box(c, RectF(x - cw * 0.46f * g, y - ch * 0.46f * g, x + cw * 0.46f * g, y + ch * 0.46f * g), 12 * d, PadDex.rankColor(i.rank), 3f)
            if (g < 1f) return@forEachIndexed
            icons[k]?.let { b ->
                val s = minOf(cw * 0.8f / b.width, ch * 0.45f / b.height)
                p.color = Color.BLACK
                c.drawBitmap(b, null, RectF(x - b.width * s / 2, y - ch * 0.02f - b.height * s / 2, x + b.width * s / 2, y - ch * 0.02f + b.height * s / 2), p)
            }
            label(c, i.name, x, y + ch * 0.36f, ch * 0.11f, Color.WHITE, cw * 0.84f)
            if (new) label(c, "새로 나옴", x, y - ch * 0.32f, ch * 0.09f, 0xFFFFD43B.toInt(), cw * 0.8f)
        }
    }

    private companion object {
        const val OPEN = 1800L
        const val INK = 0xFF1B1B1B.toInt()
        val CAPS = listOf(-18f to 48f, -6f to 49f, 6f to 48f, 18f to 49f, -12f to 38f, 1f to 38f, 13f to 38f, -4f to 28f)
    }
}
