package com.mandarin.bcu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.graphics.PathParser
import com.mandarin.bcu.androidutil.fakeandroid.CVGraphics
import common.system.P
import common.util.anim.AnimU

/** 이 앱을 위해 새로 그린 몬스터와 장식, 그림 도구. 한 줄은 "채움색|선 굵기|경로", o는 원(x y 반지름) */
object PadArt {
    class Art(val name: String, val w: Int, val h: Int, val lines: String)

    /** at: 0 머리 위, 1 얼굴, 2 등 뒤, 3 손 */
    class Deco(val art: Art, val at: Int, val size: Float)

    class Monster(val art: Art, val height: Int, val hp: Int, val atk: Int, val speed: Int, val range: Int, val area: Boolean,
                  val trait: Int, val proc: String, val info: String)

    // ART-BEGIN
    val MONSTERS = listOf(
        Monster(Art("말랑 슬라임", 200, 200, """
#7BE08A|7|M14 184 C6 112 48 46 100 46 C152 46 194 112 186 184 C150 194 50 194 14 184 Z
-|7#FFFFFF|M46 112 C50 92 62 78 78 72
#1B1B1B|0|o 112 122 10
#1B1B1B|0|o 156 122 10
#D94B5B|6|M116 146 Q134 172 152 146 Z
"""), 110, 400, 30, 8, 130, false, 1, "REVIVE", "쓰러져도 한 번 되살아나요"),
        Monster(Art("외눈 구름", 220, 200, """
#FFD43B|7|M96 146 L72 178 L94 176 L82 198 L122 166 L100 168 L114 146 Z
#CFE3FF|7|M52 152 C14 152 6 106 40 96 C36 52 88 34 112 60 C146 32 196 58 184 98 C218 108 210 152 176 152 Z
#FFFFFF|6|o 128 102 32
#1B1B1B|0|o 140 104 14
#FFFFFF|0|o 145 98 5
-|7|M92 70 L160 58
"""), 150, 900, 120, 6, 320, true, 1, "SLOW", "번개로 상대를 느리게 해요"),
        Monster(Art("선인장 무사", 200, 240, """
#5DBB63|7|M58 130 H36 C18 130 14 116 14 100 V84 C14 68 38 68 38 84 V104 H58 Z
#5DBB63|7|M142 150 H166 C184 150 188 136 188 120 V104 C188 88 164 88 164 104 V124 H142 Z
#5DBB63|7|M56 226 V74 C56 6 146 6 146 74 V226 Z
#E2483D|6|M54 66 H148 V86 H54 Z
#E2483D|6|M56 70 L24 56 L30 78 L20 92 L56 84 Z
-|6|M92 104 L112 112 M146 104 L128 112
#1B1B1B|0|o 106 124 8
#1B1B1B|0|o 134 124 8
-|6|M108 148 H134
-|5|M76 112 V122 M74 160 V170 M96 178 V188 M124 172 V182 M80 200 V210 M112 206 V216
"""), 190, 3500, 260, 5, 160, false, 0, "KB", "때리면 상대를 밀어내요"),
        Monster(Art("폭탄 호박", 200, 200, """
-|8#7A4A21|M100 44 C100 22 118 18 132 26
#FFD43B|5|M138 6 L144 20 L158 22 L147 32 L150 46 L137 38 L124 44 L129 30 L119 20 L133 19 Z
#FF9438|7|M100 48 C140 34 192 60 190 118 C188 172 150 194 100 188 C50 194 12 172 10 118 C8 60 60 34 100 48 Z
-|5#CF5F14|M72 52 C48 90 48 148 72 184 M100 50 V186 M130 52 C154 90 154 148 130 184
#2B1B12|0|M70 92 L104 112 L76 122 Z
#2B1B12|0|M172 92 L138 112 L166 122 Z
#2B1B12|0|M70 140 L88 148 L102 138 L118 148 L132 138 L150 148 L168 138 C158 176 84 176 70 140 Z
"""), 140, 700, 1500, 14, 110, true, 7, "VOLC", "부딪히면 열파가 터져요"),
        Monster(Art("꼬마 드래곤", 240, 220, """
#3FA796|7|M62 172 C28 176 14 154 12 128 C30 142 44 138 60 134 Z
#FFB84D|7|M96 104 C70 60 40 52 16 60 C34 72 34 82 32 96 C48 90 58 96 62 108 C74 102 84 108 90 124 Z
#4FC3B0|7|M66 206 C44 150 78 104 124 104 C170 104 184 150 170 206 Z
#FFF0C2|5|M118 204 C104 164 126 132 152 136 C170 150 172 180 164 204 Z
#FFF0C2|6|M120 42 L112 10 L138 32 Z
#FFF0C2|6|M156 34 L164 6 L178 36 Z
#4FC3B0|7|M104 82 C100 38 142 24 174 36 C196 44 206 58 224 66 C234 80 226 100 204 104 C170 116 112 118 104 82 Z
#FFFFFF|5|o 162 62 13
#1B1B1B|0|o 167 63 6
#1B1B1B|0|o 214 74 4
-|6|M172 94 C190 96 206 92 218 86
#FFFFFF|4|M184 94 L190 106 L197 92 Z
"""), 180, 6000, 500, 9, 280, true, 1, "BURROW", "땅속으로 숨어 다가와요"),
        Monster(Art("버섯 괴물", 200, 210, """
#F3E2C0|7|M62 108 C60 150 50 178 56 200 H146 C152 178 142 150 140 108 Z
#E2483D|7|M8 112 C4 48 52 10 102 10 C152 10 198 48 192 112 C140 126 60 126 8 112 Z
#FFFFFF|5|o 58 62 17
#FFFFFF|5|o 118 40 14
#FFFFFF|5|o 156 82 15
#1B1B1B|0|o 104 142 8
#1B1B1B|0|o 134 142 8
-|6|M108 170 Q120 158 132 170
"""), 150, 1800, 90, 5, 150, true, 0, "POIATK", "독으로 체력을 깎아요"),
        Monster(Art("깡통 로봇", 200, 230, """
-|7|M100 40 V16
#E2483D|6|o 100 14 9
#8E9AAF|7|M34 118 H12 V168 H34 Z
#8E9AAF|7|M166 118 H188 V168 H166 Z
#8E9AAF|7|M58 196 H88 V222 H50 Z
#8E9AAF|7|M112 196 H142 L150 222 H112 Z
#C3CCDA|7|M34 52 C34 32 166 32 166 52 V188 C166 206 34 206 34 188 Z
#1B2A41|6|M64 72 H170 V112 H64 Z
#55E6FF|0|M96 84 H116 V100 H96 Z
#55E6FF|0|M134 84 H154 V100 H134 Z
-|5|M70 138 H146 M70 152 H146 M70 166 H146
"""), 190, 9000, 180, 4, 180, false, 3, "BARRIER", "단단한 방어막을 둘러요"),
        Monster(Art("찻잔 유령", 220, 220, """
#F4F6FB|7|M54 140 C40 60 72 14 116 14 C160 14 188 60 172 140 Z
#1B1B1B|0|M106 66 a9 13 0 1 0 18 0 a9 13 0 1 0 -18 0 Z
#1B1B1B|0|M144 66 a9 13 0 1 0 18 0 a9 13 0 1 0 -18 0 Z
#7A5CD6|5|M122 100 a12 10 0 1 0 24 0 a12 10 0 1 0 -24 0 Z
-|9|M40 150 C6 142 6 194 52 188
#A9D8F5|7|M34 130 H190 C190 176 168 208 112 208 C56 208 34 176 34 130 Z
-|6#FFFFFF|M58 152 C62 172 72 184 88 190
"""), 160, 2200, 350, 8, 400, false, 6, "CURSE", "저주로 능력을 막아요")
    )

