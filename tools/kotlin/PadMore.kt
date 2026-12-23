package com.mandarin.bcu

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import com.mandarin.bcu.CustomStudio.Pick
import com.mandarin.bcu.androidutil.StaticStore
import com.mandarin.bcu.androidutil.fakeandroid.FIBM
import common.CommonStatic
import common.battle.BasisSet
import common.battle.data.AtkDataModel
import common.battle.data.CustomEntity
import common.battle.data.CustomUnit
import common.battle.data.MaskEntity
import common.pack.Identifier
import common.pack.Source.Workspace
import common.pack.UserProfile
import common.util.Data
import common.util.anim.AnimCE
import common.util.anim.AnimU
import common.util.lang.MultiLangCont
import common.util.pack.Background
import common.util.pack.Soul
import common.util.stage.CastleImg
import common.util.stage.CastleList
import common.util.stage.CharaGroup
import common.util.stage.LvRestrict
import common.util.stage.MapColc
import common.util.stage.Music
import common.util.stage.SCDef
import common.util.stage.SCGroup
import common.util.stage.Stage
import common.util.stage.StageLimit
import common.util.stage.StageMap
import common.util.stage.info.CustomStageInfo
import common.util.unit.AbEnemy
import common.util.unit.Combo
import common.util.unit.EneRand
import common.util.unit.Enemy
import common.util.unit.Form
import common.util.unit.Trait
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import common.util.unit.Unit as GameUnit

/** PC판 BCU에 있는 나머지 만들기: 팩 재료, 스테이지 규칙, 본능, 특별 공격, 비교 */
class PadMore(private val s: CustomStudio) {
    private val p get() = s.pack
    private val bc get() = UserProfile.getBCData()

    private var onMusic: ((Uri) -> Unit)? = null
    private var player: MediaPlayer? = null

    // ---- 이름

    fun nameOf(e: Any?): String = when (e) {
        is Enemy -> s.nameOf(e)
        is Form -> s.nameOf(e)
        is GameUnit -> s.nameOf(e.forms[0])
        is EneRand -> e.name.ifBlank { "무작위 적 ${e.id.id}" }
        is Combo -> e.getName() ?: "콤보 ${e.id.id}"
        is Soul -> if (mine(e.id)) e.name else "영혼 ${e.id.id}번"
        is CharaGroup -> e.name.ifBlank { "묶음 ${e.id.id}" }
        is LvRestrict -> e.name.ifBlank { "제한 ${e.id.id}" }
        null -> "알 수 없는 적"
        else -> e.toString()
    }

    private fun mine(id: Identifier<*>?) = id != null && id.pack == p.sid
    private fun num(id: Identifier<*>?) = if (id == null) "없음" else if (mine(id)) "내 것 ${id.id}번" else if (id.pack.length == 8) "빌린 것 ${id.id}번" else "${id.id}번"

    private fun png(b: Bitmap) = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    // ---- 첫 화면

    fun homeRows() {
        s.row("재료 만들기", "배경, 성, 음악, 영혼, 속성, 무작위 적, 콤보를 만들어요", R.drawable.pad_box) { mats() }
        s.row("맵 정리하기", "스테이지를 여러 맵으로 나누고 별 난이도를 정해요", R.drawable.pad_folder) { maps() }
        s.row("비교하기", "캐릭터 여럿의 능력치를 나란히 봐요", R.drawable.pad_number) { compare() }
        s.row("무작위 편성", "지금 편성을 아무 캐릭터로 채워요", R.drawable.pad_lineup) { randomLineup() }
        s.row("다시보기", "지난 전투를 다시 보고, 원하는 순간부터 이어서 해요", R.drawable.pad_play) { replays() }
    }

    private fun mats() = s.open({ "재료 만들기" }) {
        s.section("그림과 소리")
        s.row("배경", "사진이나 그림이 전투 배경이 돼요", R.drawable.pad_image) { bgs() }.text = "${p.bgs.list.size}개"
        s.row("적 성", "적의 성 그림을 바꿔요", R.drawable.pad_castle) { castles() }.text = "${p.castles.list.size}개"
        s.row("음악", "ogg 파일을 전투 음악으로 써요", R.drawable.pad_music) { musics() }.text = "${p.musics.list.size}개"
        s.row("영혼", "쓰러질 때 나오는 모습이에요", R.drawable.pad_cat) { souls() }.text = "${p.souls.list.size}개"
        s.section("규칙")
        s.row("속성", "빨간 적, 좀비처럼 나만의 속성을 만들어요", R.drawable.pad_effect) { traits() }.text = "${p.traits.list.size}개"
        s.row("무작위 적", "여러 적 가운데 하나가 나와요", R.drawable.pad_enemy) { rands() }.text = "${p.randEnemies.list.size}개"
        s.row("냥콤보", "함께 편성하면 강해지는 조합이에요", R.drawable.pad_lineup) { combos() }.text = "${p.combos.list.size}개"
        s.row("캐릭터 묶음", "스테이지의 출격 제한과 콤보에 써요", R.drawable.pad_pack) { groups() }.text = "${p.groups.list.size}개"
        s.row("레벨 제한", "스테이지에서 쓸 수 있는 가장 높은 레벨이에요", R.drawable.pad_number) { lvrs() }.text = "${p.lvrs.list.size}개"
    }

    private fun named(title: String, now: String, set: (String) -> Unit) =
        s.row("이름", "") { s.askText(title, now) { if (it.isNotEmpty()) { set(it); s.redraw() } } }.also { it.text = now }

    private fun remove(what: String, sub: String, done: () -> Unit) {
        s.section("관리")
        s.row("$what 지우기", sub) { s.ask("$what 을(를) 지울까요? 되돌릴 수 없어요.", "지우기") { s.guard { done(); s.goUp() } } }
    }

    // ---- 배경

    private val thumbs = HashMap<Any, Bitmap?>()

    @Synchronized
    private fun small(key: Any, w: Int, h: Int, src: () -> Bitmap?): Bitmap? = thumbs.getOrPut(key) {
        try { src()?.let { b -> s.thumb(b, w, h) } } catch (e: Exception) { e.printStackTrace(); null }
    }

    private fun bgIcon(b: Background) = small(b.id, 160, 100) {
        val loaded = b.img?.bimg != null
        val full = b.img?.img?.bimg() as? Bitmap
        val cut = full?.let { Bitmap.createBitmap(it, 0, 0, minOf(768, it.width), minOf(510, it.height)) }
        cut?.let { s.thumb(it, 160, 100) }.also { if (!loaded) b.img?.unload() }
    }

    private fun castleIcon(c: CastleImg) = small(c.id, 110, 76) { c.img?.img?.bimg() as? Bitmap }

    fun pickBg(none: Boolean, done: (Identifier<Background>?) -> Unit) {
        val all = p.bgs.list + s.friends.flatMap { it.bgs.list } + bc.bgs.list
        val first = if (none) listOf(Pick("없음", { null }, 0)) else emptyList()
        s.grid("배경 고르기", first + all.map { b -> Pick(num(b.id), { bgIcon(b) }, b, true) }) { done((it as? Background)?.id) }
    }

    /** 그림을 게임 배경의 크기와 자리에 맞춤. 파도 같은 나머지 조각은 원래 배경의 것을 씀 */
    private fun bgSheet(b: Bitmap, sky: Bitmap?): Bitmap {
        val o = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
        val c = Canvas(o)
        val q = Paint(Paint.FILTER_BITMAP_FLAG)
        (bc.bgs.get(0).img.img.bimg() as Bitmap).let { c.drawBitmap(it, Rect(770, 0, 1024, 512), Rect(770, 0, 1024, 512), q) }
        fun fill(x: Bitmap, y: Int) {
            val k = maxOf(770f / x.width, 512f / x.height)
            val w = (770 / k).toInt().coerceAtMost(x.width)
            val h = (512 / k).toInt().coerceAtMost(x.height)
            c.drawBitmap(x, Rect((x.width - w) / 2, (x.height - h) / 2, (x.width + w) / 2, (x.height + h) / 2), Rect(0, y, 770, y + 512), q)
        }
        fill(b, 0)
        if (sky != null) fill(sky, 512)
        return o
    }

    private fun line(b: Bitmap, y: Int): IntArray {
        val a = IntArray(768)
        b.getPixels(a, 0, 768, 1, y, 768, 1)
        return intArrayOf(a.sumOf { Color.red(it) } / 768, a.sumOf { Color.green(it) } / 768, a.sumOf { Color.blue(it) } / 768)
    }

    private fun dark(c: IntArray, k: Float) = IntArray(3) { (c[it] * k).toInt() }

    private fun bgs(): Unit = s.open({ "배경" }) {
        s.section("내 배경")
        p.bgs.list.forEach { b -> s.row(num(b.id), used(p, b.id), bgIcon(b)) { bg(b) }.text = "편집" }
        s.row("새 배경 넣기", "가로로 긴 사진이 좋아요. 옆으로 이어 붙여서 보여 줘요", R.drawable.pad_plus) {
            s.pickImage(true) { b -> s.guard {
                val x = bgSheet(b, null)
                val n = PadPack.addBg(p, png(x), false)
                // 그림 위아래로 남는 곳을 그림의 끝 색으로 자연스럽게 이어 줌
                val top = line(x, 2)
                val low = line(x, 508)
                n.cs = arrayOf(dark(top, 0.8f), top, low, dark(low, 0.6f))
                s.save()
                s.redraw()
                bg(n)
            } }
        }
        s.row("원래 배경 복사하기", "색과 효과만 바꾸고 싶을 때 써요", R.drawable.pad_bring) {
            pickBg(false) { id -> val o = id?.get() ?: return@pickBg
                s.guard {
                    val f = o.img.img.bimg() as Bitmap
                    val x = if (o.ic == 1) f else bgSheet(Bitmap.createBitmap(f, 0, 0, minOf(768, f.width), minOf(510, f.height)), null)
                    val n = PadPack.addBg(p, png(x), o.ic == 1 && o.top)
                    n.cs = Array(4) { o.cs[it].clone() }
                    n.effect = o.effect
                    n.overlay = o.overlay?.let { a -> Array(a.size) { a[it].clone() } }
                    n.overlayAlpha = o.overlayAlpha
                    s.save()
                    s.redraw()
                    bg(n)
                }
            }
        }
    }

