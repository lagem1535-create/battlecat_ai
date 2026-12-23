package com.mandarin.bcu

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.Spannable
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.mandarin.bcu.androidutil.StaticStore
import com.mandarin.bcu.androidutil.battle.sound.SoundHandler
import common.battle.BasisLU
import common.battle.BasisSet
import common.battle.data.CustomEnemy
import common.battle.data.CustomEntity
import common.battle.data.CustomUnit
import common.io.json.JsonEncoder
import common.pack.UserProfile
import common.util.anim.AnimCE
import common.util.stage.Stage
import common.util.unit.Enemy
import common.util.unit.Form
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 줄이 바뀔 때마다 알려 주고 색을 입히는 코드 입력 칸 */
class CodeField(private val s: PadScreen) : EditText(s) {
    var onLine: (Int) -> Unit = {}
    private val paint = Runnable { tint() }

    init {
        PixelFont.set(this, 16f, false)
        setTextColor(s.attr(R.attr.TextPrimary))
        setBackgroundColor(0)
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        setHorizontallyScrolling(false)
        setLineSpacing(0f, 1.35f)
        setPadding(s.px(20f), s.px(12f), s.px(20f), s.px(40f))
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(x: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(x: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) { removeCallbacks(paint); postDelayed(paint, 200) }
        })
    }

    override fun onSelectionChanged(a: Int, b: Int) {
        super.onSelectionChanged(a, b)
        @Suppress("UNNECESSARY_SAFE_CALL")
        onLine?.invoke(line())
    }

    fun line() = (text ?: "").substring(0, selectionStart.coerceIn(0, text?.length ?: 0)).count { it == '\n' }

    fun goTo(line: Int) {
        var at = 0
        repeat(line) { at = text.indexOf('\n', at) + 1 }
        requestFocus()
        setSelection(at.coerceIn(0, text.length))
    }

    private fun tint() {
        val e = text
        e.getSpans(0, e.length, ForegroundColorSpan::class.java).forEach { e.removeSpan(it) }
        var at = 0
        for (l in e.toString().split('\n')) {
            fun c(a: Int, b: Int, color: Int) { if (b > a) e.setSpan(ForegroundColorSpan(color), at + a, at + b, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) }
            val t = PadCode.bare(l)
            val body = if (t.isEmpty()) 0 else l.indexOf(t) + t.length
            val eq = l.indexOf('=')
            if (t.startsWith("[") || t.startsWith("===")) c(0, body, BLUE) else if (eq in 1 until body) c(0, eq, s.orange)
            c(body, l.length, GRAY)
            at += l.length + 1
        }
    }

    private companion object {
        val BLUE = Color.rgb(47, 111, 208)
        val GRAY = Color.rgb(134, 144, 160)
    }
}

/** 코드 편집기, AI로 만들기와 고치기, 맵 공략 */
class PadMaker(private val s: CustomStudio) {
    private val ai get() = PadAi(s)
    private val refs get() = PadCode.Refs(s.pack)

    // ---- 메뉴

    fun homeRows() {
        s.row("AI 채팅", "물어보고, 이야기하다가 바로 만들 수도 있어요", R.drawable.pad_chat) { need { chat() } }
        s.row("말로 만들기", "적, 아군, 스테이지를 설명하면 AI가 만들어요", R.drawable.pad_magic) { need { make() } }
        s.row("어려운 맵 공략", "맵을 고르면 AI가 깨는 방법과 편성을 알려 줘요", R.drawable.pad_flag) { s.pickStage { st, star -> guide(st, star) } }
        s.row("코드로 만들기", "코드를 직접 써서 새로 만들어요. AI 없이도 돼요", R.drawable.pad_code) { byHand() }
        s.row("AI 연결", if (ai.ready) "연결할 준비가 됐어요" else "먼저 AI 주소나 키를 넣어 주세요", R.drawable.pad_link) { s.startActivity(Intent(s, PadAiScreen::class.java)) }.text = if (ai.ready) ai.model.take(24) else "넣기"
    }

    fun rows(d: CustomEntity, a: AnimCE, f: Form?) {
        val kind = if (f == null) PadCode.ENEMY else PadCode.UNIT
        s.row("코드로 고치기", "능력치, 공격, 특수능력을 한 화면에서 고쳐요", R.drawable.pad_code) { edit(d, a, f, code(d, a, f), "저장하기") }
        s.row("AI에게 고쳐 달라고 하기", "바꾸고 싶은 점을 말하면 코드를 고쳐 줘요", R.drawable.pad_magic) {
            need { askLong("어떻게 바꿀까요?", "예: 더 느리지만 엄청 튼튼하게, 가끔 멈추게 해 줘", "") { w -> fix(kind, code(d, a, f), w) { edit(d, a, f, it, "저장하기") } } }
        }
        s.row("AI에게 평가받기", "너무 센지, 약한지 실제 전투와 함께 봐 줘요", R.drawable.pad_effect) { need { review(d, a, f) } }
    }

