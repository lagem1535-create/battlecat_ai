package com.mandarin.bcu

import com.mandarin.bcu.CustomStudio.Pick
import com.mandarin.bcu.androidutil.StaticStore
import common.pack.PackData.UserPack
import common.pack.UserProfile
import common.util.stage.Stage

/** 여러 팩을 나눠 쓰기와 스테이지에 정해진 편성 */
class PadPacks(private val s: CustomStudio) {
    // ---- 정해진 편성

    fun stageRows(t: Stage) {
        s.section("정해진 편성")
        if (t.preset == null) s.row("지금 편성으로 정하기", "이 스테이지는 누가 해도 지금 편성과 보물로 싸우게 돼요", R.drawable.pad_lineup) { s.guard { PadPreset.set(t); s.save(); s.redraw() } }
        else {
            s.row(t.preset.fs.flatMap { it.toList() }.filterNotNull().joinToString(", ") { s.nameOf(it) }.ifEmpty { "빈 편성" }, "이 스테이지에서는 이 편성으로만 싸워요", R.drawable.pad_lineup)
            s.row("지금 편성으로 다시 정하기", "") { s.guard { PadPreset.set(t); s.save(); s.redraw() } }
            s.row("정해진 편성 없애기", "저마다 자기 편성으로 싸워요") { t.preset = null; s.save(); s.redraw() }
        }
    }

    // ---- 팩

    fun packRow() {
        s.row("팩 고르기", "만든 것을 여러 팩으로 나누고, 다른 팩의 것을 빌려 써요", R.drawable.pad_pack) { packs() }.text = "${PadCustom.packs().size}개"
    }

    private fun switchTo(p: UserPack) {
        s.usePack(p)
        s.redraw()
    }

    private fun packs(): Unit = s.open({ "팩 고르기" }) {
        s.section("내가 고칠 수 있는 팩")
        PadCustom.packs().forEach { p ->
            s.row(p.desc.names.toString().ifBlank { p.sid }, "적 ${p.enemies.list.size}, 아군 ${p.units.list.size}, 스테이지 ${PadPack.stages(p).count { !PadCustom.isTrial(it) }}", R.drawable.pad_pack) { if (p !== s.pack) switchTo(p) }.text = if (p === s.pack) "쓰는 중" else "바꾸기"
        }
        s.row("새 팩 만들기", "빈 팩에서 새로 시작해요", R.drawable.pad_plus) { s.askText("팩 이름", "내 팩 ${PadCustom.packs().size + 1}") { n -> if (n.isNotEmpty()) s.guard { switchTo(PadCustom.newPack(n)) } } }

        s.section("빌려 쓰는 팩")
        s.pack.desc.dependency.toList().forEach { id ->
            val p = UserProfile.getUserPack(id)
            s.row(p?.desc?.names?.toString()?.ifBlank { id } ?: id, "이 팩의 적, 아군, 배경을 고를 때 함께 나와요", R.drawable.pad_link) {
                if (s.pack.relyOn(id)) StaticStore.showShortMessage(s, "이 팩의 것을 쓰고 있어서 뺄 수 없어요. 먼저 스테이지나 캐릭터에서 빼 주세요")
                else { s.pack.desc.dependency.remove(id); s.save(); s.redraw() }
            }.text = "빼기"
        }
        s.row("다른 팩 빌려 쓰기", "내 다른 팩이나 받은 팩을 골라요. 내보낼 때는 그 팩도 함께 줘야 해요", R.drawable.pad_plus) {
            // 서로 빌리면 어느 것도 먼저 읽을 수 없으므로 막음
            val o = UserProfile.getUserPacks().filter { it !== s.pack && it.sid !in s.pack.desc.dependency && !reaches(it, s.pack.sid, 0) }
            if (o.isEmpty()) StaticStore.showShortMessage(s, "빌릴 수 있는 팩이 없어요")
            else s.grid("어떤 팩을 빌릴까요?", o.map { Pick(it.desc.names.toString().ifBlank { it.sid }, s.noIcon, it) }) { s.pack.desc.dependency.add((it as UserPack).sid); s.save(); s.redraw() }
        }
        if (PadCustom.packs().size > 1) {
            s.section("관리")
            s.row("쓰는 중인 팩 지우기", "이 팩의 캐릭터와 스테이지가 모두 없어져요") {
                val who = PadCustom.usedBy(s.pack)
                if (who != null) StaticStore.showShortMessage(s, "$who 팩이 빌려 쓰고 있어서 지울 수 없어요")
                else s.ask("${s.pack.desc.names} 팩을 지울까요? 안에 있는 적 ${s.pack.enemies.list.size}, 아군 ${s.pack.units.list.size}이(가) 모두 없어지고 되돌릴 수 없어요. 지우기 전에 자동 백업을 하나 남겨요.", "지우기") {
                    s.guard {
                        s.save()
                        PadBackup.auto(s, true)
                        val old = s.pack
                        StaticStore.mapcode.remove(old.sid)
                        PadCustom.deletePack(old)
                        StaticStore.saveLineUp(s, true)
                        switchTo(PadCustom.pack())
                    }
                }
            }
        }
    }

    private fun reaches(p: UserPack, id: String, deep: Int): Boolean = deep > 20 || p.desc.dependency.any { it == id || UserProfile.getUserPack(it)?.let { q -> reaches(q, id, deep + 1) } == true }
}
