package com.mandarin.bcu

import android.graphics.Canvas
import android.graphics.Paint
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.core.content.ContextCompat
import com.mandarin.bcu.androidutil.StaticStore
import com.mandarin.bcu.androidutil.battle.BBCtrl
import com.mandarin.bcu.androidutil.battle.BattleView
import common.CommonStatic
import kotlin.math.abs

/** 게임패드와 키보드 입력을 전투 명령으로 바꿈 */
class PadControl(
    private val view: BattleView,
    private val prefs: PadPrefs,
    private val togglePause: () -> Unit,
    private val faster: () -> Unit,
    private val slower: () -> Unit
) {
    private var row = 0
    private var col = 0
    private var shown = false
    private var stickX = 0
    private var stickY = 0
    private var camera = 0f
    private var scrolling = false

    private val stroke = StaticStore.dptopx(prefs.cursorDp.toFloat(), view.context).toFloat()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        color = ContextCompat.getColor(view.context, R.color.pad_cursor)
    }

    init {
        view.overlay = ::draw
        view.onPaused = ::holdFocus
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
            view.defaultFocusHighlightEnabled = false
        holdFocus(view.paused)
    }

    /** 터치한 뒤 첫 방향키가 무시되지 않도록 전투 중에는 전투 화면이 초점을 잡음 */
    private fun holdFocus(paused: Boolean) {
        view.isFocusable = !paused
        view.isFocusableInTouchMode = !paused
        if (paused) view.clearFocus() else view.post { view.requestFocus() }
    }

    private val fighting: Boolean
        get() = view.initialized && view.painter.bf.sb.ubase.health > 0 && view.painter.bf.sb.ebase.health > 0

    private val ctrl get() = view.painter as? BBCtrl

    private fun draw(c: Canvas) {
        if (!shown || !fighting) return
        val r = ctrl?.slotRect(row, col) ?: return
        val g = stroke / 2
        c.drawRoundRect(r[0] - g, r[1] - g, r[2] + g, r[3] + g, stroke * 2, stroke * 2, paint)
    }

    private fun command(code: Int) {
        ctrl?.command(code)
        if (prefs.vibrate)
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    private fun changeRow(dir: Int) {
        if (CommonStatic.getConfig().twoRow)
            row = 1 - row
        else
            ctrl?.perform(if (dir < 0) BBCtrl.ACTION_LINEUP_CHANGE_UP else BBCtrl.ACTION_LINEUP_CHANGE_DOWN)
    }

    private fun move(dx: Int, dy: Int) {
        shown = true
        if (dx != 0)
            col = if (prefs.wrap) (col + dx + 5) % 5 else (col + dx).coerceIn(0, 4)
        if (dy != 0)
            changeRow(dy)
        view.postInvalidate()
    }

    private fun slot() = col + 5 * if (CommonStatic.getConfig().twoRow) row else view.painter.bf.sb.frontLineup

    fun onKey(e: KeyEvent): Boolean {
        val pad = e.isFromSource(InputDevice.SOURCE_GAMEPAD) || KeyEvent.isGamepadButton(e.keyCode)
        val dpad = e.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT
        if (pad && !prefs.gamepad) return false

        val act = PadPrefs.Act.values().firstOrNull { prefs.key(it) == e.keyCode }
        val code = if (prefs.keyboard && !pad) keyboard(e.keyCode) else null

        if (act == PadPrefs.Act.PAUSE || e.keyCode == KeyEvent.KEYCODE_P && prefs.keyboard) {
            if (!fighting) return false
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) togglePause()
            return true
        }
        // 멈춘 동안이나 전투가 끝난 뒤에는 화면 버튼을 고를 수 있게 넘겨줌
        if (view.paused || !fighting || (act == null && !dpad && code == null)) return false
        if (dpad && !pad && !prefs.keyboard) return false
        if (e.action != KeyEvent.ACTION_DOWN) return true

        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { move(-1, 0); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { move(1, 0); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { if (e.repeatCount == 0) move(0, -1); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { if (e.repeatCount == 0) move(0, 1); return true }
        }
        if (code != null) {
            command(code)
            return true
        }
        when (act) {
            PadPrefs.Act.DEPLOY -> { shown = true; command(slot()) }
            PadPrefs.Act.WALLET -> if (e.repeatCount == 0) command(-1)
            PadPrefs.Act.CANNON -> if (e.repeatCount == 0) command(-2)
            PadPrefs.Act.SLOWER -> if (e.repeatCount == 0) slower()
            PadPrefs.Act.FASTER -> if (e.repeatCount == 0) faster()
            PadPrefs.Act.ROW -> if (e.repeatCount == 0) move(0, 1)
            else -> {}
        }
        return true
    }

    private fun keyboard(code: Int): Int? = when (code) {
        in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_1
        KeyEvent.KEYCODE_0 -> 9
        KeyEvent.KEYCODE_W -> -1
        KeyEvent.KEYCODE_SPACE -> -2
        else -> null
    }

    fun onMotion(e: MotionEvent): Boolean {
        if (!prefs.gamepad || !e.isFromSource(InputDevice.SOURCE_JOYSTICK) || e.action != MotionEvent.ACTION_MOVE)
            return false
        if (view.paused || !fighting) {
            camera = 0f
            return false
        }

        fun strong(a: Int, b: Int): Float {
            val x = e.getAxisValue(a)
            val y = e.getAxisValue(b)
            return if (abs(x) > abs(y)) x else y
        }
        fun step(v: Float) = if (v > 0.6f) 1 else if (v < -0.6f) -1 else 0

        val x = step(strong(MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_X))
        val y = step(strong(MotionEvent.AXIS_HAT_Y, MotionEvent.AXIS_Y))
        if (x != stickX && x != 0) move(x, 0)
        if (y != stickY && y != 0) move(0, y)
        stickX = x
        stickY = y

        val z = e.getAxisValue(MotionEvent.AXIS_Z)
        camera = if (abs(z) < prefs.deadZone) 0f else if (prefs.invertCamera) z else -z
        if (camera != 0f && !scrolling) {
            scrolling = true
            view.post(scroll)
        }
        return true
    }

    private val scroll = object : Runnable {
        override fun run() {
            if (camera == 0f || !view.isAttachedToWindow || view.paused) {
                scrolling = false
                return
            }
            view.painter.bf.sb.pos += (camera * prefs.cameraSpeed * view.width / 400f).toInt()
            view.postDelayed(this, 16)
        }
    }
}
