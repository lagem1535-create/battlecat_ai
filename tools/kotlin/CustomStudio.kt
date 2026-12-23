package com.mandarin.bcu

import android.app.Dialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.mandarin.bcu.androidutil.Definer
import com.mandarin.bcu.androidutil.StaticStore
import com.mandarin.bcu.androidutil.fakeandroid.FIBM
import com.mandarin.bcu.androidutil.io.AContext
import com.mandarin.bcu.androidutil.io.DefineItf
import common.CommonStatic
import common.battle.BasisSet
import common.battle.data.CustomEnemy
import common.battle.data.CustomEntity
import common.battle.data.CustomUnit
import common.io.json.JsonEncoder
import common.pack.Identifier
import common.pack.PackData.UserPack
import common.pack.Source.Workspace
import common.pack.UserProfile
import common.util.Data
import common.util.anim.AnimCE
import common.util.anim.AnimU
import common.util.lang.MultiLangCont
import common.util.lang.ProcLang
import common.util.pack.Background
import common.util.stage.CastleImg
import common.util.stage.MapColc
import common.util.stage.Music
import common.util.stage.SCDef
import common.util.stage.Stage
import common.util.stage.StageMap
import common.util.unit.Enemy
import common.util.unit.Form
import common.util.unit.Unit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.lang.reflect.Field
import java.util.Locale

/** 커스텀 공방: 적, 아군, 스테이지를 패드에서 만들고 고침 */
class CustomStudio : PadScreen() {
    private class Page(val title: () -> String, var scroll: Int = 0, val build: () -> kotlin.Unit)

    /** 고르기 창의 한 칸 */
    private class Pick(val name: String, val icon: () -> Bitmap?, val value: Any)

    private val pages = ArrayList<Page>()
    private lateinit var pack: UserPack
    private var ready = false
    private var onImage: ((Bitmap) -> kotlin.Unit)? = null

