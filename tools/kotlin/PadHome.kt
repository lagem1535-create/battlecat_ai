package com.mandarin.bcu

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.appcompat.widget.AppCompatTextView
import com.mandarin.bcu.androidutil.StaticStore
import com.mandarin.bcu.androidutil.fakeandroid.CVGraphics
import common.battle.BasisSet
import common.pack.UserProfile
import common.system.P
import common.util.anim.AnimU
import common.util.anim.EAnimU
import common.util.pack.Background
import common.util.unit.Form
import kotlin.concurrent.thread

/** 검은 테두리가 있는 만화 느낌의 큰 글자 */
class OutlineText @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : AppCompatTextView(c, a) {
    override fun onDraw(canvas: Canvas) {
        val color = currentTextColor
        paint.strokeJoin = Paint.Join.ROUND
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = textSize * 0.22f
        paint.color = 0xFF1B1B1B.toInt()
        layout?.let {
            canvas.save()
            canvas.translate(compoundPaddingLeft.toFloat(), extendedPaddingTop.toFloat())
            it.draw(canvas)
            canvas.restore()
        }
        paint.style = Paint.Style.FILL
        paint.color = color
        super.onDraw(canvas)
    }
}

/** 첫 화면: 전투 배경 위를 편성한 고양이가 걸어 다님. 그림은 모두 기기에 받은 게임 자료에서 읽음 */
class PadHome @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    private class Walker(val anim: EAnimU, var x: Float, val speed: Float, val low: Float, var dir: Int = -1)

    private val prefs = PadPrefs(c)
    private var bg: Background? = null
    @Volatile private var walkers: List<Walker> = emptyList()
    private val cv = CVGraphics(Canvas(), Paint().apply { isFilterBitmap = true }, Paint(), false)
    private val flat = Paint()
    private var last = 0L
    private var broken = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!StaticStore.init) return
        thread {
            try {
                val bgs = UserProfile.getBCData().bgs
                val b = bgs.get(prefs.homeBg.coerceIn(0, bgs.size() - 1)) ?: bgs.get(0)
                b.check()
                bg = b
                if (prefs.homeCats) walkers = forms().mapIndexedNotNull { i, f ->
                    f.anim.check()
                    f.getEAnim(AnimU.UType.WALK)?.let { Walker(it, 0.36f + i * 0.14f, 0.018f + (i * 7 % 5) * 0.004f, (i * 3 % 4) * 0.012f) }
                }
            } catch (e: Exception) { e.printStackTrace() }
            postInvalidate()
        }
    }

    private fun forms(): List<Form> {
        val mine = try { BasisSet.current().sele.lu.fs.flatMap { it.toList() }.filterNotNull().take(5) } catch (e: Exception) { emptyList() }
        return mine.ifEmpty { (0..4).mapNotNull { UserProfile.getBCData().units.get(it)?.forms?.get(0) } }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val ground = h * 0.54f
        val b = bg
        if (b == null || broken) {
            c.drawColor(0xFF8FDDFF.toInt())
            flat.color = 0xFF9BD84A.toInt()
            c.drawRect(0f, ground - h * 0.1f, w, h, flat)
            flat.color = 0xFF8A5A33.toInt()
            c.drawRect(0f, ground + h * 0.05f, w, h, flat)
            return
        }
        try {
            val siz = ground / (b.parts[0].height * 1.12f)
            cv.setCanvas(c)
            b.draw(cv, P(w, h), 0, (ground + h * 0.05f).toInt(), siz.toDouble(), (h * 0.41f).toInt() + 1)
            val now = SystemClock.uptimeMillis()
            val step = now - last >= 33
            if (step) last = now
            for (k in walkers) {
                if (step) {
                    k.anim.update(true)
                    k.x += k.dir * k.speed / 30f
                    // 메뉴 버튼 뒤로 숨지 않게 끝에서 돌아섬
                    val edge = if (w > h) 0.34f else 0.08f
                    if (k.x < edge) k.dir = 1
                    if (k.x > 0.94f) k.dir = -1
                }
                val t = cv.transform
                // 엔진의 위치 표시선(빨간 선)은 첫 화면에서 끔
                val cfg = common.CommonStatic.getConfig()
                val ref = cfg.ref
                cfg.ref = false
                cv.translate(k.x * w, ground + k.low * h)
                if (k.dir > 0) cv.scale(-1f, 1f)
                try { k.anim.draw(cv, P(0f, 0f), siz * 0.9f) } finally { cfg.ref = ref }
                cv.transform = t
            }
        } catch (e: Exception) {
            e.printStackTrace()
            broken = true
        }
        if (walkers.isNotEmpty() && isShown) postInvalidateDelayed(16)
    }
}

/** 공방 미리보기: 걷는 모습, 누르면 공격 모습 */
class PadPreview(c: Context, private val src: common.util.anim.AnimU<*>) : View(c) {
    /** 모습을 고친 뒤 다시 읽음 */
    fun reload() { box = null; anim = null; broken = false; invalidate() }

    private val cv = CVGraphics(Canvas(), Paint().apply { isFilterBitmap = true }, Paint(), false)
    private var anim: EAnimU? = null
    private var attack = false
    private var box: android.graphics.RectF? = null
    private var last = 0L
    private var broken = false

    init {
        contentDescription = "캐릭터 미리보기"
        setOnClickListener { attack = !attack; anim = null; invalidate() }
    }

    override fun onDraw(c: Canvas) {
        if (broken) return
        try {
            val a = anim ?: run {
                src.check()
                if (box == null) box = PadArt.bounds(src) ?: android.graphics.RectF(-150f, -300f, 150f, 0f)
                src.getEAnim(if (attack) AnimU.UType.ATK else AnimU.UType.WALK).also { anim = it }
            }
            val now = SystemClock.uptimeMillis()
            if (now - last >= 33 && hasWindowFocus()) { last = now; a.update(true) }
            cv.setCanvas(c)
            val cfg = common.CommonStatic.getConfig()
            val ref = cfg.ref
            cfg.ref = false
            c.save()
            c.clipRect(0, 0, width, height)
            val r = box!!
            val z = minOf(height * 0.78f / maxOf(r.height(), 1f), width * 0.7f / maxOf(r.width(), 1f), 3f * resources.displayMetrics.density)
            try { a.draw(cv, P(width / 2f - r.centerX() * z, height * 0.92f - r.bottom * z), z) } finally { cfg.ref = ref; c.restore() }
        } catch (e: Exception) {
            e.printStackTrace()
            broken = true
        }
        if (isShown) postInvalidateDelayed(16)
    }
}
