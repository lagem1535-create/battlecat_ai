package com.mandarin.bcu

import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.appcompat.view.WindowCallbackWrapper
import androidx.lifecycle.lifecycleScope
import com.mandarin.bcu.androidutil.StaticStore
import com.mandarin.bcu.androidutil.battle.BattleView
import common.battle.BasisSet
import common.pack.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 모든 화면에서 음량 올리기 두 번 누르기를 알아챔 */
class PadApp : Application(), Application.ActivityLifecycleCallbacks {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(this)
        PadCustom.current = getSharedPreferences("pad_settings", Context.MODE_PRIVATE).getString("pack", "") ?: ""
    }

    override fun onActivityPostCreated(a: Activity, b: Bundle?) {}
    override fun onActivityCreated(a: Activity, b: Bundle?) {}
    override fun onActivityStarted(a: Activity) {
        val w = a.window ?: return
        if (a is ComponentActivity && w.callback !is Keys) w.callback = Keys(w.callback ?: return, a)
    }
    override fun onActivityResumed(a: Activity) {}
    override fun onActivityPaused(a: Activity) {}
    override fun onActivityStopped(a: Activity) {}
    override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
    override fun onActivityDestroyed(a: Activity) {}

    @Suppress("RestrictedApi")
    private class Keys(base: Window.Callback, private val a: ComponentActivity) : WindowCallbackWrapper(base) {
        override fun dispatchKeyEvent(e: KeyEvent) = VolumeTap.take(a, e) || super.dispatchKeyEvent(e)
    }
}

/** 음량 올리기를 빠르게 두 번 눌렀는지 봄. 한 번 누르면 평소처럼 음량이 올라감 */
object VolumeTap {
    private const val GAP = 450L
    private var last = 0L
    private var level = 0
    private var eat = false
    private var seen = 0L to -1
    private var result = false

    fun take(a: ComponentActivity, e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_VOLUME_UP) return false
        // 같은 누르기가 두 번 전해져도 한 번만 셈
        val id = e.eventTime to e.action
        if (id == seen) return result
        seen = id
        result = check(a, e)
        return result
    }

    private fun check(a: ComponentActivity, e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_UP) return eat.also { eat = false }
        if (e.repeatCount > 0) return eat
        if (!PadPrefs(a).aiKey) return false
        val am = a.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val now = e.eventTime
        if (now - last < GAP) {
            last = 0L
            eat = true
            // 첫 번째 누르기로 올라간 음량을 되돌림
            try { am.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0) } catch (_: SecurityException) {}
            PadPopup.toggle(a)
            return true
        }
        last = now
        level = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return false
    }
}

/** 어느 화면에서나 아래에서 올라오는 AI 창. 전투 중이면 전투를 멈춤 */
class PadPopup private constructor(private val a: ComponentActivity) {
    private val light = PadPrefs.light(a)
    private val ink = if (light) INK else Color.WHITE
    private val battle: BattleView? = (a as? BattleSimulation)?.findViewById<View>(R.id.battleView) as? BattleView
    private var held = false
    private var live: PadAi? = null
    private lateinit var box: LinearLayout
    private lateinit var scroll: ScrollView
    private val d = Dialog(a, android.R.style.Theme_DeviceDefault_Light_NoActionBar)

    private fun px(v: Float) = StaticStore.dptopx(v, a)

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(a).apply { text = s; PixelFont.set(this, size, bold); setTextColor(color); setLineSpacing(0f, 1.35f) }

    private fun button(s: String, main: Boolean, click: () -> Unit) = text(s, 17f, INK, true).apply {
        gravity = Gravity.CENTER
        setBackgroundResource(if (main) R.drawable.pad_btn_yellow else R.drawable.pad_btn_white)
        setPadding(px(16f), px(8f), px(16f), px(14f))
        isFocusable = true
        setOnClickListener { click() }
    }

