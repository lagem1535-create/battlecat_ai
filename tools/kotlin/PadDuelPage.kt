package com.mandarin.bcu

import android.content.Intent
import common.battle.BasisSet
import common.io.json.JsonEncoder
import common.util.stage.EStage
import common.util.unit.Enemy
import common.util.unit.Form
import org.json.JSONArray

/** 대결을 준비하는 화면. 아군끼리, 적끼리, 아군과 적을 붙임 */
class PadDuelPage(private val s: CustomStudio) {
    private val sides = listOf(ArrayList<PadDuel.Fighter>(), ArrayList())
    private var read = false
    private val sp get() = s.getSharedPreferences("pad_duel", android.content.Context.MODE_PRIVATE)

    fun homeRow() {
        s.row("아군끼리, 적끼리 대결", "마음대로 두 편을 골라서 싸움을 붙여요. 누가 이기는지 봐요", R.drawable.pad_battle) { load(); page() }
    }

    private fun name(x: Any) = if (x is Enemy) s.nameOf(x) else s.nameOf(x as Form)
    private fun icon(x: Any) = if (x is Enemy) s.iconOf(x) else s.iconOf(x as Form)

    private fun key(x: Any) = if (x is Enemy) "e/${x.id.pack}/${x.id.id}" else (x as Form).let { "u/${it.uid.pack}/${it.uid.id}/${it.fid}" }

    /** 지난번에 고른 두 편을 다시 불러옴 */
    private fun load() {
        // 고르고 나서 지운 캐릭터가 남지 않게 매번 다시 찾음
        if (read) store()
        read = true
        sides.forEachIndexed { i, l ->
            l.clear()
            try {
                val a = JSONArray(sp.getString("side$i", "[]"))
                for (k in 0 until a.length()) a.getJSONArray(k).let { x -> PadDex.find(x.getString(0))?.let { d -> l.add(PadDuel.Fighter(d.value, x.getInt(1), x.getInt(2))) } }
            } catch (e: Exception) { e.printStackTrace() }
        }
    }

    private fun store() {
        val e = sp.edit()
        sides.forEachIndexed { i, l -> e.putString("side$i", JSONArray().apply { l.forEach { put(JSONArray().put(key(it.who)).put(it.count).put(it.power)) } }.toString()) }
        e.apply()
    }

    private fun page(): Unit = s.open({ "대결" }) {
        listOf("첫째 편", "둘째 편").forEachIndexed { i, title ->
            val l = sides[i]
            val foe = l.firstOrNull()?.who is Enemy
            s.section(title + if (l.isEmpty()) "" else if (foe) " (적)" else " (아군)")
            l.toList().forEach { f ->
                s.row(name(f.who), if (f.who is Enemy) "배율 ${f.power}%" else "${f.power}레벨", icon(f.who)) {
                    s.dialog().setTitle(name(f.who)).setItems(arrayOf("몇 마리", if (f.who is Enemy) "배율" else "레벨", "빼기")) { _, k ->
                        if (k == 0) s.askNumber("몇 마리", f.count, 1, 20) { f.count = it; done() }
                        if (k == 1) s.askNumber(if (f.who is Enemy) "배율 (%)" else "레벨", f.power, 1, if (f.who is Enemy) 100000 else 200) { f.power = it; done() }
                        if (k == 2) { l.remove(f); done() }
                    }.show()
                }.text = "${f.count}마리"
            }
            if (l.size < 5) s.row(if (l.isEmpty()) "캐릭터 고르기" else "한 종류 더하기", if (l.isEmpty()) "아군이나 적을 골라요" else "한 편에는 ${if (foe) "적" else "아군"}만 넣을 수 있어요", R.drawable.pad_plus) {
                fun add(x: Any) { l.add(PadDuel.Fighter(x, 1, if (x is Enemy) 100 else 30)); done() }
                if (l.isEmpty()) s.chooseBase("$title: 누구를 넣을까요?") { add(it) } else if (foe) s.chooseEnemy { add(it) } else s.chooseForm { add(it) }
            }
        }
        s.section("싸움")
        s.row("싸움 시작", "양쪽이 저절로 싸우고, 한 편이 모두 쓰러지면 끝나요", R.drawable.pad_battle) {
            if (sides.any { it.isEmpty() }) return@row com.mandarin.bcu.androidutil.StaticStore.showShortMessage(s, "두 편 모두 캐릭터를 넣어 주세요")
            s.guard {
                val st = PadDuel.build(sides[0], sides[1], BasisSet.current().sele)
                EStage.padHp = 1f
                EStage.padAtk = 1f
                s.startActivity(Intent(s, BattleSimulation::class.java).putExtra("Data", JsonEncoder.encode(st.id).toString()).putExtra("star", 0).putExtra("item", 0))
            }
        }
        s.row("두 편 자리 바꾸기", "") { val t = sides[0].toList(); sides[0].clear(); sides[0].addAll(sides[1]); sides[1].clear(); sides[1].addAll(t); done() }
        s.section("알아 두면 좋아요")
        s.row("능력은 게임과 똑같아요", "아군의 '느리게 한다'처럼 적의 속성을 보는 능력은 아군끼리 싸울 때 통하지 않아요. 크리티컬이나 파동은 통해요", R.drawable.pad_dex)
    }

    private fun done() { store(); s.redraw() }
}
