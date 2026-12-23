package com.mandarin.bcu

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.mandarin.bcu.androidutil.StaticStore
import com.mandarin.bcu.androidutil.battle.BBCtrl
import com.mandarin.bcu.androidutil.battle.BattleView
import com.mandarin.bcu.androidutil.battle.sound.SoundHandler
import com.mandarin.bcu.androidutil.fakeandroid.AndroidKeys
import common.CommonStatic
import common.battle.BattleField
import common.battle.SBCtrl
import common.battle.SBRply
import common.battle.entity.EEnemy
import common.battle.entity.Entity
import common.io.json.JsonEncoder
import common.pack.Source.ResourceLocation
import common.util.lang.MultiLangCont
import common.util.stage.EStage
import common.util.stage.Replay
import common.util.unit.Enemy
import common.util.unit.Form
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 지난 전투를 남기고 다시 봄. 파일은 PC판 BCU와 같은 형식 */
class PadReplay(val id: String, val title: String, val sub: String, val result: String, val keep: Boolean, private val hp: Float, private val atk: Float) {
    companion object {
        const val KEEP = 10

        private fun prefs(c: Context) = c.getSharedPreferences("pad_replay", Context.MODE_PRIVATE)

        private fun file(id: String) = CommonStatic.ctx.getWorkspaceFile("./_local/replays/$id.replay")

        fun list(c: Context): List<PadReplay> = prefs(c).all.entries.mapNotNull { (id, v) ->
            try {
                val o = JSONObject(v as String)
                if (!file(id).exists()) return@mapNotNull null
                val t = o.getInt("len") / 30
                val m = if (o.getDouble("hp") != 1.0 || o.getDouble("atk") != 1.0) ", 배율 바꿈" else ""
                o.getLong("at") to PadReplay(id, o.getString("name"), "${SimpleDateFormat("M월 d일 HH:mm", Locale.KOREA).format(Date(o.getLong("at")))}, ${t / 60}분 ${t % 60}초$m", o.getString("end"), o.optBoolean("keep"), o.getDouble("hp").toFloat(), o.getDouble("atk").toFloat())
            } catch (e: Exception) { null }
        }.sortedByDescending { it.first }.map { it.second }

        /** 전투를 남김. 간직한 것 말고는 최근 것만 둠 */
        @JvmStatic
        fun save(c: Context, bf: BattleField, end: String, keep: Boolean) {
            val x = bf as? SBCtrl ?: return
            if (x.sb.time < 30 || PadDuel.isDuel(x.sb.st)) return
            try {
                val r = x.data.clone()
                r.action = x.re.action
                r.sniperCoords = x.re.sniperCoords
                r.len = x.re.len
                val at = System.currentTimeMillis()
                val id = "pad_$at"
                r.rl = ResourceLocation(ResourceLocation.LOCAL, id, common.pack.Source.BasePath.REPLAY)
                r.write()
                val st = x.sb.st
                val name = (MultiLangCont.get(st) ?: st.names.toString()).ifBlank { "스테이지 ${st.id.id}" }
                prefs(c).edit().putString(id, JSONObject().put("name", name).put("at", at).put("len", r.len).put("end", end).put("keep", keep).put("hp", EStage.padHp.toDouble()).put("atk", EStage.padAtk.toDouble()).toString()).apply()
                list(c).filter { !it.keep }.drop(KEEP).forEach { delete(c, it) }
            } catch (e: Exception) { e.printStackTrace() }
        }

        fun keep(c: Context, r: PadReplay, on: Boolean) {
            val o = JSONObject(prefs(c).getString(r.id, null) ?: return)
            prefs(c).edit().putString(r.id, o.put("keep", on).toString()).apply()
        }

        fun delete(c: Context, r: PadReplay) {
            file(r.id).delete()
            prefs(c).edit().remove(r.id).apply()
        }

        private fun read(id: String): Replay? = try { File(file(id).path).inputStream().buffered().use { Replay.read(it) } } catch (e: Exception) { e.printStackTrace(); null }

        fun watch(a: Activity, r: PadReplay) {
            val x = read(r.id)
            val st = x?.st?.get()
            if (x == null || st == null) return StaticStore.showShortMessage(a, "이 전투의 스테이지가 지워져서 볼 수 없어요")
            EStage.padHp = r.hp
            EStage.padAtk = r.atk
            a.startActivity(Intent(a, BattleSimulation::class.java).putExtra("Data", JsonEncoder.encode(st.id).toString()).putExtra("star", x.star).putExtra("item", x.conf.getOrElse(0) { 0 }).putExtra("replay", r.id))
        }

        /** 다시보기로 연 전투면 그 기록을, 아니면 null */
        @JvmStatic
        fun open(a: Activity): SBRply? = a.intent.getStringExtra("replay")?.let { read(it) }?.let { r ->
            if (r.sniperCoords == null) r.sniperCoords = HashMap()
            SBRply(r)
        }

        /** 스테이지가 막은 아이템은 끔. 1은 고양이 도령, 2는 스냥이퍼 */
        @JvmStatic
        fun items(st: common.util.stage.Stage, star: Int, item: Int): Int {
            val l = st.getLim(star)
            return item and (if (l.rich != 0) 1.inv() else -1) and (if (l.sniper != 0) 2.inv() else -1)
        }

        /** 멈췄을 때 뜨는 단추들과, 다시보기의 시간 막대 */
        @JvmStatic
        fun attach(a: BattleSimulation, v: BattleView, fast: View, slow: View) { Bar(a, v, fast, slow) }
    }