    private fun show() {
        if (battle != null && !battle.paused) { battle.paused = true; held = true }
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val full = ViewGroup.LayoutParams.MATCH_PARENT
        box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        scroll = object : ScrollView(a) {
            override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, View.MeasureSpec.makeMeasureSpec((a.resources.displayMetrics.heightPixels * 0.42f).toInt(), View.MeasureSpec.AT_MOST))
        }.apply { addView(box) }
        val input = EditText(a).apply {
            hint = "AI에게 물어보세요"
            textSize = 18f
            maxLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setTextColor(ink)
            setHintTextColor(Color.rgb(134, 144, 160))
        }
        val go = button("보내기", true) {}
        fun send(t: String) { if (live == null && t.isNotEmpty()) { input.setText(""); ask(t, { go.text = it }) { input.setText(t) } } }
        go.setOnClickListener { live?.stop() ?: send(input.text.toString().trim()) }
        input.setOnKeyListener { _, k, e -> (k == KeyEvent.KEYCODE_ENTER && !e.isShiftPressed).also { if (it && e.action == KeyEvent.ACTION_DOWN) send(input.text.toString().trim()) } }

        val panel = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(if (light) Color.WHITE else Color.rgb(34, 38, 48)); setStroke(px(3f), INK) }
            setPadding(px(20f), px(14f), px(20f), px(16f))
            isClickable = true
            addView(LinearLayout(a).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(text(if (held) "AI 도우미  전투를 멈췄어요" else "AI 도우미", 20f, ink, true), LinearLayout.LayoutParams(0, wrap, 1f))
                if (battle == null && loaded()) addView(button("크게 열기", false) { PadChat.add(a, talk); talk.clear(); d.dismiss(); a.startActivity(Intent(a, CustomStudio::class.java).putExtra("chat", true)) })
                addView(button("닫기", false) { d.dismiss() }, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = px(8f) })
            })
            addView(scroll, LinearLayout.LayoutParams(full, wrap))
        }
        if (!PadAi(a).ready) {
            box.addView(text("먼저 AI를 연결해 주세요. 주소나 키를 넣으면 여기서 바로 물어볼 수 있어요.", 17f, ink).apply { setPadding(0, px(12f), 0, px(12f)) })
            box.addView(button("AI 연결하기", true) { d.dismiss(); a.startActivity(Intent(a, PadAiScreen::class.java)) }, LinearLayout.LayoutParams(wrap, wrap))
        } else {
            if (key != where()) { talk.clear(); key = where() }
            talk.forEachIndexed { i, t -> bubble(t, i % 2 == 0) }
            panel.addView(HorizontalScrollView(a).apply {
                isHorizontalScrollBarEnabled = false
                addView(LinearLayout(a).apply { chips().forEach { c -> addView(button(c, false) { send(c) }, LinearLayout.LayoutParams(wrap, wrap).apply { marginEnd = px(8f) }) } })
            }, LinearLayout.LayoutParams(full, wrap).apply { topMargin = px(10f) })
            panel.addView(LinearLayout(a).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(input, LinearLayout.LayoutParams(0, wrap, 1f))
                addView(go, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = px(8f) })
            }, LinearLayout.LayoutParams(full, wrap).apply { topMargin = px(8f) })
        }

        val wide = minOf(a.resources.displayMetrics.widthPixels - px(24f), px(1100f))
        d.setContentView(LinearLayout(a).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            setPadding(0, 0, 0, px(12f))
            setOnClickListener { d.dismiss() }
            addView(panel, LinearLayout.LayoutParams(wide, wrap))
        })
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.argb(110, 0, 0, 0)))
            setLayout(full, full)
            setWindowAnimations(android.R.style.Animation_InputMethod)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        }
        d.setOnKeyListener { _, _, e -> VolumeTap.take(a, e) }
        d.setOnDismissListener {
            live?.stop()
            if (now === this) now = null
            // 내가 멈춘 전투만 다시 이어 감
            if (held) battle?.let { it.paused = false; it.invalidate() }
        }
        d.show()
        down()
    }

    private fun down() { scroll.post { scroll.fullScroll(View.FOCUS_DOWN) } }

    private fun bubble(t: String, mine: Boolean): View {
        val v = text(if (mine) t else PadMaker.plain(t), 17f, if (mine) INK else ink).apply {
            setTextIsSelectable(true)
            setPadding(px(14f), px(9f), px(14f), px(10f))
            background = GradientDrawable().apply { setColor(if (mine) Color.rgb(255, 224, 120) else if (light) Color.rgb(238, 242, 250) else Color.rgb(52, 58, 72)); setStroke(px(2f), INK) }
        }
        box.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(8f); gravity = if (mine) Gravity.END else Gravity.START })
        return v
    }

    private fun ask(t: String, label: (String) -> Unit, failed: () -> Unit) {
        val ai = PadAi(a)
        live = ai
        label("그만")
        val mine = bubble(t, true)
        val wait = bubble("생각하는 중이에요", false)
        down()
        val sys = try { system() } catch (e: Exception) { e.printStackTrace(); PadMaker.TALK }
        val say = talk.takeLast(8) + t
        a.lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ai.chat(sys, say, 1200).ifEmpty { throw PadAi.Failed("빈 답이 왔어요. 다시 물어봐 주세요") } } }
            live = null
            label("보내기")
            box.removeView(wait)
            r.onSuccess { talk.add(t); talk.add(it); bubble(it, false) }.onFailure {
                box.removeView(mine)
                if (!d.isShowing) return@launch
                failed()
                StaticStore.showShortMessage(a, (it as? PadAi.Failed)?.message ?: "문제가 생겼어요 (${it.javaClass.simpleName})")
            }
            down()
        }
    }

    private fun loaded() = try { StaticStore.LUread && UserProfile.getBCData().units.size() > 0 } catch (_: Exception) { false }

    /** 전투마다, 그리고 전투 밖은 따로 이야기함 */
    private fun where() = battle?.let { "battle" + System.identityHashCode(it) } ?: "app"

    private fun chips() = if (battle != null) listOf("지금 뭐 해야 해?", "저 적은 어떻게 막아?", "이대로 이길 수 있을까?", "다음에 누구를 낼까?")
    else listOf("이 화면에서 뭘 할 수 있어?", "내 편성 봐 줘", "재미있는 캐릭터 생각해 줘")

    private fun system(): String {
        val b = StringBuilder(PadMaker.TALK).append("\n세 문장에서 여섯 문장으로 짧게 답해. ")
        if (!loaded()) return b.append("사용자는 냥시뮬 패드 앱의 '${SCREENS[a.javaClass.simpleName] ?: "앱"}' 화면을 보고 있어.").toString()
        val r = PadCode.Refs(PadCustom.pack())
        if (battle != null) {
            val sb = battle.painter.bf.sb
            b.append("사용자는 전투를 잠깐 멈추고 물어보는 거야. 아래 지금 상황의 숫자를 보고 바로 할 일부터 말해.\n\n# 지금 전투\n").append(PadGuide.battle(sb, r)).append("\n# 이 맵에 나오는 적\n").append(PadGuide.stage(sb.st, sb.est.star, r))
                .append("\n# 편성 (레벨 ${PadGuide.LEVEL}일 때 능력치)\n").append(PadGuide.lineup(sb.b, r))
        } else b.append("사용자는 냥시뮬 패드 앱의 '${SCREENS[a.javaClass.simpleName] ?: "앱"}' 화면을 보고 있어.\n이 앱에서 할 수 있는 것: $ABOUT\n\n# 지금 편성 (레벨 ${PadGuide.LEVEL}일 때 능력치)\n").append(PadGuide.lineup(BasisSet.current().sele, r))
        return b.toString()
    }

    companion object {
        private val INK = Color.rgb(27, 20, 24)
        private var now: PadPopup? = null
        private var key = ""
        private val talk = ArrayList<String>()

        private val SCREENS = mapOf("MainActivity" to "메뉴", "CheckUpdateScreen" to "시작", "CustomStudio" to "커스텀 공방", "LineUpScreen" to "편성", "BattlePrepare" to "전투 준비", "MapList" to "맵 목록", "StageList" to "스테이지 목록", "StageInfo" to "스테이지 정보",
            "EnemyList" to "적 목록", "EnemyInfo" to "적 정보", "UnitInfo" to "아군 정보", "AnimationViewer" to "아군 목록", "DexScreen" to "도감", "PadSettings" to "패드 설정", "MusicList" to "음악", "PackManagement" to "팩 관리")
        private const val ABOUT = "모든 스테이지에서 전투해 보기, 편성 짜기, 적과 아군 도감 보기, 커스텀 공방에서 적과 아군과 스테이지와 동작 만들기, AI 채팅과 맵 공략, 코드로 고치기, 백업, 음악 듣기"

        /** 열려 있으면 닫고, 아니면 엶 */
        fun toggle(a: ComponentActivity) {
            now?.let { if (it.d.isShowing) { it.d.dismiss(); return } }
            if (a.isFinishing) return
            now = PadPopup(a).also { it.show() }
        }
    }
}