    fun rows(st: Stage) {
        s.row("코드로 고치기", "적과 규칙을 한 화면에서 고쳐요", R.drawable.pad_code) { edit(st, PadCode.write(st, refs), "저장하기") }
        s.row("AI에게 고쳐 달라고 하기", "바꾸고 싶은 점을 말하면 코드를 고쳐 줘요", R.drawable.pad_magic) {
            need { askLong("어떻게 바꿀까요?", "예: 보스를 하나 더 넣고 조금 쉽게 해 줘", "") { w -> fix(PadCode.STAGE, PadCode.write(st, refs), w) { edit(st, it, "저장하기") } } }
        }
        s.row("AI 공략", "이 스테이지를 깨는 방법을 알려 줘요", R.drawable.pad_flag) { guide(st, 0) }
    }

    internal fun need(go: () -> Unit) {
        if (ai.ready) return go()
        s.dialog().setTitle("AI를 먼저 연결해 주세요").setMessage("주소나 키를 넣고 연결 확인을 누르면 쓸 수 있어요.")
            .setPositiveButton("연결하러 가기") { _, _ -> s.startActivity(Intent(s, PadAiScreen::class.java)) }.setNegativeButton("취소", null).show()
    }

    // ---- 코드

    private fun nameOf(d: CustomEntity) = if (d is CustomEnemy) s.nameOf(d.pack) else s.nameOf((d as CustomUnit).pack)

    private fun code(d: CustomEntity, a: AnimCE, f: Form?) = PadCode.write(d, nameOf(d), PadCustom.bodyScale(a, 9), s.look(a).color, refs)

    private fun edit(d: CustomEntity, a: AnimCE, f: Form?, text: String, ok: String) =
        editor(nameOf(d), text, if (f == null) PadCode.ENEMY else PadCode.UNIT, ok, { PadCode.read(it, d, refs, false).let { r -> r.text() to r.bad } }) { t ->
            put(d, a, f, PadCode.read(t, d, refs, true), PadCustom.bodyScale(a, 9), 100)
            s.save()
            s.redraw()
        }

    /** 코드에 적힌 이름과 모습을 입힘. 크기는 of를 기준으로 함 */
    private fun put(d: CustomEntity, a: AnimCE, f: Form?, r: PadCode.Result, now: Int, of: Int) {
        r.name?.let { if (f == null) (d as CustomEnemy).pack.names.put(it) else f.names.put(it) }
        var changed = false
        r.size?.let {
            val to = (it.toLong() * of / 100).toInt().coerceIn(5, 5000)
            if (to != now) {
                val wide = PadCustom.bodyScale(a, 8)
                PadCustom.setBodyScale(a, 8, (wide.toLong() * to / maxOf(1, now)).toInt().coerceAtLeast(5))
                PadCustom.setBodyScale(a, 9, to)
                changed = true
            }
        }
        r.color?.let { if (it != s.look(a).color) { s.look(a).body(it); changed = true } }
        if (changed) s.applied(d, a, f)
    }

    private fun edit(st: Stage, text: String, ok: String) =
        editor(s.nameOf(st), text, PadCode.STAGE, ok, { PadCode.read(it, st, refs, false).let { r -> r.text() to r.bad } }) { t ->
            PadCode.read(t, st, refs, true).name?.let { st.names.put(it) }
            s.save()
            s.redraw()
        }

