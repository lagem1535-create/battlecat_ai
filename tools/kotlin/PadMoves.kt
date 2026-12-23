package com.mandarin.bcu

import com.mandarin.bcu.androidutil.StaticStore
import common.battle.data.CustomEntity
import common.util.anim.AnimCE
import common.util.anim.AnimU
import common.util.anim.MaAnim
import common.util.anim.PadMotion
import common.util.unit.Form

/** 걷기, 공격, 넉백 같은 동작을 고르거나 말로 만들어 넣는 화면 */
class PadMoves(private val s: CustomStudio, private val m: PadMaker, private val d: CustomEntity, private val a: AnimCE, private val f: Form?) {
    private class Shot(val parts: Array<IntArray>, val names: Array<String>, val anims: Array<MaAnim>, val code: String?, val type: AnimU.UType)

    private val ally = f != null
    private val undo = ArrayList<Shot>()
    private var type = AnimU.UType.ATK
    private var power = 1

    private val hit get() = d.atks[0].pre.coerceAtLeast(1)
    private val motion get() = a.also { it.check() }.let { PadMotion.motion(it, type) }!!
    private fun tall() = PadArt.bounds(a)?.height()?.coerceIn(20f, 5000f) ?: 200f

    private fun keep() {
        a.check()
        undo.add(Shot(a.mamodel.parts.map { it.clone() }.toTypedArray(), a.mamodel.strs0.clone(), a.anims.map { it.clone() }.toTypedArray(), s.look(a).move(type.name), type))
        if (undo.size > 30) undo.removeAt(0)
    }

    private fun saved() {
        PadCustom.lookSaved(d, a)
        s.save()
        s.redraw()
    }

    private fun put(code: String) {
        val mv = PadMove.read(code, a.mamodel.n)
        if (mv.error.isNotEmpty()) return StaticStore.showShortMessage(s, mv.error)
        val h = tall()
        keep()
        PadMove.apply(a, type, mv, h, ally)
        s.look(a).move(type.name, code)
        saved()
        // 바뀐 동작이 바로 보이게 미리보기로 올라감
        s.redraw(0)
    }

    fun open() = s.open({ "동작" }) {
        val v = PadPreview(s, a).apply { fill = 0.58f; type = this@PadMoves.type }
        val n = motion.max
        s.section("미리보기")
        s.addToCard(v, 230f)
        s.pick("어떤 동작을 바꿀까요?", ABOUT[type].orEmpty(), PadMove.TYPE_NAMES.mapIndexed { i, x -> x to i }, { PadMove.TYPES.indexOf(type) }) { type = PadMove.TYPES[it]; s.redraw() }

        s.section("골라서 넣기")
        s.pick("세기", "움직임을 얼마나 크게 할지 정해요", POWERS.mapIndexed { i, x -> x.first to i }, { power }) { power = it }
        PadMove.ready(type).forEach { r ->
            s.row(r.name, r.about, R.drawable.pad_play) { put(r.code(PadMove.length(a, type, hit), hit, POWERS[power].second)) }.text = "넣기"
        }

        s.section("직접 만들기")
        s.row("AI에게 동작 만들어 달라고 하기", "어떻게 움직일지 말하면 만들어 줘요", R.drawable.pad_magic) { m.need { m.askLong("어떻게 움직일까요?", HINT[type] ?: "예: 땅에서 빙글 돌며 튀어나와요", "") { ask(it) } } }
        s.row("코드로 고치기", "프레임마다 자세를 글로 적어요", R.drawable.pad_code) { code(now()) }
        s.row("부위마다 고치기", "팔, 다리를 프레임마다 손으로 움직여요", R.drawable.pad_studio) { s.openBody(d, a, f, type) }
        s.number("동작 길이", "짧게 하면 빨라지고 길게 하면 느려져요", { n }, 2, 3000, { "${it}프레임 (${it / 3 / 10f}초)" }) { x -> keep(); PadMotion.fitLength(a, motion, maxOf(1, PadMove.body(a)), x); saved() }
        if (type == AnimU.UType.ATK) s.row("맞는 순간", "공격은 ${hit}프레임에 맞아요. 바꾼 다음 동작을 다시 넣으면 순간이 맞아요") {
            s.askNumber("공격을 시작하고 맞을 때까지 (프레임)", hit, 1, 3000) { d.atks[0].pre = it; saved() }
        }.text = "${hit}프레임"

        s.section("관리")
        s.row("되돌리기", if (undo.isEmpty()) "아직 바꾼 것이 없어요" else "마지막에 바꾼 것을 취소해요", R.drawable.pad_turnl) {
            val u = undo.removeLastOrNull() ?: return@row
            a.mamodel.parts = u.parts
            a.mamodel.n = u.parts.size
            a.mamodel.strs0 = u.names
            a.anims = u.anims
            s.look(a).move(u.type.name, u.code)
            type = u.type
            saved()
        }
        s.row("넣은 동작 빼기", "이 동작에서 몸 전체의 움직임만 빼요. 팔다리의 원래 움직임은 남아요", R.drawable.pad_trash) {
            keep()
            PadMove.clear(a, type)
            s.look(a).move(type.name, null)
            saved()
        }
    }

