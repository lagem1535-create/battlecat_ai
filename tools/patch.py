import re,os,sys
R=sys.argv[1]; M=R+'/app/src/main/'; J=M+'java/com/mandarin/bcu/'
def rd(p): return open(p,encoding='utf-8').read()
def wr(p,s):
    os.makedirs(os.path.dirname(p),exist_ok=True); open(p,'w',encoding='utf-8').write(s)
def sub(p,*prs):
    s=rd(p)
    for a,b in prs:
        assert a in s,(p,a[:70]); s=s.replace(a,b)
    wr(p,s)
# --- identity
APP='com.nyangsim.pad'
for d,_,fs in os.walk(M+'java/com'):
    for f in fs:
        p=d+'/'+f; s=rd(p)
        n=s.replace('/data/com.mandarin.bcu/','/data/%s/'%APP).replace('com.mandarin.bcu.provider',APP+'.provider')
        if n!=s: wr(p,n)
sub(M+'AndroidManifest.xml',('com.mandarin.bcu.provider',APP+'.provider'),
 ('        <activity android:name=".MainActivity" />','        <activity android:name=".MainActivity" />\n        <activity android:name=".PadSettings" />'),
 ('    <uses-permission android:name="android.permission.GET_ACCOUNTS" />\n',''),
 ('    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />\n','    <uses-permission android:name="android.permission.VIBRATE" />\n    <uses-feature android:name="android.hardware.gamepad" android:required="false" />\n    <uses-feature android:name="android.hardware.touchscreen" android:required="false" />\n'))
sub(R+'/app/build.gradle',('applicationId "com.mandarin.bcu"','applicationId "%s"'%APP),('versionName "0.18.13"','versionName "1.0.2"'),('versionCode 1\n','versionCode 3\n'),
 ("    implementation 'com.google.apis:google-api-services-drive:v3-rev20230815-2.0.0'\n",''))
# 서명 키는 환경 변수로만 받음 (저장소에 올리지 않음)
sub(R+'/app/build.gradle',('    compileSdkVersion 34\n','''    signingConfigs {
        if (System.getenv('NYANG_KEYSTORE')) {
            pad {
                storeFile file(System.getenv('NYANG_KEYSTORE'))
                storePassword System.getenv('NYANG_KEYSTORE_PASS')
                keyAlias 'nyang'
                keyPassword System.getenv('NYANG_KEYSTORE_PASS')
            }
        }
    }
    compileSdkVersion 34
'''),('        release {\n            debuggable true\n','        release {\n            debuggable false\n            signingConfig signingConfigs.findByName("pad") ?: signingConfigs.debug\n'))
for v in ('values','values-ko-rKR'):
    p=M+'res/%s/strings.xml'%v; s=rd(p)
    s=s.replace('<string name="app_name">BCU</string>','<string name="app_name">냥시뮬 패드</string>'); wr(p,s)
