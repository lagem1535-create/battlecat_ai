package com.mandarin.bcu

import android.content.Context
import android.view.KeyEvent

/** 패드 설정 저장소 */
class PadPrefs(context: Context) {
    enum class Act(val label: String, val default: Int) {
        DEPLOY("고양이 출격", KeyEvent.KEYCODE_BUTTON_A),
        WALLET("지갑 레벨 올리기", KeyEvent.KEYCODE_BUTTON_X),
        CANNON("냥코 대포 발사", KeyEvent.KEYCODE_BUTTON_Y),
        PAUSE("일시정지 / 계속", KeyEvent.KEYCODE_BUTTON_START),
        SLOWER("느리게", KeyEvent.KEYCODE_BUTTON_L1),
        FASTER("빠르게", KeyEvent.KEYCODE_BUTTON_R1),
        ROW("편성 줄 바꾸기", KeyEvent.KEYCODE_BUTTON_B)
    }

    val sp = context.getSharedPreferences("pad_settings", Context.MODE_PRIVATE)

    val homeCats get() = sp.getBoolean("homeCats", true)
    val aiKey get() = sp.getBoolean("aiKey", true)
    val pixelBattle get() = sp.getBoolean("pixelBattle", false)
    val pixelSize get() = sp.getInt("pixelSize", 2)
    val homeBg get() = sp.getInt("homeBg", 0)
    val buttonDp get() = sp.getInt("buttonDp", 64)
    val startSpeed get() = sp.getInt("startSpeed", 0)
    val gamepad get() = sp.getBoolean("gamepad", true)
    val keyboard get() = sp.getBoolean("keyboard", true)
    val vibrate get() = sp.getBoolean("vibrate", true)
    val wrap get() = sp.getBoolean("wrap", true)
    val invertCamera get() = sp.getBoolean("invertCamera", false)
    val cameraSpeed get() = sp.getInt("cameraSpeed", 5)
    val deadZone get() = sp.getInt("deadZone", 25) / 100f
    val cursorDp get() = sp.getInt("cursorDp", 4)

    fun key(a: Act) = sp.getInt("key_${a.name}", a.default)

    /** 같은 버튼을 두 동작에 쓰면 서로 맞바꿈 */
    fun bind(a: Act, code: Int) {
        val old = key(a)
        val e = sp.edit()
        Act.values().firstOrNull { it != a && key(it) == code }?.let { e.putInt("key_${it.name}", old) }
        e.putInt("key_${a.name}", code).apply()
    }

    companion object {
        /** 처음 한 번 밝은 화면으로 바꾸고 개발용 공격 범위 선을 끔. 어두운 화면은 패드 설정에서 다시 켤 수 있음 */
        fun white(c: Context) {
            val sp = c.getSharedPreferences("pad_settings", Context.MODE_PRIVATE)
            if (sp.getBoolean("whiteFirst", false)) return
            sp.edit().putBoolean("whiteFirst", true).commit()
            c.getSharedPreferences(com.mandarin.bcu.androidutil.StaticStore.CONFIG, Context.MODE_PRIVATE).edit().putBoolean("theme", true).putBoolean("Axis", false).commit()
        }

        fun light(c: Context) = c.getSharedPreferences(com.mandarin.bcu.androidutil.StaticStore.CONFIG, Context.MODE_PRIVATE).getBoolean("theme", true)

        /** 화면 테마(밝게/어둡게)에 맞는 창 */
        fun dialogTheme(c: Context) = if (light(c)) R.style.PadDialog else R.style.PadDialogN

        fun ensureSavedLineup(c: Context): Boolean {
            if (common.battle.BasisSet.list().size > 1) return false
            common.battle.BasisSet().name = "내 편성"
            c.getSharedPreferences(com.mandarin.bcu.androidutil.StaticStore.CONFIG, Context.MODE_PRIVATE)
                .edit().putInt("equip_set", 1).putInt("equip_lu", 0).commit()
            return true
        }

        /** 편성 화면에서 고른 편성을 지금 편성으로 씀 */
        fun useLineup(c: Context) {
            val sp = c.getSharedPreferences(com.mandarin.bcu.androidutil.StaticStore.CONFIG, Context.MODE_PRIVATE)
            val b = common.battle.BasisSet.list().getOrNull(sp.getInt("equip_set", 0)) ?: return
            common.battle.BasisSet.setCurrent(b)
            b.lb.getOrNull(sp.getInt("equip_lu", 0))?.let { b.sele = it }
        }

        /** 지금 편성을 편성 화면과 전투 준비 화면에서도 고른 것으로 함 */
        fun keepLineup(c: Context) {
            val b = common.battle.BasisSet.current()
            c.getSharedPreferences(com.mandarin.bcu.androidutil.StaticStore.CONFIG, Context.MODE_PRIVATE)
                .edit().putInt("equip_set", common.battle.BasisSet.list().indexOf(b).coerceAtLeast(0)).putInt("equip_lu", b.lb.indexOf(b.sele).coerceAtLeast(0)).commit()
        }

        fun keyName(code: Int): String = when (code) {
            KeyEvent.KEYCODE_BUTTON_A -> "A"
            KeyEvent.KEYCODE_BUTTON_B -> "B"
            KeyEvent.KEYCODE_BUTTON_X -> "X"
            KeyEvent.KEYCODE_BUTTON_Y -> "Y"
            KeyEvent.KEYCODE_BUTTON_L1 -> "L1"
            KeyEvent.KEYCODE_BUTTON_R1 -> "R1"
            KeyEvent.KEYCODE_BUTTON_L2 -> "L2"
            KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
            KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
            KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
            KeyEvent.KEYCODE_BUTTON_START -> "START"
            KeyEvent.KEYCODE_BUTTON_SELECT -> "SELECT"
            else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")
        }
    }
}