    /** 왼쪽에서 코드를 고치고, 오른쪽에서 그 줄이 하는 일을 봄. check는 (잘못, 줄 번호)를 돌려줌 */
    internal fun editor(title: String, first: String, kind: Int, ok: String, check: (String) -> Pair<String, Int>,
        explain: ((String, Int) -> String)? = null, manual: (() -> String)? = null, fixer: ((String, String, (String) -> Unit) -> Unit)? = null, done: (String) -> Unit) {
        val v = CodeField(s)
        val d = PadEditor(s, title, v)
        val history = ArrayList<String>()
        var last = first
        val about = s.text("", 16f, s.attr(R.attr.TextPrimary))
        val state = s.text("", 15f, s.attr(R.attr.TextPrimary))
        fun kindAt(line: Int): Int {
            if (kind >= 0) return kind
            val h = v.text.toString().split('\n').take(line + 1).lastOrNull { it.trim().startsWith("===") } ?: return PadCode.ENEMY
            return PadCode.KINDS.indexOfFirst { h.contains(it) }.coerceAtLeast(0)
        }
        fun set(t: String) {
            if (v.text.toString() != t) history.add(v.text.toString())
            v.setText(t)
            last = t
            v.goTo(0)
        }
        fun test(): Boolean {
            val (m, line) = try { check(v.text.toString()) } catch (e: Exception) { e.printStackTrace(); "읽지 못했어요: ${e.message}" to -1 }
            state.text = m.ifEmpty { "잘못된 곳이 없어요" }
            state.setTextColor(if (m.isEmpty()) GOOD else BAD)
            if (m.isNotEmpty() && line >= 0) v.goTo(line)
            return m.isEmpty()
        }
        fun close() {
            if (v.text.toString() == first && ok == "저장하기") return d.dismiss()
            s.ask("저장하지 않고 닫을까요?", "닫기") { d.dismiss() }
        }
        d.setCancelable(false)
        d.setOnKeyListener { _, k, e -> (k == android.view.KeyEvent.KEYCODE_BACK).also { if (it && e.action == android.view.KeyEvent.ACTION_UP) close() } }
        d.top("닫기", false) { close() }
        d.top(ok, true) {
            if (test()) s.guard { done(v.text.toString()); d.dismiss() }
            else StaticStore.showShortMessage(s, "먼저 빨간 글을 보고 고쳐 주세요")
        }
        d.head("이 줄이 하는 일")
        d.add(about)
        d.head("확인")
        d.add(state)
        d.head("도구")
        d.tool(R.drawable.pad_play, "확인하기") { test() }
        d.tool(R.drawable.pad_turnl, "되돌리기") {
            val now = v.text.toString()
            val to = if (now != last) last else history.removeLastOrNull()
            if (to == null) StaticStore.showShortMessage(s, "되돌릴 것이 없어요") else { last = to; v.setText(to); v.goTo(0) }
        }
        d.tool(R.drawable.pad_dex, "설명서") { read("코드 설명서", manual?.invoke() ?: PadCode.manual(kindAt(v.line()))) }
        d.tool(R.drawable.pad_magic, "AI로 고치기") {
            need { askLong("어떻게 바꿀까요?", "예: 공격을 세 번 연달아 하게 해 줘", "") { w ->
                val after = { x: String -> set(x); test(); Unit }
                if (fixer != null) fixer(v.text.toString(), w, after) else fix(kind, v.text.toString(), w, after)
            } }
        }
        d.tool(R.drawable.pad_effect, "AI 설명") {
            need { think("AI가 코드를 읽는 중이에요", { it.chat(TALK, listOf("아래 코드의 캐릭터나 스테이지가 게임에서 어떻게 움직이고 싸우는지 쉽게 설명해 줘. 중요한 줄이 무슨 일을 하는지도 알려 줘.\n\n" + v.text), 1500) }) { read("AI 설명", plain(it)) } }
        }
        v.onLine = { n -> about.text = explain?.invoke(v.text.toString(), n) ?: PadCode.explain(v.text.toString(), n, kindAt(n)) }
        v.setText(first)
        d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        d.show()
        v.goTo(0)
        test()
    }

    /** 긴 글을 보여 주는 창 */
    private fun read(title: String, t: String) {
        val v = s.text(t, 16f, s.attr(R.attr.TextPrimary)).apply { setTextIsSelectable(true); setPadding(s.px(24f), s.px(16f), s.px(24f), s.px(24f)); setLineSpacing(0f, 1.35f) }
        s.dialog().setTitle(title).setView(android.widget.ScrollView(s).apply { addView(v) }).setPositiveButton("닫기", null).show()
    }