    /** 마지막에 넣은 코드. 없으면 첫 번째 동작을 보기로 보여 줌 */
    private fun now() = s.look(a).move(type.name) ?: PadMove.ready(type)[0].code(PadMove.length(a, type, hit), hit, 1f)

    private fun code(t: String) = m.editor("${PadMove.nameOf(type)} 동작", t, 0, "넣기", { PadMove.read(it, a.mamodel.n).let { r -> r.error to r.bad } }, { x, n -> PadMove.explain(x, n) },
        { PadMove.MANUAL + "\n부위 번호 (자리와 크기는 캐릭터 키의 %)\n" + PadMove.parts(a, tall(), ally) }, { old, w, done -> ask(w, old, done) }) { put(it) }

    private fun ask(w: String, old: String? = null, done: (String) -> Unit = { code(it) }) {
        val n = PadMove.length(a, type, hit)
        val system = """너는 2D 게임 캐릭터의 동작을 만드는 애니메이터야. 부탁을 읽고 아래 형식의 코드만 ``` 사이에 적어. 다른 말은 적지 마.

# 형식
${PadMove.MANUAL}
# 규칙
- 첫 줄은 '길이 = $n'으로 적어. 부탁에 빠르기가 있으면 바꿔도 돼.
- 만들 것은 '${PadMove.nameOf(type)}' 동작이야. ${ABOUT[type].orEmpty()}
${if (type == AnimU.UType.ATK) "- 공격은 ${hit}프레임에 맞아. 그 전에 힘을 모으고, ${hit}프레임에 가장 세게 뻗고, 끝에는 원래 자세(앞 0, 위 0, 기울기 0, 크기 100)로 돌아와.\n" else "- 처음과 끝 자세를 같게 해서 자연스럽게 이어지게 해.\n"}- 온몸으로 큰 움직임을 만들고, 어울리면 부위도 2개에서 4개쯤 움직여. 부위는 아래 목록에 있는 번호만 써.
- 만화처럼 과장하고, 힘을 모을 때 줄었다가 뻗을 때 늘어나게 해.

# 보기
```
${PadMove.ready(type)[0].code(n, hit, 1f)}```

# 이 캐릭터의 부위 (자리와 크기는 캐릭터 키의 %)
${PadMove.parts(a, tall(), ally)}"""
        val body = if (old == null) w else "# 지금 코드\n$old\n# 부탁\n$w"
        m.think("AI가 동작을 만드는 중이에요", { ai ->
            m.write(ai, system, body, { t -> (Regex("(?s)```[a-z가-힣]*\\n(.*?)(```|$)").find(t)?.groupValues?.get(1) ?: t).trim().let { if (it.contains('=')) it + "\n" else "" } }, { PadMove.read(it, a.mamodel.n).error })
        }, done)
    }

    private companion object {
        val POWERS = listOf("약하게" to 0.6f, "보통" to 1f, "세게" to 1.5f, "아주 세게" to 2.2f)
        val ABOUT = mapOf(AnimU.UType.WALK to "걸어갈 때 계속 되풀이돼요", AnimU.UType.IDLE to "멈춰 있을 때 계속 되풀이돼요", AnimU.UType.ATK to "공격할 때 한 번 나와요", AnimU.UType.HB to "맞아서 밀려날 때 나와요. 게임은 23프레임 동안 밀려나요",
            AnimU.UType.BURROW_DOWN to "땅속 이동 능력(BURROW)이 있을 때 들어가는 동작이에요", AnimU.UType.BURROW_MOVE to "땅속에서 움직일 때 되풀이돼요", AnimU.UType.BURROW_UP to "땅에서 나올 때 나와요")
        val HINT = mapOf(AnimU.UType.WALK to "예: 신나서 춤추듯이 걸어요", AnimU.UType.IDLE to "예: 졸려서 꾸벅꾸벅 졸아요", AnimU.UType.ATK to "예: 뒤로 물러났다가 회전하면서 들이받아요", AnimU.UType.HB to "예: 깜짝 놀라 튀어 올랐다가 엉덩방아를 찧어요")
    }
}