    val DECOS = listOf(
        Deco(Art("왕관", 160, 110, """
#FFD43B|7|M14 100 L6 28 L46 58 L80 8 L114 58 L154 28 L146 100 Z
#E2483D|4|o 80 76 9
#5CC4F5|4|o 42 80 7
#5CC4F5|4|o 118 80 7
"""), 0, 0.7f),
        Deco(Art("산타 모자", 180, 140, """
#E2483D|7|M24 112 C30 40 84 4 130 22 C158 34 166 60 160 84 C146 66 134 62 126 66 L148 112 Z
#FFFFFF|6|M10 104 H166 V132 H10 Z
#FFFFFF|6|o 160 88 16
"""), 0, 0.9f),
        Deco(Art("도깨비 뿔", 180, 100, """
#FFF0C2|7|M12 94 C2 54 12 24 38 6 C36 40 50 66 66 94 Z
#FFF0C2|7|M168 94 C178 54 168 24 142 6 C144 40 130 66 114 94 Z
"""), 0, 0.85f),
        Deco(Art("리본", 160, 100, """
#FF8FB8|7|M80 50 L16 10 C2 34 2 66 16 90 Z
#FF8FB8|7|M80 50 L144 10 C158 34 158 66 144 90 Z
#FF6AA0|6|o 80 50 16
"""), 0, 0.5f),
        Deco(Art("꽃", 120, 120, """
#FF8FB8|5|o 60 26 20
#FF8FB8|5|o 94 50 20
#FF8FB8|5|o 82 92 20
#FF8FB8|5|o 38 92 20
#FF8FB8|5|o 26 50 20
#FFD43B|5|o 60 62 20
"""), 0, 0.35f),
        Deco(Art("선글라스", 180, 70, """
-|8|M8 18 H172
#1B1B1B|5|M12 16 H82 C84 66 16 66 12 16 Z
#1B1B1B|5|M98 16 H168 C168 66 98 66 98 16 Z
-|5#FFFFFF|M28 26 L42 44 M114 26 L128 44
"""), 1, 0.75f),
        Deco(Art("콧수염", 160, 70, """
#4A2E1B|5|M80 22 C60 4 36 14 32 34 C26 46 14 44 6 34 C12 64 54 70 80 42 C106 70 148 64 154 34 C146 44 134 46 128 34 C124 14 100 4 80 22 Z
"""), 1, 0.5f),
        Deco(Art("날개", 260, 150, """
#FFFFFF|7|M122 132 C84 134 30 116 8 20 C40 38 54 34 72 26 C78 50 92 54 108 50 C106 78 112 104 122 132 Z
#FFFFFF|7|M138 132 C176 134 230 116 252 20 C220 38 206 34 188 26 C182 50 168 54 152 50 C154 78 148 104 138 132 Z
"""), 2, 1.9f),
        Deco(Art("영웅 망토", 200, 200, """
#E2483D|7|M56 12 H144 C158 80 178 140 192 178 C170 194 152 176 134 190 C116 200 98 178 78 192 C56 200 40 178 8 184 C28 140 46 80 56 12 Z
"""), 2, 1.3f),
        Deco(Art("장난감 검", 60, 220, """
#DCE4F0|6|M20 138 V34 L30 8 L40 34 V138 Z
#FFD43B|6|M4 138 H56 V154 H4 Z
#7A4A21|6|M22 154 H38 V202 H22 Z
#FFD43B|5|o 30 206 9
"""), 3, 0.35f)
    )
    // ART-END