# --- no log upload, no official-APK update prompt
os.remove(J+'androidutil/io/drive/DriveUtil.kt')
p=J+'MainActivity.kt'; s=rd(p)
i=s.index('    private fun uploadLog() {'); j=s.index('    private fun safeCheck('); k=s.index('\n    }\n',j)+7
s=s[:i]+s[k:]
i=s.index('        val upath = '); j=s.index('        isRunning = true\n')
s=s[:i]+s[j:]
i=s.index('        val grid = findViewById<GridLayout>'); j=s.index('        onBackPressedDispatcher.addCallback')
s=s[:i]+'''        buildPadMenu()

'''+s[j:]
s=s.replace('import com.mandarin.bcu.androidutil.io.drive.DriveUtil\n','')
s=re.sub(r'StaticStore\.upload = .*','StaticStore.upload = false',s)
s=re.sub(r'ErrorLogWriter\(StaticStore\.getExternalLog\(this\), .*\)\)','ErrorLogWriter(StaticStore.getExternalLog(this), false))',s)
s=s.rstrip(); assert s.endswith('}')
s=s[:-1]+'''
    private class MenuEntry(val title: Int, val sub: Int, val icon: Int, val color: Int, val target: Class<*>, val finish: Boolean = false)

    /** 화면 너비에 맞춰 열 개수를 바꾸는 패드용 메뉴 */
    private fun buildPadMenu() {
        val grid = findViewById<GridLayout>(R.id.maingrid)
        val pad = PadPrefs(this)

        val entries = listOf(
            MenuEntry(R.string.pad_battle, R.string.pad_battle_sub, R.drawable.pad_battle, R.color.pad_orange, MapList::class.java),
            MenuEntry(R.string.main_equip, R.string.pad_equip_sub, R.drawable.pad_lineup, R.color.pad_blue, LineUpScreen::class.java),
            MenuEntry(R.string.main_unitinfo, R.string.pad_unit_sub, R.drawable.pad_cat, R.color.pad_green, AnimationViewer::class.java),
            MenuEntry(R.string.main_enemy_info, R.string.pad_enemy_sub, R.drawable.pad_enemy, R.color.pad_red, EnemyList::class.java),
            MenuEntry(R.string.main_packs, R.string.pad_pack_sub, R.drawable.pad_pack, R.color.pad_purple, PackManagement::class.java, true),
            MenuEntry(R.string.pad_settings, R.string.pad_settings_sub, R.drawable.pad_gamepad, R.color.pad_teal, PadSettings::class.java),
            MenuEntry(R.string.main_medal, R.string.pad_medal_sub, R.drawable.pad_medal, R.color.pad_orange, MedalList::class.java),
            MenuEntry(R.string.main_bg, R.string.pad_bg_sub, R.drawable.pad_image, R.color.pad_blue, BackgroundList::class.java),
            MenuEntry(R.string.main_castle, R.string.pad_castle_sub, R.drawable.pad_castle, R.color.pad_green, CastleList::class.java),
            MenuEntry(R.string.main_music, R.string.pad_music_sub, R.drawable.pad_music, R.color.pad_red, MusicList::class.java),
            MenuEntry(R.string.main_effect, R.string.pad_effect_sub, R.drawable.pad_effect, R.color.pad_purple, EffectList::class.java),
            MenuEntry(R.string.main_asset, R.string.pad_asset_sub, R.drawable.pad_folder, R.color.pad_teal, AssetBrowser::class.java)
        )

        val widthPx = StaticStore.getScreenWidth(this, false)
        val widthDp = widthPx / resources.displayMetrics.density
        val col = if (pad.columns > 0) pad.columns else when {
            widthDp >= 1100 -> 4
            widthDp >= 700 -> 3
            else -> 2
        }
        val gap = StaticStore.dptopx(8f, this)
        val cell = (widthPx - StaticStore.dptopx(48f, this)) / col - gap * 2

        grid.columnCount = col

        entries.forEachIndexed { n, e ->
            val v = LayoutInflater.from(this).inflate(R.layout.pad_menu_card, grid, false)

            v.findViewById<TextView>(R.id.cardname).setText(e.title)
            v.findViewById<TextView>(R.id.cardsub).setText(e.sub)
            val img = v.findViewById<ImageView>(R.id.cardimg)
            img.setImageDrawable(ContextCompat.getDrawable(this, e.icon))
            img.backgroundTintList = ContextCompat.getColorStateList(this, e.color)

            v.layoutParams = GridLayout.LayoutParams(GridLayout.spec(n / col), GridLayout.spec(n % col)).apply {
                width = cell
                height = StaticStore.dptopx(if (pad.bigCards) 148f else 112f, this@MainActivity)
                setMargins(gap, gap, gap, gap)
            }
            v.setOnClickListener(object : SingleClick() {
                override fun onSingleClick(v: View?) {
                    startActivity(Intent(this@MainActivity, e.target))
                    if (e.finish)
                        finish()
                }
            })
            grid.addView(v)
        }

        findViewById<View>(R.id.mainconfig).setOnClickListener(object : SingleClick() {
            override fun onSingleClick(v: View?) {
                startActivity(Intent(this@MainActivity, ConfigScreen::class.java))
                finish()
            }
        })
    }
}
'''
wr(p,s)
p=J+'CheckUpdateScreen.kt'; s=rd(p)
i=s.index('    private fun checkApk('); j=s.index('    private fun progressSmoothly')
s=s[:i]+'''    /** 이 앱은 공식 BCU APK로 갱신되지 않으므로 항상 새 버전 없음 */
    @Suppress("UNUSED_PARAMETER")
    private fun checkApk(apks: Array<UpdateCheck.UpdateJson.ApkJson>) : UpdateCheck.UpdateJson.ApkJson? = null

'''+s[j:]; wr(p,s)
# --- newest engine compatibility
sub(J+'androidutil/GetStrings.kt',
 ('t.getFinRes(du.respawn, false)','t.getFinRes(du.respawn, common.battle.BasisSet.current().sele.getInc(common.util.Data.C_RESP.toInt(), f.unit))'),
 ('t.getDropMulti(false)','t.getDropMulti() * (1 + common.battle.BasisSet.current().sele.getInc(common.util.Data.C_MEAR.toInt()) * 0.01f)'))