    private fun used(p: common.pack.PackData.UserPack, id: Identifier<*>): String {
        val n = PadPack.stages(p).filter { !PadCustom.isTrial(it) }.count { id == it.bg || id == it.bg1 || id == it.castle || id == it.mus0 || id == it.mus1 }
        return if (n == 0) "아직 쓰는 스테이지가 없어요" else "스테이지 ${n}개에서 써요"
    }

    private fun colorRow(title: String, sub: String, c: IntArray, done: () -> Unit) {
        val chip = Bitmap.createBitmap(110, 76, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(Color.rgb(c[0], c[1], c[2])) }
        s.row(title, sub, chip) {
            s.dialog().setTitle(title).setItems(arrayOf("색 고르기", "숫자로 넣기")) { _, k ->
                if (k == 0) s.askColor { x -> if (x != 0) { c[0] = Color.red(x); c[1] = Color.green(x); c[2] = Color.blue(x); done() } }
                else s.askText("빨강, 초록, 파랑 (0에서 255)", c.joinToString(", ")) { t ->
                    val v = t.split(',').mapNotNull { it.trim().toIntOrNull()?.coerceIn(0, 255) }
                    if (v.size == 3) { v.forEachIndexed { i, x -> c[i] = x }; done() } else StaticStore.showShortMessage(s, "숫자 세 개를 쉼표로 나눠 적어 주세요")
                }
            }.show()
        }.text = c.joinToString(", ")
    }

    private fun bg(b: Background): Unit = s.open({ "배경 ${num(b.id)}" }) {
        s.section("미리보기")
        s.addToCard(android.widget.ImageView(s).apply { setImageBitmap(bgIcon(b)); scaleType = android.widget.ImageView.ScaleType.FIT_CENTER }, 160f)
        s.section("색")
        listOf("하늘 위쪽", "하늘 아래쪽", "땅 위쪽", "땅 아래쪽").forEachIndexed { i, n -> colorRow(n, if (i < 2) "그림보다 위에 남는 곳의 색" else "그림보다 아래에 남는 곳의 색", b.cs[i]) { s.save(); s.redraw() } }
        s.section("꾸미기")
        s.pick("날씨 효과", "전투 화면에 움직이는 효과를 더해요", EFFECTS, { b.effect }) { b.effect = it; s.save() }
        s.number("덧씌운 색의 진하기", "0이면 덧씌우지 않아요", { b.overlayAlpha }, 0, 255) {
            b.overlayAlpha = it
            if (it > 0 && b.overlay == null) b.overlay = arrayOf(intArrayOf(255, 255, 255), intArrayOf(255, 255, 255))
            if (it == 0) b.overlay = null
            s.save(); s.redraw()
        }
        b.overlay?.let { o ->
            colorRow("덧씌운 색 위쪽", "", o[0]) { s.save(); s.redraw() }
            colorRow("덧씌운 색 아래쪽", "", o[1]) { s.save(); s.redraw() }
        }
        s.row("하늘 그림 덧붙이기", "화면을 작게 줄였을 때 배경 위에 이어지는 그림이에요", R.drawable.pad_image) {
            s.pickImage(true) { sky -> s.guard {
                val old = Bitmap.createBitmap(b.img.img.bimg() as Bitmap, 0, 0, 768, 510)
                val f = (p.source as Workspace).getBGFile(b.id)
                f.writeBytes(png(bgSheet(old, sky)))
                replace(b, true)
                s.save(); s.redraw()
            } }
        }
        remove("이 배경", "쓰던 스테이지는 0번 배경으로 바뀌어요") { thumbs.remove(b.id); PadPack.delete(p, b); s.save() }
    }

    /** 그림 파일이 바뀐 배경을 다시 읽도록 새것으로 바꿔 넣음 */
    private fun replace(b: Background, top: Boolean) {
        thumbs.remove(b.id)
        b.img = p.source.readImage("backgrounds", b.id.id)
        b.top = top
        b.parts = null
        Background::class.java.getDeclaredField("loaded").apply { isAccessible = true }.setBoolean(b, false)
    }

    // ---- 성

    fun pickCastle(done: (Identifier<CastleImg>) -> Unit) {
        val all = p.castles.list + s.friends.flatMap { it.castles.list } + CastleList.defset().flatMap { it.list }
        s.grid("성 고르기", all.map { c -> Pick(if (mine(c.id)) num(c.id) else "${c.id.pack.takeLast(1)}-${c.id.id}번", { castleIcon(c) }, c, true) }) { done((it as CastleImg).id) }
    }

    private fun castles(): Unit = s.open({ "적 성" }) {
        s.section("내 성")
        p.castles.list.forEach { c -> s.row(num(c.id), used(p, c.id), castleIcon(c)) { castle(c) }.text = "편집" }
        s.row("새 성 넣기", "세로로 긴 그림이 좋아요. 배경이 투명한 PNG를 추천해요", R.drawable.pad_plus) {
            s.pickImage { b -> s.guard {
                val o = Bitmap.createBitmap(128, 256, Bitmap.Config.ARGB_8888)
                val k = minOf(128f / b.width, 256f / b.height)
                val w = (b.width * k).toInt()
                val h = (b.height * k).toInt()
                Canvas(o).drawBitmap(b, null, Rect((128 - w) / 2, 256 - h, (128 + w) / 2, 256), Paint(Paint.FILTER_BITMAP_FLAG))
                PadPack.addCastle(p, png(o))
                s.save()
                s.redraw()
            } }
        }
    }

    private fun castle(c: CastleImg): Unit = s.open({ "성 ${num(c.id)}" }) {
        s.section("설정")
        s.number("보스가 나오는 자리", "성에서 떨어진 거리예요. 보통 829", { c.boss_spawn.toInt() }, 0, 5000) { c.boss_spawn = it.toFloat(); s.save() }
        remove("이 성", "쓰던 스테이지는 원래 성으로 바뀌어요") { thumbs.remove(c.id); PadPack.delete(p, c, MapColc.get("000003")!!.maps.get(0).list.get(0).castle); s.save() }
    }

    // ---- 음악

    private val musicPicker = s.registerPick { onMusic?.invoke(it) }

    private fun play(m: Music) {
        stop()
        try {
            val f = StaticStore.getMusicDataSource(m) ?: return StaticStore.showShortMessage(s, "소리 파일이 없어요")
            player = MediaPlayer().apply { setDataSource(f.absolutePath); setVolume(0.6f, 0.6f); prepare(); start() }
        } catch (e: Exception) { e.printStackTrace(); StaticStore.showShortMessage(s, "이 기기에서 들을 수 없어요") }
    }

    fun stop() { player?.release(); player = null }

    fun pickMusic(done: (Identifier<Music>?) -> Unit): Unit = s.grid("음악 고르기",
        listOf(Pick("없음", s.noIcon, 0)) + (p.musics.list + s.friends.flatMap { it.musics.list } + bc.musics.list).map { Pick(num(it.id), s.noIcon, it) }) { x ->
        val m = x as? Music ?: return@grid done(null)
        play(m)
        s.dialog().setTitle("${num(m.id)} 음악을 쓸까요?").setMessage("지금 들려드리고 있어요").setPositiveButton("쓰기") { _, _ -> done(m.id) }.setNegativeButton("다시 고르기") { _, _ -> pickMusic(done) }
            .setOnDismissListener { stop() }.show()
    }

    private fun musics(): Unit = s.open({ "음악" }) {
        s.section("내 음악")
        p.musics.list.forEach { m -> s.row(num(m.id), used(p, m.id), R.drawable.pad_music) { music(m) }.text = "편집" }
        s.row("새 음악 넣기", "ogg 파일만 돼요. mp3는 먼저 ogg로 바꿔 주세요", R.drawable.pad_plus) {
            onMusic = { u -> s.guard { s.contentResolver.openInputStream(u)!!.use { PadPack.addMusic(p, it) }; s.save(); s.redraw() } }
            s.pickFile { musicPicker.launch("*/*") }
        }
    }

    private fun music(m: Music): Unit = s.open({ "음악 ${num(m.id)}" }) {
        s.section("듣기")
        s.row("들어 보기", "", R.drawable.pad_play) { play(m) }
        s.row("멈추기", "", R.drawable.pad_pause) { stop() }
        s.section("설정")
        s.number("되풀이 시작", "끝까지 들으면 이 시간으로 돌아가요. 1000이 1초", { m.loop.toInt() }, 0, 3600000, { "${it / 1000f}초" }) { m.loop = it.toLong(); s.save() }
        remove("이 음악", "쓰던 스테이지는 음악이 없어져요") { stop(); PadPack.delete(p, m); s.save() }
    }

    // ---- 영혼

    private fun pickSoul(done: (Identifier<Soul>?) -> Unit) = s.grid("쓰러질 때 모습",
        listOf(Pick("없음", { null }, 0)) + (p.souls.list + bc.souls.list).map { Pick(nameOf(it), { soulIcon(it) }, it, true) }) { done((it as? Soul)?.id) }

    private fun soulIcon(x: Soul) = small(x.id, 110, 76) { PadArt.portrait(x.anim) }

    private fun souls(): Unit = s.open({ "영혼" }) {
        s.section("내 영혼")
        p.souls.list.forEach { x -> s.row(x.name, "", soulIcon(x)) { soul(x) }.text = "편집" }
        s.row("새 영혼 만들기", "원래 영혼을 골라 그림이나 움직임을 바꿔요", R.drawable.pad_plus) {
            s.grid("어떤 영혼으로 만들까요?", bc.souls.list.map { Pick(nameOf(it), { soulIcon(it) }, it, true) }) { o ->
                s.guard { val n = PadPack.addSoul(p, o as Soul, "내 영혼 ${p.souls.list.size + 1}"); s.save(); s.redraw(); soul(n) }
            }
        }
    }

