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
 ('        <activity android:name=".MainActivity" />','        <activity android:name=".MainActivity" />\n        <activity android:name=".PadSettings" />\n        <activity android:name=".PadAiScreen" android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboard|keyboardHidden|navigation" />\n        <activity android:name=".DexScreen" />\n        <activity android:name=".ClearScreen" />\n        <activity android:name=".CustomStudio" android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboard|keyboardHidden|navigation" android:windowSoftInputMode="adjustResize" />'),
 ('    <uses-permission android:name="android.permission.GET_ACCOUNTS" />\n',''),
 ('    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />\n','    <uses-permission android:name="android.permission.VIBRATE" />\n    <uses-feature android:name="android.hardware.gamepad" android:required="false" />\n    <uses-feature android:name="android.hardware.touchscreen" android:required="false" />\n'))
sub(R+'/app/build.gradle',('applicationId "com.mandarin.bcu"','applicationId "%s"'%APP),('versionName "0.18.13"','versionName "1.9.0"'),('versionCode 1\n','versionCode 12\n'),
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
for d,_,fs in os.walk(M+'java/com'):
    for f in fs:
        p=d+'/'+f; x=rd(p); y=x.replace('getBoolean("Axis", true)','getBoolean("Axis", false)').replace('getBoolean("theme", false)','getBoolean("theme", true)')
        if f=='Definer.kt': y=y.replace('putBoolean("theme", false)','putBoolean("theme", true)')
        if x!=y: wr(p,y)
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
    private fun buildPadMenu() {
        fun go(id: Int, target: Class<*>, close: Boolean = false) =
            findViewById<View>(id).setOnClickListener(object : SingleClick() {
                override fun onSingleClick(v: View?) {
                    startActivity(Intent(this@MainActivity, target))
                    if (close)
                        finish()
                }
            })

        go(R.id.homebattle, MapList::class.java)
        go(R.id.homelineup, LineUpScreen::class.java)
        go(R.id.homestudio, CustomStudio::class.java)
        go(R.id.homedex, DexScreen::class.java)
        go(R.id.homeclear, ClearScreen::class.java)
        go(R.id.titleoption, PadSettings::class.java)
        val title = findViewById<View>(R.id.hometitle)
        title.visibility = if (started) View.GONE else View.VISIBLE
        findViewById<View>(R.id.homemenu).visibility = if (started) View.VISIBLE else View.GONE
        findViewById<View>(R.id.titlestart).setOnClickListener {
            started = true
            findViewById<View>(R.id.homemenu).visibility = View.VISIBLE
            title.animate().alpha(0f).setDuration(250).withEndAction { title.visibility = View.GONE }
        }
        go(R.id.homeunit, AnimationViewer::class.java)
        go(R.id.homeenemy, EnemyList::class.java)
        go(R.id.homepack, PackManagement::class.java, true)
        go(R.id.homepad, PadSettings::class.java)
        go(R.id.mainconfig, ConfigScreen::class.java, true)

        val more = listOf(
            R.string.main_medal to MedalList::class.java, R.string.main_bg to BackgroundList::class.java,
            R.string.main_castle to CastleList::class.java, R.string.main_music to MusicList::class.java,
            R.string.main_effect to EffectList::class.java, R.string.main_asset to AssetBrowser::class.java
        )
        findViewById<View>(R.id.homemore).setOnClickListener {
            android.app.AlertDialog.Builder(this, PadPrefs.dialogTheme(this)).setTitle(R.string.pad_more)
                .setItems(more.map { getString(it.first) }.toTypedArray()) { _, i -> startActivity(Intent(this, more[i].second)) }.show()
        }
    }
}
'''
s=s.replace('super.onCreate(savedInstanceState)','super.onCreate(savedInstanceState)\n        PadPrefs.white(this)',1)
i=s.index('companion object {')+len('companion object {'); s=s[:i]+'\n        /** 시작 화면을 이미 지났는지. 앱을 켤 때마다 한 번만 보여줌 */\n        private var started = false\n'+s[i:]
wr(p,s)
p=J+'CheckUpdateScreen.kt'; s=rd(p)
assert 'super.onCreate(savedInstanceState)' in s
s=s.replace('super.onCreate(savedInstanceState)','super.onCreate(savedInstanceState)\n        PadPrefs.white(this)',1)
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
# --- 적 배율: 엔진에 체력, 공격력 배율을 하나씩 더 곱함
sub(M+'java/common/util/stage/EStage.java',
 ('\tprivate StageBasis b;\n','\t/** 전투 준비 화면에서 정한 적 체력, 공격력 배율 */\n\t@common.io.assets.Admin.StaticPermitted\n\tpublic static float padHp = 1f, padAtk = 1f;\n\n\tprivate StageBasis b;\n'),
 ('data.multiple) * mul * 0.01f;','data.multiple) * mul * 0.01f * padHp;'),
 ('data.mult_atk) * mul * 0.01f;','data.mult_atk) * mul * 0.01f * padAtk;'),
 ('float multi = data.multiple * mul * 0.01f;','float multi = data.multiple * mul * 0.01f * padHp;'),
 ('float mulatk = data.mult_atk * mul * 0.01f;','float mulatk = data.mult_atk * mul * 0.01f * padAtk;'))
sub(J+'BattlePrepare.kt',
 ('                stname.text = MultiLangCont.get(stage) ?: stage.names.toString()\n','''                stname.text = MultiLangCont.get(stage) ?: stage.names.toString()
                addScaleButton()