sub(J+'androidutil/StatFilterElement.kt',('t.getFinRes(du.respawn, false)','t.getFinRes(du.respawn, BasisSet.current().sele.getInc(common.util.Data.C_RESP.toInt(), du.pack.unit))'))
p=J+'androidutil/Interpret.kt'; s=rd(p); s=s.replace('Formatter.Context(isEnemy, useSecond, magnif)','Formatter.Context(isEnemy, useSecond, magnif, BcuCommon.getConfig().lang)').replace('\nimport ','\nimport common.CommonStatic as BcuCommon\nimport ',1); wr(p,s)
p=J+'androidutil/lineup/adapters/LUOrbSetting.kt'; s=rd(p)
s=s.replace('f.orbs.','f.orbs!!.')
s=re.sub(r'\.(TRAITS|TYPES|GRADES)\[',r'.\1[0][',s)
s=s.rstrip()+'''

/** 새 엔진의 본능옥 칸 목록을 기존 화면이 읽는 모양으로 바꿔 줌 */
class OrbSlots(val slots: Int, val limits: IntArray)

val Form.orbs: OrbSlots?
    get() {
        val list = unit?.orbs ?: return null
        if (list.isEmpty() || list.all { fid < it.minForm })
            return null
        return OrbSlots(list.size, IntArray(list.size) { if (list[it].minLv >= 60) 1 else 0 })
    }

val Trait.BCTrait: Boolean
    get() = id != null && id.pack == common.pack.Identifier.DEF
'''
wr(p,s)
# --- battle: gamepad + keyboard
sub(J+'BattleSimulation.kt',
 ('lu.performRealisticLeveling()','lu.performRealisticLeveling(stg.lim?.stageLimit)'),
 ('    var paused = false\n        private set\n','    var paused = false\n        private set\n\n    private var padControl: PadControl? = null\n'),
 ('                layout.addView(battleView)\n','''                layout.addView(battleView)

                val padPrefs = PadPrefs(this@BattleSimulation)
                battleView.spd = padPrefs.startSpeed
                SoundHandler.speed = padPrefs.startSpeed

                padControl = PadControl(battleView, padPrefs, {
                    if (battleView.paused) play.performClick() else pauseButton.performClick()
                }, { fast.performClick() }, { slow.performClick() })

                listOf(fast, slow, pauseButton).forEach {
                    it.customSize = StaticStore.dptopx(padPrefs.buttonDp.toFloat(), this@BattleSimulation)
                    it.setMaxImageSize(StaticStore.dptopx(padPrefs.buttonDp * 0.7f, this@BattleSimulation))
                }
'''))
p=J+'BattleSimulation.kt'; s=rd(p).rstrip(); assert s.endswith('}')
i=s.index('    override fun onCreate(')
s=s[:i]+'''    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        padControl?.onKey(event) == true || super.dispatchKeyEvent(event)

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        padControl?.onMotion(event) == true || super.dispatchGenericMotionEvent(event)

'''+s[i:]+'\n'; wr(p,s)
sub(J+'androidutil/battle/BattleView.kt',
 ('                painter.draw(cv)\n            } catch','                painter.draw(cv)\n                overlay?.invoke(c)\n            } catch'),
 ('    var initialized = false\n','    var initialized = false\n\n    /** 게임패드 커서처럼 전투 화면 위에 덧그릴 것 */\n    var overlay: ((Canvas) -> Unit)? = null\n'),
 ('    var paused = false\n','    var onPaused: ((Boolean) -> Unit)? = null\n    var paused = false\n        set(value) {\n            field = value\n            onPaused?.invoke(value)\n        }\n'))