    private fun soul(x: Soul): Unit = s.open({ x.name }) {
        val a = x.anim as AnimCE
        s.section("미리보기")
        s.addToCard(PadPreview(s, a).also { it.type = AnimU.UType.SOUL; it.fill = 0.6f; it.setBackgroundColor(0xFF7F95AA.toInt()) }, 180f)
        s.section("설정")
        named("영혼 이름", x.name) { x.name = it; s.save() }
        s.row("소리", "나타날 때 나는 소리예요") { pickMusic { x.audio = it; s.save(); s.redraw() } }.text = num(x.audio)
        s.pick("앞뒤 줄", "캐릭터와 겹칠 때의 순서예요", listOf("캐릭터와 같은 줄" to 0, "줄 직접 정하기" to 1, "캐릭터의 줄에 더하기" to 2), { x.layertype.ordinal }) { x.layertype = CommonStatic.LayerType.values()[it]; s.save(); s.redraw() }
        if (x.layertype.ordinal > 0) {
            s.number("줄 처음", "", { x.layer_0 }, 0, 9) { x.layer_0 = it; if (x.layer_1 < it) x.layer_1 = it }
            s.number("줄 끝", "", { x.layer_1 }, 0, 9) { x.layer_1 = maxOf(it, x.layer_0) }
        }
        rawRows(a, null)
        remove("이 영혼", "쓰던 캐릭터는 원래 영혼으로 바뀌어요") { thumbs.remove(x.id); PadPack.delete(p, x); s.save() }
    }

    // ---- 속성

    private fun traits(): Unit = s.open({ "속성" }) {
        s.section("내 속성")
        p.traits.list.forEach { t -> s.row(t.name, "", t.icon?.let { s.bmp(it) }) { trait(t) }.text = "편집" }
        s.row("새 속성 만들기", "만든 뒤 적의 속성과 아군의 대상 속성에서 켜요", R.drawable.pad_plus) {
            s.askText("속성 이름", "") { if (it.isNotEmpty()) { val t = PadPack.addTrait(p, it); s.save(); s.redraw(); trait(t) } }
        }
    }

    private fun trait(t: Trait): Unit = s.open({ t.name }) {
        s.section("설정")
        named("속성 이름", t.name) { t.name = it; s.save() }
        s.row("아이콘 바꾸기", "", t.icon?.let { s.bmp(it) } ?: R.drawable.pad_image) {
            s.pickImage { b -> s.guard { PadPack.setIcon(p, t, png(s.thumb(b, 41, 41)!!)); s.save(); s.redraw() } }
        }
        s.section("원래 아군에게도 통하게 하기")
        s.switch("모든 속성에 강한 아군", "빨간 적부터 고대종까지 모두 상대하는 아군은 이 속성에도 강해요", t.targetType) { t.targetType = it; s.save() }
        t.targetForms.toList().forEach { f -> s.row(s.nameOf(f), "이 속성에 강해요", s.iconOf(f)) { t.targetForms.remove(f); s.save(); s.redraw() }.text = "빼기" }
        s.row("아군 더하기", "원래 게임의 아군이 이 속성에 강해져요. 내가 만든 아군은 대상 속성에서 켜요", R.drawable.pad_plus) {
            s.grid("아군 고르기", bc.units.list.flatMap { it.forms.toList() }.map { f -> Pick(s.nameOf(f), { s.iconOf(f) }, f) }) { if (it !in t.targetForms) t.targetForms.add(it as Form); s.save(); s.redraw() }
        }
        remove("이 속성", "캐릭터에서도 빠져요") { PadPack.delete(p, t); s.save() }
    }

    // ---- 무작위 적

    /** 보통 적과, 넣은 적이 있는 무작위 적 */
    fun chooseAny(done: (AbEnemy) -> Unit) {
        val r = p.randEnemies.list.filter { PadPack.usable(it as EneRand) }
        if (r.isEmpty()) return s.chooseEnemy { done(it) }
        s.dialog().setTitle("무엇을 넣을까요?").setItems(arrayOf("적 하나", "무작위 적")) { _, i ->
            if (i == 0) s.chooseEnemy { done(it) } else s.grid("무작위 적", r.map { Pick(nameOf(it), s.noIcon, it) }) { done(it as AbEnemy) }
        }.show()
    }

    private fun rands(): Unit = s.open({ "무작위 적" }) {
        s.section("내 무작위 적")
        p.randEnemies.list.forEach { r -> r as EneRand; s.row(nameOf(r), "적 ${r.list.size}종류", R.drawable.pad_enemy) { rand(r) }.text = "편집" }
        s.row("새로 만들기", "스테이지의 등장하는 적에 넣어서 써요", R.drawable.pad_plus) {
            s.askText("이름", "무작위 적 ${p.randEnemies.list.size + 1}") { if (it.isNotEmpty()) { val r = PadPack.addRand(p, it); s.save(); s.redraw(); rand(r) } }
        }
    }

    private fun rand(r: EneRand): Unit = s.open({ nameOf(r) }) {
        val tot = r.list.sumOf { it.share }.coerceAtLeast(1)
        s.section("나올 수 있는 적")
        r.list.toList().forEach { x ->
            val e = Identifier.get(x.ent)
            s.row(nameOf(e), "나올 확률 ${x.share * 100 / tot}%, 배율 ${x.multi}%", (e as? Enemy)?.let { s.iconOf(it) }) {
                s.dialog().setTitle(nameOf(e)).setItems(arrayOf("몫 바꾸기 (지금 ${x.share})", "배율 바꾸기 (지금 ${x.multi}%)", "빼기")) { _, i ->
                    if (i == 0) s.askNumber("몫 (클수록 자주 나와요)", x.share, 1, 10000) { x.share = it; s.save(); s.redraw() }
                    if (i == 1) s.askNumber("배율 (%)", x.multi, 1, 1000000) { x.multi = it; x.mula = it; s.save(); s.redraw() }
                    if (i == 2) { r.list.remove(x); s.save(); s.redraw() }
                }.show()
            }.text = "바꾸기"
        }
        s.row("적 더하기", "", R.drawable.pad_plus) {
            chooseAny { if (PadPack.put(r, it)) { s.save(); s.redraw() } else StaticStore.showShortMessage(s, "서로를 부르게 돼서 넣을 수 없어요") }
        }
        s.section("설정")
        named("이름", r.name) { r.name = it; s.save() }
        s.pick("고르는 방법", "언제 새로 고를지 정해요", listOf("나올 때마다 새로" to 0, "등장 줄마다 하나로" to 1, "전투 내내 하나로" to 2), { r.type }) { r.type = it; s.save() }
        remove("이 무작위 적", "스테이지에서도 빠져요") { PadPack.delete(p, r); s.save() }
    }

    // ---- 콤보, 묶음, 레벨 제한

    private fun effect(c: Combo): String {
        val v = CommonStatic.getBCAssets().values
        return COMBOS.getOrElse(c.type) { "효과 ${c.type}" } + (v.getOrNull(c.type)?.getOrNull(c.lv)?.let { " $it" } ?: "")
    }

    private fun combos(): Unit = s.open({ "냥콤보" }) {
        s.section("내 냥콤보")
        p.combos.list.forEach { c -> s.row(nameOf(c), "${effect(c)}, ${c.forms.joinToString(", ") { s.nameOf(it) }}", R.drawable.pad_lineup) { combo(c) }.text = "편집" }
        s.row("새 콤보 만들기", "첫 캐릭터부터 골라요", R.drawable.pad_plus) {
            s.chooseForm { f -> val c = PadPack.addCombo(p, "내 콤보 ${p.combos.list.size + 1}", f); s.save(); s.redraw(); combo(c) }
        }
    }

    private fun combo(c: Combo): Unit = s.open({ nameOf(c) }) {
        fun done() { PadPack.renew(); s.save(); s.redraw() }
        s.section("필요한 캐릭터")
        c.forms.forEachIndexed { i, f -> s.row(s.nameOf(f), "이 형태부터 돼요", s.iconOf(f)) { if (c.forms.size > 1) { c.removeForm(i); done() } else StaticStore.showShortMessage(s, "하나는 남겨 둬야 해요") }.text = "빼기" }
        if (c.forms.size < 5) s.row("캐릭터 더하기", "다섯까지 넣을 수 있어요", R.drawable.pad_plus) {
            s.chooseForm { f -> if (c.forms.any { it.unit === f.unit }) StaticStore.showShortMessage(s, "이미 들어 있어요") else { c.addForm(f); done() } }
        }
        s.section("효과")
        s.pick("종류", "", COMBOS.mapIndexed { i, n -> n to i }, { c.type }) { c.type = it; done() }
        val v = CommonStatic.getBCAssets().values.getOrNull(c.type)
        s.pick("크기", "", listOf("소", "중", "대", "특대", "초특대").mapIndexed { i, n -> "$n (${v?.getOrNull(i) ?: 0})" to i }, { c.lv }) { c.lv = it; done() }
        s.section("설정")
        named("콤보 이름", nameOf(c)) { c.name = it; s.save() }
        groupRow("캐릭터 묶음 제한", "편성이 이 묶음에 맞을 때만 켜져요", { c.group }) { c.group = it; done() }
        remove("이 콤보", "") { PadPack.delete(p, c); s.save() }
    }

    private fun pickGroup(done: (CharaGroup?) -> Unit) = s.grid("캐릭터 묶음", listOf(Pick("없음", s.noIcon, 0)) + p.groups.list.map { Pick(nameOf(it), s.noIcon, it) }) { done(it as? CharaGroup) }

    private fun groupRow(title: String, sub: String, get: () -> CharaGroup?, set: (CharaGroup?) -> Unit) =
        s.row(title, sub) { if (p.groups.list.isEmpty()) StaticStore.showShortMessage(s, "먼저 재료 만들기에서 캐릭터 묶음을 만들어 주세요") else pickGroup(set) }.also { it.text = get()?.let { g -> nameOf(g) } ?: "없음" }

