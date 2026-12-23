package com.mandarin.bcu

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mandarin.bcu.androidutil.StaticStore
import common.battle.data.CustomEntity
import common.pack.PackData.UserPack
import common.pack.Source.Workspace
import common.pack.UserProfile
import common.util.Data
import common.util.anim.AnimU
import common.util.lang.MultiLangCont
import common.util.unit.Enemy
import common.util.unit.Form

/** 도감에 나오는 캐릭터. value는 Enemy 또는 Form */
class PadDex private constructor(val key: String, val name: String, val value: Any) {
    val anim: AnimU<*> get() = if (value is Enemy) value.anim else (value as Form).anim
    val icon: Bitmap? get() = try {
        ((if (value is Enemy) anim.edi else anim.uni)?.img?.bimg() as? Bitmap)?.takeIf { !it.isRecycled }?.copy(Bitmap.Config.ARGB_8888, false)
    } catch (e: Exception) { null }

    companion object {
        private fun of(e: Enemy) = PadDex("e/${e.id.pack}/${e.id.id}", (MultiLangCont.get(e) ?: e.names.toString()).ifBlank { "적 ${e.id.id}" }, e)
        private fun of(f: Form) = PadDex("u/${f.uid.pack}/${f.uid.id}/${f.fid}", (MultiLangCont.get(f) ?: f.names.toString()).ifBlank { "아군 ${Data.trio(f.uid.id)}" }, f)
        private fun packs(): List<UserPack> = UserProfile.getUserPacks().filter { it.editable && it.source is Workspace }

        /** 내가 만든 적과 아군 */
        fun mine() = packs().flatMap { p -> p.units.list.flatMap { u -> u.forms.map { of(it) } } + p.enemies.list.map { of(it) } }
        fun enemies() = UserProfile.getBCData().enemies.list.map { of(it) }
        fun units(rarity: Int) = UserProfile.getBCData().units.list.filter { it.rarity == rarity }.flatMap { u -> u.forms.map { of(it) } }

        fun find(key: String?): PadDex? {
            val k = key?.split("/") ?: return null
            return (mine() + if (k[0] == "e") enemies() else (0..5).flatMap { units(it) }).firstOrNull { it.key == key }
        }
    }
}

/** 도감: 내가 만든 캐릭터와 냥시뮬의 모든 캐릭터 */
class DexScreen : PadScreen() {
    private var tab = 0
    private val tabs = listOf<Pair<String, () -> List<PadDex>>>("내가 만든 것" to { PadDex.mine() }, "적" to { PadDex.enemies() }, "기본" to { PadDex.units(0) }, "EX" to { PadDex.units(1) },
        "레어" to { PadDex.units(2) }, "슈퍼레어" to { PadDex.units(3) }, "울트라" to { PadDex.units(4) }, "레전드" to { PadDex.units(5) })

    override fun goBack() = finish()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHead("도감")
        loadGame { build() }
    }

    override fun onRestart() {
        super.onRestart()
        if (StaticStore.init) build()
    }

    private fun build() {
        list.removeAllViews()
        val items = tabs[tab].second()
        setHead("도감  ${tabs[tab].first} ${items.size}")
        val bar = LinearLayout(this).apply { setPadding(0, px(8f), 0, px(12f)) }
        tabs.forEachIndexed { i, (n, _) ->
            bar.addView(text(n, 16f, if (i == tab) 0xFF1B1B1B.toInt() else attr(R.attr.TextPrimary), true).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                setBackgroundResource(if (i == tab) R.drawable.pad_btn_yellow else R.drawable.pad_card_bg)
                setPadding(0, 0, 0, px(5f))
                isFocusable = true
                setOnClickListener { tab = i; build() }
            }, LinearLayout.LayoutParams(0, px(58f), if (i == 0) 1.4f else 1f).apply { marginStart = px(3f); marginEnd = px(3f) })
        }
        list.addView(bar)
        if (items.isEmpty()) {
            section("아직 비어 있어요")
            row("커스텀 공방으로 가기", "캐릭터를 만들면 여기에 바로 들어와요", R.drawable.pad_studio) { startActivity(Intent(this, CustomStudio::class.java)) }
            return
        }
        val g = GridView(this).apply {
            numColumns = GridView.AUTO_FIT
            columnWidth = px(140f)
            verticalSpacing = px(8f)
            horizontalSpacing = px(8f)
        }
        g.adapter = object : BaseAdapter() {
            override fun getCount() = items.size
            override fun getItem(p: Int) = items[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, old: View?, parent: ViewGroup): View {
                val box = old as? LinearLayout ?: LinearLayout(this@DexScreen).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.pad_card_bg)
                    setPadding(px(8f), px(10f), px(8f), px(10f))
                    addView(ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }, LinearLayout.LayoutParams(px(110f), px(72f)))
                    addView(text("", 14f, this@DexScreen.attr(R.attr.TextPrimary), true).apply {
                        gravity = Gravity.CENTER
                        setLines(2)
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
                (box.getChildAt(0) as ImageView).setImageBitmap(items[p].icon)
                (box.getChildAt(1) as TextView).text = items[p].name
                return box
            }
        }
        g.setOnItemClickListener { _, _, p, _ -> detail(items[p]) }
        // 화면의 남은 높이를 모두 써서 목록만 스크롤
        val h = resources.displayMetrics.heightPixels - px(72f + 78f + 40f)
        list.addView(g, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h))
    }

    private fun detail(i: PadDex) {
        val d = if (i.value is Enemy) i.value.de else (i.value as Form).du
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20f), px(8f), px(20f), 0)
            addView(PadPreview(context, i.anim), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(220f)))
            addView(text("체력 ${d.hp}, 사거리 ${d.range}, 속도 ${d.speed}, 넉백 ${d.hb}", 16f, this@DexScreen.attr(R.attr.TextPrimary)).apply { gravity = Gravity.CENTER })
        }
        val b: AlertDialog.Builder = dialog().setTitle(i.name).setView(box).setNegativeButton("닫기", null)
            .setPositiveButton("이걸로 새로 만들기") { _, _ -> startActivity(Intent(this, CustomStudio::class.java).putExtra("base", i.key)) }
        if (d is CustomEntity) b.setNeutralButton("고치기") { _, _ -> startActivity(Intent(this, CustomStudio::class.java).putExtra("open", i.key)) }
        b.show()
    }
}
