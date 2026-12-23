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
 ('        <activity android:name=".MainActivity" />','        <activity android:name=".MainActivity" />\n        <activity android:name=".PadSettings" />\n        <activity android:name=".DexScreen" />\n        <activity android:name=".CustomStudio" android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboard|keyboardHidden|navigation" android:windowSoftInputMode="adjustResize" />'),
 ('    <uses-permission android:name="android.permission.GET_ACCOUNTS" />\n',''),
 ('    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />\n','    <uses-permission android:name="android.permission.VIBRATE" />\n    <uses-feature android:name="android.hardware.gamepad" android:required="false" />\n    <uses-feature android:name="android.hardware.touchscreen" android:required="false" />\n'))
sub(R+'/app/build.gradle',('applicationId "com.mandarin.bcu"','applicationId "%s"'%APP),('versionName "0.18.13"','versionName "1.3.0"'),('versionCode 1\n','versionCode 6\n'),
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
colours('colors.xml',dict(colorPrimary='#FFFFFF',colorPrimaryDark='#E6EAF2',colorAccent='#F2742B',stageSelect='#E9EDF5',unitinfButton='#FFFFFF',backgroundPrimary='#F3F5FA',ButtonPrimary='#FFFFFF',TextPrimary='#1F2637',TableBorder='#D5DBE7',UnitinfoName='#3A4560',iconPrimary='#4C5872',SelectionPrimary='#FFE3CF',HintPrimary='#586480'))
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
'plus':'M12 5 V19 M5 12 H19','share':'M12 15 V4 M7.5 8 L12 3.5 L16.5 8 M5 12 V20 H19 V12','studio':'M4 20 L5 16 L16 5 L19 8 L8 19 Z M14 7 L17 10 M13 20 H20','more':'M5 11 A1 1 0 1 1 4.99 11 Z M12 11 A1 1 0 1 1 11.99 11 Z M19 11 A1 1 0 1 1 18.99 11 Z',
'back':'M15 5 L8 12 L15 19',
'dex':'M4 5 C8 3 10 4 12 6 C14 4 16 3 20 5 V19 C16 17 14 18 12 20 C10 18 8 17 4 19 Z M12 6 V20',
'cut':'M8 8 L20 18 M8 16 L20 6 M6 4 A2.500 2.500 0 1 0 6.010 4 Z M6 15 A2.500 2.500 0 1 0 6.010 15 Z','erase':'M9 19 L3.5 13.5 L13 4 L20 11 L12 19 Z M8 9 L15 16 M9 19 H20','fill':'M11 3 L19 11 L11 19 L4 12 Z M4 12 H18 M21 15 C22.5 18 22 20 21 20 C20 20 19.500 18 21 15 Z',
'pick':'M13 6 L18 11 M15 9 L6 18 L4 20 L5 16 L13 7 M15 8 L18 4 L20 6 L17 9','line':'M5 19 L19 5','box':'M4 5 H20 V19 H4 Z','mirror':'M12 3 V21 M9 7 L3 17 H9 Z M15 7 L21 17 H15 Z',
'left':'M20 12 H5 M11 6 L5 12 L11 18','right':'M4 12 H19 M13 6 L19 12 L13 18','up':'M12 20 V5 M6 11 L12 5 L18 11','down':'M12 4 V19 M6 13 L12 19 L18 13',
'trash':'M4 7 H20 M9 7 V4 H15 V7 M6 7 L7 20 H17 L18 7 M10 11 V16 M14 11 V16','minus':'M5 12 H19','wide':'M3 12 H21 M7 8 L3 12 L7 16 M17 8 L21 12 L17 16','tall':'M12 3 V21 M8 7 L12 3 L16 7 M8 17 L12 21 L16 17',
'turnl':'M5 5 V10 H10 M5 10 A8 8 0 1 1 4.500 14','turnr':'M19 5 V10 H14 M19 10 A8 8 0 1 0 19.500 14','front':'M4 4 H15 V15 H4 Z M18 9 H20 V20 H9 V18','rear':'M9 9 H20 V20 H9 Z M6 15 H4 V4 H15 V6','pause':'M8 5 V19 M16 5 V19','rec':'M12 5 A7 7 0 1 0 12.010 5 Z M12 10 A2 2 0 1 0 12.010 10 Z','bring':'M12 3 V14 M7 9.500 L12 14.500 L17 9.500 M4 15 V20 H20 V15','joint':'M7 7 A3 3 0 1 0 7.010 7 Z M17 11 A3 3 0 1 0 17.010 11 Z M9.500 11 L14.500 13','number':'M9 4 L7 20 M17 4 L15 20 M4 9 H20 M4 15 H20','play':'M7 4 L19 12 L7 20 Z'}
for k,d in IC.items():
    if k in('settings','back'): col='?attr/TextPrimary'
    else: col='#FFFFFFFF'
    wr(M+'res/drawable/pad_%s.xml'%k,'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">\n    <path android:pathData="%s" android:strokeColor="%s" android:strokeWidth="1.8" android:strokeLineCap="round" android:strokeLineJoin="round" />\n</vector>\n'%(d,col))
    if k not in('settings','back'):
        wr(os.path.dirname(os.path.abspath(__file__))+'/svg/%s.svg'%k,'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="#1F2637" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="%s"/></svg>\n'%d)
