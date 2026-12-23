package com.mandarin.bcu

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent

/** 패드 전용 세부 설정 화면 */
class PadSettings : PadScreen() {
    private lateinit var prefs: PadPrefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PadPrefs(this)
        build()
    }

    /** 바꾼 설정이 바로 보이도록 첫 화면을 새로 엶 */
    override fun goBack() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    private fun build() {
        list.removeAllViews()

        section("화면 색")
        switch("어두운 화면", "끄면 하얀 화면으로 보여요", !PadPrefs.light(this)) {
            getSharedPreferences(com.mandarin.bcu.androidutil.StaticStore.CONFIG, MODE_PRIVATE).edit().putBoolean("theme", !it).commit()
            recreate()
        }

        section("다른 설정")
        row("일반 설정", "언어, 소리, 전투 화면 같은 BCU 설정", R.drawable.pad_settings) { startActivity(Intent(this, ConfigScreen::class.java)); finish() }

        row("AI 연결", "로컬 클로드 모델이나 API를 연결해요", R.drawable.pad_link) { startActivity(Intent(this, PadAiScreen::class.java)) }
        toggle("음량 올리기 두 번으로 AI 열기", "앱 안 어디서나 빠르게 두 번 누르면 AI 창이 나와요. 전투 중이면 전투가 멈춰요", "aiKey", true)

        section("첫 화면")
        toggle("움직이는 고양이", "편성한 고양이가 첫 화면에서 걸어 다녀요", "homeCats", true)
        slider("배경 번호", "첫 화면에 보여줄 전투 배경", "homeBg", 0, 0, 200, "")

        section("전투")
        toggle("전투를 픽셀로 보기", "캐릭터와 배경을 큰 점으로 그려요. 버튼과 글자는 그대로예요", "pixelBattle", false)
        slider("픽셀 크기", "클수록 점이 커져요", "pixelSize", 2, 1, 6, "")
        slider("전투 버튼 크기", "속도와 일시정지 버튼 크기", "buttonDp", 64, 40, 96, "dp")
        switch("공격 범위 선 보기", "전투에서 사거리와 맞는 범위를 선으로 보여요", getSharedPreferences(com.mandarin.bcu.androidutil.StaticStore.CONFIG, MODE_PRIVATE).getBoolean("Axis", false)) {
            getSharedPreferences(com.mandarin.bcu.androidutil.StaticStore.CONFIG, MODE_PRIVATE).edit().putBoolean("Axis", it).apply()
        }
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
            row(a.label, "눌러서 새 버튼을 정해요") { capture(a) }.text = PadPrefs.keyName(prefs.key(a))
        }

        section("키보드")
        toggle("키보드 사용", "1~0 출격, W 지갑, 스페이스 대포, P 일시정지, 방향키 커서", "keyboard", true)

        section("초기화")
        row("패드 설정 초기화", "이 화면의 설정만 처음 값으로 돌려요") {
            ask("패드 설정을 처음 값으로 돌릴까요?", "초기화") { prefs.sp.edit().clear().putBoolean("whiteFirst", true).apply(); build() }
        }.text = "초기화"
    }

    private fun toggle(title: String, sub: String, key: String, def: Boolean) =
        switch(title, sub, prefs.sp.getBoolean(key, def)) { prefs.sp.edit().putBoolean(key, it).apply() }

    private fun slider(title: String, sub: String, key: String, def: Int, min: Int, max: Int, unit: String) =
        slide(title, sub, prefs.sp.getInt(key, def), min, max, unit) { prefs.sp.edit().putInt(key, it).apply() }

    private fun capture(a: PadPrefs.Act) {
        val d = dialog().setTitle(a.label).setMessage("컨트롤러에서 쓸 버튼을 눌러 주세요.")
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
}