    private fun groups(): Unit = s.open({ "캐릭터 묶음" }) {
        s.section("내 묶음")
        p.groups.list.forEach { g -> s.row(nameOf(g), "${if (g.type == 0) "이 캐릭터만" else "이 캐릭터 빼고"}, ${g.set.size}명", R.drawable.pad_pack) { group(g) }.text = "편집" }
        s.row("새 묶음 만들기", "", R.drawable.pad_plus) { s.askText("묶음 이름", "내 묶음 ${p.groups.list.size + 1}") { if (it.isNotEmpty()) { val g = PadPack.addGroup(p, it); s.save(); s.redraw(); group(g) } } }
    }

    private fun group(g: CharaGroup): Unit = s.open({ nameOf(g) }) {
        s.section("설정")
        named("묶음 이름", g.name) { g.name = it; s.save() }
        s.pick("뜻", "", listOf("이 캐릭터만 쓸 수 있어요" to 0, "이 캐릭터는 쓸 수 없어요" to 2), { g.type }) { g.type = it; s.save() }
        s.section("캐릭터")
        g.set.toList().forEach { u -> s.row(nameOf(u), "", s.iconOf(u.forms[0])) { g.set.remove(u); s.save(); s.redraw() }.text = "빼기" }
        s.row("캐릭터 더하기", "", R.drawable.pad_plus) {
            s.grid("아군 고르기", (p.units.list + bc.units.list).filter { it !in g.set }.map { u -> Pick(nameOf(u), { s.iconOf(u.forms[0]) }, u) }) { g.set.add(it as GameUnit); s.save(); s.redraw() }
        }
        remove("이 묶음", "스테이지 제한과 콤보에서도 빠져요") { PadPack.delete(p, g); s.save() }
    }

    private fun lvrs(): Unit = s.open({ "레벨 제한" }) {
        s.section("내 레벨 제한")
        p.lvrs.list.forEach { r -> s.row(nameOf(r), "모두 ${r.all[0]}레벨까지", R.drawable.pad_number) { lvr(r) }.text = "편집" }
        s.row("새로 만들기", "", R.drawable.pad_plus) { s.askText("이름", "내 레벨 제한 ${p.lvrs.list.size + 1}") { if (it.isNotEmpty()) { val r = PadPack.addLvr(p, it); s.save(); s.redraw(); lvr(r) } } }
    }

    private fun lvr(r: LvRestrict): Unit = s.open({ nameOf(r) }) {
        fun rows(v: IntArray) {
            s.number("레벨", "", { v[0] }, 1, 200) { v[0] = it; s.save() }
            s.number("+ 레벨", "", { v[1] }, 0, 200) { v[1] = it; s.save() }
            s.number("본능 레벨", "", { v[2] }, 0, 100) { x -> for (i in 2 until v.size) v[i] = x; s.save() }
        }
        s.section("설정")
        named("이름", r.name) { r.name = it; s.save() }
        s.section("모든 캐릭터")
        rows(r.all)
        RARITY.forEachIndexed { i, n -> s.section(n); rows(r.rares[i]) }
        remove("이 레벨 제한", "스테이지에서도 빠져요") { PadPack.delete(p, r); s.save() }
    }

    // ---- 스테이지

    fun stageRows(t: Stage) {
        s.section("배경과 음악")
        s.row("배경", "", t.bg?.get()?.let { bgIcon(it) }) { pickBg(false) { if (it != null) t.bg = it; s.redraw() } }.text = num(t.bg)
        s.row("바뀌는 배경", "적 성 체력이 줄면 이 배경으로 바뀌어요", t.bg1?.get()?.let { bgIcon(it) }) { pickBg(true) { t.bg1 = it; if (it != null && t.bgh !in 1..99) t.bgh = 50; s.redraw() } }.text = num(t.bg1)
        if (t.bg1 != null) s.number("배경이 바뀌는 성 체력", "", { t.bgh }, 0, 100, { "$it%" }) { t.bgh = it }
        s.row("음악", "", R.drawable.pad_music) { pickMusic { t.mus0 = it; s.redraw() } }.text = num(t.mus0)
        s.row("바뀌는 음악", "적 성 체력이 줄면 이 음악으로 바뀌어요", R.drawable.pad_music) { pickMusic { t.mus1 = it; t.mush = if (it == null) 0 else if (t.mush in 1..99) t.mush else 50; s.redraw() } }.text = num(t.mus1)
        if (t.mus1 != null) s.number("음악이 바뀌는 성 체력", "", { t.mush }, 0, 100, { "$it%" }) { t.mush = it }
        s.row("성 모양", "", t.castle?.get()?.let { castleIcon(it) }) { pickCastle { t.castle = it; s.redraw() } }.text = num(t.castle)

        s.section("규칙")
        s.row("출격 제한", limitText(t), R.drawable.pad_lineup) { limits(t) }
        s.row("특별 규칙", "지갑, 가격, 재생산, 속도를 이 스테이지에서만 바꿔요", R.drawable.pad_effect) { rules(t) }
        s.row("도장과 점수", if (t.trail) "켜져 있어요" else "시간 안에 점수를 모으는 도장으로 바꿔요", R.drawable.pad_medal) { dojo(t) }
        s.row("적 묶음별 최대 수", "등장 줄을 묶어서 동시에 나오는 수를 정해요", R.drawable.pad_enemy) { subs(t) }.text = "${t.data.sub.list.size}개"
        s.switch("적이 돈을 줌", "끄면 쓰러뜨려도 돈이 들어오지 않아요", t.drop) { t.drop = it }

        s.section("맵")
        val e = t.info as? CustomStageInfo
        s.row("이어지는 스테이지", "이기면 확률로 다음 스테이지가 나와요", R.drawable.pad_flag) { ex(t) }.text = "${e?.stages?.size ?: 0}개"
        s.row("들어 있는 맵", "다른 맵으로 옮길 수 있어요", R.drawable.pad_folder) {
            val o = p.mc.maps.list.filter { it !== t.cont }
            if (o.isEmpty()) StaticStore.showShortMessage(s, "먼저 맵 정리하기에서 맵을 더 만들어 주세요")
            else s.grid("어느 맵으로 옮길까요?", o.map { Pick(s.nameOf(it), s.noIcon, it) }) { s.guard { val n = PadPack.move(t, it as StageMap); s.save(); s.goUp(); s.openStage(n) } }
        }.text = s.nameOf(t.cont)
    }

    private fun limitText(t: Stage): String {
        val l = t.lim ?: return "없음"
        val a = ArrayList<String>()
        if (l.rare != 0) a.add(RARITY.filterIndexed { i, _ -> l.rare shr i and 1 == 1 }.joinToString("·") + "만")
        if (l.num > 0) a.add("${l.num}명까지")
        if (l.line == 1) a.add("첫 줄만")
        if (l.min > 0) a.add("${l.min}원 이상")
        if (l.max > 0) a.add("${l.max}원 이하")
        l.group?.let { a.add(nameOf(it)) }
        l.lvr?.let { a.add(nameOf(it)) }
        return a.joinToString(", ").ifEmpty { "없음" }
    }

    private fun limits(t: Stage): Unit = s.open({ "출격 제한" }) {
        val l = PadPack.limit(t)
        s.section("쓸 수 있는 희귀도")
        RARITY.forEachIndexed { i, n ->
            s.switch(n, "", l.rare == 0 || l.rare shr i and 1 == 1) { on ->
                var v = if (l.rare == 0) 63 else l.rare
                v = if (on) v or (1 shl i) else v and (1 shl i).inv()
                // 모두 켜거나 모두 끄면 제한이 없는 것
                l.rare = if (v == 63) 0 else v
                if (v == 0) { StaticStore.showShortMessage(s, "모두 끄면 제한이 없는 것이 돼요"); s.redraw() }
            }
        }
        s.section("편성")
        s.number("출격할 수 있는 종류", "0은 제한 없음", { l.num }, 0, 10, { if (it == 0) "제한 없음" else "${it}명" }) { l.num = it }
        s.switch("첫 줄만 쓰기", "편성의 둘째 줄은 나갈 수 없어요", l.line == 1) { l.line = if (it) 1 else 0 }
        s.number("가장 싼 비용", "이 값보다 싸면 못 나가요. 0은 제한 없음", { l.min }, 0, 100000, { "${it}원" }) { l.min = it }
        s.number("가장 비싼 비용", "이 값보다 비싸면 못 나가요. 0은 제한 없음", { l.max }, 0, 100000, { "${it}원" }) { l.max = it }
        groupRow("캐릭터 묶음", "재료 만들기에서 만든 묶음이에요", { l.group }) { l.group = it; s.redraw() }
        s.row("레벨 제한", "재료 만들기에서 만든 레벨 제한이에요") {
            if (p.lvrs.list.isEmpty()) StaticStore.showShortMessage(s, "먼저 재료 만들기에서 레벨 제한을 만들어 주세요")
            else s.grid("레벨 제한", listOf(Pick("없음", s.noIcon, 0)) + p.lvrs.list.map { Pick(nameOf(it), s.noIcon, it) }) { l.lvr = it as? LvRestrict; s.redraw() }
        }.text = l.lvr?.let { nameOf(it) } ?: "없음"
        s.section("아이템")
        s.switch("고양이 도령 금지", "일하는 고양이를 가장 높은 레벨로 시작하는 아이템을 못 써요", l.rich != 0) { l.rich = if (it) 1 else 0 }
        s.switch("스냥이퍼 금지", "", l.sniper != 0) { l.sniper = if (it) 1 else 0 }
    }

    private fun rarity(title: String, sub: String, v: IntArray, min: Int, max: Int, off: Int, unit: String) {
        s.section(title)
        RARITY.forEachIndexed { i, n -> s.number(n, if (i == 0) sub else "", { v[i] }, min, max, { if (it == off) "그대로" else "$it$unit" }) { v[i] = it } }
    }

