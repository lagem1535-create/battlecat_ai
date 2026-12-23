package com.mandarin.bcu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.mandarin.bcu.PixelArt.Px
import com.mandarin.bcu.androidutil.StaticStore
import com.mandarin.bcu.androidutil.fakeandroid.CVGraphics
import common.CommonStatic
import common.battle.BasisSet
import common.pack.UserProfile
import common.system.P
import common.util.anim.AnimU
import common.util.stage.MapColc
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** 냥시뮬 자료를 그려서 픽셀 엔진에 넘겨줌 */
class PixelSource(private val who: List<AnimU<*>>) : PixelArt.Source {
    private fun px(b: Bitmap) = IntArray(b.width * b.height).let { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height); Px(b.width, b.height, it) }

    private fun draw(w: Int, h: Int, f: (CVGraphics) -> Unit): Px {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cfg = CommonStatic.getConfig()
        val ref = cfg.ref
        cfg.ref = false
        try { f(CVGraphics(Canvas(b), Paint().apply { isFilterBitmap = true }, Paint(), false).apply { independent = true }) } finally { cfg.ref = ref }
        return px(b).also { b.recycle() }
    }

    override fun walker(who: Int, k: Float, w: Int, h: Int, scale: Float) = draw(w, h) { g ->
        val a = this.who[who]
        a.check()
        val e = a.getEAnim(AnimU.UType.WALK)
        e.setTime((k * e.len()).toInt().toFloat())
        e.draw(g, P(w / 2f, h.toFloat()), scale)
    }

    override fun back(id: Int, w: Int, h: Int, ground: Int) = draw(w, h) { g ->
        val bgs = UserProfile.getBCData().bgs
        val b = bgs.get(id.coerceIn(0, bgs.size() - 1)) ?: bgs.get(0)
        b.check()
        b.draw(g, P(w.toFloat(), h.toFloat()), 0, ground, ground.toDouble() / b.parts[0].height, h - ground + 1)
    }

    private fun image(v: common.system.VImg?): Px? = (v?.img?.bimg() as? Bitmap)?.let { px(it) }

    override fun castle(id: Int): Px {
        for (mc in MapColc.values()) for (m in mc.maps.list) for (s in m.list.list)
            if (s.castle != null && s.castle.id == id && s.castle.pack == common.pack.Identifier.DEF) try { image(s.castle.get().img)?.let { return it } } catch (e: Exception) { }
        return Px(1, 1)
    }

    override fun base(): Px {
        val o = Px(128, 384)
        val kind = try { BasisSet.current().sele.nyc } catch (e: Exception) { intArrayOf(0, 0, 0) }
        val all = CommonStatic.getBCAssets().main
        for ((part, y) in listOf(2 to 256, 0 to 128, 1 to 256)) image(all[part][kind[part].coerceIn(0, all[part].size - 1)])?.let { over(o, it, y) }
        return o
    }

    private fun over(to: Px, s: Px, y: Int) {
        for (j in 0 until minOf(s.h, to.h - y)) for (i in 0 until minOf(s.w, to.w)) {
            val c = s.d[j * s.w + i]
            if (c ushr 24 > 100) to.d[(y + j) * to.w + i] = c
        }
    }

    override fun count() = who.size
}

/** 픽셀 장면을 화면에 크게 보여 줌. 점 하나가 정확히 같은 크기로 보이게 정수배로 키움 */
abstract class SceneView(c: Context, a: AttributeSet?) : View(c, a) {
    private val p = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private var bit: Bitmap? = null
    private var zoom = 1
    private var start = 0L
    private var last = 0L
    private var made = 0

    @Volatile private var scene: PixelArt.Scene? = null

