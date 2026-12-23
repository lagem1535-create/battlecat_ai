package com.mandarin.bcu

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.mandarin.bcu.androidutil.StaticStore
import com.mandarin.bcu.androidutil.battle.BattleView
import common.io.json.JsonEncoder
import common.util.lang.MultiLangCont
import common.util.stage.EStage
import common.util.stage.MapColc
import common.util.stage.Stage
import common.util.stage.StageMap

/** 깬 스테이지 기록. 별마다 따로 남기고, 배율을 낮춰서 깬 것은 따로 표시함 */
object PadClear {
    private const val EASY = 8

    private fun sp(c: Context) = c.getSharedPreferences("pad_clear", Context.MODE_PRIVATE)

    /** 아래 여덟 자리는 별마다 깼는지, 위 여덟 자리는 배율을 낮춰서 깼는지 */
    fun of(c: Context, s: Stage) = sp(c).getInt(s.id.toString(), 0)

    fun name(s: Stage) = (MultiLangCont.get(s) ?: s.names.toString()).ifBlank { "스테이지 ${s.id.id + 1}" }
    fun name(m: StageMap) = (MultiLangCont.get(m) ?: m.names.toString()).ifBlank { "맵 ${m.id.id + 1}" }

    /** 목록에 붙이는 글. 못 깼으면 빈 글 */
    @JvmStatic
    fun mark(c: Context, s: Stage): String {
        val v = of(c, s)
        if (v == 0) return ""
        val n = s.cont.stars.size
        val done = (0 until n).count { v shr it and 1 == 1 }
        return if (done == 0) "쉽게 깸" else if (n > 1) "깸 (별 $done/$n)" else "깸"
    }

    fun done(c: Context, m: StageMap) = m.list.list.count { of(c, it) != 0 }

    @JvmStatic
    fun mark(c: Context, m: StageMap): String {
        val d = done(c, m)
        return if (d == 0) "" else if (d >= m.list.size()) "모두 깸" else "$d/${m.list.size()} 깸"
    }

    /** 이겼을 때. 기록하고, 같은 맵에 다음 스테이지가 있으면 바로 갈 수 있는 단추를 띄움 */
    @JvmStatic
    fun won(a: BattleSimulation, v: BattleView) {
        val s = v.painter.bf.sb.st
        val star = v.painter.bf.sb.est.star.coerceIn(0, EASY - 1)
        if (PadCustom.isTrial(s)) return
        // 다시보기에서 이어 한 전투는 처음부터 한 것이 아니므로 기록하지 않음
        if (!a.intent.getBooleanExtra("took", false)) {
            val easy = EStage.padHp < 1f || EStage.padAtk < 1f
            sp(a).edit().putInt(s.id.toString(), of(a, s) or (1 shl if (easy) star + EASY else star)).apply()
        }
        val l = s.cont.list.list
        val next = l.getOrNull(l.indexOf(s) + 1)?.takeIf { !PadCustom.isTrial(it) } ?: return
        val b = TextView(a).apply {
            text = "다음 스테이지: ${name(next)}"
            PixelFont.set(this, 18f, true)
            setTextColor(0xFF1B1B1B.toInt())
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.pad_btn_yellow)
            val p = StaticStore.dptopx(16f, a)
            setPadding(p, p / 2, p, p * 3 / 4)
            isFocusable = true
            setOnClickListener { isEnabled = false; v.reopenStage(next, false) }
        }
        a.addContentView(b, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = StaticStore.dptopx(72f, a) })
    }
}

/** 냥코탑과 모든 스테이지를 얼마나 깼는지 보고, 다음에 깰 스테이지로 바로 감 */
class ClearScreen : PadScreen() {
    private val pages = ArrayList<Pair<() -> String, () -> Unit>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHead("깬 기록")
        loadGame { open({ "깬 기록" }) { home() } }
    }

    override fun onRestart() {
        super.onRestart()
        if (pages.isNotEmpty()) draw()
    }

    override fun goBack() {
        if (pages.size <= 1) return finish()
        pages.removeAt(pages.size - 1)
        draw()
    }

    private fun open(t: () -> String, b: () -> Unit) { pages.add(t to b); draw() }

    private fun draw() {
        list.removeAllViews()
        setHead(pages.last().first())
        pages.last().second()
    }

    private fun play(s: Stage) = startActivity(Intent(this, BattlePrepare::class.java).putExtra("Data", JsonEncoder.encode(s.id).toString()).putExtra("selection", 0))

    private fun next(m: StageMap) = m.list.list.firstOrNull { PadClear.of(this, it) == 0 }

    private fun mapRow(m: StageMap, icon: Int) {
        val n = next(m)
        row(PadClear.name(m), if (n == null) "모두 깼어요" else "다음: ${PadClear.name(n)}", icon) { open({ PadClear.name(m) }) { map(m) } }.text = "${PadClear.done(this, m)}/${m.list.size()}"
    }

    private fun home() {
        val towers = MapColc.get(TOWER)?.maps?.list?.filter { it.list.size() > 0 && PadClear.name(it).contains("탑") }.orEmpty()
        if (towers.isNotEmpty()) section("냥코탑")
        towers.forEach { mapRow(it, R.drawable.pad_tall) }
        section("모든 스테이지")
        val names = StaticStore.collectMapCollectionNames(this)
        StaticStore.mapcode.forEachIndexed { i, code ->
            val mc = MapColc.get(code) ?: return@forEachIndexed
            val ms = mc.maps.list.filter { it.list.size() > 0 }
            if (ms.isEmpty()) return@forEachIndexed
            val all = ms.sumOf { it.list.size() }
            val done = ms.sumOf { PadClear.done(this, it) }
            row(names.getOrElse(i) { code }, "맵 ${ms.size}개", R.drawable.pad_castle) {
                open({ names.getOrElse(i) { code } }) { section("맵"); ms.forEach { mapRow(it, R.drawable.pad_folder) } }
            }.text = "$done/$all"
        }
    }

    private fun map(m: StageMap) {
        next(m)?.let { n ->
            section("다음에 깰 스테이지")
            row(PadClear.name(n), "눌러서 전투 준비로 가요", R.drawable.pad_battle) { play(n) }
        }
        section("스테이지")
        m.list.list.forEach { s -> row(PadClear.name(s), "", if (PadClear.of(this, s) != 0) R.drawable.pad_medal else R.drawable.pad_castle) { play(s) }.text = PadClear.mark(this, s).ifEmpty { "아직" } }
    }

    private companion object { const val TOWER = "000007" }
}