    private fun rules(t: Stage): Unit = s.open({ "특별 규칙" }) {
        val r = PadPack.rules(t)
        fun num(title: String, sub: String, get: () -> Int, min: Int, max: Int, off: Int, unit: String, set: (Int) -> Unit) = s.number(title, sub, get, min, max, { if (it == off) "그대로" else "$it$unit" }, set)
        s.section("돈과 출격")
        num("지갑 최대", "정하면 돈을 가득 채우고 시작해요. 0은 그대로", { r.maxMoney }, 0, 10000000, 0, "원") { r.maxMoney = it }
        num("모든 가격", "모든 아군의 비용을 이 값으로. -1은 그대로", { r.globalCost }, -1, 1000000, -1, "원") { r.globalCost = it }
        num("모든 재생산 시간", "프레임. 30이 1초, 0은 그대로", { r.globalCooldown }, 0, 100000, 0, "프레임") { r.globalCooldown = it }
        num("필드에 나갈 수 있는 아군", "-1은 그대로", { r.maxUnitSpawn }, -1, 50, -1, "명") { r.maxUnitSpawn = it }
        s.switch("재생산 시간을 채우고 시작", "켜면 처음에는 아무도 바로 나갈 수 없어요", r.coolStart) { r.coolStart = it }
        num("대포 위력", "", { r.cannonMultiplier }, 0, 100000, 100, "%") { r.cannonMultiplier = it }

        s.section("나갈수록 비싸지기")
        s.pick("방법", "같은 아군을 낼 때마다 비용이 올라요", listOf("없음" to 0, "더하기" to 1, "곱하기" to 2), { r.costIncreaseMode?.let { it.ordinal + 1 } ?: 0 }) { r.costIncreaseMode = if (it == 0) null else StageLimit.CostIncreaseMode.values()[it - 1] }
        s.number("오르는 만큼", "", { r.costIncreaseValue }, 0, 100000) { r.costIncreaseValue = it }
        s.number("가장 많이 오르는 값", "0은 끝없이", { r.costMaxIncreaseValue }, 0, 1000000) { r.costMaxIncreaseValue = it }

        s.section("속도")
        fun speed(who: String, get: () -> Int, set: (Int) -> Unit, mode: () -> StageLimit.SpeedOverrideMode?, setMode: (StageLimit.SpeedOverrideMode?) -> Unit) {
            s.pick("$who 속도 바꾸기", "", listOf("그대로" to 0, "이 값으로" to 1, "이만큼 곱하기(%)" to 2), { mode()?.let { it.ordinal + 1 } ?: 0 }) {
                setMode(if (it == 0) null else StageLimit.SpeedOverrideMode.values()[it - 1])
                set(if (it == 0) -1 else if (it == 1) 10 else 100)
                s.redraw()
            }
            if (mode() != null) s.number("$who 속도", "", get, 0, 10000, { "$it${mode()!!.post}" }, set)
        }
        speed("아군", { r.unitSpeedOverride }, { r.unitSpeedOverride = it }, { r.unitSpeedOverrideMode }) { r.unitSpeedOverrideMode = it }
        speed("적", { r.enemySpeedOverride }, { r.enemySpeedOverride = it }, { r.enemySpeedOverrideMode }) { r.enemySpeedOverrideMode = it }

        rarity("희귀도별 가격", "100%가 그대로", r.costMultiplier, 0, 100000, 100, "%")
        rarity("희귀도별 재생산 시간", "100%가 그대로", r.cooldownMultiplier, 0, 100000, 100, "%")
        rarity("희귀도별 필드 최대 수", "-1은 그대로", r.rarityDeployLimit, -1, 50, -1, "명")
        rarity("희귀도별 편성 최대 수", "-1은 그대로", r.rarityLineupLimit, -1, 10, -1, "명")
        rarity("한 번에 더 나오는 수", "누르면 이만큼 더 나와요. 0은 그대로", r.deployDuplicationTimes, 0, 50, 0, "명")
        rarity("더 나오는 간격", "프레임. 30이 1초", r.deployDuplicationDelay, 0, 3000, 0, "프레임")

        s.section("금지한 냥콤보")
        val all = p.combos.list + bc.combos.list
        r.bannedCatCombo.toList().forEach { id -> s.row(all.firstOrNull { it.id.id == id }?.let { nameOf(it) } ?: "콤보 $id", "") { r.bannedCatCombo.remove(id); s.redraw() }.text = "풀기" }
        s.row("콤보 금지하기", "", R.drawable.pad_plus) { s.grid("냥콤보", all.filter { it.id.id !in r.bannedCatCombo }.map { Pick("${nameOf(it)}\n${effect(it)}", s.noIcon, it) }) { r.bannedCatCombo.add((it as Combo).id.id); s.redraw() } }

        s.section("금지한 본능 구슬")
        r.bannedOrb.toList().sorted().forEach { k -> s.row(ORBS.getOrElse(k) { "구슬 $k" }, "이 스테이지에서는 효과가 없어요") { r.bannedOrb.remove(k); s.redraw() }.text = "풀기" }
        s.row("구슬 금지하기", "", R.drawable.pad_plus) { s.grid("본능 구슬", ORBS.indices.filter { it !in r.bannedOrb }.map { Pick(ORBS[it], s.noIcon, it) }) { r.bannedOrb.add(it as Int); s.redraw() } }

        s.section("피버")
        val f = r.fever
        s.switch("피버 쓰기", "적을 쓰러뜨려 게이지를 채우면 피버가 켜져요", f.enabled) { f.enabled = it; s.redraw() }
        if (f.enabled) {
            s.number("필요한 점수", "", { f.maxPoints }, 1, 100000000) { f.maxPoints = it }
            s.number("피버 시간", "", { f.duration }, 1, 100000, { "${it / 30f}초" }) { f.duration = it }
            s.number("쓰러뜨릴 때 점수", "적이 주는 돈의 몇 %인지", { f.killMultiplier }, 0, 100000, { "$it%" }) { f.killMultiplier = it }
            s.section("비용마다 받는 피버 점수")
            // 비용이 낮은 것부터 차례대로 쓰임
            f.bonusCost.indices.filter { f.bonusCost[it] > 0 }.forEach { i ->
                s.row("${f.bonusCost[i]}원까지", "아군을 낼 때 비용의 이만큼이 점수가 돼요") {
                    s.dialog().setTitle("${f.bonusCost[i]}원까지").setItems(arrayOf("비용 바꾸기", "점수 바꾸기", "빼기")) { _, k ->
                        if (k == 0) s.askNumber("비용", f.bonusCost[i], 1, 1000000) { f.bonusCost[i] = it; f.normalize(); s.redraw() }
                        if (k == 1) s.askNumber("비용의 몇 %", f.bonusPercent[i], 0, 100000) { f.bonusPercent[i] = it; s.redraw() }
                        if (k == 2) { f.bonusCost[i] = -1; f.normalize(); s.redraw() }
                    }.show()
                }.text = "${f.bonusPercent[i]}%"
            }
            if (f.bonusCost.any { it <= 0 }) s.row("한 줄 더하기", "", R.drawable.pad_plus) {
                s.askNumber("몇 원까지인가요?", (f.bonusCost.max() + 1000).coerceAtLeast(1000), 1, 1000000) { c -> f.bonusCost.indexOfFirst { it <= 0 }.let { f.bonusCost[it] = c; f.bonusPercent[it] = 10 }; f.normalize(); s.redraw() }
            }
            s.section("시간 보너스")
            s.number("처음 점수 배율", "시간이 지나면 100%로 내려가요", { f.timeBonusStart }, 0, 100000, { "$it%" }) { f.timeBonusStart = it }
            s.number("100%로 내려가는 시간", "-1이면 도장 시간이나 3분에 맞춰요. 0은 보너스 없음", { f.timeBonusFrames }, -1, 1000000, { if (it < 0) "자동" else if (it == 0) "없음" else s.frames(it) }) { f.timeBonusFrames = it }
        }
        s.section("관리")
        s.row("특별 규칙 모두 지우기", "") { s.ask("특별 규칙을 모두 지울까요?", "지우기") { t.lim.stageLimit = null; s.goUp() } }
    }

    private fun dojo(t: Stage): Unit = s.open({ "도장과 점수" }) {
        s.section("도장")
        s.switch("도장으로 바꾸기", "성이 거의 부서지지 않고, 시간 안에 점수를 모아요", t.trail) { t.trail = it; if (it && t.timeLimit == 0) t.timeLimit = 3; s.redraw() }
        if (!t.trail) return@open
        s.number("제한 시간", "", { t.timeLimit }, 0, 1000, { if (it == 0) "없음" else "${it}분" }) { t.timeLimit = it }
        s.number("이기는 점수", "시간이 끝났을 때 이보다 낮으면 져요", { PadPack.limit(t).score }, 0, Int.MAX_VALUE) { PadPack.limit(t).score = it }
        s.section("추가 점수")
        t.scoreBonus.toList().forEach { b -> s.row(SCORES.getOrElse(b.proc) { "${b.proc}" }, "${b.score}점, ${listOf("아군이 받을 때", "모두", "적에게 걸 때")[b.dire.coerceIn(-1, 1) + 1]}") { t.scoreBonus.remove(b); s.redraw() }.text = "빼기" }
        s.row("추가 점수 넣기", "능력이 통할 때마다 점수를 받아요", R.drawable.pad_plus) {
            s.dialog().setTitle("어떤 능력인가요?").setItems(SCORES.toTypedArray()) { _, i -> s.askNumber("점수", 100, 1, 100000000) { t.scoreBonus.add(Stage.ScoreBonus(i, it, 1)); s.redraw() } }.show()
        }
    }

    private fun subs(t: Stage): Unit = s.open({ "적 묶음별 최대 수" }) {
        s.section("묶음")
        t.data.sub.list.forEach { g ->
            s.row("${g.id}번 묶음", "등장 줄 ${t.data.datas.count { it.group == g.id }}개") {
                s.dialog().setTitle("${g.id}번 묶음").setItems(arrayOf("최대 수 바꾸기", "지우기")) { _, i ->
                    if (i == 0) s.askNumber("동시에 나오는 수", g.getMax(0), 0, 50) { g.setMax(it, -1); s.redraw() } else { PadPack.removeSub(t, g); s.redraw() }
                }.show()
            }.text = "${g.getMax(0)}마리"
        }
        s.row("묶음 만들기", "만든 다음 등장 줄에서 이 묶음을 골라요", R.drawable.pad_plus) { PadPack.addSub(t); s.redraw() }
    }