p=J+'androidutil/battle/BBCtrl.java'; s=rd(p); i=s.index('    public void perform(int action)')
s=s[:i]+'''    /** 편성 칸의 화면 위치 {왼쪽, 위, 오른쪽, 아래} */
    public float[] slotRect(int row, int col) {
        CommonStatic.BCAuxAssets aux = CommonStatic.getBCAssets();
        boolean two = CommonStatic.getConfig().twoRow;
        int w = box.getWidth(), h = box.getHeight();
        float hr = unir;
        float term = hr * aux.slot[0].getImg().getWidth() * 0.2f;
        float termh = hr * aux.slot[0].getImg().getHeight() * 0.1f;
        Form f = ctrl.sb.b.lu.fs[two ? row : ctrl.sb.frontLineup][col];
        FakeImage img = f == null ? aux.slot[0].getImg() : f.anim.getUni().getImg();
        int iw = (int) (hr * img.getWidth()), ih = (int) (hr * img.getHeight());
        float x = (w - iw * 5) / 2f + iw * col + term * (col - 2) + (ctrl.sb.frontLineup == 0 ? 0 : term / 2);
        float y = two ? h - (2 - row) * (ih + termh) : h - ih * 1.1f;
        return new float[]{x, y, x + iw, y + ih};
    }

    /** 터치 없이 전투 명령 실행: 0~9 출격, -1 지갑, -2 대포, -3 저격 */
    public void command(int code) {
        ctrl.action.add(code);
        reset();
    }

'''+s[i:]; wr(p,s)
sub(J+'androidutil/battle/BattleBox.java',
 ('(bf.sb.summoner[i][j] != null && bf.sb.summoner[i][j].anim.dead >= 0)','summonerDying(i, j)'),
 ('(bf.sb.summoner[index][i % 5] != null && bf.sb.summoner[index][i % 5].anim.dead >= 0)','summonerDying(index, i % 5)'),
 ('bf.sb.le.get(i).layer','bf.sb.le.get(i).currentLayer'),
 ('int pri = bf.sb.elu.price[i][j];','int pri = cost(i, j);'),
 ('int pri = bf.sb.elu.price[index][i % 5];','int pri = cost(index, i % 5);'),
 ('        public float corr, unir; // siz = pix/p;\n','''        public float corr, unir; // siz = pix/p;

        private boolean summonerDying(int i, int j) {
            for (common.battle.entity.Entity e : bf.sb.findEntitiesOf(i, j))
                if (e.anim.dead >= 0)
                    return true;
            return false;
        }

        private int cost(int i, int j) {
            int pri = bf.sb.elu.price[i][j];
            if (bf.sb.elu.priceDownOrb[i][j] > 0 && bf.sb.elu.tick[i][j] == 1)
                pri -= pri * bf.sb.elu.priceDownOrb[i][j] / 100;
            return pri;
        }
'''))
sub(J+'androidutil/Definer.kt',('                } catch (e: Exception) {\n                    throw AssetException','                } catch (e: Exception) {\n                    FirebaseCrashlytics.getInstance().recordException(e)\n                    throw AssetException'))
for v in os.listdir(M+'res'):
    p=M+'res/'+v+'/strings.xml'
    if os.path.exists(p): wr(p,re.sub(r'(<string name="app_name"[^>]*>)[^<]*',r'\g<1>냥시뮬 패드',rd(p)))
