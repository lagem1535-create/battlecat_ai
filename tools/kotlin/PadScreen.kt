package com.mandarin.bcu

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.mandarin.bcu.androidutil.LocaleManager
import com.mandarin.bcu.androidutil.StaticStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 패드용 화면의 공통 부품: 제목 줄, 카드, 스위치, 슬라이더, 숫자 입력 */
abstract class PadScreen : AppCompatActivity() {
    protected lateinit var list: LinearLayout
    private lateinit var card: LinearLayout
    val orange get() = ContextCompat.getColor(this, R.color.pad_orange)

    /** 화면 테마(밝게/어둡게)에 맞는 창 */
    fun dialog(): AlertDialog.Builder = AlertDialog.Builder(this, PadPrefs.dialogTheme(this))

    /** 게임 자료와 편성, 내 팩을 읽은 뒤 done을 부름. 이미 읽었으면 바로 끝남 */
    protected fun loadGame(done: (common.pack.PackData.UserPack) -> Unit) {
        com.mandarin.bcu.androidutil.io.DefineItf.check(this)
        com.mandarin.bcu.androidutil.io.AContext.check()
        (common.CommonStatic.ctx as com.mandarin.bcu.androidutil.io.AContext).updateActivity(this)
        val wait = text("게임 자료를 읽는 중이에요", 18f, attr(R.attr.TextPrimary)).apply { setPadding(px(8f), px(32f), 0, 0) }
        list.addView(wait)
        lifecycleScope.launch {
            try {
                val p = withContext(Dispatchers.IO) {
                    com.mandarin.bcu.androidutil.Definer.define(this@PadScreen, { }, { t -> runOnUiThread { wait.text = t } })
                    if (!StaticStore.LUread) {
                        try { common.battle.BasisSet.read() } catch (e: Exception) { e.printStackTrace() }
                        StaticStore.LUread = true
                        PadPrefs.ensureSavedLineup(this@PadScreen)
                    }
                    PadCustom.pack()
                }
                list.removeAllViews()
                done(p)
            } catch (e: Exception) {
                e.printStackTrace()
                wait.text = "열지 못했어요: ${e.message}"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = getSharedPreferences(StaticStore.CONFIG, Context.MODE_PRIVATE)
        setTheme(if (shared.getBoolean("theme", true)) R.style.AppTheme_day else R.style.AppTheme_night)
        setContentView(R.layout.activity_pad_settings)
        list = findViewById(R.id.padlist)
        findViewById<View>(R.id.padback).setOnClickListener { goBack() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goBack()
        })
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.langChange(newBase, newBase.getSharedPreferences(StaticStore.CONFIG, Context.MODE_PRIVATE).getInt("Language", 0)))
    }

    protected abstract fun goBack()

    protected fun setHead(s: String) {
        findViewById<TextView>(R.id.padtitle).text = s
    }

    fun px(dp: Float) = StaticStore.dptopx(dp, this)

    fun attr(id: Int): Int = TypedValue().let { theme.resolveAttribute(id, it, true); it.data }

    fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    protected fun addToCard(v: View, dp: Float) {
        card.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(dp)))
    }

    protected fun section(title: String) {
        list.addView(text(title, 16f, orange, true).apply { setPadding(px(8f), px(24f), 0, px(8f)) })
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
    protected fun base(title: String, sub: String, icon: Any? = null) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = px(72f)
        setPadding(px(20f), px(10f), px(20f), px(10f))
        isFocusable = true
        val tv = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        setBackgroundResource(tv.resourceId)
        if (icon != null) addView(ImageView(context).apply {
            when (icon) {
                is android.graphics.Bitmap -> setImageBitmap(icon)
                is Int -> {
                    setImageResource(icon)
                    imageTintList = ColorStateList.valueOf(orange)
                    setPadding(px(10f), px(10f), px(10f), px(10f))
                }
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(px(64f), px(52f)).apply { marginEnd = px(16f) })
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(text(title, 18f, attr(R.attr.TextPrimary), true))
        if (sub.isNotBlank()) col.addView(text(sub, 14f, attr(R.attr.HintPrimary)))
        addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(this)
    }

    protected fun row(title: String, sub: String, icon: Any? = null, click: (() -> Unit)? = null): TextView {
        val v = text("", 18f, orange, true)
        v.setPadding(px(16f), 0, 0, 0)
        base(title, sub, icon).apply {
            addView(v)
            if (click != null) setOnClickListener { click() }
        }
        return v
    }

    protected fun switch(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
        val s = SwitchCompat(this).apply {
            isChecked = on
            thumbTintList = ColorStateList.valueOf(orange)
            setOnCheckedChangeListener { _, v -> set(v) }
            contentDescription = title
            isFocusable = false
        }
        base(title, sub).apply {
            addView(s)
            setOnClickListener { s.toggle() }
        }
    }

    protected fun pick(title: String, sub: String, items: List<Pair<String, Int>>, get: () -> Int, set: (Int) -> Unit) {
        val v = row(title, sub)
        fun show() { v.text = items.firstOrNull { it.second == get() }?.first ?: get().toString() }
        show()
        (v.parent as View).setOnClickListener {
            dialog().setTitle(title).setItems(items.map { it.first }.toTypedArray()) { _, i ->
                set(items[i].second)
                show()
            }.show()
        }
    }

    protected fun slide(title: String, sub: String, value: Int, min: Int, max: Int, unit: String, set: (Int) -> Unit) {
        val r = base(title, sub).apply { isFocusable = false }
        val v = text("$value$unit", 18f, orange, true).apply { gravity = Gravity.END }
        val bar = SeekBar(this).apply {
            this.max = max - min
            progress = value - min
            contentDescription = title
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    v.text = "${p + min}$unit"
                    if (user) set(p + min)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        r.addView(bar, LinearLayout.LayoutParams(0, px(48f), 1f))
        r.addView(v, LinearLayout.LayoutParams(px(72f), ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** 누르면 숫자를 입력하는 줄. show로 단위나 초를 붙여 보여줌 */
    protected fun number(title: String, sub: String, get: () -> Int, min: Int, max: Int, show: (Int) -> String = { it.toString() }, set: (Int) -> Unit) {
        val v = row(title, sub)
        v.text = show(get())
        (v.parent as View).setOnClickListener {
            askNumber(title, get(), min, max) { set(it); v.text = show(get()) }
        }
    }

    fun askNumber(title: String, now: Int, min: Int, max: Int, done: (Int) -> Unit) {
        val e = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
            setText(now.toString())
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(attr(R.attr.TextPrimary))
            selectAll()
        }
        fun value() = (e.text.toString().toLongOrNull() ?: now.toLong()).coerceIn(min.toLong(), max.toLong()).toInt()
        val quick = LinearLayout(this).apply { gravity = Gravity.CENTER }
        listOf<Pair<String, (Double) -> Double>>("절반" to { it / 2 }, "-10%" to { it * 0.9 }, "+10%" to { it * 1.1 }, "2배" to { it * 2 }, "10배" to { it * 10 }).forEach { (t, f) ->
            quick.addView(android.widget.Button(this).apply {
                text = t
                minWidth = px(56f)
                minimumWidth = px(56f)
                setTextColor(attr(R.attr.TextPrimary))
                setOnClickListener { e.setText(f(value().toDouble()).coerceIn(min.toDouble(), max.toDouble()).toInt().toString()) }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20f), px(8f), px(20f), 0)
            addView(e)
            addView(quick)
        }
        dialog().setTitle(title).setView(box)
            .setMessage(if (max == Int.MAX_VALUE) "$min 이상" else "$min ~ $max")
            .setPositiveButton("확인") { _, _ -> done(value()) }.setNegativeButton("취소", null).show()
    }

    fun askText(title: String, now: String, done: (String) -> Unit) {
        val e = EditText(this).apply {
            setText(now)
            textSize = 20f
            setSingleLine()
            setTextColor(attr(R.attr.TextPrimary))
            setSelection(text.length)
        }
        val box = LinearLayout(this).apply {
            setPadding(px(20f), px(8f), px(20f), 0)
            addView(e, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        dialog().setTitle(title).setView(box)
            .setPositiveButton("확인") { _, _ -> done(e.text.toString().trim()) }.setNegativeButton("취소", null).show()
    }

    fun ask(msg: String, yes: String, done: () -> Unit) {
        dialog().setMessage(msg).setPositiveButton(yes) { _, _ -> done() }.setNegativeButton("취소", null).show()
    }
}