NS='xmlns:android="http://schemas.android.com/apk/res/android" xmlns:app="http://schemas.android.com/apk/res-auto"'
wr(M+'res/drawable/pad_card_bg.xml','''<ripple xmlns:android="http://schemas.android.com/apk/res/android" android:color="#33F2742B">
    <item><selector>
        <item android:state_focused="true"><shape><solid android:color="?attr/ButtonPrimary" /><stroke android:width="3dp" android:color="@color/pad_orange" /><corners android:radius="20dp" /></shape></item>
        <item><shape><solid android:color="?attr/ButtonPrimary" /><stroke android:width="1.5dp" android:color="?attr/TableBorder" /><corners android:radius="20dp" /></shape></item>
    </selector></item>
</ripple>
''')
HEAD='''    <LinearLayout android:id="@+id/padbar" android:layout_width="match_parent" android:layout_height="72dp"
        android:gravity="center_vertical" android:orientation="horizontal" android:paddingHorizontal="%s">
%s    </LinearLayout>
'''
ib='''        <ImageButton android:id="@+id/%s" android:layout_width="56dp" android:layout_height="56dp" android:padding="14dp"
            android:background="?android:attr/selectableItemBackgroundBorderless" android:contentDescription="@string/%s"
            android:scaleType="fitCenter" android:src="@drawable/%s" />
'''
tv='''        <TextView android:id="@+id/padtitle" android:maxLines="1" android:ellipsize="end" android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1"
            android:text="@string/%s" android:textColor="?attr/TextPrimary" android:textSize="26sp" android:textStyle="bold" />
'''
def screen(bar,pad,body):
    return '<?xml version="1.0" encoding="utf-8"?>\n<LinearLayout %s\n    android:layout_width="match_parent" android:layout_height="match_parent"\n    android:background="?attr/backgroundPrimary" android:fitsSystemWindows="true" android:orientation="vertical">\n'%NS+HEAD%(pad,bar)+'''    <ScrollView android:layout_width="match_parent" android:layout_height="match_parent" android:clipToPadding="false" android:paddingBottom="24dp">
%s    </ScrollView>
</LinearLayout>
'''%body
def face(fill,edge,down):
    # 단색 면 + 아래쪽 두꺼운 테두리. 누르면 살짝 내려감
    return '''<item%s><layer-list>
            <item android:top="%s"><shape><solid android:color="#1B1B1B" /><corners android:radius="18dp" /></shape></item>
            <item android:top="%s" android:bottom="%s" android:left="4dp" android:right="4dp"><shape><solid android:color="%s" /><corners android:radius="14dp" /></shape></item>
            <item android:top="%s" android:bottom="%s" android:left="4dp" android:right="4dp"><shape><solid android:color="%s" /><corners android:radius="14dp" /></shape></item>
        </layer-list></item>'''%((' android:state_pressed="true"','5dp','9dp','4dp',edge,'9dp','7dp',fill) if down else ('','0dp','4dp','4dp',edge,'4dp','11dp',fill))
for n,f,e in (('yellow','#FFD43B','#E09A12'),('orange','#FF9438','#CF5F14'),('blue','#5CC4F5','#2488BD'),('white','#FFFFFF','#C9CED8'),('pink','#FF9DC2','#D6517F'),('green','#8EDB6A','#4C9A2E')):
    wr(M+'res/drawable/pad_btn_%s.xml'%n,'<selector xmlns:android="http://schemas.android.com/apk/res/android">\n        '+face(f,e,True)+'\n        <item android:state_focused="true"><layer-list><item><shape><solid android:color="#FFFFFF" /><corners android:radius="18dp" /></shape></item><item android:top="5dp" android:bottom="5dp" android:left="5dp" android:right="5dp"><shape><solid android:color="%s" /><corners android:radius="13dp" /></shape></item></layer-list></item>\n        '%f+face(f,e,False)+'\n</selector>\n')