# BCU의 첫 편성(temporary)은 저장되지 않으므로 저장되는 편성을 기본으로 만듦
for f,t in (('LineUpScreen','LineUpScreen'),('BattlePrepare','BattlePrepare')):
    q=J+f+'.kt'; x=rd(q); assert x.count('StaticStore.LUread = true')==1
    wr(q,x.replace('StaticStore.LUread = true','StaticStore.LUread = true\n                    '+('PadPrefs.ensureSavedLineup(this@BattlePrepare)' if t=='BattlePrepare' else 'if (PadPrefs.ensureSavedLineup(this@LineUpScreen)) {\n                        setIndex = 1\n                        lineupIndex = 0\n                    }')))
# --- colours
def colours(f,m):
    p=M+'res/values/'+f; s=rd(p)
    for k,v in m.items():
        s,n=re.subn(r'(<color name="%s"[^>]*>)[^<]*'%k,r'\g<1>'+v,s); assert n,k
    if f=='colors.xml':
        s=s.replace('</resources>',''.join('    <color name="pad_%s">%s</color>\n'%x for x in [('orange','#F2742B'),('blue','#3B78E7'),('green','#2E9E6B'),('red','#DB4C4C'),('purple','#7C5CD6'),('teal','#16899A'),('cursor','#FF8A3D')])+'</resources>')
    wr(p,s)
colours('colors.xml',dict(colorPrimary='#FFFFFF',colorPrimaryDark='#E6EAF2',colorAccent='#F2742B',stageSelect='#E9EDF5',unitinfButton='#FFFFFF',backgroundPrimary='#F3F5FA',ButtonPrimary='#FFFFFF',TextPrimary='#1F2637',TableBorder='#D5DBE7',UnitinfoName='#E3E8F2',iconPrimary='#4C5872',SelectionPrimary='#FFE3CF',HintPrimary='#586480'))
colours('colors_night.xml',dict(colorPrimaryN='#1B2130',colorPrimaryDarkN='#12161F',colorAccentN='#F2742B',stageSelectN='#2A3346',unitinfButtonN='#222A3B',backgroundPrimaryN='#12161F',ButtonPrimaryN='#222A3B',TextPrimaryN='#EEF1F7',TableBorderN='#2C3548',HintPrimaryN='#A3AEC4',SelectionPrimaryN='#4A3325',SemiBackgroundPrimaryN='#CC12161F'))
# --- icons, layouts, strings
IC={
'battle':'M5 3 L15 13 M19 3 L9 13 M4 14 L10 20 M20 14 L14 20 M7 17 L3 21 M17 17 L21 21',
'lineup':'M4 4 H10 V10 H4 Z M14 4 H20 V10 H14 Z M4 14 H10 V20 H4 Z M14 14 H20 V20 H14 Z',
'cat':'M4 4 L8.5 7 H15.5 L20 4 V13 A8 7 0 0 1 4 13 Z M9 12 V13 M15 12 V13 M10.5 16 H13.5',
'enemy':'M12 3 A8 8 0 0 0 4 11 V20 L8 17.5 L12 20 L16 17.5 L20 20 V11 A8 8 0 0 0 12 3 Z M8 9 L10.5 11 M16 9 L13.5 11',
'pack':'M12 3 L20 7.5 V16.5 L12 21 L4 16.5 V7.5 Z M4 7.5 L12 12 L20 7.5 M12 12 V21',
'gamepad':'M7 7 H17 A5 5 0 0 1 22 12 V15 A3 3 0 0 1 17 17 L15 15 H9 L7 17 A3 3 0 0 1 2 15 V12 A5 5 0 0 1 7 7 Z M7 10 V13 M5.5 11.5 H8.5 M15 12.5 V12.6 M17.5 10.5 V10.6',
'medal':'M8 3 L10 9 M16 3 L14 9 M12 9 A6 6 0 1 1 11.99 9 Z M12 12.5 V17.5',
'image':'M4 5 H20 V19 H4 Z M4 16 L9 11 L13 15 L15.5 12.5 L20 17 M15.5 8.5 V8.6',
'castle':'M4 21 V6 H7 V9 H10.5 V6 H13.5 V9 H17 V6 H20 V21 Z M10 21 V16 A2 2 0 0 1 14 16 V21',
'music':'M9 18 V5 L19 3 V16 M9 18 A3 3 0 1 1 8.99 17 M19 16 A3 3 0 1 1 18.99 15',
'effect':'M12 3 L14 10 L21 12 L14 14 L12 21 L10 14 L3 12 L10 10 Z',
'folder':'M3 6 H9 L11 8.5 H21 V19 H3 Z',
'settings':'M4 7 H13 M17 7 H20 M4 17 H7 M11 17 H20 M15 5 A2 2 0 1 1 14.99 5 Z M9 15 A2 2 0 1 1 8.99 15 Z',
'back':'M15 5 L8 12 L15 19'}
for k,d in IC.items():
    if k in('settings','back'): col='?attr/TextPrimary'
    else: col='#FFFFFFFF'
    wr(M+'res/drawable/pad_%s.xml'%k,'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">\n    <path android:pathData="%s" android:strokeColor="%s" android:strokeWidth="1.8" android:strokeLineCap="round" android:strokeLineJoin="round" />\n</vector>\n'%(d,col))
    if k not in('settings','back'):
        wr(os.path.dirname(os.path.abspath(__file__))+'/svg/%s.svg'%k,'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="#1F2637" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="%s"/></svg>\n'%d)
