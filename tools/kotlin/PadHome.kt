package com.mandarin.bcu

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.appcompat.widget.AppCompatTextView
import com.mandarin.bcu.androidutil.fakeandroid.CVGraphics
import common.system.P
import common.util.anim.AnimU
import common.util.anim.EAnimU

/** 픽셀 글꼴 도구. 글꼴의 점과 화면의 점이 딱 맞게 글자 크기를 12의 배수로 맞춤 */
object PixelFont {
    private var plain: android.graphics.Typeface? = null
    private var thick: android.graphics.Typeface? = null

    fun face(c: Context, bold: Boolean): android.graphics.Typeface? = try {
        if (bold) thick ?: androidx.core.content.res.ResourcesCompat.getFont(c, R.font.galmuri11_bold).also { thick = it }
        else plain ?: androidx.core.content.res.ResourcesCompat.getFont(c, R.font.galmuri11).also { plain = it }
    } catch (e: Exception) { null }

    fun size(c: Context, sp: Float): Float {
        val m = c.resources.displayMetrics
        return maxOf(12f, Math.round(sp * m.density * c.resources.configuration.fontScale / 12f) * 12f)
    }

    fun set(v: android.widget.TextView, sp: Float, bold: Boolean) {
        face(v.context, bold)?.let { v.typeface = it }
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size(v.context, sp))
        v.includeFontPadding = false
    }
}

/** 버튼과 제목에 쓰는 픽셀 글자 */
class PixelText @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : AppCompatTextView(c, a) {
    init { PixelFont.set(this, textSize / resources.displayMetrics.scaledDensity, true) }
}

/** 공방 미리보기: 걷는 모습, 누르면 공격 모습 */
class PadPreview(c: Context, private val src: common.util.anim.AnimU<*>) : View(c) {
    /** 모습을 고친 뒤 다시 읽음 */
    fun reload() { box = null; anim = null; broken = false; invalidate() }

    private val cv = CVGraphics(Canvas(), Paint().apply { isFilterBitmap = true }, Paint(), false)
    private var anim: EAnimU? = null
    /** 캐릭터가 차지할 크기. 뛰거나 돌 자리를 남길 때 줄임 */
    var fill = 1f

    /** 보여 줄 동작 */
    var type = AnimU.UType.WALK
        set(v) { field = v; anim = null; invalidate() }
    private var box: android.graphics.RectF? = null
    private var last = 0L
    private var broken = false

    init {
        contentDescription = "캐릭터 미리보기"
        setOnClickListener { type = when (type) { AnimU.UType.WALK -> AnimU.UType.ATK; AnimU.UType.ATK -> AnimU.UType.HB; AnimU.UType.SOUL -> AnimU.UType.SOUL; else -> AnimU.UType.WALK } }
    }

    override fun onDraw(c: Canvas) {
        if (broken) return
        try {
            val a = anim ?: run {
                src.check()
                if (box == null) box = PadArt.bounds(src) ?: android.graphics.RectF(-150f, -300f, 150f, 0f)
                src.getEAnim(type).also { anim = it }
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
            val z = minOf(height * 0.78f * fill / maxOf(r.height(), 1f), width * 0.7f * fill / maxOf(r.width(), 1f), 3f * resources.displayMetrics.density)
            try { a.draw(cv, P(width / 2f - r.centerX() * z, height * 0.92f - r.bottom * z), z) } finally { cfg.ref = ref; c.restore() }
        } catch (e: Exception) {
            e.printStackTrace()
            broken = true
        }
        if (isShown) postInvalidateDelayed(16)
    }
}