def hb(i,txt,icon,col,big):
    hh,mg,ic,ms,ts=('78dp','5dp','34dp','12dp','23sp') if big else ('64dp','5dp','24dp','8dp','16sp')
    im='' if icon is None else '<ImageView android:layout_width="%s" android:layout_height="%s" android:src="@drawable/%s" android:tint="#1B1B1B" android:contentDescription="@null" />'%(ic,ic,icon)
    return """            <LinearLayout android:id="@+id/%s" android:layout_width="0dp" android:layout_height="%s" android:layout_weight="1" android:layout_margin="%s"
                android:background="@drawable/pad_btn_%s" android:clickable="true" android:focusable="true" android:gravity="center"
                android:orientation="horizontal" android:paddingBottom="7dp" android:contentDescription="@string/%s">
                %s
                <TextView android:layout_width="wrap_content" android:layout_height="wrap_content" android:layout_marginStart="%s" android:maxLines="1"
                    android:text="@string/%s" android:textColor="#1B1B1B" android:textSize="%s" android:textStyle="bold" />
            </LinearLayout>
"""%(i,hh,mg,col,txt,im,ms if icon else '0dp',txt,ts)
def rowx(x): return '        <LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal">\n'+x+'        </LinearLayout>\n'
B=[hb('homebattle','pad_battle','pad_battle','yellow',True),hb('homelineup','main_equip','pad_lineup','blue',True),hb('homestudio','pad_studio','pad_studio','orange',True),hb('homedex','pad_dex','pad_dex','green',True)]
S=[hb('homeunit','main_unitinfo','pad_cat','white',False),hb('homeenemy','main_enemy_info','pad_enemy','white',False),hb('homepack','main_packs','pad_pack','white',False),hb('homepad','pad_settings','pad_gamepad','white',False),hb('homemore','pad_more','pad_more','white',False)]
big=lambda x:x.replace('android:textSize="23sp"','android:textSize="30sp"')
T=rowx(big(hb('titlestart','pad_start',None,'yellow',True)))+rowx(big(hb('titleoption','pad_option',None,'yellow',True)))
def home(menu): return """<?xml version="1.0" encoding="utf-8"?>
<FrameLayout %s android:layout_width="match_parent" android:layout_height="match_parent">
  <FrameLayout android:id="@+id/homemenu" android:layout_width="match_parent" android:layout_height="match_parent">
    <com.mandarin.bcu.PadHome android:id="@+id/homescene" android:layout_width="match_parent" android:layout_height="match_parent" />
%s
    <LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:gravity="center_vertical" android:orientation="horizontal"
        android:paddingStart="28dp" android:paddingEnd="20dp" android:paddingTop="12dp">
        <com.mandarin.bcu.OutlineText android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1" android:padding="6dp"
            android:text="@string/app_name" android:textColor="#FFD43B" android:textSize="36sp" android:textStyle="bold" />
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
wr(M+'res/layout/activity_main.xml',home("""    <ScrollView android:layout_width="384dp" android:layout_height="match_parent" android:layout_marginTop="80dp" android:layout_marginBottom="92dp" android:layout_marginStart="22dp" android:fillViewport="true" android:scrollbars="none">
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
    return m.group(0)+'\n        <item name="colorControlNormal">@color/iconPrimary%s</item>\n        <item name="buttonStyle">@style/PadButton</item>'%n
s,n=re.subn(r'<style name="(AppTheme[^"]*)" parent="Theme\.AppCompat[^"]*">',big,s); assert n
s=s.replace('</resources>','''    <style name="PadButton" parent="Widget.AppCompat.Button">
        <item name="android:minHeight">60dp</item>
        <item name="android:textSize">18sp</item>
    </style>
</resources>''')
wr(p,s)
ST=dict(pad_start='게임 스타트',pad_option='옵션',pad_dex='도감',pad_studio='커스텀 공방',pad_more='더보기',pad_battle='전투 시작',pad_battle_sub='스테이지를 골라 전투해요',pad_equip_sub='고양이 편성과 레벨을 정해요',pad_unit_sub='고양이 능력치와 움직임',pad_enemy_sub='적 능력치와 움직임',pad_pack_sub='커스텀 적과 스테이지 팩',
pad_settings='패드 설정',pad_settings_sub='게임패드 버튼, 화면, 전투 속도',pad_medal_sub='메달 조건 보기',pad_bg_sub='전투 배경 보기',pad_castle_sub='성 그림 보기',pad_music_sub='배경 음악 듣기',pad_effect_sub='공격 효과 보기',pad_asset_sub='게임 자료 파일 보기',pad_general='일반 설정',pad_back='뒤로')
x=''.join('    <string name="%s">%s</string>\n'%kv for kv in ST.items())
wr(M+'res/values/pad_strings.xml','<?xml version="1.0" encoding="utf-8"?>\n<resources xmlns:tools="http://schemas.android.com/tools" tools:ignore="MissingTranslation">\n'+x+'</resources>\n')
E=os.path.dirname(os.path.abspath(__file__))+'/kotlin/'
for f in os.listdir(E): wr(J+f,rd(E+f))
G=os.path.dirname(os.path.abspath(__file__))+'/engine/'
for f in os.listdir(G): wr(M+'java/common/util/anim/'+f,rd(G+f))
