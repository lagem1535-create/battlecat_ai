package com.mandarin.bcu

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.mandarin.bcu.androidutil.LocaleManager
import com.mandarin.bcu.androidutil.StaticStore

/** 패드 전용 세부 설정 화면 */
class PadSettings : AppCompatActivity() {
    private lateinit var prefs: PadPrefs
    private lateinit var list: LinearLayout
    private lateinit var card: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = getSharedPreferences(StaticStore.CONFIG, Context.MODE_PRIVATE)
        setTheme(if (shared.getBoolean("theme", true)) R.style.AppTheme_day else R.style.AppTheme_night)
        setContentView(R.layout.activity_pad_settings)
        prefs = PadPrefs(this)
        list = findViewById(R.id.padlist)
        findViewById<View>(R.id.padback).setOnClickListener { close() }
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = close()
        })
        build()
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.langChange(newBase, newBase.getSharedPreferences(StaticStore.CONFIG, Context.MODE_PRIVATE).getInt("Language", 0)))
    }

    /** 메뉴 열 개수가 바로 바뀌도록 메인 화면을 새로 엶 */
    private fun close() {
        startActivity(android.content.Intent(this, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    private fun build() {
        list.removeAllViews()

        section("화면")
        choice("메뉴 열 개수", "한 줄에 보여줄 메뉴 카드 수", "columns", 0, listOf("자동" to 0, "2열" to 2, "3열" to 3, "4열" to 4))
        toggle("큰 메뉴 카드", "메뉴 카드를 더 높게 보여줘요", "bigCards", true)
        slider("전투 버튼 크기", "속도와 일시정지 버튼 크기", "buttonDp", 64, 40, 96, "dp")

        section("전투")
        slider("시작 속도", "0은 보통, 숫자가 클수록 빨라요", "startSpeed", 0, -3, 3, "")

        section("게임패드")
        toggle("게임패드 사용", "블루투스나 USB 컨트롤러로 조작해요", "gamepad", true)
        toggle("버튼 진동", "명령을 누르면 기기가 짧게 진동해요", "vibrate", true)
        toggle("커서 끝에서 반대쪽으로", "오른쪽 끝에서 한 번 더 누르면 왼쪽 끝으로 가요", "wrap", true)
        slider("커서 두께", "고른 고양이를 감싸는 테두리", "cursorDp", 4, 2, 10, "dp")
        slider("화면 이동 속도", "오른쪽 스틱으로 전장을 움직이는 속도", "cameraSpeed", 5, 1, 15, "")
        slider("스틱 무시 범위", "스틱이 저절로 움직이면 값을 올려요", "deadZone", 25, 5, 60, "%")
        toggle("화면 이동 반대로", "오른쪽 스틱의 좌우를 바꿔요", "invertCamera", false)

        section("버튼 바꾸기")
        PadPrefs.Act.values().forEach { a ->
            val value = row(a.label, "눌러서 새 버튼을 정해요")
            value.text = PadPrefs.keyName(prefs.key(a))
            (value.parent as View).setOnClickListener { capture(a) }
        }

        section("키보드")
        toggle("키보드 사용", "1~0 출격, W 지갑, 스페이스 대포, P 일시정지, 방향키 커서", "keyboard", true)

        section("초기화")
        val reset = row("패드 설정 초기화", "이 화면의 설정만 처음 값으로 돌려요")
        reset.text = "초기화"
        (reset.parent as View).setOnClickListener {
            AlertDialog.Builder(this).setMessage("패드 설정을 처음 값으로 돌릴까요?")
                .setPositiveButton("초기화") { _, _ -> prefs.sp.edit().clear().apply(); build() }
                .setNegativeButton("취소", null).show()
        }
    }

    private fun capture(a: PadPrefs.Act) {
        val d = AlertDialog.Builder(this).setTitle(a.label).setMessage("컨트롤러에서 쓸 버튼을 눌러 주세요.")
            .setNegativeButton("취소", null).create()
        d.setOnKeyListener { _, code, e ->
            if (!KeyEvent.isGamepadButton(code)) return@setOnKeyListener false
            if (e.action == KeyEvent.ACTION_UP) {
                prefs.bind(a, code)
                d.dismiss()
                build()
            }
            true
        }
        d.show()
    }

    private fun px(dp: Float) = StaticStore.dptopx(dp, this)

    private fun attr(id: Int): Int = TypedValue().let { theme.resolveAttribute(id, it, true); it.data }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun section(title: String) {
        list.addView(text(title, 16f, ContextCompat.getColor(this, R.color.pad_orange), true).apply {
            setPadding(px(8f), px(24f), 0, px(8f))
        })
        card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipToOutline = true
            background = GradientDrawable().apply {
                setColor(attr(R.attr.ButtonPrimary))
                cornerRadius = px(20f).toFloat()
                setStroke(px(1.5f), attr(R.attr.TableBorder))
            }
        }
        list.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** 왼쪽에 이름과 설명, 오른쪽에 값이 있는 한 줄 */
    private fun base(title: String, sub: String) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = px(76f)
        setPadding(px(20f), px(12f), px(20f), px(12f))
        isFocusable = true
        val tv = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        setBackgroundResource(tv.resourceId)
        val col = LinearLayout(this@PadSettings).apply { orientation = LinearLayout.VERTICAL }
        col.addView(text(title, 18f, attr(R.attr.TextPrimary), true))
        col.addView(text(sub, 14f, attr(R.attr.HintPrimary)))
        addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(this)
    }

    private fun row(title: String, sub: String): TextView {
        val v = text("", 18f, ContextCompat.getColor(this, R.color.pad_orange), true)
        v.setPadding(px(16f), 0, 0, 0)
        base(title, sub).addView(v)
        return v
    }

    private fun toggle(title: String, sub: String, key: String, def: Boolean) {
        val s = SwitchCompat(this).apply {
            isChecked = prefs.sp.getBoolean(key, def)
            thumbTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.pad_orange))
            setOnCheckedChangeListener { _, on -> prefs.sp.edit().putBoolean(key, on).apply() }
            contentDescription = title
            isFocusable = false
        }
        base(title, sub).apply {
            addView(s)
            setOnClickListener { s.toggle() }
        }
    }

    private fun choice(title: String, sub: String, key: String, def: Int, items: List<Pair<String, Int>>) {
        val v = row(title, sub)
        fun show() { v.text = items.first { it.second == prefs.sp.getInt(key, def) }.first }
        show()
        (v.parent as View).setOnClickListener {
            AlertDialog.Builder(this).setTitle(title).setItems(items.map { it.first }.toTypedArray()) { _, i ->
                prefs.sp.edit().putInt(key, items[i].second).apply()
                show()
            }.show()
        }
    }

    private fun slider(title: String, sub: String, key: String, def: Int, min: Int, max: Int, unit: String) {
        val r = base(title, sub).apply { isFocusable = false }
        val v = text("", 18f, ContextCompat.getColor(this, R.color.pad_orange), true).apply { gravity = Gravity.END }
        val bar = SeekBar(this).apply {
            this.max = max - min
            progress = prefs.sp.getInt(key, def) - min
            contentDescription = title
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    v.text = "${p + min}$unit"
                    if (user) prefs.sp.edit().putInt(key, p + min).apply()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        v.text = "${prefs.sp.getInt(key, def)}$unit"
        r.addView(bar, LinearLayout.LayoutParams(0, px(48f), 1f))
        r.addView(v, LinearLayout.LayoutParams(px(64f), ViewGroup.LayoutParams.WRAP_CONTENT))
    }
}