    private fun ex(t: Stage): Unit = s.open({ "이어지는 스테이지" }) {
        val e = t.info as? CustomStageInfo
        s.section("이긴 다음 나오는 스테이지")
        e?.stages?.toList()?.forEachIndexed { i, x ->
            s.row(s.nameOf(x), "") {
                s.dialog().setTitle(s.nameOf(x)).setItems(arrayOf("확률 바꾸기", "빼기")) { _, k ->
                    if (k == 0) s.askNumber("확률 (%)", e.chances[i].toInt(), 1, 100) { e.chances[i] = it.toFloat(); total(e); s.redraw() }
                    else { e.stages.removeAt(i); e.chances.removeAt(i); total(e); if (e.stages.isEmpty()) { p.mc.si.remove(e); t.info = null }; s.redraw() }
                }.show()
            }.text = "${e.chances[i]}%"
        }
        s.row("스테이지 더하기", "이긴 화면에서 이어 할 수 있어요", R.drawable.pad_plus) {
            val all = PadPack.stages(p).filter { !PadCustom.isTrial(it) && it !== t && e?.stages?.contains(it) != true }
            if (all.isEmpty()) return@row StaticStore.showShortMessage(s, "다른 스테이지를 먼저 만들어 주세요")
            s.grid("어떤 스테이지로 이어질까요?", all.map { Pick(s.nameOf(it), s.noIcon, it) }) { x ->
                val c = e ?: CustomStageInfo(t)
                c.stages.add(x as Stage)
                c.chances.add((100 - c.chances.sum()).coerceAtLeast(1f))
                total(c)
                s.redraw()
            }
        }
    }

    /** 확률의 합이 100을 넘으면 뒤의 것부터 줄임 */
    private fun total(e: CustomStageInfo) {
        var left = 100f
        for (i in e.chances.indices) { e.chances[i] = minOf(e.chances[i], left); left -= e.chances[i] }
        e.totalChance = Math.round(e.chances.sum()).toShort()
        s.save()
    }

    fun lineRows(t: Stage, l: SCDef.Line) {
        s.number("성 체력 조건의 아래쪽", "성 체력이 이 값과 위 조건 사이일 때만 나와요. 0이면 끝까지", { l.castle_1 }, 0, 100, { "$it%" }) { l.castle_1 = it }
        s.section("그 밖에")
        s.number("앞뒤 줄 처음", "캐릭터가 겹칠 때의 순서예요. 클수록 앞에 보여요", { l.layer_0 }, 0, 9) { l.layer_0 = it; if (l.layer_1 < it) l.layer_1 = it }
        s.number("앞뒤 줄 끝", "처음과 끝 사이에서 아무 줄이나 골라요", { l.layer_1 }, 0, 9) { l.layer_1 = maxOf(it, l.layer_0) }
        if (t.trail) s.number("쓰러뜨릴 때 점수", "", { l.score }, 0, 100000000) { l.score = it }
        val g = t.data.sub.list
        if (g.isNotEmpty()) s.pick("적 묶음", "묶음의 최대 수를 넘으면 기다려요", listOf("없음" to 0) + g.map { "${it.id}번 (${it.getMax(0)}마리)" to it.id }, { l.group }) { l.group = it }
    }

    // ---- 맵

    private fun maps(): Unit = s.open({ "맵 정리하기" }) {
        PadCustom.map(p)
        s.section("내 맵")
        p.mc.maps.list.forEach { m -> s.row(s.nameOf(m), "스테이지 ${m.list.list.count { !PadCustom.isTrial(it) }}개, 별 ${m.stars.size}개", R.drawable.pad_folder) { map(m) }.text = "편집" }
        s.row("새 맵 만들기", "", R.drawable.pad_plus) { s.askText("맵 이름", "내 맵 ${p.mc.maps.list.size + 1}") { if (it.isNotEmpty()) { val m = PadPack.addMap(p, it); s.save(); s.redraw(); map(m) } } }
    }

    private fun map(m: StageMap): Unit = s.open({ s.nameOf(m) }) {
        s.section("맵")
        named("맵 이름", s.nameOf(m)) { m.names.put(it); s.save() }
        s.section("별 난이도")
        m.stars.forEachIndexed { i, _ -> s.number("별 ${i + 1}개", "이 별을 고르면 적의 체력과 공격력이 이만큼 돼요", { m.stars[i] }, 1, 100000, { "$it%" }) { m.stars[i] = it; s.save() } }
        if (m.stars.size < 4) s.row("별 더하기", "", R.drawable.pad_plus) { m.stars = m.stars + (m.stars.last() + 50); s.save(); s.redraw() }
        if (m.stars.size > 1) s.row("마지막 별 빼기", "", R.drawable.pad_minus) { m.stars = m.stars.copyOf(m.stars.size - 1); s.save(); s.redraw() }
        s.section("스테이지")
        val ls = m.list.list.filter { !PadCustom.isTrial(it) }
        ls.forEach { t -> s.row(s.nameOf(t), "", R.drawable.pad_castle) { s.openStage(t) }.text = "편집" }
        if (ls.isEmpty()) s.row("아직 없어요", "스테이지 편집 화면의 '들어 있는 맵'에서 옮겨 와요")
        if (m.list.list.isEmpty() && p.mc.maps.list.size > 1) remove("이 맵", "비어 있는 맵만 지울 수 있어요") { p.mc.maps.remove(m); s.save() }
    }

    // ---- 캐릭터의 더 자세한 값

    fun attackRows(a: AtkDataModel, later: Boolean, special: Boolean = false) {
        s.section("공격")
        s.number("공격력", "0보다 작으면 체력을 채워 줘요", { a.atk }, -100000000, Int.MAX_VALUE) { a.atk = it }
        s.number("준비 시간", if (special) "그 순간부터 맞을 때까지" else if (later) "앞 공격이 맞은 뒤부터" else "공격 동작을 시작하고 맞을 때까지", { a.pre }, if (later) 0 else 1, 100000, { s.frames(it) }) { a.pre = it }
        s.switch("범위 공격", "끄면 한 명만 맞아요", a.range) { a.range = it }

        s.section("원거리와 전방위")
        s.number("맞는 범위 시작", "시작과 끝이 모두 0이면 보통 공격", { a.ld0 }, -100000, 100000) { a.ld0 = it }
        s.number("맞는 범위 끝", "", { a.ld1 }, -100000, 100000) { a.ld1 = it }

        s.section("더 자세히")
        s.pick("누구를 때리나요", "우리 편을 때리는 공격에 공격력을 0보다 작게 하면 치료가 돼요", listOf("상대" to 1, "우리 편" to -1), { a.dire }) { a.dire = it }
        s.number("쓰는 횟수", "이만큼 쓰면 더 쓰지 않아요. -1은 끝없이", { a.count }, -1, 100000, { if (it < 0) "무제한" else "${it}번" }) { a.count = it }
        s.number("때릴 때 움직이기", "0보다 크면 앞으로, 작으면 뒤로 가요", { a.move }, -10000, 10000) { a.move = it }
        s.switch("속성 규칙 바꾸기", "속성을 가리던 공격은 모두에게, 가리지 않던 공격은 대상 속성에만 통해요", a.specialTrait) { a.specialTrait = it }
        s.row("맞출 수 있는 상태", TARGETS.filter { a.targ and it.first != 0 }.joinToString(", ") { it.second }) { s.open({ "맞출 수 있는 상태" }) {
            s.section("켜면 이 상태의 상대도 맞아요")
            TARGETS.forEach { (b, n) -> s.switch(n, "", a.targ and b != 0) { a.targ = if (it) a.targ or b else a.targ and b.inv() } }
        } }
        s.row("때리면 바뀌는 능력", PadCode.ABI_IDS.indices.filter { a.alt and PadCode.ABI_IDS[it] != 0 }.joinToString(", ") { PadCode.ABIS[it] }.ifEmpty { "없음" }) { s.open({ "때리면 바뀌는 능력" }) {
            s.section("이 공격을 하면 켜져 있던 것은 꺼지고, 꺼져 있던 것은 켜져요")
            PadCode.ABI_IDS.forEachIndexed { i, b -> s.switch(PadCode.ABIS[i], "", a.alt and b != 0) { a.alt = if (it) a.alt or b else a.alt and b.inv() } }
        } }
    }

    fun entityRows(d: CustomEntity, unit: Boolean) {
        s.section("더 자세히")
        val on = (0 until PadPack.SPECIAL).filter { PadPack.special(d, it) != null }
        s.row("특별한 순간의 공격", on.joinToString(", ") { PadPack.SPECIALS[it] }.ifEmpty { "넉백하거나 쓰러질 때 공격해요" }) { specials(d) }.text = "${on.size}개"
        if (unit) (d as CustomUnit).let { u -> s.row("본능", "레벨을 올리면 강해지는 능력이에요") { talents(u) }.text = "${u.pcoin?.info?.size ?: 0}개" }
        s.row("쓰러질 때 모습", "", (d.death?.let { Identifier.get(it) } as? Soul)?.let { soulIcon(it) }) {
            pickSoul { d.death = it; s.redraw() }
        }.text = num(d.death)
        s.number("성을 알아보는 사거리", "0이면 인식 사거리와 같아요", { d.base }, 0, 100000) { d.base = it }
        s.number("자리를 더 차지하는 수", "한 마리가 이만큼 더 있는 것으로 세요", { d.will }, 0, 50) { d.will = it }
        s.switch("넉백할 때 튀어 오르기", "", d.kbBounce) { d.kbBounce = it }
        s.switch("보스에게 밀릴 때 튀어 오르기", "", d.bossBounce) { d.bossBounce = it }
        s.row("부딪힐 수 있는 상태", TARGETS.filter { d.touch and it.first != 0 }.joinToString(", ") { it.second }) { s.open({ "부딪힐 수 있는 상태" }) {
            s.section("켜면 이 상태의 상대 앞에서 멈춰요")
            TARGETS.forEach { (b, n) -> s.switch(n, "", d.touch and b != 0) { d.touch = if (it) d.touch or b else d.touch and b.inv() } }
        } }
        if (unit) (d as CustomUnit).let { u ->
            s.number("앞뒤 줄 처음", "겹칠 때의 순서예요", { u.back }, 0, 9) { u.back = it; if (u.front < it) u.front = it }
            s.number("앞뒤 줄 끝", "", { u.front }, 0, 9) { u.front = maxOf(it, u.back) }
            val g = u.pack.unit
            s.row("레벨마다 세지는 만큼", "레벨 10개마다 오르는 비율이에요") { growth(g) }
        }
        val names = if (unit) (d as CustomUnit).pack.description else (d as common.battle.data.CustomEnemy).pack.description
        val now = names.toString().split("<br>").map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        s.row("설명", now.ifEmpty { "도감에 나오는 글을 적어요" }) {
            s.maker.askLong("설명", "네 줄까지 적을 수 있어요", now) { t -> names.put((t.split('\n') + listOf("", "", "", "")).take(4).joinToString("<br>") { it.replace("<", "") }); s.save(); s.redraw() }
        }
    }

