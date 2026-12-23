package com.mandarin.bcu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import com.mandarin.bcu.androidutil.fakeandroid.FIBM
import common.util.anim.AnimCE
import common.util.anim.AnimU
import common.util.anim.PadMotion
import org.json.JSONObject
import java.io.File

/** 캐릭터 그림의 색과 부위 그림. 원래 그림을 따로 보관해서 색을 여러 번 바꿔도 망가지지 않음 */
class PadLook(c: Context, private val a: AnimCE) {
    private val dir = File(c.filesDir, "looks").apply { mkdirs() }
    private val key = "${a.id.pack}_${a.id.id}".replace(Regex("[^A-Za-z0-9_-]"), "_")
    private val png = File(dir, "$key.png")
    private val json = File(dir, "$key.json")

    fun forget() {
        png.delete()
        json.delete()
    }

    private fun sheet(): Bitmap = a.also { it.check() }.num.bimg() as Bitmap

    private fun original(): Bitmap {
        val o = if (png.exists()) BitmapFactory.decodeFile(png.path, BitmapFactory.Options().apply { inPremultiplied = true }) else null
        return o ?: sheet().copy(Bitmap.Config.ARGB_8888, false).also { keep(it) }
    }

    private fun keep(b: Bitmap) = png.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun state() = try { JSONObject(json.readText()) } catch (e: Exception) { JSONObject() }

    private fun rect(cut: Int, b: Bitmap): Rect {
        val r = a.imgcut.cuts[cut]
        return Rect(r[0], r[1], r[0] + r[2], r[1] + r[3]).apply { intersect(0, 0, b.width, b.height) }
    }

    /** 원래 그림에 몸 색과 부위 색을 다시 입힘. 장식은 몸 색에 물들지 않음 */
    private fun paint(o: Bitmap, st: JSONObject): Bitmap {
        val b = o.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(b)
        val body = st.optInt("body", 0)
        if (body != 0) PadArt.tint(c, o, Rect(0, 0, o.width, st.optInt("h", o.height)), body)
        // 몸에서 떼어낸 부위도 몸 색을 따라감
        if (body != 0) st.optJSONArray("own")?.let { m -> for (i in 0 until m.length()) PadArt.tint(c, o, rect(m.getInt(i), o), body) }
        st.optJSONObject("cuts")?.let { m -> m.keys().forEach { k -> PadArt.tint(c, o, rect(k.toInt(), o), m.getInt(k)) } }
        return b
    }

    private fun apply(o: Bitmap, st: JSONObject) {
        json.writeText(st.toString())
        a.setNum(FIBM.build(paint(o, st)))
    }

    /** 동작마다 마지막에 넣은 코드 */
    fun move(type: String): String? = state().optJSONObject("moves")?.optString(type)?.ifEmpty { null }

    fun move(type: String, code: String?) {
        val st = state()
        json.writeText(st.put("moves", (st.optJSONObject("moves") ?: JSONObject()).put(type, code ?: "")).toString())
    }

    /** 지금 입힌 몸 색. 없으면 0 */
    val color get() = state().optInt("body", 0)

    fun body(color: Int) {
        val o = original()
        apply(o, state().apply { put("body", color); remove("cuts") })
    }

    fun part(cut: Int, color: Int) {
        val o = original()
        val st = state()
        st.put("cuts", (st.optJSONObject("cuts") ?: JSONObject()).put(cut.toString(), color))
        apply(o, st)
    }

    /** 되돌리기에 쓸 지금 상태 */
    fun snapshot(): Pair<ByteArray, String> {
        original()
        return png.readBytes() to state().toString()
    }

    fun restore(x: Pair<ByteArray, String>) {
        png.writeBytes(x.first)
        apply(original(), JSONObject(x.second))
    }

    /** 큰 점으로 그린 그림은 점 하나가 여러 칸이므로 그 크기를 기억함 */
    fun unit(cut: Int) = state().optJSONObject("units")?.optInt(cut.toString(), 1) ?: 1

    fun setUnit(cut: Int, k: Int) {
        val st = state()
        json.writeText(st.put("units", (st.optJSONObject("units") ?: JSONObject()).put(cut.toString(), k)).toString())
    }