wr(M+'res/drawable/pad_chip.xml','<shape xmlns:android="http://schemas.android.com/apk/res/android"><solid android:color="#FFFFFFFF"/><corners android:radius="16dp"/></shape>\n')
NS='xmlns:android="http://schemas.android.com/apk/res/android" xmlns:app="http://schemas.android.com/apk/res-auto"'
wr(M+'res/drawable/pad_card_bg.xml','''<ripple xmlns:android="http://schemas.android.com/apk/res/android" android:color="#33F2742B">
    <item><selector>
        <item android:state_focused="true"><shape><solid android:color="?attr/ButtonPrimary" /><stroke android:width="3dp" android:color="@color/pad_orange" /><corners android:radius="20dp" /></shape></item>
        <item><shape><solid android:color="?attr/ButtonPrimary" /><stroke android:width="1.5dp" android:color="?attr/TableBorder" /><corners android:radius="20dp" /></shape></item>
    </selector></item>
</ripple>
''')
wr(M+'res/layout/pad_menu_card.xml','''<?xml version="1.0" encoding="utf-8"?>
<LinearLayout %s
    android:layout_width="wrap_content" android:layout_height="wrap_content"
    android:background="@drawable/pad_card_bg" android:clickable="true" android:focusable="true"
    android:gravity="center_vertical" android:orientation="horizontal" android:paddingHorizontal="20dp">
    <ImageView android:id="@+id/cardimg" android:layout_width="60dp" android:layout_height="60dp"
        android:background="@drawable/pad_chip" android:contentDescription="@null" android:padding="13dp" />
    <LinearLayout android:layout_width="0dp" android:layout_height="wrap_content" android:layout_marginStart="16dp"
        android:layout_weight="1" android:orientation="vertical">
        <TextView android:id="@+id/cardname" android:layout_width="match_parent" android:layout_height="wrap_content"
            android:maxLines="1" android:ellipsize="end" android:textColor="?attr/TextPrimary" android:textSize="20sp" android:textStyle="bold" />
        <TextView android:id="@+id/cardsub" android:layout_width="match_parent" android:layout_height="wrap_content"
            android:layout_marginTop="2dp" android:maxLines="2" android:ellipsize="end" android:textColor="?attr/HintPrimary" android:textSize="14sp" />
    </LinearLayout>
</LinearLayout>
'''%NS)
HEAD='''    <LinearLayout android:id="@+id/padbar" android:layout_width="match_parent" android:layout_height="72dp"
        android:gravity="center_vertical" android:orientation="horizontal" android:paddingHorizontal="%s">
%s    </LinearLayout>
'''
ib='''        <ImageButton android:id="@+id/%s" android:layout_width="56dp" android:layout_height="56dp" android:padding="14dp"
            android:background="?android:attr/selectableItemBackgroundBorderless" android:contentDescription="@string/%s"
            android:scaleType="fitCenter" android:src="@drawable/%s" />
'''
tv='''        <TextView android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1"
            android:text="@string/%s" android:textColor="?attr/TextPrimary" android:textSize="26sp" android:textStyle="bold" />
'''
def screen(bar,pad,body):
    return '<?xml version="1.0" encoding="utf-8"?>\n<LinearLayout %s\n    android:layout_width="match_parent" android:layout_height="match_parent"\n    android:background="?attr/backgroundPrimary" android:fitsSystemWindows="true" android:orientation="vertical">\n'%NS+HEAD%(pad,bar)+'''    <ScrollView android:layout_width="match_parent" android:layout_height="match_parent" android:clipToPadding="false" android:paddingBottom="24dp">
%s    </ScrollView>
</LinearLayout>
'''%body
wr(M+'res/layout/activity_main.xml',screen(tv%'app_name'+ib%('mainconfig','pad_general','pad_settings'),'32dp','''        <androidx.gridlayout.widget.GridLayout android:id="@+id/maingrid" android:layout_width="match_parent"
            android:layout_height="wrap_content" android:layout_marginHorizontal="24dp" />
'''))
wr(M+'res/layout/activity_pad_settings.xml',screen(ib%('padback','pad_back','pad_back')+tv%'pad_settings','16dp','''        <LinearLayout android:id="@+id/padlist" android:layout_width="match_parent" android:layout_height="wrap_content"
            android:orientation="vertical" android:paddingHorizontal="24dp" />
'''))
# 누르기 쉬운 버튼 크기, 어두운 화면에서도 보이는 체크박스 테두리
p=M+'res/values/styles.xml'; s=rd(p)
def big(m):
    n='' if 'day' in m.group(1).lower() else 'N'
    return m.group(0)+'\n        <item name="colorControlNormal">@color/iconPrimary%s</item>\n        <item name="buttonStyle">@style/PadButton</item>'%n