    val COLORS = listOf("빨강" to 0xFFFF6B5E, "주황" to 0xFFFFA64D, "노랑" to 0xFFFFE066, "초록" to 0xFF7EDB72, "하늘" to 0xFF7FD6FF, "파랑" to 0xFF6C95FF,
        "보라" to 0xFFB58CFF, "분홍" to 0xFFFFA3CB, "갈색" to 0xFFC08A5B, "회색" to 0xFFA8B0BF, "금색" to 0xFFFFCB3D, "그림자" to 0xFF50556B).map { it.first to it.second.toInt() }

    private fun circle(s: String): String {
        val (x, y, r) = s.trim().split(" ").map { it.toFloat() }
        return "M${x - r} $y a$r $r 0 1 0 ${2 * r} 0 a$r $r 0 1 0 ${-2 * r} 0 Z"
    }

    fun draw(a: Art, scale: Float, mirror: Boolean = false): Bitmap {
        val m = 6
        val b = Bitmap.createBitmap(((a.w + m * 2) * scale).toInt(), ((a.h + m * 2) * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        if (mirror) c.scale(-1f, 1f, b.width / 2f, 0f)
        c.scale(scale, scale)
        c.translate(m.toFloat(), m.toFloat())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        for (l in a.lines.trim().lines()) {
            val (fill, line, d) = l.split("|")
            val path = PathParser.createPathFromPathData(if (d.startsWith("o ")) circle(d.substring(2)) else d)
            if (fill != "-") { p.style = Paint.Style.FILL; p.color = Color.parseColor(fill); c.drawPath(path, p) }
            val w = line.substringBefore('#').toFloat()
            if (w > 0) {
                p.style = Paint.Style.STROKE
                p.strokeWidth = w
                p.color = if ('#' in line) Color.parseColor("#" + line.substringAfter('#')) else 0xFF1B1B1B.toInt()
                c.drawPath(path, p)
            }
        }
        return b
    }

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