    private fun resize(b: Bitmap, w: Int, h: Int) = Bitmap.createScaledBitmap(b, maxOf(1, w), maxOf(1, h), false)

    /** 부위의 점들. 화면에 보이는 색 그대로 */
    fun pixels(cut: Int): Bitmap? = cut(cut)?.let { b -> unit(cut).let { k -> if (k == 1) b else resize(b, b.width / k, b.height / k) } }

    /** 고친 점들을 원래 자리에 그대로 넣음 */
    fun setPixels(cut: Int, n: Bitmap) {
        val o = original().copy(Bitmap.Config.ARGB_8888, true)
        val r = rect(cut, o)
        val b = if (n.width == r.width() && n.height == r.height()) n else resize(n, r.width(), r.height())
        val px = IntArray(r.width() * r.height())
        b.getPixels(px, 0, r.width(), 0, 0, r.width(), r.height())
        o.setPixels(px, 0, r.width(), r.left, r.top, r.width(), r.height())
        keep(o)
        val st = state()
        st.put("cuts", (st.optJSONObject("cuts") ?: JSONObject()).put(cut.toString(), 0))
        apply(o, st)
    }

    /** 부위 자리에 다른 그림을 맞춰 넣음 */
    fun replace(cut: Int, img: Bitmap) {
        val o = original().copy(Bitmap.Config.ARGB_8888, true)
        val r = rect(cut, o)
        val c = Canvas(o)
        c.drawRect(r, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        val s = minOf(r.width() / img.width.toFloat(), r.height() / img.height.toFloat())
        val w = (img.width * s).toInt().coerceAtLeast(1)
        val h = (img.height * s).toInt().coerceAtLeast(1)
        val x = r.left + (r.width() - w) / 2
        val y = r.top + (r.height() - h) / 2
        c.drawBitmap(img, null, Rect(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
        keep(o)
        val st = state()
        st.put("cuts", (st.optJSONObject("cuts") ?: JSONObject()).put(cut.toString(), 0))
        apply(o, st)
    }

    /** 다른 캐릭터의 그림 조각들을 시트 아래에 차곡차곡 넣음. 첫 조각의 그림 번호를 돌려줌 */
    fun bring(src: AnimU<*>, cuts: IntArray): Int {
        src.check()
        val from = src.num.bimg() as Bitmap
        val o = original()
        val st = state()
        if (!st.has("h")) st.put("h", o.height)
        val rs = cuts.map { k -> src.imgcut.cuts[k].let { r -> Rect(r[0], r[1], r[0] + maxOf(1, r[2]), r[1] + maxOf(1, r[3])) }.apply { if (!intersect(0, 0, from.width, from.height)) set(0, 0, 1, 1) } }
        val w = maxOf(o.width, rs.maxOf { it.width() } + 2)
        var x = 0
        var y = o.height + 2
        var row = 0
        val to = rs.map { r ->
            if (x + r.width() > w) { x = 0; y += row + 2; row = 0 }
            Rect(x, y, x + r.width(), y + r.height()).also { x += r.width() + 2; row = maxOf(row, r.height()) }
        }
        val n = Bitmap.createBitmap(w, y + row, Bitmap.Config.ARGB_8888)
        val c = Canvas(n)
        c.drawBitmap(o, 0f, 0f, null)
        rs.forEachIndexed { k, r -> c.drawBitmap(from, r, to[k], null) }
        keep(n)
        json.writeText(st.toString())
        a.setNum(FIBM.build(paint(n, st)))
        val ic = a.imgcut
        val first = ic.n
        ic.cuts = ic.cuts + to.map { intArrayOf(it.left, it.top, it.width(), it.height()) }
        ic.strs = ic.strs + cuts.map { k -> src.imgcut.strs.getOrElse(k) { "" } }
        ic.n = ic.cuts.size
        a.ICedited()
        return first
    }

    /** 둘러 그린 곳(mask)을 새 부위로 떼어냄. erase가 아니면 복사만 함 */
    fun split(i: Int, cut: Int, mask: Bitmap, erase: Boolean, ally: Boolean): Int {
        val o = original().copy(Bitmap.Config.ARGB_8888, true)
        val r = rect(cut, o)
        val w = r.width()
        val h = r.height()
        val m = IntArray(w * h).also { resize(mask, w, h).getPixels(it, 0, w, 0, 0, w, h) }
        val px = IntArray(w * h).also { o.getPixels(it, 0, w, r.left, r.top, w, h) }
        val box = Rect(w, h, 0, 0)
        for (k in px.indices) if (m[k] ushr 24 > 0 && px[k] ushr 24 > 0) box.union(k % w, k / w, k % w + 1, k / w + 1)
        require(box.width() in 1..w && box.left < box.right) { "둘러 그린 곳에 그림이 없어요" }
        val part = Bitmap.createBitmap(IntArray(box.width() * box.height()) { k ->
            val q = (box.top + k / box.width()) * w + box.left + k % box.width()
            if (m[q] ushr 24 > 0) px[q] else 0
        }, box.width(), box.height(), Bitmap.Config.ARGB_8888)
        if (erase) {
            for (k in px.indices) if (m[k] ushr 24 > 0) px[k] = 0
            o.setPixels(px, 0, w, r.left, r.top, w, h)
            keep(o)
        }
        val n = attach(part, "떼어낸 부위", i, 1, 1f, ally)
        PadCustom.seat(a, n, i, box.left, box.top)
        PadMotion.onlyWith(a, n, i, cut)
        val st = state()
        val c = a.mamodel.parts[n][2]
        val cuts = st.optJSONObject("cuts") ?: JSONObject()
        if (cuts.has(cut.toString())) st.put("cuts", cuts.put(c.toString(), cuts.getInt(cut.toString())))
        else st.put("own", (st.optJSONArray("own") ?: org.json.JSONArray()).put(c))
        val k = unit(cut)
        apply(original(), st)
        if (k > 1) setUnit(c, k)
        return n
    }

    /** 직접 그린 그림을 새 부위로 붙임. k는 점 하나의 크기 */
    fun add(b: Bitmap, k: Int, name: String, parent: Int, size: Float, ally: Boolean): Int {
        val i = attach(if (k == 1) b else resize(b, b.width * k, b.height * k), name, parent, 1, size, ally)
        if (k > 1) setUnit(a.mamodel.parts[i][2], k)
        return i
    }

    /** 그림을 시트 아래에 그려 넣고 몸에 붙임. 새 부위 번호를 돌려줌 */
    private fun attach(art: Bitmap, name: String, parent: Int, at: Int, size: Float, ally: Boolean): Int {
        val o = original()
        val st = state()
        if (!st.has("h")) st.put("h", o.height)
        val n = Bitmap.createBitmap(maxOf(o.width, art.width), o.height + art.height + 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(n)
        c.drawBitmap(o, 0f, 0f, null)
        c.drawBitmap(art, 0f, o.height + 2f, null)
        keep(n)
        json.writeText(st.toString())
        return PadCustom.addDeco(a, FIBM.build(paint(n, st)), 0, o.height + 2, art.width, art.height, name, parent, at, size, if (ally) -1 else 1)
    }

    /** 그림 조각 하나 */
    fun cut(cut: Int): Bitmap? = try {
        val b = sheet()
        val r = rect(cut, b)
        Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height())
    } catch (e: Exception) { null }

    companion object {
        /** 둘러 그린 곳만 잘라냄 */
        fun crop(b: Bitmap, mask: Bitmap): Bitmap? {
            val w = b.width
            val h = b.height
            val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
            val m = IntArray(w * h).also { mask.getPixels(it, 0, w, 0, 0, w, h) }
            val r = Rect(w, h, 0, 0)
            for (k in px.indices) if (m[k] ushr 24 > 0 && px[k] ushr 24 > 0) r.set(minOf(r.left, k % w), minOf(r.top, k / w), maxOf(r.right, k % w + 1), maxOf(r.bottom, k / w + 1)) else px[k] = 0
            return if (r.left >= r.right) null else Bitmap.createBitmap(Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888), r.left, r.top, r.width(), r.height())
        }
    }
}