    /** 여러 줄을 쓸 수 있는 입력 창 */
    internal fun askLong(title: String, hint: String, now: String, done: (String) -> Unit) {
        val e = EditText(s).apply {
            setText(now)
            this.hint = hint
            textSize = 18f
            minLines = 3
            maxLines = 8
            gravity = Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setTextColor(s.attr(R.attr.TextPrimary))
            setHintTextColor(s.attr(R.attr.HintPrimary))
        }
        val box = LinearLayout(s).apply {
            setPadding(s.px(20f), s.px(8f), s.px(20f), 0)
            addView(e, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        s.dialog().setTitle(title).setView(box).setPositiveButton("확인") { _, _ -> e.text.toString().trim().let { if (it.isNotEmpty()) done(it) } }.setNegativeButton("취소", null).show()
    }

    // ---- AI 부르기

    /** AI가 답할 때까지 기다리는 창을 띄움. 그만두면 연결을 끊음 */
    internal fun <T> think(title: String, what: (PadAi) -> T, done: (T) -> Unit) {
        val a = ai
        var over = false
        val note = s.text("컴퓨터에서 켠 모델은 몇 분 걸릴 수 있어요.", 15f, s.attr(R.attr.HintPrimary)).apply { setPadding(s.px(20f), 0, 0, 0) }
        val box = LinearLayout(s).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(s.px(24f), s.px(16f), s.px(24f), 0)
            addView(ProgressBar(s), LinearLayout.LayoutParams(s.px(44f), s.px(44f)))
            addView(note)
        }
        val d = s.dialog().setTitle(title).setView(box).setCancelable(false).setNegativeButton("그만두기") { _, _ -> over = true; a.stop() }.show()
        val keep = s.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        s.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        s.lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { what(a) } }
            if (!keep) s.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (over || s.isFinishing) return@launch
            try { d.dismiss() } catch (_: Exception) {}
            r.onSuccess { x -> s.guard { done(x) } }.onFailure {
                it.printStackTrace()
                s.dialog().setTitle("하지 못했어요").setMessage((it as? PadAi.Failed)?.message ?: "문제가 생겼어요 (${it.javaClass.simpleName})").setPositiveButton("확인", null).show()
            }
        }
    }

    /** AI가 쓴 코드를 확인하고, 잘못이 있으면 알려 주고 한 번 더 받음 */
    internal fun write(a: PadAi, system: String, ask: String, pick: (String) -> String, check: (String) -> String): String {
        val one = a.chat(system, listOf(ask), 6000)
        val t = pick(one)
        val bad = if (t.isEmpty()) "코드를 찾지 못했어요. === 줄로 시작하는 코드를 적어 주세요" else check(t)
        if (bad.isEmpty()) return t
        val u = pick(a.chat(system, listOf(ask, one, "앱이 코드를 읽어 보니 잘못이 있어요.\n$bad\n고쳐서 코드 전체를 다시 적어 주세요."), 6000))
        // 그래도 잘못이 남으면 편집기에서 보고 고칠 수 있게 함
        return u.ifEmpty { t.ifEmpty { throw PadAi.Failed("AI가 코드를 만들지 못했어요. 다르게 말해 보거나 다른 모델을 골라 주세요") } }
    }

    private fun join(all: List<PadCode.Block>) = all.joinToString("\n") { "=== ${PadCode.KINDS[it.kind]}\n${it.text.trim()}\n" }

    private fun spec(vararg kinds: Int) = kinds.joinToString("\n\n") { "## ${PadCode.KINDS[it]} 코드\n${PadCode.manual(it)}" }

    // ---- 채팅

    internal fun chat() = PadChat(s, {
        val r = refs
        val mine = s.pack.enemies.list.take(20).joinToString("") { "- " + PadGuide.enemy(it, 1.0, 1.0, r) + "\n" } + s.pack.units.list.take(20).joinToString("") { "- " + PadGuide.unit(it.forms.last(), r) + "\n" }
        """$TALK
이 앱에서는 적, 아군, 스테이지를 만들 수 있어. 만들어 달라고 하면 짧게 설명하고, 코드 하나를 ``` 사이에 적어 줘. 그러면 앱이 만들기 버튼을 보여 줘. 만들어 달라고 하지 않으면 코드는 적지 마.
코드는 '=== 적', '=== 아군', '=== 스테이지' 줄로 시작하고, 적과 아군은 바로 아래에 '바탕 = 적 3'처럼 그림과 동작을 가져올 캐릭터를 목록에서 골라 적어. 이번에 새로 만든 적은 스테이지에서 '적 = 새 적 1'로 적어.

# 내가 만든 캐릭터
${mine.ifEmpty { "아직 없음\n" }}
# 지금 편성 (레벨 ${PadGuide.LEVEL}일 때 능력치)
${PadGuide.lineup(BasisSet.current().sele, r)}
# 코드 형식
${spec(0, 1, 2)}

# 바탕으로 쓸 수 있는 캐릭터
${PadGuide.bases("", s.pack, 60)}"""
    }, ::plain) { t, made -> build(join(PadCode.split(t)), made) }.open()

    // ---- 말로 만들기

    private fun make() {
        val hints = listOf("예: 불을 뿜는 느린 거북이 보스. 체력이 높고 가끔 밀쳐 내요", "예: 검은 적을 멈추는 값싼 닌자 고양이", "예: 처음엔 쉬운데 끝에 큰 보스가 나오는 바다 맵", "예: 얼음 왕국. 얼음 적 둘과 얼음 여왕 보스, 이길 수 있는 불 고양이")
        s.dialog().setTitle("무엇을 만들까요?").setItems(arrayOf("적", "아군", "스테이지", "한꺼번에 (적, 아군, 스테이지)")) { _, i ->
            askLong("어떤 것을 만들까요?", hints[i], "") { w -> create(i, w) }
        }.show()
    }

    private fun create(what: Int, ask: String) {
        val kinds = if (what == 3) intArrayOf(0, 1, 2) else intArrayOf(what)
        val system = """너는 냥코대전쟁 시뮬레이터에서 새 캐릭터와 스테이지를 만드는 도우미야. 부탁을 읽고 아래 형식의 코드만 적어. 다른 말은 적지 마.

# 규칙
- 만들 것마다 '=== 적', '=== 아군', '=== 스테이지' 가운데 하나로 시작해.
- 적과 아군은 첫 줄에 '바탕 = 적 3'처럼 그림과 동작을 가져올 캐릭터를 목록에서 골라. 부탁과 생김새가 어울리는 것으로 골라.
- 적지 않은 줄은 바탕 캐릭터의 값이 그대로 쓰여. 특수능력은 적은 것만 켜져.
- 이름은 짧고 재미있는 한국어로 지어.
- 값은 부탁에 맞게 정하고, 따로 말이 없으면 놀기에 알맞은 세기로 해. 아군은 센 만큼 비용과 재생산도 크게 해.
- 스테이지에 이번에 새로 만든 적을 넣을 때는 '적 = 새 적 1'처럼 만든 순서로 적어.
- 스테이지는 성 체력, 길이, 최대 적, 배경과 등장 묶음 3개에서 8개를 적어. 값싼 적으로 시작하고 보스는 '성 체력 조건'을 99 이하로 해.
${if (what == 3) "- 적 1개에서 3개, 아군 1개, 스테이지 1개를 이 순서로 만들어. 아군은 그 적들에게 강하게 해.\n" else "- ${PadCode.KINDS[what]} 하나만 만들어. 부탁에서 여러 개를 말하면 그만큼 만들어.\n"}
# 보기
=== 적
바탕 = 적 0
이름 = 불꽃 멍뭉이
몸 색 = #FFB070
체력 = 5000
속성 = 빨간 적
[공격 1]
공격력 = 300
[특수능력 KB]
prob = 30

# 형식
${spec(*kinds)}

# 바탕으로 쓸 수 있는 캐릭터
${PadGuide.bases(ask, s.pack, if (what == 2) 140 else 100)}"""
        think("AI가 만드는 중이에요", { a -> write(a, system, ask, { join(PadCode.split(it)) }, { PadCode.check(PadCode.split(it), s.pack).text() }) }) { build(it) }
    }

    private fun byHand() = s.dialog().setTitle("무엇을 만들까요?").setItems(arrayOf("적", "아군", "스테이지")) { _, i ->
        val p = refs
        build("=== ${PadCode.KINDS[i]}\n" + when (i) {
            0 -> PadCode.write(CustomEnemy().apply { pack = UserProfile.getBCData().enemies.get(0); importData(pack.de) }, "새 적", 100, 0, p).let { "바탕 = 적 0  # 그림과 동작을 가져올 캐릭터\n$it" }
            1 -> PadCode.write(CustomUnit().apply { pack = UserProfile.getBCData().units.get(0).forms[0]; importData(pack.du) }, "새 아군", 100, 0, p).let { "바탕 = 아군 0-1  # 그림과 동작을 가져올 캐릭터\n$it" }
            else -> "이름 = 새 스테이지\n성 체력 = 50000\n길이 = 4000\n최대 적 = 10\n배경 = 0\n\n[등장 1]\n적 = 적 0  # 멍뭉이\n체력 배율 = 200\n공격력 배율 = 200\n마리 = 0\n처음 = 3초\n다시 최소 = 4초\n다시 최대 = 8초\n"
        })
    }.show()

    /** 새로 만들 코드를 보여 주고, 만들기를 누르면 진짜로 만듦 */
    private fun build(text: String, made: () -> Unit = {}) = editor("새로 만들기", text, -1, "만들기", {
        PadCode.check(PadCode.split(it), s.pack).let { r -> r.text() to r.bad }
    }) { t ->
        val all = PadCode.split(t)
        val r = refs
        var show: () -> Unit = {}
        for (b in all.filter { it.kind != PadCode.STAGE }) {
            val src = PadCode.base(b.text, r)
            if (b.kind == PadCode.ENEMY) {
                val e = s.newEnemy(src)
                r.freshEnemies.add(e)
                val a = e.anim as AnimCE
                val now = PadCustom.bodyScale(a, 9)
                put(e.de as CustomEnemy, a, null, PadCode.read(b.text, e.de as CustomEnemy, r, true), now, now)
                show = { s.openEnemy(e) }
            } else {
                val f = s.newUnit(src, true).forms[0]
                val a = f.anim as AnimCE
                val now = PadCustom.bodyScale(a, 9)
                put(f.du as CustomUnit, a, f, PadCode.read(b.text, f.du as CustomUnit, r, true), now, now)
                show = { s.openUnit(f.unit) }
            }
        }
        for (b in all.filter { it.kind == PadCode.STAGE }) {
            val st = PadCustom.newStage(s.pack, null, 0, "새 스테이지")
            PadCode.read(b.text, st, r, true).name?.let { st.names.put(it) }
            show = { s.openStage(st) }
        }
        s.save()
        s.redraw()
        show()
        made()
        StaticStore.showShortMessage(s, if (all.size > 1) "${all.size}개를 만들었어요. 공방 첫 화면에서 모두 볼 수 있어요" else "만들었어요")
    }

    // ---- 말로 고치기

    private fun fix(kind: Int, code: String, ask: String, done: (String) -> Unit) {
        val many = kind < 0
        val kinds = if (many) PadCode.split(code).map { it.kind }.distinct().ifEmpty { listOf(0) } else listOf(kind)
        val system = """너는 냥코대전쟁 시뮬레이터의 코드를 고치는 도우미야. 부탁받은 점만 바꾸고 나머지 줄은 그대로 둬. 고친 코드 전체를 적고 다른 말은 적지 마. 특수능력은 적은 것만 켜지니까 남길 것은 꼭 다시 적어.
${if (many) "코드의 '===' 줄도 그대로 둬." else "코드는 '=== ${PadCode.KINDS[kind]}' 줄로 시작해."}

# 형식
${spec(*kinds.toIntArray())}"""
        val now = if (many) code else "=== ${PadCode.KINDS[kind]}\n$code"
        val old = PadCode.split(now)
        think("AI가 고치는 중이에요", { a ->
            write(a, system, "# 지금 코드\n$now\n\n# 부탁\n$ask", { t ->
                val n = PadCode.split(t)
                if (many) join(n) else n.firstOrNull { it.kind == kind }?.text?.trim()?.plus("\n") ?: ""
            }, { t -> if (many) PadCode.check(PadCode.split(t), s.pack).text() else scratch(kind, old.firstOrNull()?.text ?: "", t) })
        }, done)
    }

    /** 진짜 캐릭터를 건드리지 않고 코드가 맞는지만 봄 */
    private fun scratch(kind: Int, old: String, t: String): String {
        if (kind == PadCode.STAGE) return Stage(PadCustom.map(s.pack)).let { PadCode.read(old, it, refs, true); PadCode.read(t, it, refs, false).text() }
        val d = if (kind == PadCode.ENEMY) CustomEnemy().apply { pack = UserProfile.getBCData().enemies.get(0); importData(pack.de) }
        else CustomUnit().apply { pack = UserProfile.getBCData().units.get(0).forms[0]; importData(pack.du) }
        PadCode.read(old, d, refs, true)
        return PadCode.read(t, d, refs, false).text()
    }

    // ---- 자동 전투

    /** 소리 없이 끝까지 싸워 봄. 뒤에서 불러야 함 */
    private fun sim(st: Stage, star: Int, lu: BasisLU): PadSim.Report {
        val old = SoundHandler.battleEnd
        SoundHandler.battleEnd = true
        try { return PadSim.run(st, star, lu, 600, 40_000) } finally { SoundHandler.battleEnd = old }
    }

    private fun lineup(fs: List<Form>): BasisLU = BasisSet.current().sele.copy().apply {
        for (r in lu.fs) r.fill(null)
        fs.distinctBy { it.unit }.take(10).forEachIndexed { i, f -> lu.fs[i / 5][i % 5] = f }
        lu.renew()
    }

    // ---- 평가받기

    private fun review(d: CustomEntity, a: AnimCE, f: Form?) {
        val now = BasisSet.current().sele
        val st = PadCustom.trial(s.pack, if (f == null) (d as CustomEnemy).pack else null, 1)
        val lu = if (f == null) now.copy() else lineup(listOf(f) + now.lu.fs.flatMap { it.filterNotNull() }.filter { it.unit !== f.unit })
        val text = code(d, a, f)
        val r = refs
        think("싸워 보고 평가하는 중이에요", {
            val rep = sim(st, 0, lu)
            // 시험장의 성은 체력이 아주 높아서 이기는 것보다 버티는지를 봄
            val ask = """# 캐릭터 코드 (${if (f == null) "적" else "아군"})
$text
# 함께 싸운 편성 (레벨 ${PadGuide.LEVEL}일 때)
${PadGuide.lineup(lu, r)}
# 자동으로 싸워 본 결과
${if (f == null) "이 적이 10초마다 끝없이 나옴. " else "보통 적과 싸움. "}적 성 체력은 100만. ${rep.text()}

이 캐릭터가 센지 약한지, 재미있는지 평가해 줘. 좋은 점, 아쉬운 점, 고치면 좋을 숫자를 구체적으로 알려 줘."""
            it.chat(TALK, listOf(ask), 1500) to rep.text()
        }) { (t, rep) ->
            s.open({ "AI 평가" }) {
                s.section("자동으로 싸워 본 결과")
                s.row(rep, "자동 전투는 사람만큼 잘하지 못해요. 참고만 해 주세요", R.drawable.pad_battle)
                s.section("평가")
                words(plain(t))
                s.section("다음에 할 일")
                s.row("이 의견대로 고치기", "AI가 코드를 고치면 보고 저장할 수 있어요", R.drawable.pad_magic) {
                    fix(if (f == null) 0 else 1, code(d, a, f), "아래 평가에서 고치면 좋다고 한 점을 반영해 줘.\n$t") { edit(d, a, f, it, "저장하기") }
                }
            }
        }
    }

    private fun words(t: String) = s.addToCard(s.text(t, 17f, s.attr(R.attr.TextPrimary)).apply { setTextIsSelectable(true); setLineSpacing(0f, 1.4f); setPadding(s.px(20f), s.px(14f), s.px(20f), s.px(14f)) }, null)

    private fun plain(t: String) = PadMaker.plain(t)

    // ---- 맵 공략

    private class Plan(val text: String, val team: List<Form>, val rep: PadSim.Report?)

    fun guide(st: Stage, star: Int) {
        var plan: Plan? = null
        val sp = s.getSharedPreferences("pad_settings", Context.MODE_PRIVATE)
        s.open({ "공략: ${s.nameOf(st)}" }) {
            s.section("AI 공략")
            val note = sp.getString("aiNote", "") ?: ""
            s.row("내 상황 알려 주기", note.ifEmpty { "가진 캐릭터나 막히는 곳을 적으면 더 잘 맞춰 줘요" }, R.drawable.pad_number) {
                askLong("내 상황", "예: 기본 고양이와 레어만 있어요. 보스가 나오면 바로 밀려요", note) { sp.edit().putString("aiNote", it).apply(); s.redraw() }
            }.text = if (note.isEmpty()) "쓰기" else "고치기"
            s.row(if (plan == null) "AI에게 물어보기" else "다시 물어보기", "지금 편성으로 자동 전투를 해 보고, 진짜 능력치를 보고 알려 줘요", R.drawable.pad_magic) { need { plan(st, star, note) { plan = it; s.redraw() } } }
            s.row("지금 편성으로 자동 전투", "AI 없이 이길 수 있는지만 빨리 봐요", R.drawable.pad_battle) {
                val lu = BasisSet.current().sele.copy()
                think("싸워 보는 중이에요", { sim(st, star, lu) }) { r -> s.dialog().setTitle(if (r.win) "이겼어요" else "못 이겼어요").setMessage(r.text() + "\n\n자동 전투는 사람만큼 잘하지 못해요.").setPositiveButton("확인", null).show() }
            }

            plan?.let { p ->
                s.section("깨는 방법")
                words(p.text)
                if (p.team.isNotEmpty()) {
                    s.section("추천 편성")
                    p.team.forEach { f -> s.row(s.nameOf(f), "비용 ${f.du.price}, 사거리 ${f.du.range}", s.iconOf(f)) }
                    p.rep?.let { s.row("자동 전투: ${it.text()}", "자동 전투는 사람만큼 잘하지 못해요. 져도 직접 하면 이길 수 있어요", R.drawable.pad_battle) }
                    s.row("이 편성 저장하기", "새 편성으로 저장하고 바로 골라 둬요. 원래 편성은 그대로예요", R.drawable.pad_lineup) { keep(st, p.team) }
                }
            }
            s.section("전투")
            s.row("이 맵으로 전투하기", "전투 준비 화면으로 가요", R.drawable.pad_battle) {
                s.save()
                s.startActivity(Intent(s, BattlePrepare::class.java).putExtra("Data", JsonEncoder.encode(st.id).toString()).putExtra("selection", star))
            }

            s.section("이 맵")
            val limit = PadGuide.limit(st, star).removePrefix(", ")
            s.row("적 성 체력 ${st.health}", "길이 ${st.len}, 적은 한꺼번에 ${st.max}마리까지" + if (limit.isEmpty()) "" else "\n$limit", R.drawable.pad_castle)
            val m = PadGuide.star(st, star)
            st.data.datas.mapNotNull { l -> (common.pack.Identifier.get(l.enemy) as? Enemy)?.let { it to l } }.sortedWith(compareBy({ -it.second.boss }, { -it.first.de.hp.toLong() * it.second.multiple })).distinctBy { it.first }.take(20).forEach { (e, l) ->
                s.row(s.nameOf(e) + if (l.boss > 0) " (보스)" else "", "체력 ${(e.de.hp.toLong() * l.multiple * m / 100).toLong()}, 사거리 ${e.de.range}, ${if (l.number == 0) "끝없이" else "${l.number}마리"}", s.iconOf(e))
            }
        }
    }

    private fun keep(st: Stage, team: List<Form>) = s.guard {
        val b = BasisSet.current().add()
        b.name = "AI 공략 " + s.nameOf(st).take(12)
        team.take(10).forEachIndexed { i, f -> b.lu.fs[i / 5][i % 5] = f }
        b.lu.renew()
        StaticStore.saveLineUp(s, true)
        PadPrefs.keepLineup(s)
        StaticStore.showShortMessage(s, "${b.name} 편성을 저장했어요")
    }

    private fun plan(st: Stage, star: Int, note: String, done: (Plan) -> Unit) {
        val r = refs
        val now = BasisSet.current().sele.copy()
        think("맵을 살펴보는 중이에요", { a ->
            val first = sim(st, star, now)
            val team = PadGuide.candidates(st, star).joinToString("") { "- " + PadGuide.unit(it, r) + "\n" }
            val ask = """# 맵
${PadGuide.stage(st, star, r)}
# 지금 편성 (레벨 ${PadGuide.LEVEL}일 때 능력치)
${PadGuide.lineup(now, r)}
# 지금 편성으로 자동 전투를 한 결과
${first.text()}

# 쓸 만한 아군 (레벨 ${PadGuide.LEVEL}일 때 능력치)
$team
# 내 상황
${note.ifEmpty { "따로 없음" }}

이 맵을 깨는 방법을 알려 줘."""
            val system = """너는 냥코대전쟁을 아주 잘하는 친구야. 아래 자료의 숫자만 믿고, 어려운 맵을 깨는 방법을 쉬운 한국어로 알려 줘.
- 가장 위험한 적과 이유, 시작할 때 할 일, 보스가 나올 때 할 일, 자주 하는 실수 순서로 짧게 적어.
- 내 상황에 가진 캐릭터를 말했으면 꼭 그 안에서만 골라.
- 출격 제한이 있으면 지켜.
- 자료에 없는 능력이나 숫자는 지어내지 마.
- 꾸미는 기호나 이모티콘은 쓰지 마.
- 마지막 줄은 꼭 이렇게 적어. 지금 편성이나 쓸 만한 아군에서 값싼 방패 2개에서 3개를 넣어 5개에서 10개를 골라.
추천 편성 = 아군 0-3, 아군 1-3"""
            fun cut(t: String): Pair<String, List<Form>> {
                val l = t.split('\n').lastOrNull { it.replace(" ", "").replace("*", "").startsWith("추천편성") } ?: return t to emptyList()
                val fs = l.substringAfter('=', l.substringAfter(':', "")).replace("*", "").split(',').mapNotNull { r.find(it) as? Form }.distinctBy { it.unit }.filter { PadGuide.allowed(it, st, star) }
                return t.replace(l, "").trim() to fs.take(10)
            }
            val one = a.chat(system, listOf(ask), 3000)
            val (t1, f1) = cut(one)
            if (f1.isEmpty()) return@think Plan(plain(t1), f1, null)
            val r1 = sim(st, star, lineup(f1))
            if (r1.win) return@think Plan(plain(t1), f1, r1)
            // 추천한 편성이 지면 결과를 알려 주고 한 번 더 생각하게 함
            val two = try { a.chat(system, listOf(ask, one, "추천한 편성으로 자동 전투를 해 보니 이랬어요. ${r1.text()}\n왜 그런지 생각해서 편성과 방법을 고치고, 처음부터 다시 적어 줘."), 3000) } catch (_: PadAi.Failed) { null }
            val (t2, f2) = two?.let { cut(it) } ?: ("" to emptyList())
            if (f2.isEmpty()) return@think Plan(plain(t1), f1, r1)
            val r2 = sim(st, star, lineup(f2))
            if (r2.win || r2.enemyBase < r1.enemyBase || (r2.enemyBase == r1.enemyBase && r2.seconds > r1.seconds)) Plan(plain(t2), f2, r2) else Plan(plain(t1), f1, r1)
        }, done)
    }

    companion object {
        fun plain(t: String) = t.replace("**", "").replace(Regex("(?m)^#{1,6} *"), "").replace(Regex("(?m)^[*] "), "- ").replace("`", "").trim()

        private val GOOD = Color.rgb(46, 150, 84)
        private val BAD = Color.rgb(214, 60, 60)
        const val TALK = "너는 냥코대전쟁 시뮬레이터를 잘 아는 친구야. 쉬운 한국어로 짧고 구체적으로 말해 줘. 준 자료에 없는 숫자는 지어내지 마. 꾸미는 기호나 이모티콘은 쓰지 마. 시간은 30프레임이 1초야."
    }
}