    private fun growth(u: GameUnit): Unit = s.open({ "레벨마다 세지는 만큼" }) {
        val v = u.lv.lvs
        s.section("레벨이 1 오를 때마다")
        v.forEachIndexed { i, _ -> s.number("${i * 10 + 1}~${i * 10 + 10}레벨", if (i == 0) "20%면 레벨마다 처음 능력치의 20%가 더해져요" else "", { v[i] }, 0, 10000, { "$it%" }) { x ->
            // 다른 아군과 같이 쓰는 표면 따로 복사해서 바꿈
            if (u.lv.units.size > 1 || !p.unitLevels.contains(u.lv)) {
                val n = common.util.unit.UnitLevel(p.getNextID(common.util.unit.UnitLevel::class.java), u.lv)
                p.unitLevels.add(n)
                u.lv.units.remove(u)
                n.units.clear()
                n.units.add(u)
                u.lv = n
                n.lvs[i] = x
                s.redraw()
            } else v[i] = x
            s.save()
        } }
    }

    private fun specials(d: CustomEntity): Unit = s.open({ "특별한 순간의 공격" }) {
        s.section("언제 공격할까요?")
        PadPack.SPECIALS.forEachIndexed { i, n ->
            val a = PadPack.special(d, i)
            s.row(n, if (a == null) "꺼져 있어요" else "공격력 ${a.atk}") {
                if (a == null) PadPack.setSpecial(d, i, true)
                special(d, i)
            }.text = if (a == null) "켜기" else "편집"
        }
    }

    private fun special(d: CustomEntity, i: Int): Unit = s.open({ PadPack.SPECIALS[i] + " 공격" }) {
        val a = PadPack.special(d, i) ?: return@open
        attackRows(a, true, true)
        s.section("이 공격의 특수능력")
        s.row("특수능력", "이 공격에만 적용돼요") { s.openProcSet(d, a.proc) }
        remove("이 공격", "") { PadPack.setSpecial(d, i, false); s.save() }
    }

    // ---- 본능

    private fun talentName(k: Int): String {
        val t = Data.PC_CORRES[k]
        return when (t[0].toByte()) {
            Data.PC_AB -> PadCode.ABI_IDS.indexOf(t[1]).let { if (it < 0) "능력 $k" else PadCode.ABIS[it] }
            Data.PC_BASE -> TALENT_BASE.getOrElse(t[1]) { "능력치 $k" }
            Data.PC_TRAIT -> "대상에 " + PadCode.TRAIT_IDS.indexOf(t[1]).let { if (it < 0) mapOf(10 to "사도", 11 to "마녀")[t[1]] ?: "속성 ${t[1]}" else PadCode.TRAITS[it] } + " 더하기"
            // 같은 능력이 '막기'와 '조금 막기' 두 가지로 있어서 이름을 나눔
            Data.PC_P -> s.procName(t[1]).let { if (it.endsWith("무효")) it.removeSuffix("무효") + "저항" else it }
            else -> s.procName(t[1])
        }
    }

    private fun talents(d: CustomUnit): Unit = s.open({ "본능" }) {
        s.section("본능")
        d.pcoin?.info?.toList()?.forEach { v -> s.row(talentName(v[0]), "최대 레벨 ${v[1]}${if (v[13] == 1) ", 초본능" else ""}") { talent(d, v) }.text = "편집" }
        if ((d.pcoin?.info?.size ?: 0) < PadPack.MAX_TALENT) s.row("본능 더하기", "편성의 캐릭터 화면에서 본능 레벨을 정해요", R.drawable.pad_plus) {
            s.grid("어떤 본능을 줄까요?", PadPack.talents(d).map { Pick(talentName(it), s.noIcon, it) }) { s.guard { val v = PadPack.addTalent(d, it as Int); s.save(); s.redraw(); talent(d, v) } }
        }
    }

    private fun talent(d: CustomUnit, v: IntArray): Unit = s.open({ talentName(v[0]) }) {
        val t = Data.PC_CORRES[v[0]]
        fun done() { s.guard { PadPack.fix(d.pcoin); s.save() }; s.redraw() }
        s.section("설정")
        if (t[2] > 0) s.number("최대 레벨", "", { v[1] }, 1, 100) { v[1] = it; done() }
        for (i in 0 until minOf(t[2], 4)) {
            val n = if (t[0].toByte() == Data.PC_BASE) "값" else talentField(t[1], i)
            s.number("$n, 1레벨", "", { v[2 + i * 2] }, -100000, 1000000) { v[2 + i * 2] = it; done() }
            s.number("$n, 최대 레벨", "", { v[3 + i * 2] }, -100000, 1000000) { v[3 + i * 2] = it; done() }
        }
        s.switch("초본능", "60레벨부터 열려요", v[13] == 1) { v[13] = if (it) 1 else 0; done() }
        remove("이 본능", "") { PadPack.removeTalent(d, v); s.save() }
    }