    private class Bar(private val a: BattleSimulation, private val v: BattleView, private val fast: View, private val slow: View) {
        private fun px(x: Float) = StaticStore.dptopx(x, a)
        private var line: LinearLayout? = null

        private fun button(s: String, click: () -> Unit) = TextView(a).apply {
            text = s
            PixelFont.set(this, 15f, true)
            setTextColor(0xFF1B1B1B.toInt())
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.pad_btn_white)
            setPadding(px(14f), px(8f), px(14f), px(12f))
            isFocusable = true
            setOnClickListener { click() }
        }

        private fun row(vararg b: View) = LinearLayout(a).apply {
            gravity = Gravity.CENTER_VERTICAL
            b.forEach { addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = px(8f) }) }
        }

        init {
            val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
            val rep = v.painter.bf is SBRply
            val top = row(button("전투 정보") { info() })
            val mark = button("여기까지 다시보기로 남기기") { PadReplay.save(a, v.painter.bf, "중간", true); StaticStore.showShortMessage(a, "공방의 다시보기에 남겼어요") }
            top.addView(mark)
            val duel = PadDuel.isDuel(v.painter.bf.sb.st)
            if (rep || duel) mark.visibility = View.GONE
            a.addContentView(top, FrameLayout.LayoutParams(wrap, wrap, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = px(12f) })
            top.visibility = if (v.paused) View.VISIBLE else View.GONE
            val old = v.onPaused
            val panel = a.findViewById<View>(R.id.battleconfiglayout)
            v.onPaused = {
                old?.invoke(it)
                top.visibility = if (it) View.VISIBLE else View.GONE
                mark.visibility = if (v.painter.bf is SBCtrl && !duel) View.VISIBLE else View.GONE
                // 멈췄을 때 나오는 왼쪽 단추를 시간 막대가 가리지 않게 함
                val on = it
                line?.let { l -> l.layoutParams = (l.layoutParams as FrameLayout.LayoutParams).apply { leftMargin = if (on) maxOf(panel.width, px(256f)) else 0 } }
            }
            if (rep) seek()
            if (duel) judge()
        }

        /** 대결에서 한 편이 모두 쓰러지면 결과를 알려 줌 */
        private fun judge() {
            v.post(object : Runnable {
                override fun run() {
                    if (a.isFinishing || a.isDestroyed) return
                    val sb = v.painter.bf.sb
                    val w = PadDuel.winner(sb)
                    if (w == 0) { v.postDelayed(this, 200); return }
                    v.paused = true
                    val first = (w == 1) != PadDuel.swapped
                    val rest = if (w == 2) "" else PadDuel.left(sb, w)
                    val d = androidx.appcompat.app.AlertDialog.Builder(a, PadPrefs.dialogTheme(a)).setTitle(if (w == 2) "비겼어요" else if (first) "첫째 편이 이겼어요!" else "둘째 편이 이겼어요!")
                        .setMessage("${sb.time / 30}초 동안 싸웠어요." + if (rest.isEmpty()) "" else "\n\n남은 캐릭터\n$rest")
                        .setPositiveButton("다시 싸우기") { _, _ -> v.reopenStage(sb.st, false) }
                        .setNegativeButton("나가기") { _, _ -> SoundHandler.resetHandler(); a.finish() }.setCancelable(false).show()
                    listOf(android.content.DialogInterface.BUTTON_POSITIVE, android.content.DialogInterface.BUTTON_NEGATIVE).forEach { d.getButton(it)?.setTextColor(0xFFE5630A.toInt()) }
                }
            })
        }

        private fun seek() {
            val bar = SeekBar(a).apply { max = (v.painter.bf as SBRply).size().coerceAtLeast(1); contentDescription = "전투 시간"; progressBackgroundTintList = android.content.res.ColorStateList.valueOf(-1) }
            val time = TextView(a).apply { PixelFont.set(this, 15f, true); setTextColor(-1); setShadowLayer(4f, 0f, 0f, 0xFF000000.toInt()); setPadding(px(8f), 0, px(8f), 0) }
            var drag = false
            var aim = -1
            fun back(what: (SBRply) -> Unit) {
                val r = v.painter.bf as? SBRply ?: return
                val pos = r.sb.pos
                val siz = r.sb.siz
                try { what(r) } catch (e: Exception) { e.printStackTrace() }
                r.sb.pos = pos
                r.sb.siz = siz
                v.battleEnd = false
                SoundHandler.battleEnd = false
                v.invalidate()
            }
            fun run() {
                val r = v.painter.bf as? SBRply ?: return
                if (aim < 0 || a.isFinishing || a.isDestroyed) return
                val end = android.os.SystemClock.uptimeMillis() + 60
                while (r.prog() < aim && r.sb.ebase.health > 0 && r.sb.ubase.health > 0 && android.os.SystemClock.uptimeMillis() < end) r.update()
                if (r.prog() >= aim || r.sb.ebase.health <= 0 || r.sb.ubase.health <= 0) aim = -1
                v.invalidate()
                if (aim >= 0) v.postDelayed({ run() }, 16)
            }
            bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {}
                override fun onStartTrackingTouch(s: SeekBar?) { drag = true }
                override fun onStopTrackingTouch(s: SeekBar?) {
                    drag = false
                    val r = v.painter.bf as? SBRply ?: return
                    // 이미 본 곳은 바로 가고, 아직 안 본 곳은 화면이 멈추지 않게 조금씩 앞으로 감
                    if (bar.progress <= r.prog()) { aim = -1; back { it.restoreTo(bar.progress) } } else { aim = bar.progress; run() }
                }
            })
            val l = LinearLayout(a).apply {
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(0x99000000.toInt())
                setPadding(px(16f), px(8f), px(16f), px(8f))
                addView(button("5초 뒤로") { aim = -1; back { if (it.sb.time > 150) it.back(150) else it.restoreTo(0) } })
                addView(bar, LinearLayout.LayoutParams(0, px(48f), 1f))
                addView(time)
                addView(button("여기서 이어 하기") { take() })
            }
            line = l
            a.addContentView(l, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
            v.post(object : Runnable {
                override fun run() {
                    val r = v.painter.bf as? SBRply ?: return
                    if (a.isFinishing || a.isDestroyed) return
                    if (!drag && aim < 0) bar.progress = r.prog()
                    val t = r.sb.time / 30
                    time.text = "다시보기 ${t / 60}:%02d".format(t % 60)
                    v.postDelayed(this, 300)
                }
            })
        }

        /** 보던 순간부터 직접 싸움 */
        private fun take() {
            val r = v.painter.bf as? SBRply ?: return
            if (r.sb.ebase.health <= 0 || r.sb.ubase.health <= 0) return StaticStore.showShortMessage(a, "이미 끝난 전투예요. 앞으로 돌린 다음 눌러 주세요")
            val o = v.painter
            v.painter = BBCtrl(v, r.transform(AndroidKeys()), v, StaticStore.dptopx(32f, a).toFloat(), o.cutout).apply {
                stageImage = o.stageImage
                (this as com.mandarin.bcu.androidutil.battle.BattleBox.BBPainter).dpi = o.dpi
                stmImageOffset = o.stmImageOffset
                stmImageYOffset = o.stmImageYOffset
                pixel = o.pixel
                preSiz = r.sb.siz
                prePos = r.sb.pos
            }
            a.intent.removeExtra("replay")
            a.intent.putExtra("took", true)
            line?.let { (it.parent as? ViewGroup)?.removeView(it) }
            if (v.spd > 5) v.spd = 5
            v.onPaused?.invoke(v.paused)
            v.invalidate()
            StaticStore.showShortMessage(a, "여기서부터 직접 싸워요")
        }

        private fun info() {
            val sb = v.painter.bf.sb
            val b = StringBuilder()
            fun n(x: Long) = "%,d".format(x)
            fun name(x: Any?) = when (x) { is Enemy -> MultiLangCont.get(x) ?: x.names.toString(); is Form -> MultiLangCont.get(x) ?: x.names.toString(); else -> "성" }
            val t = sb.time / 30
            b.append("지난 시간 ${t / 60}분 ${t % 60}초 (${sb.time}프레임)\n")
            b.append("돈 ${n(sb.money / 100L)}원, 지갑 ${n(sb.maxMoney / 100L)}원\n")
            b.append("아군 성 ${n(sb.ubase.health)} / ${n(sb.ubase.maxH)}\n적 성 ${n(sb.ebase.health)} / ${n(sb.ebase.maxH)}\n")
            for ((d, title) in listOf(1 to "적", -1 to "아군")) {
                val l = sb.le.filter { it.dire == d }
                b.append("\n$title ${l.size}명\n")
                l.sortedBy { it.pos * -d }.take(40).forEach { e: Entity ->
                    b.append("· ${name(e.data.pack)}${if ((e as? EEnemy)?.mark ?: 0 > 0) " (보스)" else ""}  체력 ${n(e.health)} / ${n(e.maxH)}, 자리 ${e.pos.toInt()}, 준 피해 ${n(e.damageGiven)}, 받은 피해 ${n(e.damageTaken)}\n")
                }
            }
            b.append("\n편성이 지금까지 준 피해\n")
            sb.b.lu.fs.forEachIndexed { i, r -> r.forEachIndexed { j, f -> if (f != null) b.append("· ${name(f)}  준 피해 ${n(sb.totalDamageGiven[i][j])}, 받은 피해 ${n(sb.totalDamageTaken[i][j])}\n") } }
            val x = TextView(a).apply { text = b.toString(); PixelFont.set(this, 15f, false); setLineSpacing(0f, 1.3f); setTextIsSelectable(true); setPadding(px(24f), px(12f), px(24f), px(12f)); setTextColor(if (PadPrefs.light(a)) 0xFF1B1B1B.toInt() else -1) }
            androidx.appcompat.app.AlertDialog.Builder(a, PadPrefs.dialogTheme(a)).setTitle("전투 정보").setView(android.widget.ScrollView(a).apply { addView(x) }).setPositiveButton("닫기", null).show()
                .getButton(android.content.DialogInterface.BUTTON_POSITIVE)?.setTextColor(0xFFE5630A.toInt())
        }
    }
}