'''),
 ('                    override fun onSingleClick(v: View?) {\n                        val intent = Intent(this@BattlePrepare, BattleSimulation::class.java)\n','''                    override fun onSingleClick(v: View?) {
                        common.util.stage.EStage.padHp = scaleHp / 100f
                        common.util.stage.EStage.padAtk = scaleAtk / 100f
                        val intent = Intent(this@BattlePrepare, BattleSimulation::class.java)
'''),
 ('    @SuppressLint("ClickableViewAccessibility", "SourceLockedOrientationActivity")\n    override fun onCreate(','''    private var scaleHp = 100
    private var scaleAtk = 100

    /** 위쪽 줄 오른쪽에 적 배율 버튼을 붙임 */
    private fun addScaleButton() {
        val bar = findViewById<View>(R.id.toolbar10)
        val b = Button(this)
        fun show() { b.text = "적 체력 $scaleHp%   공격력 $scaleAtk%" }
        show()
        b.isAllCaps = false
        b.minHeight = 0
        b.minimumHeight = 0
        b.setTextColor(0xFF1B1B1B.toInt())
        b.setBackgroundResource(R.drawable.pad_btn_yellow)
        b.setPadding(StaticStore.dptopx(18f, this), 0, StaticStore.dptopx(18f, this), StaticStore.dptopx(6f, this))
        b.elevation = bar.elevation + 1f
        val lp = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 0)
        lp.topToTop = R.id.toolbar10
        lp.bottomToBottom = R.id.toolbar10
        lp.endToEnd = R.id.toolbar10
        (bar.parent as ViewGroup).addView(b, lp)
        b.id = View.generateViewId()
        // AI 공략 버튼은 배율 버튼 왼쪽에 붙임
        val g = Button(this)
        g.text = "AI 공략"
        g.isAllCaps = false
        g.minHeight = 0
        g.minimumHeight = 0
        g.setTextColor(0xFF1B1B1B.toInt())
        g.setBackgroundResource(R.drawable.pad_btn_white)
        g.setPadding(StaticStore.dptopx(18f, this), 0, StaticStore.dptopx(18f, this), StaticStore.dptopx(6f, this))
        g.elevation = b.elevation
        val gp = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 0)
        gp.topToTop = R.id.toolbar10
        gp.bottomToBottom = R.id.toolbar10
        gp.endToStart = b.id
        gp.marginEnd = StaticStore.dptopx(8f, this)
        (bar.parent as ViewGroup).addView(g, gp)
        g.setOnClickListener {
            startActivity(Intent(this, CustomStudio::class.java).putExtra("guide", intent.getStringExtra("Data")).putExtra("star", findViewById<android.widget.Spinner>(R.id.battlestar)?.selectedItemPosition?.coerceAtLeast(0) ?: 0))
            // 공략에서 편성을 바꿀 수 있으므로, 돌아올 때 새로 열게 함
            finish()
        }
        b.setOnClickListener {
            fun field(now: Int) = android.widget.EditText(this).apply {
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                setText(now.toString())
                textSize = 24f
                setTextColor(StaticStore.getAttributeColor(context, R.attr.TextPrimary))
            }
            fun label(s: String) = TextView(this).apply {
                text = s
                textSize = 16f
                setTextColor(StaticStore.getAttributeColor(context, R.attr.TextPrimary))
            }
            val hp = field(scaleHp)
            val atk = field(scaleAtk)
            val pad = StaticStore.dptopx(24f, this)
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad / 2, pad, 0)
                addView(label("적 체력 (%)"))
                addView(hp)
                addView(label("적 공격력 (%)"))
                addView(atk)
            }
            android.app.AlertDialog.Builder(this, PadPrefs.dialogTheme(this)).setTitle("적 배율").setView(box)
                .setPositiveButton("확인") { _, _ ->
                    scaleHp = (hp.text.toString().toIntOrNull() ?: 100).coerceIn(1, 1000000)
                    scaleAtk = (atk.text.toString().toIntOrNull() ?: 100).coerceIn(1, 1000000)
                    show()
                }
                .setNeutralButton("100%로") { _, _ -> scaleHp = 100; scaleAtk = 100; show() }
                .setNegativeButton("취소", null).show()
        }
    }

    @SuppressLint("ClickableViewAccessibility", "SourceLockedOrientationActivity")
    override fun onCreate('''))
# --- 팩 관리에는 파일로 가져온 팩만 보여줌 (직접 만든 팩은 커스텀 공방에서 관리)
for q in (J+'PackManagement.kt',J+'androidutil/pack/adapters/PackManagementAdapter.kt'):
    x=rd(q); assert 'in UserProfile.getUserPacks())' in x
    wr(q,x.replace('in UserProfile.getUserPacks())','in UserProfile.getUserPacks().filter { it.source is common.pack.Source.ZipSource })'))
# --- colours
def colours(f,m):
    p=M+'res/values/'+f; s=rd(p)
    for k,v in m.items():
        s,n=re.subn(r'(<color name="%s"[^>]*>)[^<]*'%k,r'\g<1>'+v,s); assert n,k
    if f=='colors.xml':
        s=s.replace('</resources>',''.join('    <color name="pad_%s">%s</color>\n'%x for x in [('orange','#F2742B'),('blue','#3B78E7'),('green','#2E9E6B'),('red','#DB4C4C'),('purple','#7C5CD6'),('teal','#16899A'),('cursor','#FF8A3D')])+'</resources>')
    wr(p,s)
colours('colors.xml',dict(colorPrimary='#FFD43B',colorPrimaryDark='#E09A12',colorAccent='#F2742B',stageSelect='#E9EDF5',unitinfButton='#FFFFFF',backgroundPrimary='#F3F5FA',ButtonPrimary='#FFFFFF',TextPrimary='#1B1418',TableBorder='#C9CED8',UnitinfoName='#1B1418',iconPrimary='#4C5872',SelectionPrimary='#FFE3CF',HintPrimary='#586480'))
colours('colors_night.xml',dict(colorPrimaryN='#1B2130',colorPrimaryDarkN='#12161F',colorAccentN='#F2742B',stageSelectN='#2A3346',unitinfButtonN='#222A3B',backgroundPrimaryN='#12161F',ButtonPrimaryN='#222A3B',TextPrimaryN='#EEF1F7',TableBorderN='#2C3548',HintPrimaryN='#A3AEC4',SelectionPrimaryN='#4A3325',SemiBackgroundPrimaryN='#CC12161F'))
# --- icons, layouts, strings. 아이콘은 tools/svg의 픽셀 아이콘 (pixelarticons, MIT)
HERE=os.path.dirname(os.path.abspath(__file__))+'/'
import shutil
for f in sorted(os.listdir(HERE+'svg')):
    if not f.endswith('.svg'): continue
    k=f[:-4]; d=re.search(r'\sd="([^"]+)"',rd(HERE+'svg/'+f)).group(1)
    wr(M+'res/drawable/pad_%s.xml'%k,'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">\n    <path android:pathData="%s" android:fillColor="%s" />\n</vector>\n'%(d,'?attr/TextPrimary' if k in('settings',) else '#FF1B1418'))
def cp(a,b):
    os.makedirs(os.path.dirname(b),exist_ok=True); shutil.copy(HERE+a,b)
cp('art/title.png',M+'res/drawable-nodpi/pad_title.png'); cp('font/galmuri11.ttf',M+'res/font/galmuri11.ttf'); cp('font/galmuri11_bold.ttf',M+'res/font/galmuri11_bold.ttf')
cp('art/icon.png',M+'res/drawable-nodpi/pad_icon_img.png'); cp('art/icon_bg.png',M+'res/drawable-nodpi/pad_icon_bg_img.png')
A='xmlns:android="http://schemas.android.com/apk/res/android"'
for k,n in (('pad_icon','pad_icon_img'),('pad_icon_bg','pad_icon_bg_img')): wr(M+'res/drawable/%s.xml'%k,'<bitmap %s android:src="@drawable/%s" android:filter="false" android:antialias="false" android:gravity="fill" />\n'%(A,n))
for n in ('ic_launcher','ic_launcher_round'): wr(M+'res/mipmap-anydpi-v26/%s.xml'%n,'<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon %s>\n    <background android:drawable="@drawable/pad_icon_bg" />\n    <foreground android:drawable="@drawable/pad_icon" />\n</adaptive-icon>\n'%A)
# 픽셀 상자: 모서리가 계단 모양인 단색 판
U=3
def step(col,l,t,r,b):
    # 가운데로 갈수록 넓어지는 네모 셋을 겹쳐 계단 모서리를 만듦
    return ''.join('<item android:left="%ddp" android:top="%ddp" android:right="%ddp" android:bottom="%ddp"><shape><solid android:color="%s" /></shape></item>'%(l+x*U,t+y*U,r+x*U,b+y*U,col) for x,y in ((0,2),(1,1),(2,0)))
def bar(col,l,r,y,top,h=U):
    return '<item android:left="%ddp" android:right="%ddp" android:%s="%ddp" android:height="%ddp" android:gravity="%s|fill_horizontal"><shape><solid android:color="%s" /></shape></item>'%(l,r,'top' if top else 'bottom',y,h,'top' if top else 'bottom',col)
INK='#1B1418'
def pbox(fill,hi,lo,line=INK,down=False,lip=2):
    o=U if down else 0
    x=step(line,0,o,0,0)+step(lo,U,U+o,U,U)+step(fill,U,U+o,U,U if down else U*(1+lip))
    return '<layer-list %s>'+x+bar(hi,U*3,U*3,U+o,True)+'</layer-list>'
def inner(x): return x.replace('<layer-list %s>','<layer-list>')
NS='xmlns:android="http://schemas.android.com/apk/res/android" xmlns:app="http://schemas.android.com/apk/res-auto"'
wr(M+'res/drawable/pad_card_bg.xml','<selector %s><item android:state_pressed="true">%s</item><item android:state_focused="true">%s</item><item>%s</item></selector>\n'%(A,inner(pbox('?attr/SelectionPrimary','?attr/ButtonPrimary','?attr/TableBorder',down=True)),inner(pbox('?attr/ButtonPrimary','?attr/ButtonPrimary','@color/pad_orange','@color/pad_orange',lip=1)),inner(pbox('?attr/ButtonPrimary','?attr/ButtonPrimary','?attr/TableBorder',lip=1))))
wr(M+'res/drawable/pad_panel.xml',pbox('?attr/ButtonPrimary','?attr/ButtonPrimary','?attr/TableBorder',lip=1)%A+'\n')
wr(M+'res/drawable/pad_head.xml','<layer-list %s><item><shape><solid android:color="%s" /></shape></item><item android:bottom="4dp"><shape><solid android:color="#E09A12" /></shape></item><item android:bottom="9dp"><shape><solid android:color="#FFD43B" /></shape></item>%s</layer-list>\n'%(A,INK,bar('#FFF1A8',0,0,0,True,4)))
for n,f in (('PadDialog','#FFFFFF'),('PadDialogN','#222A3B')): wr(M+'res/drawable/%s.xml'%('pad_dialog' if n=='PadDialog' else 'pad_dialog_n'),'<inset %s android:inset="16dp">%s</inset>\n'%(A,inner(pbox(f,f,'#C9CED8' if n=='PadDialog' else '#12161F'))))
# 바탕의 옅은 바둑판 무늬
from struct import pack as sp; import zlib
def png(w,h,rows):
    raw=b''.join(b'\0'+r for r in rows); ch=lambda t,d: sp('>I',len(d))+t+d+sp('>I',zlib.crc32(t+d))
    return b'\x89PNG\r\n\x1a\n'+ch(b'IHDR',sp('>IIBBBBB',w,h,8,6,0,0,0))+ch(b'IDAT',zlib.compress(raw,9))+ch(b'IEND',b'')
c1,c0=bytes((70,90,140,16)),bytes(4)
os.makedirs(M+'res/drawable-nodpi',exist_ok=True)
open(M+'res/drawable-nodpi/pad_tile_img.png','wb').write(png(32,32,[(c1*16+c0*16) if y<16 else (c0*16+c1*16) for y in range(32)]))
wr(M+'res/drawable/pad_bg.xml','<layer-list %s><item><shape><solid android:color="?attr/backgroundPrimary" /></shape></item><item><bitmap android:src="@drawable/pad_tile_img" android:tileMode="repeat" android:filter="false" /></item></layer-list>\n'%A)
HEAD='''    <LinearLayout android:id="@+id/padbar" android:layout_width="match_parent" android:layout_height="76dp" android:background="@drawable/pad_head" android:paddingBottom="7dp"
        android:gravity="center_vertical" android:orientation="horizontal" android:paddingHorizontal="%s">
%s    </LinearLayout>
'''
ib='''        <ImageButton android:id="@+id/%s" android:layout_width="56dp" android:layout_height="56dp" android:padding="14dp"
            android:background="?android:attr/selectableItemBackgroundBorderless" android:contentDescription="@string/%s"
            android:scaleType="fitCenter" android:src="@drawable/%s" />
'''
tv='''        <com.mandarin.bcu.PixelText android:id="@+id/padtitle" android:maxLines="1" android:ellipsize="end" android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1"
            android:text="@string/%s" android:textColor="#1B1418" android:textSize="26sp" />
'''
def screen(bar,pad,body):
    return '<?xml version="1.0" encoding="utf-8"?>\n<LinearLayout %s\n    android:layout_width="match_parent" android:layout_height="match_parent"\n    android:background="@drawable/pad_bg" android:fitsSystemWindows="true" android:orientation="vertical">\n'%NS+HEAD%(pad,bar)+'''    <ScrollView android:layout_width="match_parent" android:layout_height="match_parent" android:clipToPadding="false" android:paddingBottom="24dp">
%s    </ScrollView>
</LinearLayout>
'''%body
for n,f,hi,lo in (('yellow','#FFD43B','#FFF1A8','#E09A12'),('orange','#FF9438','#FFC58A','#CF5F14'),('blue','#5CC4F5','#B8E9FF','#2488BD'),('white','#FFFFFF','#FFFFFF','#C9CED8'),('green','#8EDB6A','#CFF5B4','#4C9A2E')):
    wr(M+'res/drawable/pad_btn_%s.xml'%n,'<selector %s><item android:state_pressed="true">%s</item><item android:state_focused="true">%s</item><item>%s</item></selector>\n'%(A,inner(pbox(f,f,lo,down=True,lip=0)),inner(pbox(f,'#FFFFFF',lo,'#FFFFFF')),inner(pbox(f,hi,lo))))
def hb(i,txt,icon,col,big):
    hh,mg,ic,ms,ts=('82dp','5dp','40dp','14dp','28sp') if big else ('64dp','5dp','28dp','8dp','17sp')
    im='' if icon is None else '<ImageView android:layout_width="%s" android:layout_height="%s" android:src="@drawable/%s" android:tint="#1B1B1B" android:contentDescription="@null" />'%(ic,ic,icon)
    return """            <LinearLayout android:id="@+id/%s" android:layout_width="0dp" android:layout_height="%s" android:layout_weight="1" android:layout_margin="%s"
                android:background="@drawable/pad_btn_%s" android:clickable="true" android:focusable="true" android:gravity="center"
                android:orientation="horizontal" android:paddingBottom="7dp" android:contentDescription="@string/%s">
                %s
                <com.mandarin.bcu.PixelText android:layout_width="wrap_content" android:layout_height="wrap_content" android:layout_marginStart="%s" android:maxLines="1"
                    android:text="@string/%s" android:textColor="#1B1418" android:textSize="%s" />
            </LinearLayout>
"""%(i,hh,mg,col,txt,im,ms if icon else '0dp',txt,ts)
def rowx(x): return '        <LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal">\n'+x+'        </LinearLayout>\n'
B=[hb('homebattle','pad_battle','pad_battle','yellow',True),hb('homelineup','main_equip','pad_lineup','blue',True),hb('homestudio','pad_studio','pad_studio','orange',True),hb('homedex','pad_dex','pad_dex','green',True)]
S=[hb('homeclear','pad_clear','pad_medal','white',False),hb('homeunit','main_unitinfo','pad_cat','white',False),hb('homeenemy','main_enemy_info','pad_enemy','white',False),hb('homepack','main_packs','pad_pack','white',False),hb('homepad','pad_settings','pad_gamepad','white',False),hb('homemore','pad_more','pad_more','white',False)]
big=lambda x:x.replace('android:textSize="28sp"','android:textSize="32sp"')
T=rowx(big(hb('titlestart','pad_start',None,'yellow',True)))+rowx(big(hb('titleoption','pad_option',None,'yellow',True)))
def home(menu): return """<?xml version="1.0" encoding="utf-8"?>
<FrameLayout %s android:layout_width="match_parent" android:layout_height="match_parent">
  <FrameLayout android:id="@+id/homemenu" android:layout_width="match_parent" android:layout_height="match_parent">
    <com.mandarin.bcu.PadHome android:id="@+id/homescene" android:layout_width="match_parent" android:layout_height="match_parent" />
%s
    <LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:gravity="center_vertical" android:orientation="horizontal"
        android:paddingStart="28dp" android:paddingEnd="20dp" android:paddingTop="12dp">
        <Space android:layout_width="0dp" android:layout_height="1dp" android:layout_weight="1" />
        <ImageButton android:id="@+id/mainconfig" android:layout_width="64dp" android:layout_height="64dp" android:background="@drawable/pad_btn_white"
            android:contentDescription="@string/pad_general" android:paddingHorizontal="16dp" android:paddingTop="12dp" android:paddingBottom="18dp"
            android:scaleType="fitCenter" android:src="@drawable/pad_settings" android:tint="#1B1B1B" />
    </LinearLayout>
  </FrameLayout>
  <FrameLayout android:id="@+id/hometitle" android:layout_width="match_parent" android:layout_height="match_parent" android:clickable="true">
    <com.mandarin.bcu.PadTitle android:layout_width="match_parent" android:layout_height="match_parent" />
    <LinearLayout android:layout_width="match_parent" android:layout_height="match_parent" android:orientation="vertical" android:gravity="center_horizontal">
      <Space android:layout_width="1dp" android:layout_height="0dp" android:layout_weight="53" />
      <LinearLayout android:layout_width="400dp" android:layout_height="wrap_content" android:orientation="vertical">
%s      </LinearLayout>
      <Space android:layout_width="1dp" android:layout_height="0dp" android:layout_weight="26" />
    </LinearLayout>
  </FrameLayout>
</FrameLayout>
"""%(NS,menu,T)
BOT="""    <LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:layout_gravity="bottom" android:orientation="vertical"
        android:paddingHorizontal="22dp" android:paddingBottom="14dp">
%s    </LinearLayout>
"""
wr(M+'res/layout/activity_main.xml',home("""    <ScrollView android:layout_width="384dp" android:layout_height="match_parent" android:layout_marginTop="16dp" android:layout_marginBottom="92dp" android:layout_marginStart="22dp" android:fillViewport="true" android:scrollbars="none">
      <LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:gravity="center_vertical" android:orientation="vertical">
%s      </LinearLayout>
    </ScrollView>
"""%''.join(rowx(b) for b in B)+BOT%rowx(''.join(S))))
wr(M+'res/layout-port/activity_main.xml',home(BOT%(rowx(B[0])+rowx(B[1]+B[2])+rowx(B[3])+rowx(''.join(S[:3]))+rowx(''.join(S[3:])))))
wr(M+'res/layout/activity_pad_settings.xml',screen(ib%('padback','pad_back','pad_back')+tv%'pad_settings','16dp','''        <LinearLayout android:id="@+id/padlist" android:layout_width="match_parent" android:layout_height="wrap_content"
            android:orientation="vertical" android:paddingHorizontal="24dp" />
'''))
# 누르기 쉬운 버튼 크기, 어두운 화면에서도 보이는 체크박스 테두리
p=M+'res/values/styles.xml'; s=rd(p)
def big(m):
    n='' if 'day' in m.group(1).lower() else 'N'
    return m.group(0)+'\n        <item name="android:fontFamily">@font/galmuri11</item>\n        <item name="fontFamily">@font/galmuri11</item>\n        <item name="colorControlNormal">@color/iconPrimary%s</item>\n        <item name="buttonStyle">@style/PadButton</item>'%n
s,n=re.subn(r'<style name="(AppTheme[^"]*)" parent="Theme\.AppCompat[^"]*">',big,s); assert n
s=s.replace('</resources>','''    <style name="PadButton" parent="Widget.AppCompat.Button">
        <item name="android:minHeight">60dp</item>
        <item name="android:textSize">18sp</item>
        <item name="android:background">@drawable/pad_card_bg</item>
        <item name="android:textAllCaps">false</item>
    </style>
    <style name="PadDialog" parent="android:Theme.DeviceDefault.Light.Dialog.Alert">
        <item name="android:windowBackground">@drawable/pad_dialog</item>
        <item name="android:colorBackground">#FFFFFF</item>
        <item name="android:colorAccent">@color/pad_orange</item>
        <item name="android:fontFamily">@font/galmuri11</item>
    </style>
    <style name="PadDialogN" parent="android:Theme.DeviceDefault.Dialog.Alert">
        <item name="android:windowBackground">@drawable/pad_dialog_n</item>
        <item name="android:colorBackground">#222A3B</item>
        <item name="android:colorAccent">@color/pad_orange</item>
        <item name="android:fontFamily">@font/galmuri11</item>
    </style>
</resources>''')
wr(p,s)
ST=dict(pad_start='게임 스타트',pad_option='옵션',pad_dex='도감',pad_clear='깬 기록',pad_studio='커스텀 공방',pad_more='더보기',pad_battle='전투 시작',pad_battle_sub='스테이지를 골라 전투해요',pad_equip_sub='고양이 편성과 레벨을 정해요',pad_unit_sub='고양이 능력치와 움직임',pad_enemy_sub='적 능력치와 움직임',pad_pack_sub='커스텀 적과 스테이지 팩',
pad_settings='패드 설정',pad_settings_sub='게임패드 버튼, 화면, 전투 속도',pad_medal_sub='메달 조건 보기',pad_bg_sub='전투 배경 보기',pad_castle_sub='성 그림 보기',pad_music_sub='배경 음악 듣기',pad_effect_sub='공격 효과 보기',pad_asset_sub='게임 자료 파일 보기',pad_general='일반 설정',pad_back='뒤로')
x=''.join('    <string name="%s">%s</string>\n'%kv for kv in ST.items())
wr(M+'res/values/pad_strings.xml','<?xml version="1.0" encoding="utf-8"?>\n<resources xmlns:tools="http://schemas.android.com/tools" tools:ignore="MissingTranslation">\n'+x+'</resources>\n')
E=os.path.dirname(os.path.abspath(__file__))+'/kotlin/'
for f in os.listdir(E): wr(J+f,rd(E+f))
G=os.path.dirname(os.path.abspath(__file__))+'/engine/'
for f in os.listdir(G): wr(M+'java/common/util/anim/'+f,rd(G+f))
# --- 여러 화면이 같은 자료를 동시에 읽어도 꼬이지 않게 함
sub(M+'java/common/util/anim/AnimD.java',('\tpublic void check() {\n\t\tif (!loaded)','\tpublic synchronized void check() {\n\t\tif (!loaded)'))
sub(M+'java/common/util/anim/AnimU.java',('\tpublic void partial() {','\tpublic synchronized void partial() {'))
sub(M+'java/common/util/anim/AnimCE.java',('\tpublic void partial() {','\tpublic synchronized void partial() {'))
sub(M+'java/common/util/pack/Background.java',('    public void check() {','    public synchronized void check() {'))
# --- 로딩 화면
wr(M+'res/drawable/pad_progress.xml','<layer-list %s><item android:id="@android:id/background">%s</item><item android:id="@android:id/progress" android:left="6dp" android:right="6dp" android:top="6dp" android:bottom="6dp"><clip><shape><solid android:color="#5CC4F5" /></shape></clip></item></layer-list>\n'%(A,inner(pbox('#FFFFFF','#FFFFFF','#FFFFFF'))))
LOAD="""<?xml version="1.0" encoding="utf-8"?>
<RelativeLayout %s android:layout_width="match_parent" android:layout_height="match_parent" android:background="#FFCB48">
    <com.mandarin.bcu.PadSplash android:layout_width="match_parent" android:layout_height="match_parent" />
    <LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:layout_alignParentBottom="true" android:gravity="center_horizontal"
        android:orientation="vertical" android:paddingHorizontal="48dp" android:paddingBottom="36dp">
        <ProgressBar android:id="@+id/prog" style="@style/Widget.AppCompat.ProgressBar.Horizontal" android:layout_width="match_parent" android:layout_height="34dp"
            android:indeterminateTint="#2488BD" android:progressDrawable="@drawable/pad_progress" />
        <com.mandarin.bcu.PixelText android:id="@+id/status" android:layout_width="wrap_content" android:layout_height="wrap_content" android:layout_marginTop="12dp"
            android:text="@string/down_state_rea" android:textColor="#1B1418" android:textSize="18sp" />
        <Button android:id="@+id/retry" android:layout_width="wrap_content" android:layout_height="60dp" android:layout_marginTop="12dp" android:background="@drawable/pad_btn_yellow"
            android:paddingHorizontal="28dp" android:text="@string/down_redown" android:textAllCaps="false" android:textColor="#1B1418" />
    </LinearLayout>
</RelativeLayout>
"""%NS
for v in ('layout','layout-land'): wr(M+'res/%s/activity_check_update_screen.xml'%v,LOAD)
# --- 노란 줄 위에서 흐리던 아이콘을 글씨와 같은 색으로
for d in os.listdir(M+'res'):
    if d.startswith('drawable'):
        for f in os.listdir(M+'res/'+d):
            if f.endswith('.xml') and f[:-4] not in ('ic_baseline_arrow_downward_24','ic_delete_forever_black_24dp','ic_autorenew_black_24dp'):
                q=M+'res/'+d+'/'+f; x=rd(q); y=re.sub(r'android:tint="#(FF)?(D8D8D8|DDDDDD)"','android:tint="?attr/UnitinfoName"',x)
                if x!=y: wr(q,y)
# --- 시험 전투
sub(J+'BattleSimulation.kt',('val lu = BasisSet.current().sele.copy()\n','val lu = BasisSet.current().sele.copy()\n                PadTrial.apply(lu)\n'))
# --- 전투 픽셀 모드: 장면만 작은 판에 그리고 버튼은 원래대로
p=J+'androidutil/battle/BattleBox.java'; s=rd(p)
i=s.index('        public void draw(FakeGraphics g) {'); j=s.index('        private void setSym(',i); d=s[i:j]
for a,b in (('            regulate();\n','            regulate();\n\n            FakeGraphics full = g;\n            if (pixel != null)\n                g = pixel.begin(w, h, full);\n'),
 ('            drawCastleHealthIndicator(g);\n','            if (pixel == null)\n                drawCastleHealthIndicator(g);\n'),
 ('            drawBtm(g);\n','            if (pixel != null) {\n                pixel.end(full);\n                g = full;\n                drawCastleHealthIndicator(g);\n            }\n\n            drawBtm(g);\n')):
    assert d.count(a)==1,a
    d=d.replace(a,b)
s=s[:i]+d+s[j:]
a='        public float corr, unir; // siz = pix/p;\n'
assert a in s
wr(p,s.replace(a,a+'\n        /** 켜져 있으면 전투 장면을 픽셀로 그림 */\n        public com.mandarin.bcu.PixelBattle pixel;\n',1))
sub(J+'androidutil/battle/BattleView.kt',('        painter.dpi = StaticStore.dptopx(32f, context)\n','        painter.dpi = StaticStore.dptopx(32f, context)\n        com.mandarin.bcu.PadPrefs(context).let { if (it.pixelBattle) painter.pixel = com.mandarin.bcu.PixelBattle(it.pixelSize) }\n'))
sub(J+'androidutil/fakeandroid/CVGraphics.kt',
 ('    override fun drawImage(bimg: FakeImage, x: Float, y: Float) {','''    private var scaled = false
    private val base = Matrix()

    /** 모든 그림을 k배로 줄여서 그림 */
    fun setCanvas(c: Canvas, k: Float) {
        setCanvas(c)
        scaled = true
        base.setScale(k, k)
        m.set(base)
        c.setMatrix(m)
    }

    /** 작게 그린 장면을 k배 크기의 점으로 옮김 */
    fun drawPixels(b: android.graphics.Bitmap, k: Int) {
        m2.reset()
        c.setMatrix(m2)
        c.drawBitmap(b, null, android.graphics.Rect(0, 0, b.width * k, b.height * k), pixelPaint)
    }

    private val pixelPaint = Paint().apply { isFilterBitmap = false; isAntiAlias = false }

    override fun drawImage(bimg: FakeImage, x: Float, y: Float) {'''),
 ('        c.drawBitmap(bimg.bimg(), m2, bitmapPaint)\n','        c.drawBitmap(bimg.bimg(), m2, bitmapPaint)\n\n        if (scaled)\n            c.setMatrix(base)\n'))
# --- 노란 버튼 위의 흰 글자는 안 보이므로 어두운 글자로
import re as _re, glob as _glob
for f in _glob.glob(M+'res/layout*/*.xml'):
    s=rd(f)
    n=_re.sub(r'<[A-Za-z.]*Button\b[^>]*backgroundTint="\?attr/colorAccent"[^>]*>',lambda m:m.group(0).replace('@color/TextPrimaryN','#1B1418'),s)
    if n!=s: wr(f,n)

# --- AI 연결: 집 안의 http 주소를 쓸 수 있게 함. 그 밖의 주소는 PadAi가 https만 받음
sub(M+'AndroidManifest.xml',('        android:allowBackup="true"\n','        android:allowBackup="true"\n        android:networkSecurityConfig="@xml/pad_network"\n'))
wr(M+'res/xml/pad_network.xml','<?xml version="1.0" encoding="utf-8"?>\n<network-security-config>\n    <base-config cleartextTrafficPermitted="true" />\n    <domain-config cleartextTrafficPermitted="false">\n        <domain includeSubdomains="true">anthropic.com</domain>\n        <domain includeSubdomains="true">github.com</domain>\n        <domain includeSubdomains="true">githubusercontent.com</domain>\n    </domain-config>\n</network-security-config>\n')

sub(M+'AndroidManifest.xml',('        android:networkSecurityConfig=','        android:name=".PadApp"\n        android:networkSecurityConfig='))

# --- 다시보기, 전투 정보, 아이템 금지
sub(J+'BattleSimulation.kt',
 ('val ctrl = SBCtrl(AndroidKeys(), stg, star, lu, intArrayOf(item), r.nextLong())','val replay = PadReplay.open(this@BattleSimulation)\n                val ctrl: common.battle.BattleField = replay ?: SBCtrl(AndroidKeys(), stg, star, lu, intArrayOf(PadReplay.items(stg, star, item)), r.nextLong()).also { PadDuel.join(it.sb) }'),
 ('BattleView(this@BattleSimulation, ctrl, 1, axis','BattleView(this@BattleSimulation, ctrl, if (replay == null) 1 else 0, axis'),
 ('                battleView.initialized = true\n','                battleView.initialized = true\n                PadReplay.attach(this@BattleSimulation, battleView, fast, slow)\n'))
sub(J+'androidutil/battle/BattleView.kt',
 ('    private fun showBattleResult(win: Boolean) {\n','    private fun showBattleResult(win: Boolean) {\n        if (painter.bf !is SBCtrl) return\n        com.mandarin.bcu.PadReplay.save(context, painter.bf, if (win) "이김" else "짐", false)\n        if (win) com.mandarin.bcu.PadClear.won(activity, this)\n'),
 ('        intent.putExtra("size", painter.bf.sb.siz)\n','        activity.intent.getStringExtra("replay")?.let { intent.putExtra("replay", it) }\n        intent.putExtra("size", painter.bf.sb.siz)\n'))
# --- 내 팩의 음악은 작업 폴더의 파일을 바로 씀
sub(J+'androidutil/io/AContext.kt',('        return if(m.id.pack == Identifier.DEF) {\n','        ((common.pack.UserProfile.getUserPack(m.id.pack)?.source) as? common.pack.Source.Workspace)?.let { return it.getMusFile(m.id) }\n\n        return if(m.id.pack == Identifier.DEF) {\n'))

# --- 정해진 편성과 금지한 구슬
sub(J+'BattleSimulation.kt',
 ('                PadTrial.apply(lu)\n','                if (PadPreset.use(stg, lu)) StaticStore.showShortMessage(this@BattleSimulation, "이 스테이지에 정해진 편성으로 싸워요")\n                PadTrial.apply(lu)\n                PadDuel.empty(stg, lu)\n'),
 ('if(CommonStatic.getConfig().realLevel)','if(CommonStatic.getConfig().realLevel || !stg.lim?.stageLimit?.bannedOrb.isNullOrEmpty())'))

# --- 깬 스테이지 표시
sub(J+'androidutil/stage/adapters/StageListAdapter.kt',
 ('            holder.name.text = getStageName(stages[position].id)\n','            holder.name.text = getStageName(stages[position].id)\n\n        com.mandarin.bcu.PadClear.mark(activity, st).let { if (it.isNotEmpty()) holder.name.text = "${holder.name.text}   [$it]" }\n'))
sub(J+'androidutil/stage/adapters/CStageListAdapter.kt',
 ('            holder.name.text = getStageName(position)\n','            holder.name.text = getStageName(position)\n\n        com.mandarin.bcu.PadClear.mark(context, st).let { if (it.isNotEmpty()) holder.name.text = "${holder.name.text}   [$it]" }\n'))
sub(J+'androidutil/stage/adapters/MapListAdapter.kt',
 ('        holder.count.text = numbers\n','        holder.count.text = com.mandarin.bcu.PadClear.mark(activity, stm).let { if (it.isEmpty()) numbers else "$numbers   $it" }\n'))
for f,i in (('StageList.kt','stglist'),('MapList.kt','maplist')):
    sub(J+f,('        super.onResume()\n','        super.onResume()\n        // 전투에서 돌아오면 깬 표시를 새로 그림\n        ((findViewById<ListView>(R.id.%s)?.adapter) as? android.widget.BaseAdapter)?.notifyDataSetChanged()\n'%i))