    private val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val f = onImage
        onImage = null
        if (uri == null || f == null) return@registerForActivityResult
        val b = readImage(uri)
        if (b == null) StaticStore.showShortMessage(this, "그림을 읽지 못했어요") else f(b)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHead("커스텀 공방")
        loadGame { p ->
            pack = p
            ready = true
            open({ "커스텀 공방" }) { home() }
            jump()
        }
    }

    /** 도감에서 넘어온 캐릭터를 바로 엶. open: 내 캐릭터 고치기, base: 이 캐릭터로 새로 만들기 */
    private fun jump() {
        PadDex.find(intent.getStringExtra("open"))?.let { if (it.value is Enemy) openEnemy(it.value) else openUnit((it.value as Form).unit) }
        PadDex.find(intent.getStringExtra("base"))?.let { d ->
            dialog().setTitle("무엇으로 만들까요?").setItems(arrayOf("새 적", "새 아군")) { _, i -> if (i == 0) makeEnemy(d.value) else makeUnit(d.value) }.show()
        }
    }

    override fun onResume() {
        super.onResume()
        AContext.check()
        (CommonStatic.ctx as AContext).updateActivity(this)
    }

    override fun onPause() {
        try { closing?.invoke() } catch (e: Exception) { e.printStackTrace() }
        save()
        super.onPause()
    }

    private fun save() {
        if (!ready) return
        PadCustom.save()
        if (pack.mc.maps.list.isNotEmpty() && !StaticStore.mapcode.contains(pack.sid))
            StaticStore.mapcode.add(pack.sid)
    }

    // ---- 화면 이동

    private val scroller get() = list.parent as ScrollView

    private fun open(title: () -> String, build: () -> kotlin.Unit) {
        pages.lastOrNull()?.scroll = scroller.scrollY
        pages.add(Page(title, 0, build))
        redraw(0)
    }

    private fun redraw(y: Int = scroller.scrollY) {
        val p = pages.last()
        list.removeAllViews()
        setHead(p.title())
        p.build()
        scroller.post { scroller.scrollTo(0, y) }
    }

    override fun goBack() {
        if (pages.size <= 1) {
            finish()
            return
        }
        save()
        pages.removeAt(pages.size - 1)
        redraw(pages.last().scroll)
    }

    // ---- 이름과 그림

    private fun nameOf(e: Enemy) = (MultiLangCont.get(e) ?: e.names.toString()).ifBlank { "적 ${Data.trio(e.id.id)}" }
    private fun nameOf(f: Form) = (MultiLangCont.get(f) ?: f.names.toString()).ifBlank { "아군 ${Data.trio(f.uid.id)}-${f.fid + 1}" }
    private fun nameOf(s: Stage) = (MultiLangCont.get(s) ?: s.names.toString()).ifBlank { "스테이지 ${s.id.id}" }
    private fun nameOf(s: StageMap) = (MultiLangCont.get(s) ?: s.names.toString()).ifBlank { "맵 ${s.id.id}" }

    private fun bmp(v: common.system.VImg?): Bitmap? = try {
        (v?.img?.bimg() as? Bitmap)?.takeIf { !it.isRecycled }
    } catch (e: Exception) { null }

    private fun iconOf(e: Enemy) = bmp(e.anim?.edi)
    private fun iconOf(f: Form) = bmp(f.anim?.uni)

    private fun frames(n: Int) = "${n}프레임 (${String.format(Locale.US, "%.1f", n / 30f)}초)"

    // ---- 첫 화면

    private fun home() {
        section("적")
        pack.enemies.list.forEach { e ->
            val d = e.de as CustomEnemy
            row(nameOf(e), "체력 ${d.hp}, 공격력 ${d.atks.sumOf { it.atk }}, 사거리 ${d.range}", iconOf(e)) { openEnemy(e) }.text = "편집"
        }
        row("새 적 만들기", "기존 적이나 아군을 골라 바꿔요", R.drawable.pad_plus) { chooseBase("어떤 캐릭터로 만들까요?") { makeEnemy(it) } }
        row("새 몬스터 고르기", "바로 싸울 수 있는 새 몬스터 ${PadArt.MONSTERS.size}마리", R.drawable.pad_enemy) { chooseMonster() }
        row("픽셀로 새로 그리기", "점을 찍어 캐릭터를 처음부터 그려요", R.drawable.pad_studio) { drawNew() }

        section("아군")
        pack.units.list.forEach { u ->
            val d = u.forms[0].du as CustomUnit
            row(nameOf(u.forms[0]), "체력 ${d.hp}, 공격력 ${d.atks.sumOf { it.atk }}, 형태 ${u.forms.size}개", iconOf(u.forms[0])) { openUnit(u) }.text = "편집"
        }
        row("새 아군 만들기", "기존 아군이나 적을 골라 바꿔요", R.drawable.pad_plus) { chooseBase("어떤 캐릭터로 만들까요?") { makeUnit(it) } }

        section("스테이지")
        pack.mc.maps.list.flatMap { it.list.list }.forEach { s ->
            row(nameOf(s), "성 체력 ${s.health}, 등장 줄 ${s.data.datas.size}개", R.drawable.pad_castle) { openStage(s) }.text = "편집"
        }
        row("빠른 스테이지 만들기", "난이도만 고르면 적과 보스가 채워져요", R.drawable.pad_battle) { quickStage() }
        row("빈 스테이지 만들기", "처음부터 직접 만들어요", R.drawable.pad_plus) {
            val s = PadCustom.newStage(pack, null, 0, "내 스테이지 ${PadCustom.map(pack).list.size() + 1}")
            save()
            openStage(s)
        }
        row("기존 스테이지 복사하기", "원래 스테이지의 적, 배율, 성을 바꿔요", R.drawable.pad_plus) { chooseStage() }

        section("내 팩")
        row("팩 이름", "만든 것은 이 팩 하나에 모두 저장돼요") {
            askText("팩 이름", pack.desc.names.toString()) { if (it.isNotEmpty()) { pack.desc.names.put(it); save(); redraw() } }
        }.text = pack.desc.names.toString()
        row("팩 내보내기", "파일로 만들어 PC판 BCU나 다른 기기로 보내요", R.drawable.pad_share) { export() }
    }

    // ---- 새 몬스터와 빠른 스테이지

    private fun chooseMonster() = grid("새 몬스터 고르기", PadArt.MONSTERS.map { m ->
        val b by lazy { PadArt.draw(m.art, 0.8f) }
        Pick("${m.art.name}\n${m.info}", { b }, m)
    }) { v ->
        v as PadArt.Monster
        dialog().setTitle(v.art.name).setItems(arrayOf("적으로 만들기", "아군으로 만들기")) { _, i -> addMonster(v, i == 1, 0, v.art.name) }.show()
    }

    /** 새 몬스터를 내 팩에 넣음. color가 0이 아니면 색을 입힘 */
    private fun addMonster(m: PadArt.Monster, ally: Boolean, color: Int, name: String, drawn: Bitmap? = null) = guard {
        val base = UserProfile.getBCData().enemies.get(0)
        val e = if (ally) null else PadCustom.newEnemy(pack, base.de, base.anim, name, false)
        val u = if (ally) PadCustom.newUnit(pack, listOf(base.de), listOf(base.anim), listOf(name), null, false, null) else null
        val f = u?.forms?.get(0)
        val d = (e?.de ?: f!!.du) as CustomEntity
        val a = (e?.anim ?: f!!.anim) as AnimCE
        look(a).forget()
        if (drawn == null) PadCustom.setPicture(d, a, FIBM.build(PadArt.draw(m.art, 1.5f, ally)), m.height)
        else {
            // 점이 흐려지지 않게 정수배로 키워서 저장
            val k = maxOf(1, 256 / maxOf(drawn.width, drawn.height))
            PadCustom.setPicture(d, a, FIBM.build(Bitmap.createScaledBitmap(drawn, drawn.width * k, drawn.height * k, false)), m.height)
            look(a).setUnit(1, k)
        }
        d.hp = m.hp
        d.speed = m.speed
        d.range = m.range
        d.atks[0].atk = m.atk
        d.atks[0].range = m.area
        val raw = rawTraits(d)
        raw.clear()
        if (!ally) UserProfile.getBCData().traits.get(m.trait)?.let { raw.add(it) }
        else (0..8).forEach { k -> UserProfile.getBCData().traits.get(k)?.let { raw.add(it) } }
        val i = procFields.indexOfFirst { it.name == m.proc }
        if (i >= 0) PadCustom.enable(d, PadCustom.proc(d, 0, i), m.proc)
        if (d is CustomEnemy) d.drop = m.hp / 10 else (d as CustomUnit).let { it.price = maxOf(50, m.hp / 8); it.resp = 150 }
        if (color != 0) look(a).body(color)
        applied(d, a, f)
        save()
        if (e != null) openEnemy(e) else openUnit(u!!)
    }

    /** 빈 판에 그린 그림으로 새 캐릭터를 만듦 */
    private fun drawNew() {
        val sizes = listOf(16, 32, 64, 128)
        dialog().setTitle("그림판 크기").setItems(sizes.map { "$it x $it 픽셀" }.toTypedArray()) { _, i ->
            PixelView.open(this, "새 캐릭터 그리기", Bitmap.createBitmap(sizes[i], sizes[i], Bitmap.Config.ARGB_8888), true) { b ->
                dialog().setTitle("무엇으로 만들까요?").setItems(arrayOf("새 적 (오른쪽을 봐요)", "새 아군 (왼쪽을 봐요)")) { _, k ->
                    val m = PadArt.MONSTERS[0]
                    addMonster(PadArt.Monster(PadArt.Art("내 그림", 1, 1, ""), 150, m.hp, m.atk, m.speed, m.range, false, 9, "", ""), k == 1, 0, "내가 그린 캐릭터", b)
                }.show()
            }
        }.show()
    }

    private fun quickStage() = dialog().setTitle("난이도").setItems(PadCustom.LEVELS) { _, lv ->
        fun make(mine: Boolean) = guard {
            val n = PadCustom.map(pack).list.size() + 1
            val s = PadCustom.quickStage(pack, lv, mine, java.util.Random(), "${PadCustom.LEVELS[lv]} 스테이지 $n")
            save()
            openStage(s)
        }
        if (pack.enemies.list.isEmpty()) make(false)
        else dialog().setTitle("내가 만든 적도 넣을까요?").setItems(arrayOf("내 적도 넣기", "원래 적만")) { _, i -> make(i == 0) }.show()
    }.show()

    // ---- 모습 바꾸기

    private fun look(a: AnimCE) = PadLook(this, a)

    /** 모습을 고친 뒤 저장하고 목록 그림도 새로 만듦 */
    private fun applied(d: CustomEntity, a: AnimCE, f: Form?) {
        PadCustom.lookSaved(d, a)
        val b = PadArt.portrait(a) ?: return
        PadCustom.setIcon(a, if (f != null) FIBM.build(deployIcon(b)) else null, FIBM.build(thumb(b, 85, 32)))
    }

    private var closing: (() -> kotlin.Unit)? = null

    private fun openBody(d: CustomEntity, a: AnimCE, f: Form?) = guard {
        closing = { applied(d, a, f) }
        PadBody(this, a, f != null, { done -> onImage = done; imagePicker.launch("image/*") }, { askColor(it) },
            { done -> grid("장식 고르기", PadArt.DECOS.map { x -> val b by lazy { PadArt.draw(x.art, 0.8f) }; Pick(x.art.name, { b }, x) }) { done(it as PadArt.Deco) } }
        ) { guard { closing?.invoke(); closing = null; save(); redraw() } }.open()
    }

    private fun openLook(d: CustomEntity, a: AnimCE, f: Form?): kotlin.Unit = open({ "모습 바꾸기" }) {
        val v = PadPreview(this, a)
        fun done() { applied(d, a, f); v.reload() }
        section("미리보기")
        addToCard(v, 220f)

        section("색")
        row("몸 색 바꾸기", "하얀 부분이 고른 색이 돼요", R.drawable.pad_image) { askColor { guard { look(a).body(it); done() } } }

        section("몸 크기")
        number("전체 크기", "가로와 세로를 함께 바꿔요", { PadCustom.bodyScale(a, 9) }, 5, 2000, { "$it%" }) {
            val k = it.toFloat() / PadCustom.bodyScale(a, 9)
            PadCustom.setBodyScale(a, 8, (PadCustom.bodyScale(a, 8) * k).toInt().coerceAtLeast(5))
            PadCustom.setBodyScale(a, 9, it)
            done()
            redraw()
        }
        number("가로", "크게 하면 뚱뚱해져요", { PadCustom.bodyScale(a, 8) }, 5, 2000, { "$it%" }) { PadCustom.setBodyScale(a, 8, it); done() }
        number("세로", "크게 하면 길쭉해져요", { PadCustom.bodyScale(a, 9) }, 5, 2000, { "$it%" }) { PadCustom.setBodyScale(a, 9, it); done() }

        section("꾸미기")
        row("장식 붙이기", PadArt.DECOS.joinToString(", ") { it.art.name }, R.drawable.pad_plus) {
            grid("장식 고르기", PadArt.DECOS.map { x -> val b by lazy { PadArt.draw(x.art, 0.8f) }; Pick(x.art.name, { b }, x) }) { x ->
                guard {
                    val i = look(a).deco(x as PadArt.Deco, f != null)
                    done()
                    openPart(d, a, f, i)
                }
            }
        }

        section("부위")
        PadCustom.visibleParts(a).forEachIndexed { k, i ->
            row(partName(a, i, k), if (a.mamodel.parts[i][11] == 0) "숨겨짐" else "크기, 자리, 색, 그림을 바꿔요", look(a).cut(i)) { openPart(d, a, f, i) }.text = "편집"
        }
    }

    private fun partName(a: AnimCE, i: Int, k: Int) = a.mamodel.strs0[i].takeIf { n -> PadArt.DECOS.any { it.art.name == n } } ?: "부위 ${k + 1}"

    private fun openPart(d: CustomEntity, a: AnimCE, f: Form?, i: Int): kotlin.Unit =
        open({ partName(a, i, PadCustom.visibleParts(a).indexOf(i)) }) {
            val p = a.mamodel.parts[i]
            val m = a.mamodel.ints
            val v = PadPreview(this, a)
            fun done() { applied(d, a, f); v.reload() }
            section("미리보기")
            addToCard(v, 220f)
            section("이 부위")
            number("크기", "", { Math.round(kotlin.math.abs(p[8]) * 100f / m[0]) }, 1, 2000, { "$it%" }) {
                val k = it * m[0] / 100f
                val r = if (p[8] == 0) 1f else kotlin.math.abs(p[9].toFloat() / p[8])
                p[9] = Math.round(k * r) * (if (p[9] < 0) -1 else 1)
                p[8] = Math.round(k) * (if (p[8] < 0) -1 else 1)
                done()
            }
            number("좌우 자리", "클수록 오른쪽", { p[4] }, -3000, 3000) { p[4] = it; done() }
            number("위아래 자리", "클수록 위쪽", { -p[5] }, -3000, 3000) { p[5] = -it; done() }
            number("기울기", "", { p[10] * 360 / m[1] }, -360, 360, { "${it}도" }) { p[10] = it * m[1] / 360; done() }
            number("앞뒤 순서", "클수록 앞에 보여요", { p[3] }, -1000, 1000) { p[3] = it; done() }
            row("픽셀 편집", "점 하나씩 고쳐요", R.drawable.pad_studio) {
                look(a).pixels(i)?.let { b -> PixelView.open(this, "픽셀 편집", b, false) { n -> guard { look(a).setPixels(i, n); done() } } }
            }
            row("색 바꾸기", "이 부위만 바뀌어요") { askColor { guard { look(a).part(i, it); done() } } }
            row("내 그림으로 바꾸기", "이 부위 자리에 그림을 넣어요", R.drawable.pad_image) {
                onImage = { b -> guard { look(a).replace(i, b); done() } }
                imagePicker.launch("image/*")
            }
            if (PadArt.DECOS.any { it.art.name == a.mamodel.strs0[i] }) row("다른 부위에 붙이기", "머리나 몸을 골라요") {
                val ps = PadCustom.visibleParts(a)
                grid("붙일 부위", ps.withIndex().filter { it.value < i }.map { (k, x) -> Pick(partName(a, x, k), { look(a).cut(x) }, x) }) { x ->
                    PadCustom.placeDeco(a, i, x as Int, PadArt.DECOS.first { it.art.name == a.mamodel.strs0[i] }.at, if (f != null) -1 else 1)
                    done()
                    redraw()
                }
            }
            switch("숨기기", "", p[11] == 0) { PadCustom.hidePart(a, i, it); done() }
        }

    private fun askColor(done: (Int) -> kotlin.Unit) {
        val all = listOf("원래 색" to 0) + PadArt.COLORS
        grid("색 고르기", all.map { (n, c) ->
            val b by lazy {
                Bitmap.createBitmap(110, 76, Bitmap.Config.ARGB_8888).also { x ->
                    val p = Paint(Paint.ANTI_ALIAS_FLAG)
                    p.color = 0xFF1B1B1B.toInt()
                    Canvas(x).drawCircle(55f, 38f, 36f, p)
                    p.color = if (c == 0) -1 else c
                    Canvas(x).drawCircle(55f, 38f, 31f, p)
                }
            }
            Pick(n, { b }, c)
        }) { done(it as Int) }
    }

    // ---- 바탕 캐릭터 고르기

    private fun chooseBase(title: String, done: (Any) -> kotlin.Unit) {
        dialog().setTitle(title).setItems(arrayOf("적에서 고르기", "아군에서 고르기")) { _, i ->
            if (i == 0) chooseEnemy(done) else chooseForm(done)
        }.show()
    }

    private fun chooseEnemy(done: (Enemy) -> kotlin.Unit): kotlin.Unit = grid("적 고르기",
        (pack.enemies.list + UserProfile.getBCData().enemies.list).map { e -> Pick(nameOf(e), { iconOf(e) }, e) }) { done(it as Enemy) }

    private fun chooseForm(done: (Form) -> kotlin.Unit): kotlin.Unit = grid("아군 고르기",
        (pack.units.list + UserProfile.getBCData().units.list).flatMap { u -> u.forms.toList() }.map { f -> Pick(nameOf(f), { iconOf(f) }, f) }) { done(it as Form) }

    /** 검색할 수 있는 큰 그림 목록 */
    private fun grid(title: String, all: List<Pick>, done: (Any) -> kotlin.Unit) {
        val d = Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar)
        var shown = all
        val withIcon = all.isNotEmpty() && all.first().icon !== noIcon
        val g = GridView(this).apply {
            numColumns = GridView.AUTO_FIT
            columnWidth = px(if (withIcon) 148f else 280f)
            verticalSpacing = px(8f)
            horizontalSpacing = px(8f)
            setPadding(px(16f), px(8f), px(16f), px(16f))
            clipToPadding = false
        }
        val ad = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(p: Int) = shown[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, old: View?, parent: ViewGroup): View {
                val box = old as? LinearLayout ?: LinearLayout(this@CustomStudio).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = android.view.Gravity.CENTER
                    setBackgroundResource(R.drawable.pad_card_bg)
                    setPadding(px(8f), px(10f), px(8f), px(10f))
                    isClickable = false
                    isFocusable = false
                    if (withIcon) addView(ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER },
                        LinearLayout.LayoutParams(px(110f), px(76f)))
                    addView(text("", 15f, this@CustomStudio.attr(R.attr.TextPrimary), true).apply {
                        gravity = android.view.Gravity.CENTER
                        maxLines = 3
                        minLines = if (withIcon) 2 else 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
                if (withIcon) (box.getChildAt(0) as ImageView).setImageBitmap(shown[p].icon())
                (box.getChildAt(box.childCount - 1) as TextView).text = shown[p].name
                return box
            }
        }
        g.adapter = ad
        g.setOnItemClickListener { _, _, p, _ ->
            val v = shown[p].value
            d.dismiss()
            done(v)
        }
        val search = EditText(this).apply {
            hint = "이름으로 찾기"
            textSize = 18f
            setSingleLine()
            setTextColor(attr(R.attr.TextPrimary))
            setHintTextColor(attr(R.attr.HintPrimary))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val q = s.toString().trim()
                    shown = if (q.isEmpty()) all else all.filter { it.name.contains(q, true) }
                    ad.notifyDataSetChanged()
                }
            })
        }
        val head = LinearLayout(this).apply {
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(px(16f), px(8f), px(24f), px(8f))
            addView(android.widget.ImageButton(context).apply {
                setImageDrawable(androidx.core.content.ContextCompat.getDrawable(this@CustomStudio, R.drawable.pad_back))
                setBackgroundColor(0)
                contentDescription = "뒤로"
                setOnClickListener { d.dismiss() }
            }, LinearLayout.LayoutParams(px(56f), px(56f)))
            addView(text(title, 24f, attr(R.attr.TextPrimary), true).apply { setPadding(px(8f), 0, px(24f), 0) })
            addView(search, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        d.setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(attr(R.attr.backgroundPrimary))
            addView(head)
            addView(g, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })
        d.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        d.show()
    }

    private val noIcon: () -> Bitmap? = { null }

    // ---- 만들기

    private fun guard(what: () -> kotlin.Unit) {
        try { what() } catch (e: Exception) {
            e.printStackTrace()
            StaticStore.showShortMessage(this, "만들지 못했어요: ${e.message}")
        }
    }

    private fun makeEnemy(src: Any): kotlin.Unit = guard {
        val e = if (src is Enemy) PadCustom.newEnemy(pack, src.de, src.anim, "나만의 ${nameOf(src)}", false)
        else (src as Form).let { PadCustom.newEnemy(pack, it.du, it.anim, "나만의 ${nameOf(it)}", true) }
        look(e.anim as AnimCE).forget()
        if (iconOf(e) == null) thumb((src as? Form)?.let { iconOf(it) }, 85, 32)?.let { PadCustom.setIcon(e.anim as AnimCE, null, FIBM.build(it)) }
        save()
        openEnemy(e)
    }

    private fun makeUnit(src: Any): kotlin.Unit = guard {
        val u = if (src is Form) {
            val fs = src.unit.forms.toList()
            PadCustom.newUnit(pack, fs.map { it.du }, fs.map { it.anim }, fs.map { "나만의 ${nameOf(it)}" }, src.unit, false, null)
        } else (src as Enemy).let {
            PadCustom.newUnit(pack, listOf(it.de), listOf(it.anim), listOf("나만의 ${nameOf(it)}"), null, true, FIBM.build(deployIcon(iconOf(it))))
        }
        u.forms.forEach { look(it.anim as AnimCE).forget() }
        save()
        openUnit(u)
    }

    /** 출격 칸 크기(110x85)에 그림을 넣음 */
    private fun deployIcon(src: Bitmap?): Bitmap {
        val b = Bitmap.createBitmap(110, 85, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(0xFF1B1B1B.toInt())
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFFFFD84A.toInt()
        c.drawRect(5f, 5f, 105f, 80f, p)
        if (src != null) c.drawBitmap(src, null, fit(src, RectF(8f, 8f, 102f, 62f)), p)
        return b
    }

    private fun fit(b: Bitmap, r: RectF): RectF {
        val s = minOf(r.width() / b.width, r.height() / b.height)
        val w = b.width * s / 2
        val h = b.height * s / 2
        return RectF(r.centerX() - w, r.centerY() - h, r.centerX() + w, r.centerY() + h)
    }

    private fun thumb(b: Bitmap?, w: Int, h: Int): Bitmap? {
        b ?: return null
        val o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(o).drawBitmap(b, null, fit(b, RectF(0f, 0f, w.toFloat(), h.toFloat())), Paint(Paint.FILTER_BITMAP_FLAG))
        return o
    }

    /** 너무 큰 사진은 줄여서 읽음 */
    private fun readImage(uri: Uri): Bitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / s > 1024) s *= 2
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
    } catch (e: Exception) { e.printStackTrace(); null }

    // ---- 적과 아군 편집

    private fun preview(a: common.util.anim.AnimU<*>) = addToCard(PadPreview(this, a), 150f)

    private fun openEnemy(e: Enemy): kotlin.Unit = open({ nameOf(e) }) {
        val d = e.de as CustomEnemy
        section("겉모습")
        preview(e.anim)
        nameRow(nameOf(e)) { e.names.put(it) }
        pictureRows(d, e.anim as AnimCE, null)

        section("능력치")
        stats(d)
        number("처치 보상", "쓰러뜨리면 받는 돈", { d.drop }, 0, 1000000, { "${it}원" }) { d.drop = it }
        pick("별 등급", "스타 에일리언의 별 수", listOf("없음" to 0, "1개" to 1, "2개" to 2, "3개" to 3, "4개" to 4), { d.star }) { d.star = it }

        shared(d, false)

        section("관리")
        row("이 적 복제하기", "똑같은 적을 하나 더 만들어요") { pages.removeAt(pages.size - 1); makeEnemy(e) }
        row("이 적 지우기", "스테이지에 넣은 등장 줄도 함께 지워져요") {
            ask("${nameOf(e)} 을(를) 지울까요? 되돌릴 수 없어요.", "지우기") { look(e.anim as AnimCE).forget(); PadCustom.delete(pack, e); goBack() }
        }
    }

    private fun openUnit(u: Unit): kotlin.Unit = open({ nameOf(u.forms[0]) }) {
        section("형태")
        u.forms.forEach { f -> row("${f.fid + 1}단계: ${nameOf(f)}", "체력 ${(f.du as CustomUnit).hp}", iconOf(f)) { openForm(f) }.text = "편집" }

        section("레벨과 희귀도")
        pick("희귀도", "레벨과 편성 필터에 쓰여요", listOf("기본" to 0, "EX" to 1, "레어" to 2, "슈퍼레어" to 3, "울트라슈퍼레어" to 4, "레전드레어" to 5), { u.rarity }) { u.rarity = it }
        number("최대 레벨", "", { u.max }, 1, 200) { u.max = it }
        number("최대 + 레벨", "", { u.maxp }, 0, 200) { u.maxp = it }

        section("관리")
        row("이 아군 지우기", "편성에서도 빠져요") {
            ask("${nameOf(u.forms[0])} 을(를) 지울까요? 되돌릴 수 없어요.", "지우기") {
                u.forms.forEach { look(it.anim as AnimCE).forget() }
                PadCustom.delete(pack, u)
                StaticStore.saveLineUp(this, false)
                goBack()
            }
        }
    }

    private fun openForm(f: Form): kotlin.Unit = open({ nameOf(f) }) {
        val d = f.du as CustomUnit
        section("겉모습")
        preview(f.anim)
        nameRow(nameOf(f)) { f.names.put(it) }
        pictureRows(d, f.anim as AnimCE, f)

        section("능력치")
        stats(d)
        number("출격 비용", "1장 기준 가격, 실제 전투에서는 1.5배~2배가 돼요", { d.price }, 0, 1000000, { "${it}원" }) { d.price = it }
        number("재생산 시간", "연구력을 적용하기 전 시간", { d.resp }, 0, 100000, ::frames) { d.resp = it }

        shared(d, true)
    }

    private fun nameRow(now: String, set: (String) -> kotlin.Unit) {
        row("이름", "") { askText("이름", now) { if (it.isNotEmpty()) { set(it); redraw() } } }.text = now
    }

    private fun pictureRows(d: CustomEntity, a: AnimCE, f: Form?) {
        row("몸 편집하기", "부위를 끌어서 옮기고, 픽셀로 그리고, 새 부위를 붙여요", R.drawable.pad_studio) { openBody(d, a, f) }
        row("색, 크기, 장식", "숫자로 정확하게 바꿔요", R.drawable.pad_effect) { openLook(d, a, f) }
        row("내 그림으로 바꾸기", "그림이나 사진 한 장이 캐릭터가 돼요. 배경이 투명한 PNG가 좋아요", R.drawable.pad_image) {
            onImage = { b ->
                askNumber("캐릭터 키", 150, 30, 2000) { h ->
                    guard {
                        look(a).forget()
                        PadCustom.setPicture(d, a, FIBM.build(b), h)
                        PadCustom.setIcon(a, if (f != null) FIBM.build(deployIcon(b)) else null, FIBM.build(thumb(b, 85, 32)))
                        save()
                        redraw()
                        StaticStore.showShortMessage(this, "그림을 바꿨어요")
                    }
                }
            }
            imagePicker.launch("image/*")
        }
        row("좌우 뒤집기", "캐릭터가 반대쪽을 보면 눌러 주세요") {
            PadCustom.flip(a)
            PadCustom.refreshLimit(d, a)
            save()
            redraw()
            StaticStore.showShortMessage(this, "좌우를 뒤집었어요")
        }
    }

    private fun stats(d: CustomEntity) {
        number("체력", "", { d.hp }, 1, Int.MAX_VALUE) { d.hp = it }
        number("이동 속도", "클수록 빨라요", { d.speed }, 0, 1000) { d.speed = it }
        number("넉백 횟수", "쓰러질 때까지 밀려나는 횟수", { d.hb }, 1, 100000) { d.hb = it }
        number("인식 사거리", "상대가 이 거리 안에 오면 공격해요", { d.range }, 1, 100000) { d.range = it }
        number("공격 간격", "한 번 공격한 뒤 쉬는 시간", { d.tba }, 0, 100000, ::frames) { d.tba = it }
        number("공격 횟수 제한", "-1은 계속 공격", { d.loop }, -1, 100000, { if (it < 0) "무제한" else "${it}번" }) { d.loop = it }
        number("몸 너비", "맞는 범위의 크기", { d.width }, 0, 100000) { d.width = it }
    }

    private fun shared(d: CustomEntity, unit: Boolean) {
        section("공격")
        d.atks.forEachIndexed { i, a ->
            row("${i + 1}번째 공격", "공격력 ${a.atk}, ${if (a.range) "범위" else "단일"}, 준비 ${frames(a.pre)}") { openAttack(d, i) }.text = "편집"
        }
        row("공격 추가", "연속 공격을 만들어요", R.drawable.pad_plus) { PadCustom.addAttack(d); redraw() }
        switch("모든 공격에 같은 특수능력", "끄면 공격마다 특수능력을 다르게 정할 수 있어요", d.common) { PadCustom.setCommon(d, it); redraw() }

        section(if (unit) "대상 속성" else "속성")
        row(if (unit) "어떤 적에게 강한가요?" else "이 적의 속성", "") { openTraits(d, unit) }.text =
            traits(d).joinToString(", ").ifEmpty { "없음" }

        section("능력")
        row("켜고 끄는 능력", ABI.filter { d.abi and it.first != 0 }.joinToString(", ") { it.second }.ifEmpty { "없음" }) { openAbi(d) }
        val on = (0 until Data.PROC_TOT.toInt()).filter { i -> d.atks.indices.any { PadCustom.proc(d, it, i).exists() } }
        row("특수능력", on.joinToString(", ") { procName(it) }.ifEmpty { "없음" }) { openProcs(d, 0) }.text = "${on.size}개"
    }

    private fun openAttack(d: CustomEntity, i: Int): kotlin.Unit = open({ "${i + 1}번째 공격" }) {
        val a = d.atks[i]
        section("공격")
        number("공격력", "", { a.atk }, -100000000, Int.MAX_VALUE) { a.atk = it }
        number("준비 시간", if (i == 0) "공격 동작을 시작하고 맞을 때까지" else "앞 공격이 맞은 뒤부터", { a.pre }, if (i == 0) 1 else 0, 100000, ::frames) { a.pre = it }
        switch("범위 공격", "끄면 한 명만 맞아요", a.range) { a.range = it }

        section("원거리와 전방위")
        number("맞는 범위 시작", "시작과 끝이 모두 0이면 보통 공격", { a.ld0 }, -100000, 100000) { a.ld0 = it }
        number("맞는 범위 끝", "", { a.ld1 }, -100000, 100000) { a.ld1 = it }

        if (!d.common) {
            section("이 공격의 특수능력")
            row("특수능력", "이 공격에만 적용돼요") { openProcs(d, i) }
        }
        if (d.atks.size > 1) {
            section("관리")
            row("이 공격 지우기", "") { PadCustom.removeAttack(d, i); goBack() }
        }
    }

    private fun traits(d: CustomEntity) = TRAITS.filter { (id, _) -> d.getTraits().any { it.id.pack == Identifier.DEF && it.id.id == id } }.map { it.second }

    private fun openTraits(d: CustomEntity, unit: Boolean): kotlin.Unit = open({ if (unit) "대상 속성" else "속성" }) {
        section(if (unit) "능력이 통하는 적" else "이 적의 속성")
        val all = UserProfile.getBCData().traits
        TRAITS.forEach { (id, name) ->
            val t = all.get(id) ?: return@forEach
            switch(name, "", rawTraits(d).contains(t)) { on -> if (on) { if (!rawTraits(d).contains(t)) rawTraits(d).add(t) } else rawTraits(d).remove(t) }
        }
    }

    private fun rawTraits(d: CustomEntity) = (d as common.battle.data.DataEntity).traits

    private fun openAbi(d: CustomEntity): kotlin.Unit = open({ "켜고 끄는 능력" }) {
        section("능력")
        ABI.forEach { (bit, name) ->
            switch(name, "", d.abi and bit != 0) { on -> d.abi = if (on) d.abi or bit else d.abi and bit.inv() }
        }
    }

    // ---- 특수능력. 엔진에 있는 항목을 그대로 읽어 모두 편집할 수 있게 함

    private val procFields: Array<Field> by lazy { Data.Proc.getDeclaredFields() }

    private fun procName(i: Int): String {
        val key = procFields[i].name
        val lang = try { ProcLang.get().get(key)?.full_name } catch (e: Exception) { null }
        return PROC_NAMES[key] ?: lang?.takeIf { it.isNotBlank() } ?: key
    }

    private fun openProcs(d: CustomEntity, atk: Int): kotlin.Unit = open({ "특수능력" }) {
        val all = (0 until Data.PROC_TOT.toInt()).toList()
        val (on, off) = all.partition { PadCustom.proc(d, atk, it).exists() }
        if (on.isNotEmpty()) {
            section("켜진 능력")
            on.forEach { i -> row(procName(i), tip(i)) { openProc(d, atk, i) }.text = "편집" }
        }
        section("추가할 수 있는 능력")
        off.forEach { i ->
            row(procName(i), tip(i)) { PadCustom.enable(d, PadCustom.proc(d, atk, i), procFields[i].name); openProc(d, atk, i) }.text = "켜기"
        }
    }

    private fun tip(i: Int) = try { ProcLang.get().get(procFields[i].name)?.tooltip.orEmpty() } catch (e: Exception) { "" }

    private fun openProc(d: CustomEntity, atk: Int, i: Int): kotlin.Unit = open({ procName(i) }) {
        val item = PadCustom.proc(d, atk, i)
        section("설정")
        fieldRows(item, item, i, "")
        section("관리")
        row("이 능력 끄기", "모든 값을 0으로 돌려요") { PadCustom.disable(d, item); goBack() }
    }

    private fun label(i: Int, path: String, name: String): Pair<String, String> {
        val b = try { ProcLang.get().get(procFields[i].name)?.get(path) } catch (e: Exception) { null }
        val n = try { b?.nameValue } catch (e: Exception) { null }
        val t = try { b?.toolTipValue } catch (e: Exception) { null }
        return (n?.takeIf { it.isNotBlank() } ?: FIELD_NAMES[name] ?: name) to t.orEmpty().replace(Regex("<[^>]+>"), "")
    }

    private fun fieldRows(root: Data.Proc.ProcItem, obj: Any, i: Int, pre: String) {
        for (f in common.io.json.FieldOrder.getDeclaredFields(obj.javaClass)) {
            if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
            f.isAccessible = true
            val (n, t) = label(i, pre + f.name, f.name)
            when {
                f.type == Int::class.javaPrimitiveType -> number(n, t, { f.getInt(obj) }, -1000000, 100000000,
                    { if (f.name == "prob") "$it%" else if (f.name in TIMES) frames(it) else it.toString() }) { f.setInt(obj, it) }
                f.type == Boolean::class.javaPrimitiveType -> switch(n, t, f.getBoolean(obj)) { f.setBoolean(obj, it) }
                f.type.isEnum -> {
                    val c = f.type.enumConstants!!
                    pick(n, t, c.mapIndexed { k, e -> (LAYERS[e.toString()] ?: e.toString()) to k }, { c.indexOf(f.get(obj)) }) { f.set(obj, c[it]) }
                }
                Data.Proc.IntType::class.java.isAssignableFrom(f.type) -> f.get(obj)?.let { fieldRows(root, it, i, f.name + ".") }
                f.type == Identifier::class.java -> idRow(f, obj, n, t)
            }
        }
    }

    private fun idRow(f: Field, obj: Any, n: String, t: String) {
        val now = f.get(obj) as Identifier<*>?
        val v = try { now?.get() } catch (e: Exception) { null }
        val name = when (v) {
            is Enemy -> nameOf(v)
            is Unit -> nameOf(v.forms[0])
            null -> "없음"
            else -> "${now?.id}번"
        }
        fun put(x: Any?) { f.set(obj, x); redraw() }
        row(n, t) {
            when {
                obj is Data.Proc.SUMMON || obj is Data.Proc.SPIRIT -> dialog().setTitle(n)
                    .setItems(arrayOf("적에서 고르기", "아군에서 고르기")) { _, k ->
                        if (k == 0) chooseEnemy { put(it.id) } else chooseForm { put(it.uid) }
                    }.show()
                f.name == "mus" -> askNumber("음악 번호", now?.id ?: 0, 0, UserProfile.getBCData().musics.size() - 1) { put(Identifier(Identifier.DEF, Music::class.java, it)) }
                else -> askNumber("배경 번호", now?.id ?: 0, 0, UserProfile.getBCData().bgs.size() - 1) { k -> UserProfile.getBCData().bgs.get(k)?.let { put(it.id) } }
            }
        }.text = name
    }

    // ---- 스테이지

    private fun chooseStage() {
        val names = StaticStore.collectMapCollectionNames(this)
        val cols = StaticStore.mapcode.mapIndexedNotNull { i, c -> MapColc.get(c)?.let { Pick(names.getOrElse(i) { c }, noIcon, it) } }
        grid("어느 모음에서 가져올까요?", cols) { mc ->
            grid("맵 고르기", (mc as MapColc).maps.list.map { Pick(nameOf(it), noIcon, it) }) { sm ->
                sm as StageMap
                grid("스테이지 고르기", sm.list.list.map { Pick(nameOf(it), noIcon, it) }) { s ->
                    s as Stage
                    val go = { star: Int -> guard {
                        val n = PadCustom.newStage(pack, s, star, "나만의 ${nameOf(s)}")
                        save()
                        openStage(n)
                    } }
                    if (sm.stars.size < 2) go(0)
                    else dialog().setTitle("난이도")
                        .setItems(sm.stars.mapIndexed { i, m -> "별 ${i + 1}개 ($m%)" }.toTypedArray()) { _, i -> go(i) }.show()
                }
            }
        }
    }

    private fun openStage(s: Stage): kotlin.Unit = open({ nameOf(s) }) {
        section("전투")
        row("이 스테이지로 전투하기", "저장하고 전투 준비 화면으로 가요", R.drawable.pad_battle) {
            save()
            startActivity(Intent(this, BattlePrepare::class.java).putExtra("Data", JsonEncoder.encode(s.id).toString()).putExtra("selection", 0))
        }

        section("등장하는 적")
        s.data.datas.forEach { l ->
            val e = Identifier.get(l.enemy)
            row((e as? Enemy)?.let { nameOf(it) } ?: "알 수 없는 적", "체력 ${l.multiple}%, 공격력 ${l.mult_atk}%, ${if (l.number == 0) "무한" else "${l.number}마리"}, 시작 ${frames(kotlin.math.abs(l.spawn_0))}${if (l.boss > 0) ", 보스" else ""}",
                (e as? Enemy)?.let { iconOf(it) }) { openLine(s, l) }.text = "편집"
        }
        row("적 추가", "내가 만든 적도 넣을 수 있어요", R.drawable.pad_plus) {
            chooseEnemy { e -> val l = PadCustom.addLine(s, e); redraw(); openLine(s, l) }
        }
        if (s.data.datas.isNotEmpty()) row("모든 적 배율 한꺼번에 바꾸기", "지금 배율에 곱해요") {
            askNumber("몇 %로 바꿀까요? (100 = 그대로)", 100, 1, 100000) { m ->
                s.data.datas.forEach { it.multiple = scale(it.multiple, m); it.mult_atk = scale(it.mult_atk, m) }
                redraw()
            }
        }

        section("스테이지")
        nameRow(nameOf(s)) { s.names.put(it) }
        number("적 성 체력", "", { s.health }, 1, Int.MAX_VALUE) { s.health = it }
        number("전장 길이", "", { s.len }, 2000, 30000) { s.len = it }
        number("동시에 나오는 적 수", "", { s.max }, 1, 50, { "${it}마리" }) { s.max = it }
        number("적이 나오는 최소 간격", "", { s.minSpawn }, 1, 100000, ::frames) { s.minSpawn = it; if (s.maxSpawn < it) s.maxSpawn = it }
        number("적이 나오는 최대 간격", "", { s.maxSpawn }, 1, 100000, ::frames) { s.maxSpawn = maxOf(it, s.minSpawn) }
        switch("컨티뉴 금지", "", s.non_con) { s.non_con = it }
        switch("보스가 성을 지킴", "보스가 살아 있으면 성이 피해를 받지 않아요", s.bossGuard) { s.bossGuard = it }

        section("배경과 음악")
        val bgs = UserProfile.getBCData().bgs
        number("배경 번호", "", { s.bg?.id ?: 0 }, 0, bgs.size() - 1) { k -> bgs.get(k)?.let { s.bg = it.id } }
        number("음악 번호", "", { s.mus0?.id ?: 0 }, 0, UserProfile.getBCData().musics.size() - 1) { s.mus0 = Identifier(Identifier.DEF, Music::class.java, it) }
        row("성 모양 가져오기", "다른 스테이지의 적 성을 써요") { chooseCastle(s) }.text = s.castle?.let { "${it.id}번" } ?: "기본"

        section("관리")
        row("이 스테이지 복제하기", "") { val n = PadCustom.newStage(pack, s, 0, nameOf(s) + " 복사"); pages.removeAt(pages.size - 1); save(); openStage(n) }
        row("이 스테이지 지우기", "") {
            ask("${nameOf(s)} 을(를) 지울까요? 되돌릴 수 없어요.", "지우기") { s.cont.list.remove(s); goBack() }
        }
    }

    private fun scale(v: Int, m: Int) = (v.toLong() * m / 100).coerceIn(1, 100000000).toInt()

    private fun chooseCastle(s: Stage) {
        val seen = LinkedHashMap<Identifier<CastleImg>, Stage>()
        MapColc.values().forEach { mc -> mc.maps.list.forEach { m -> m.list.list.forEach { t -> t.castle?.let { c -> if (!seen.containsKey(c)) seen[c] = t } } } }
        grid("성 고르기", seen.map { (id, _) -> Pick("${id.pack.takeLast(1)}-${id.id}번", { bmp(try { id.get()?.img } catch (e: Exception) { null }) }, id) }) {
            @Suppress("UNCHECKED_CAST")
            s.castle = it as Identifier<CastleImg>
            redraw()
        }
    }

    private fun openLine(s: Stage, l: SCDef.Line): kotlin.Unit = open({ (Identifier.get(l.enemy) as? Enemy)?.let { nameOf(it) } ?: "적" }) {
        val e = Identifier.get(l.enemy) as? Enemy
        section("적")
        row(e?.let { nameOf(it) } ?: "적", "눌러서 다른 적으로 바꿔요", e?.let { iconOf(it) }) { chooseEnemy { l.enemy = it.id; redraw() } }.text = "바꾸기"

        section("배율")
        number("체력 배율", "100%가 원래 체력", { l.multiple }, 1, 100000000, { "$it%" }) { l.multiple = it }
        number("공격력 배율", "100%가 원래 공격력", { l.mult_atk }, 1, 100000000, { "$it%" }) { l.mult_atk = it }

        section("등장")
        number("몇 마리", "0은 끝없이 나와요", { l.number }, 0, 100000, { if (it == 0) "무한" else "${it}마리" }) { l.number = it }
        number("처음 나오는 시간", "", { kotlin.math.abs(l.spawn_0) }, 0, 1000000, ::frames) { l.spawn_0 = it; l.spawn_1 = 0 }
        number("다시 나오는 최소 시간", "", { l.respawn_0 }, 0, 1000000, ::frames) { l.respawn_0 = it; if (l.respawn_1 < it) l.respawn_1 = it }
        number("다시 나오는 최대 시간", "", { l.respawn_1 }, 0, 1000000, ::frames) { l.respawn_1 = maxOf(it, l.respawn_0) }
        number("성 체력 조건", "적 성 체력이 이만큼 이하일 때 나와요. 0은 이 적이 성이 돼요", { l.castle_0 }, 0, 100, { "$it%" }) { l.castle_0 = it }
        number("쓰러뜨린 적 수 조건", "이만큼 쓰러뜨린 뒤 나와요", { l.kill_count }, 0, 100000, { "${it}마리" }) { l.kill_count = it }
        pick("보스", "나올 때 아군을 밀어내요", listOf("아니요" to 0, "보스" to 1, "보스 (화면 흔들림)" to 2), { l.boss }) { l.boss = it }

        section("관리")
        row("이 줄 복제하기", "") { val d = s.data.datas.toMutableList(); d.add(l.clone()); s.data.datas = d.toTypedArray(); goBack() }
        row("이 줄 지우기", "") { PadCustom.removeLine(s, l); goBack() }
    }

    // ---- 내보내기

    private fun export() {
        setHead("내보내는 중")
        save()
        lifecycleScope.launch {
            val f = withContext(Dispatchers.IO) {
                try {
                    (pack.source as Workspace).export(pack, "", null) { }
                    CommonStatic.ctx.getAuxFile("./exports/${pack.sid}.pack.bcuzip")
                } catch (e: Exception) { e.printStackTrace(); null }
            }
            setHead("커스텀 공방")
            if (f == null || !f.exists()) {
                StaticStore.showShortMessage(this@CustomStudio, "내보내지 못했어요")
                return@launch
            }
            share(f)
        }
    }

    private fun share(f: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.provider", f)
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/octet-stream")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra(Intent.EXTRA_STREAM, uri), "팩 보내기"))
    }

    companion object {
        private val TRAITS = listOf(0 to "빨간 적", 1 to "떠있는 적", 2 to "검은 적", 3 to "메탈 적", 4 to "천사", 5 to "에일리언", 6 to "좀비", 7 to "악마", 8 to "고대종", 9 to "속성 없음(하얀 적)", 12 to "초생명체", 13 to "초수", 14 to "초현자", 15 to "초빌런")

        private val ABI = listOf(
            Data.AB_GOOD to "엄청 강하다", Data.AB_RESIST to "맷집이 좋다", Data.AB_RESISTS to "초 맷집이 좋다", Data.AB_MASSIVE to "초 데미지", Data.AB_MASSIVES to "극 데미지",
            Data.AB_ONLY to "대상만 공격", Data.AB_METALIC to "메탈(크리티컬만 통함)", Data.AB_GLASS to "한 번 공격하면 사라짐", Data.AB_GHOST to "공격받지 않음",
            Data.AB_WAVES to "파동 스토퍼", Data.AB_CSUR to "열파 카운터", Data.AB_ZKILL to "좀비 킬러", Data.AB_CKILL to "영혼 공격", Data.AB_BAKILL to "초생명체 특효", Data.AB_SKILL to "초현자 특효", Data.AB_VKILL to "초빌런 특효",
            Data.AB_WKILL to "마녀 킬러", Data.AB_EKILL to "사도 킬러", Data.AB_SNIPERI to "스냥이퍼 무효", Data.AB_TIMEI to "시간 정지 무효", Data.AB_THEMEI to "배경 변경 무효", Data.AB_IMUSW to "보스 충격파 무효"
        )

        private val TIMES = setOf("time", "itv", "cd", "tba", "timeout", "regentime", "interval", "maxtime")
        private val LAYERS = mapOf("ORIG" to "소환한 캐릭터와 같은 줄", "SET" to "줄 직접 정하기")

        private val PROC_NAMES = mapOf("LETHAL" to "살아남는다", "INTERFERENCE" to "공격 방해", "SPEEDUP" to "체력이 줄면 빨라짐", "HPREGEN" to "체력 회복", "BLAST" to "폭파", "IMUBLAST" to "폭파 무효",
            "LETHARGY" to "무기력", "IMULETH" to "무기력 무효", "DELAY" to "생산 지연", "IMUDELAY" to "생산 지연 무효", "CDDEC" to "재생산 시간 감소", "MINIDEATHSURGE" to "사망 시 소열파", "MONEYBACK" to "비용 돌려받기",
            "CANONCHARGE" to "대포 충전", "IMUATKANY" to "모든 공격 무효", "BERSERK" to "광폭화")

        private val FIELD_NAMES = mapOf("prob" to "확률", "time" to "시간", "mult" to "배율(%)", "dis" to "거리", "dis_0" to "거리 시작", "dis_1" to "거리 끝", "lv" to "레벨", "maxlv" to "최대 레벨", "maxtime" to "최대 시간",
            "health" to "체력", "count" to "횟수", "block" to "막는 비율(%)", "speed" to "속도", "type" to "종류", "itv" to "간격", "cd" to "다시 쓰는 시간", "damage" to "피해", "form" to "형태", "id" to "대상", "mus" to "음악", "multi" to "위력(%)",
            "inverted" to "반대 방향", "interval" to "간격", "amount" to "양", "smartImu" to "막는 방향", "width" to "너비", "hp" to "체력", "regen" to "회복량(%)", "active" to "사용", "reduction" to "감소율(%)", "dmg" to "기준 피해")

    }
}