s,n=re.subn(r'<style name="(AppTheme[^"]*)" parent="Theme\.AppCompat[^"]*">',big,s); assert n
s=s.replace('</resources>','''    <style name="PadButton" parent="Widget.AppCompat.Button">
        <item name="android:minHeight">60dp</item>
        <item name="android:textSize">18sp</item>
    </style>
</resources>''')
wr(p,s)
ST=dict(pad_battle='전투 시작',pad_battle_sub='스테이지를 골라 전투해요',pad_equip_sub='고양이 편성과 레벨을 정해요',pad_unit_sub='고양이 능력치와 움직임',pad_enemy_sub='적 능력치와 움직임',pad_pack_sub='커스텀 적과 스테이지 팩',
pad_settings='패드 설정',pad_settings_sub='게임패드 버튼, 화면, 전투 속도',pad_medal_sub='메달 조건 보기',pad_bg_sub='전투 배경 보기',pad_castle_sub='성 그림 보기',pad_music_sub='배경 음악 듣기',pad_effect_sub='공격 효과 보기',pad_asset_sub='게임 자료 파일 보기',pad_general='일반 설정',pad_back='뒤로')
x=''.join('    <string name="%s">%s</string>\n'%kv for kv in ST.items())
wr(M+'res/values/pad_strings.xml','<?xml version="1.0" encoding="utf-8"?>\n<resources xmlns:tools="http://schemas.android.com/tools" tools:ignore="MissingTranslation">\n'+x+'</resources>\n')
E=os.path.dirname(os.path.abspath(__file__))+'/kotlin/'
for f in os.listdir(E): wr(J+f,rd(E+f))