    protected open fun ready() = StaticStore.init
    protected open val tick = 66L
    protected abstract fun people(): List<AnimU<*>>
    protected abstract fun make(s: PixelSource, w: Int, h: Int): PixelArt.Scene
    protected abstract fun key(): String

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (w < 10 || h < 10 || !ready()) return
        zoom = maxOf(1, minOf((h / 266f).roundToInt(), w / 215))
        val lw = (w + zoom - 1) / zoom
        val lh = (h + zoom - 1) / zoom
        val me = ++made
        thread {
            // 시작 화면과 메뉴를 차례로 만듦
            synchronized(cache) { try {
                if (me != made) return@thread
                val who = people()
                val k = "${key()} $lw $lh ${who.joinToString { System.identityHashCode(it).toString() }}"
                val old = cache[javaClass.simpleName]
                if (old != null && old.first == k) scene = old.second
                else {
                    val src = PixelSource(who)
                    val s = make(src, lw, lh)
                    if (me != made) return@thread
                    scene = s
                    postInvalidate()
                    for (i in who.indices) if (me == made) try { s.add(src, i) } catch (e: Exception) { e.printStackTrace() }
                    if (me == made) cache[javaClass.simpleName] = k to s
                }
            } catch (e: Exception) { e.printStackTrace() } }
            postInvalidate()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        made++
    }

    override fun onDraw(c: Canvas) {
        val s = scene
        if (s == null) {
            c.drawColor(0xFFFFCB48.toInt())
            return
        }
        val now = SystemClock.uptimeMillis()
        if (start == 0L) start = now
        val b = bit?.takeIf { it.width == s.w && it.height == s.h } ?: Bitmap.createBitmap(s.w, s.h, Bitmap.Config.ARGB_8888).also { bit = it; last = 0L }
        if (now - last >= 60) {
            last = now
            s.frame((now - start) / 1000f)
            b.setPixels(s.out.d, 0, s.w, 0, 0, s.w, s.h)
        }
        c.drawBitmap(b, null, Rect(0, 0, s.w * zoom, s.h * zoom), p)
        if (isShown) postInvalidateDelayed(tick)
    }

    protected fun titleArt(): Px {
        val b = BitmapFactory.decodeResource(resources, R.drawable.pad_title, BitmapFactory.Options().apply { inScaled = false })
        val d = IntArray(b.width * b.height)
        b.getPixels(d, 0, b.width, 0, 0, b.width, b.height)
        return Px(b.width, b.height, d)
    }

    companion object {
        private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<String, PixelArt.Scene>>()

        fun lineup() = try { BasisSet.current().sele.lu.fs.flatMap { it.toList() }.filterNotNull().map { it.anim } } catch (e: Exception) { emptyList() }
        fun basic(vararg id: Int) = id.toList().mapNotNull { UserProfile.getBCData().units.get(it)?.forms?.get(0)?.anim }
    }
}

/** 시작 화면: 노을 산, 금빛 성, 줄지어 선 고양이들. 직접 만든 캐릭터와 편성도 섞여 나옴 */
class PadTitle @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : SceneView(c, a) {
    override fun people() = (basic(0) + PadDex.mine().map { it.anim }.takeLast(4) + lineup() + basic(1, 2, 4, 3)).distinct().take(10)
    override fun key() = "title"
    override fun make(s: PixelSource, w: Int, h: Int): PixelArt.Scene = PixelArt.Title(s, w, h, titleArt())
}

/** 자료를 읽는 동안의 화면 */
class PadSplash @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : SceneView(c, a) {
    override fun ready() = true

    // 자료를 읽는 일이 먼저이므로 천천히 움직임
    override val tick = 180L
    override fun people() = emptyList<AnimU<*>>()
    override fun key() = "splash"
    override fun make(s: PixelSource, w: Int, h: Int): PixelArt.Scene = PixelArt.Splash(w, h, titleArt())
}

/** 메뉴 화면: 전투 배경과 내 냥코성, 성 앞을 걷는 편성 */
class PadHome @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : SceneView(c, a) {
    private val prefs = PadPrefs(c)
    override fun people() = if (!prefs.homeCats) emptyList() else lineup().ifEmpty { basic(0, 1, 2, 4, 3) }.take(6)
    override fun key() = "menu ${prefs.homeBg} ${try { BasisSet.current().sele.nyc.joinToString() } catch (e: Exception) { "" }}"
    override fun make(s: PixelSource, w: Int, h: Int): PixelArt.Scene = PixelArt.Menu(s, w, h, prefs.homeBg, if (w > h) 0.4f else 0.1f, if (w > h) 72 else 52)
}