    private fun talentField(proc: Int, i: Int): String = try {
        val o = Data.Proc.blank().getArr(proc)
        val f = common.io.json.FieldOrder.getDeclaredFields(o.javaClass).filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }.getOrNull(if (proc == Data.P_BSTHUNT.toInt()) i + 1 else i)
        if (f == null) "값 ${i + 1}" else s.label(proc, f.name, f.name).first
    } catch (e: Exception) { "값 ${i + 1}" }

    // ---- 원본 파일

    fun rawRows(a: AnimCE, f: Form?) {
        s.row("원본 파일 고치기", "PC판과 같은 그림, imgcut, mamodel, maanim을 직접 다뤄요", R.drawable.pad_code) { raw(a, f) }
    }

    private fun raw(a: AnimCE, f: Form?): Unit = s.open({ "원본 파일" }) {
        a.check()
        s.section("그림")
        s.row("그림 파일 내보내기", "${a.num.width}x${a.num.height} PNG", R.drawable.pad_share) { s.guard {
            val o = File(s.getExternalFilesDir(null), "exports/${a.id.id}.png").apply { parentFile?.mkdirs() }
            o.writeBytes(png(a.num.bimg() as Bitmap))
            s.share(o, "그림 보내기")
        } }
        s.row("그림 파일 바꾸기", "내보낸 그림을 고친 다음 같은 크기로 넣어 주세요", R.drawable.pad_image) {
            s.pickImage(true) { b ->
                if (b.width != a.num.width || b.height != a.num.height) return@pickImage StaticStore.showShortMessage(s, "크기가 ${a.num.width}x${a.num.height}이어야 해요. 고른 그림은 ${b.width}x${b.height}이에요")
                s.guard { a.setNum(FIBM.build(b)); a.ICedited(); a.unSave("sprite"); a.save(); s.redraw(); StaticStore.showShortMessage(s, "그림을 바꿨어요") }
            }
        }
        s.section("글자로 된 파일")
        for (i in 0 until 2 + a.anims.size) s.row(if (a.anims.size == 1 && i == 2) "움직임 (maanim)" else PadPack.RAW[i], "") {
            s.maker.editor(PadPack.RAW[i], PadPack.rawText(a, i), 0, "저장하기", { PadPack.rawSet(a, i, it, false) to -1 }, { t, n -> explain(i, t, n) }, { MANUAL }) { PadPack.rawSet(a, i, it, true); s.redraw() }
        }
        if (f != null) s.section("출격 칸 그림")
        if (f != null) s.row("출격 칸 그림 바꾸기", "110x85 그림이 좋아요", s.iconOf(f)) { s.pickImage(true) { b -> s.guard { PadCustom.setIcon(a, FIBM.build(s.thumb(b, 110, 85)!!), null); s.save(); s.redraw() } } }
    }

    private fun explain(i: Int, t: String, n: Int): String {
        val v = t.split('\n').getOrNull(n)?.split(',')?.map { it.trim() } ?: return ""
        if (v.size < 4) return "파일의 머리말이거나 줄 수예요. 줄을 더하거나 빼면 이 수도 바꿔 주세요."
        return when {
            i == 0 -> "그림에서 가로 ${v[0]}, 세로 ${v[1]} 자리부터 너비 ${v[2]}, 높이 ${v[3]}만큼 오려 낸 조각이에요."
            i == 1 && v.size >= 13 -> "${v[0]}번 부위에 붙고, ${v[2]}번 조각을 써요. 앞뒤 순서 ${v[3]}, 위치 ${v[4]}, ${v[5]}, 중심 ${v[6]}, ${v[7]}, 크기 ${v[8]}, ${v[9]}, 기울기 ${v[10]}, 투명도 ${v[11]}이에요."
            i >= 2 && v.size == 4 -> "${v[0]}프레임에 값이 ${v[1]}이 돼요. 다음 프레임까지 바뀌는 방법은 ${v[2]}이에요."
            i >= 2 -> "${v[0]}번 부위의 ${MODIF[v[1].toIntOrNull()] ?: "${v[1]}번 값"}을(를) 바꿔요. ${if (v[2] == "-1") "끝없이 되풀이해요" else "${v[2]}번 해요"}."
            else -> ""
        }
    }

    // ---- 비교와 편성

    private val picked = ArrayList<Any>()
    private var level = 30
    private var mul = 100

    private fun compare(): Unit = s.open({ "비교하기" }) {
        s.section("캐릭터")
        picked.toList().forEach { x -> s.row(nameOf(x), "", if (x is Enemy) s.iconOf(x) else s.iconOf(x as Form)) { picked.remove(x); s.redraw() }.text = "빼기" }
        if (picked.size < 5) s.row("캐릭터 더하기", "다섯까지 나란히 볼 수 있어요", R.drawable.pad_plus) { s.chooseBase("누구를 볼까요?") { if (it !in picked) picked.add(it); s.redraw() } }
        s.number("아군 레벨", "", { level }, 1, 200) { level = it; s.redraw() }
        s.number("적 배율", "", { mul }, 1, 1000000, { "$it%" }) { mul = it; s.redraw() }
        if (picked.isEmpty()) return@open
        s.section("능력치")
        val ds = picked.map { x -> stat(x) }
        val t = android.widget.TableLayout(s).apply { isStretchAllColumns = true; setPadding(s.px(16f), s.px(8f), s.px(16f), s.px(8f)) }
        fun line(name: String, v: List<String>, best: Int = -1) = t.addView(android.widget.TableRow(s).apply {
            (listOf(name) + v).forEachIndexed { i, c -> addView(s.text(c, if (i == 0) 14f else 16f, if (i == 0) s.attr(R.attr.HintPrimary) else if (i - 1 == best) 0xFFE5630A.toInt() else s.attr(R.attr.TextPrimary), i > 0).apply { maxWidth = s.px(200f); setPadding(s.px(4f), s.px(8f), s.px(12f), s.px(8f)) }) }
        })
        line("", picked.map { nameOf(it) })
        ds[0].keys.forEach { k ->
            val v = ds.map { it[k] ?: 0.0 }
            val low = k in LOWER
            val ok = v.filter { it >= 0 }
            val b = if (ok.toSet().size < 2) -1 else v.indexOf(if (low) ok.min() else ok.max())
            line(k, v.map { if (it < 0) "-" else if (it == it.toLong().toDouble()) "%,d".format(it.toLong()) else "%.1f".format(it) }, b)
        }
        s.addToCard(t, null)
        s.section("속성과 능력")
        picked.forEach { x ->
            val d = data(x)
            val a = PadCode.ABI_IDS.indices.filter { d.abi and PadCode.ABI_IDS[it] != 0 }.map { PadCode.ABIS[it] }
            val q = (0 until Data.PROC_TOT.toInt()).filter { d.proc.getArr(it).exists() }.map { s.procName(it) }
            val r = d.traits.map { if (it.id.pack != Identifier.DEF) it.name else PadCode.TRAIT_IDS.indexOf(it.id.id).let { i -> if (i < 0) "" else PadCode.TRAITS[i] } }.filter { it.isNotEmpty() }
            s.row(nameOf(x), (listOf("속성: " + r.joinToString(", ").ifEmpty { "없음" }) + (a + q).joinToString(", ")).joinToString("\n"))
        }
    }

    private fun data(x: Any): MaskEntity = if (x is Enemy) x.de else (x as Form).du

    private fun stat(x: Any): Map<String, Double> {
        val d = data(x)
        val f = x as? Form
        val k = if (f != null) f.unit.lv.getMult(level).toDouble() else mul / 100.0
        val b = BasisSet.current().t()
        val hp = d.hp * k * (if (f != null) b.defMulti else 1f)
        val atk = (0 until d.atkCount).sumOf { d.getAtkModel(it).atk.toDouble() } * k * (if (f != null) b.atkMulti else 1f)
        val it = d.itv.coerceAtLeast(1)
        return linkedMapOf("체력" to Math.floor(hp), "공격력" to Math.floor(atk), "1초당 공격력" to atk * 30 / it, "사거리" to d.range.toDouble(), "넉백" to d.hb.toDouble(), "속도" to d.speed.toDouble(),
            "공격 간격(초)" to it / 30.0, "비용(2장)" to (f?.du?.price?.times(1.5) ?: -1.0), "재생산(초)" to (f?.let { u -> b.getFinRes(u.du.respawn, 0) / 30.0 } ?: -1.0))
    }

    private fun randomLineup(): Unit = s.askNumber("몇 명을 바꿀까요?", 10, 1, 10) { n ->
        s.guard {
            val now = BasisSet.current().sele
            val old = now.lu.fs.map { it.clone() }
            fun put(fs: List<Array<Form?>>) {
                for (i in fs.indices) for (j in fs[i].indices) now.lu.fs[i][j] = fs[i][j]
                now.lu.arrange()
                now.lu.renew()
                StaticStore.saveLineUp(s, true)
            }
            val r = now.randomize(n)
            put(r.lu.fs.map { it.clone() })
            s.dialog().setTitle("이렇게 뽑았어요").setMessage(now.lu.fs.flatMap { it.toList() }.filterNotNull().joinToString("\n") { s.nameOf(it) }).setPositiveButton("좋아요", null).setNegativeButton("다시 뽑기") { _, _ -> put(old); randomLineup() }.setNeutralButton("원래대로") { _, _ -> put(old) }.show()
        }
    }

    // ---- 다시보기

    private fun replays(): Unit = s.open({ "다시보기" }) {
        val all = PadReplay.list(s)
        s.section("지난 전투")
        if (all.isEmpty()) s.row("아직 없어요", "전투가 끝나면 최근 ${PadReplay.KEEP}판이 저절로 남아요")
        all.forEach { r ->
            s.row(r.title, r.sub, if (r.keep) R.drawable.pad_flag else R.drawable.pad_play) {
                s.dialog().setTitle(r.title).setItems(arrayOf("다시 보기", if (r.keep) "간직하기 풀기" else "간직하기 (저절로 지워지지 않아요)", "지우기")) { _, i ->
                    if (i == 0) PadReplay.watch(s, r)
                    if (i == 1) { PadReplay.keep(s, r, !r.keep); s.redraw() }
                    if (i == 2) { PadReplay.delete(s, r); s.redraw() }
                }.show()
            }.text = r.result
        }
    }

    companion object {
        val RARITY = listOf("기본", "EX", "레어", "슈퍼레어", "울트라슈퍼레어", "레전드레어")
        private val EFFECTS = listOf("없음", "별", "비", "거품", "내리는 눈", "눈", "눈과 별", "눈보라", "반짝임", "풍선", "돌").mapIndexed { i, n -> n to i - 1 }
        private val COMBOS = listOf("공격력 올리기", "체력 올리기", "이동 속도 올리기", "대포 미리 채우기", "일하는 고양이 레벨", "처음 돈", "대포 위력", "대포 충전 속도", "돈 버는 속도", "지갑 크기", "성 체력", "재생산 빠르게", "적에게 받는 돈", "경험치", "엄청 강하다 강화",
            "초 데미지 강화", "맷집이 좋다 강화", "날려 버리기 강화", "느리게 하기 강화", "멈추기 강화", "공격력 낮추기 강화", "공격력 올리기 능력 강화", "마녀 킬러 강화", "사도 킬러 강화", "크리티컬 확률", "초빌런 특효 강화", "파동 피해 줄이기", "출격 비용 줄이기", "열파 피해 줄이기")
        private val SCORES = listOf("공격력 낮추기", "멈추기", "느리게 하기", "날려 버리기", "엄청 강하다", "맷집이 좋다", "초 데미지", "초 맷집이 좋다", "극 데미지")
        private val TALENT_BASE = listOf("체력 올리기(%)", "공격력 올리기(%)", "이동 속도 올리기", "출격 비용 줄이기", "재생산 시간 줄이기", "넉백 횟수 늘리기", "공격 간격 줄이기", "공격력 더 올리기(%)", "체력 더 올리기(%)")
        private val TARGETS = listOf(Data.TCH_N.toInt() to "보통", Data.TCH_KB.toInt() to "밀려나는 중", Data.TCH_UG.toInt() to "땅속", Data.TCH_CORPSE.toInt() to "시체", Data.TCH_SOUL.toInt() to "영혼", Data.TCH_EX.toInt() to "그 밖의 특별한 상태", Data.TCH_ZOMBX.toInt() to "되살릴 수 있는 시체", Data.TCH_ENTER.toInt() to "막 나온 상태")
        private val ORBS = listOf("공격력 올리기", "받는 피해 줄이기", "엄청 강하다", "초 데미지", "맷집이 좋다", "쓰러질 때 열파", "파동 저항", "비용 돌려받기", "밀치기 저항", "레전드 스토리 강화", "초생명체 특효", "대포 충전", "독 데미지 저항", "공격 무효", "느리게 저항", "저주 저항", "신 레전드 강화",
            "열파 반격", "광폭화", "재생산 줄이기", "멈춤 저항", "약화 저항", "비용 줄이기", "열파 저항", "현상금", "폭파 저항")
        private val LOWER = setOf("공격 간격(초)", "비용(2장)", "재생산(초)")
        private val MODIF = mapOf(0 to "부모", 1 to "번호", 2 to "그림 조각", 3 to "앞뒤 순서", 4 to "가로 위치", 5 to "세로 위치", 6 to "가로 중심", 7 to "세로 중심", 8 to "크기", 9 to "가로 크기", 10 to "세로 크기", 11 to "기울기", 12 to "투명도", 13 to "좌우 뒤집기", 14 to "위아래 뒤집기", 50 to "가로로 이어 붙이기", 52 to "세로로 이어 붙이기", 53 to "전체 크기")
        private const val MANUAL = "PC판 BCU와 같은 형식이에요.\n\n그림 자르기 (imgcut)\n가로 자리, 세로 자리, 너비, 높이, 이름\n\n부위 (mamodel)\n부모 부위, 번호, 그림 조각, 앞뒤 순서, 가로 위치, 세로 위치, 가로 중심, 세로 중심, 가로 크기, 세로 크기, 기울기, 투명도, 빛 효과, 이름\n\n움직임 (maanim)\n부위, 바꿀 값, 되풀이, 시작, 끝, 이름\n그다음 줄에 점의 수\n그다음부터 프레임, 값, 바뀌는 방법, 세기\n\n크기는 1000이 100%, 기울기는 3600이 한 바퀴, 투명도는 1000이 다 보이는 값이에요. 줄을 더하거나 빼면 위에 있는 줄 수도 바꿔 주세요."
    }
}
