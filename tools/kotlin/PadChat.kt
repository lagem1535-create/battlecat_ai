package com.mandarin.bcu

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.mandarin.bcu.androidutil.StaticStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

/** AI와 이야기하는 창. AI가 코드를 적으면 바로 만들 수 있는 버튼을 붙임 */
class PadChat(private val s: CustomStudio, private val system: () -> String, private val plain: (String) -> String, private val make: (String, () -> Unit) -> Unit) {
    private val file = File(s.filesDir, "ai_chat.json")
    /** 내 말과 AI의 답을 번갈아 담음 */
    private val talk = ArrayList<String>()
    private lateinit var box: LinearLayout
    private lateinit var scroll: ScrollView
    private var live: PadAi? = null
    private var d: Dialog? = null

    init {
        try { JSONArray(file.readText()).let { a -> for (i in 0 until a.length()) talk.add(a.getString(i)) } } catch (_: Exception) {}
        if (talk.size % 2 == 1) talk.removeAt(talk.size - 1)
    }

    private fun save() {
        while (talk.size > KEEP) repeat(2) { talk.removeAt(0) }
        try { file.writeText(JSONArray(talk).toString()) } catch (e: Exception) { e.printStackTrace() }
    }

    fun open() {
        val d = Dialog(s, if (PadPrefs.light(s)) android.R.style.Theme_DeviceDefault_Light_NoActionBar else android.R.style.Theme_DeviceDefault_NoActionBar)
        box = LinearLayout(s).apply { orientation = LinearLayout.VERTICAL; setPadding(s.px(24f), s.px(12f), s.px(24f), s.px(12f)) }
        scroll = ScrollView(s).apply { addView(box); isFillViewport = true }
        val input = EditText(s).apply {
            hint = "하고 싶은 말을 적어요"
            textSize = 18f
            maxLines = 5
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setTextColor(s.attr(R.attr.TextPrimary))
            setHintTextColor(s.attr(R.attr.HintPrimary))
        }
        fun button(label: String, main: Boolean, click: () -> Unit) = s.text(label, 18f, INK, true).apply {
            gravity = Gravity.CENTER
            setBackgroundResource(if (main) R.drawable.pad_btn_yellow else R.drawable.pad_btn_white)
            setPadding(s.px(20f), 0, s.px(20f), s.px(6f))
            minHeight = s.px(56f)
            isFocusable = true
            setOnClickListener { click() }
        }
        val go = button("보내기", true) {}
        fun send() {
            val a = live
            if (a != null) { a.stop(); return }
            val t = input.text.toString().trim()
            if (t.isEmpty()) return
            input.setText("")
            ask(t, { go.text = it }) { input.setText(t); input.setSelection(t.length) }
        }
        go.setOnClickListener { send() }
        input.setOnKeyListener { _, k, e -> (k == KeyEvent.KEYCODE_ENTER && !e.isShiftPressed).also { if (it && e.action == KeyEvent.ACTION_DOWN && live == null) send() } }
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val head = LinearLayout(s).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(s.px(16f), s.px(8f), s.px(16f), s.px(8f))
            addView(s.text("AI 채팅", 24f, s.attr(R.attr.TextPrimary), true), LinearLayout.LayoutParams(0, wrap, 1f))
            addView(button("새 대화", false) {
                if (live == null && talk.isNotEmpty()) s.ask("지금까지 한 이야기를 지울까요?", "지우기") { talk.clear(); file.delete(); fill() }
            })
            addView(button("닫기", false) { d.dismiss() }, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = s.px(8f) })
        }
        val foot = LinearLayout(s).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(s.px(16f), s.px(8f), s.px(16f), s.px(12f))
            addView(input, LinearLayout.LayoutParams(0, wrap, 1f))
            addView(go, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = s.px(8f) })
        }
        d.setContentView(LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(s.attr(R.attr.backgroundPrimary))
            addView(head)
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(foot)
        })
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        d.setOnDismissListener { live?.stop() }
        this.d = d
        fill()
        d.show()
    }

    private fun fill() {
        box.removeAllViews()
        if (talk.isEmpty()) {
            box.addView(s.text("냥코와 만들기에 대해 무엇이든 물어보세요.", 18f, s.attr(R.attr.TextPrimary), true).apply { setPadding(0, s.px(20f), 0, s.px(8f)) })
            for (x in listOf("검은 적에게 강한 고양이를 만들어 줘", "보스가 나오면 바로 져요. 어떻게 해요?", "내가 만든 적 가운데 누가 제일 세요?"))
                box.addView(s.text(x, 17f, INK).apply {
                    setBackgroundResource(R.drawable.pad_btn_white)
                    setPadding(s.px(20f), s.px(14f), s.px(20f), s.px(18f))
                    setOnClickListener { if (live == null) ask(x, {}, {}) }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = s.px(8f) })
        }
        talk.forEachIndexed { i, t -> bubble(t, i % 2 == 0) }
        down()
    }

    private fun down() { scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) } }

    private fun bubble(t: String, mine: Boolean): TextView {
        val blocks = if (mine) emptyList() else PadCode.split(t)
        // 코드는 버튼으로 열어 보므로 말만 보여 줌
        val words = if (blocks.isEmpty()) t else t.replace(Regex("(?s)```.*?(```|$)"), "").let { if (it.contains("===")) it.substringBefore("===") else it }.replace(Regex("\n{3,}"), "\n\n")
        val v = s.text(if (mine) words else plain(words).ifEmpty { "코드를 적었어요." }, 17f, if (mine) INK else s.attr(R.attr.TextPrimary)).apply {
            setTextIsSelectable(true)
            setLineSpacing(0f, 1.35f)
            setPadding(s.px(18f), s.px(12f), s.px(18f), s.px(14f))
            maxWidth = (s.resources.displayMetrics.widthPixels * 0.72f).toInt()
            if (mine) background = GradientDrawable().apply { setColor(Color.rgb(255, 224, 120)); setStroke(s.px(2f), INK) }
            else setBackgroundResource(R.drawable.pad_panel)
        }
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        box.addView(v, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = s.px(12f); gravity = if (mine) Gravity.END else Gravity.START })
        if (blocks.isNotEmpty()) box.addView(s.text("코드 보고 만들기 (${blocks.joinToString(", ") { PadCode.KINDS[it.kind] }})", 17f, INK, true).apply {
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.pad_btn_yellow)
            setPadding(s.px(20f), s.px(10f), s.px(20f), s.px(16f))
            isFocusable = true
            setOnClickListener { make(t) { d?.dismiss() } }
        }, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = s.px(6f) })
        return v
    }

    private fun ask(t: String, label: (String) -> Unit, failed: () -> Unit) {
        val a = PadAi(s)
        if (talk.isEmpty()) box.removeAllViews()
        live = a
        label("그만")
        val mine = bubble(t, true)
        val w = bubble("생각하는 중이에요", false)
        down()
        val sys = system()
        val say = talk.takeLast(SEND) + t
        s.lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { a.chat(sys, say, 3000).ifEmpty { throw PadAi.Failed("빈 답이 왔어요. 다시 물어봐 주세요") } } }
            live = null
            label("보내기")
            box.removeView(w)
            r.onSuccess { talk.add(t); talk.add(it); save(); bubble(it, false) }.onFailure {
                box.removeView(mine)
                failed()
                StaticStore.showShortMessage(s, (it as? PadAi.Failed)?.message ?: "문제가 생겼어요 (${it.javaClass.simpleName})")
                if (talk.isEmpty()) fill()
            }
            down()
        }
    }

    companion object {
        /** 다른 창에서 한 이야기를 뒤에 이어 붙임 */
        fun add(c: android.content.Context, more: List<String>) {
            val f = File(c.filesDir, "ai_chat.json")
            val old = try { JSONArray(f.readText()) } catch (_: Exception) { JSONArray() }
            more.forEach { old.put(it) }
            try { f.writeText(old.toString()) } catch (e: Exception) { e.printStackTrace() }
        }

        private val INK = Color.rgb(27, 20, 24)
        /** 저장하는 말의 수와 한 번에 보내는 말의 수. 둘 다 짝수 */
        private const val KEEP = 60
        private const val SEND = 12
    }
}
