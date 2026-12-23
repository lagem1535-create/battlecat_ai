package com.mandarin.bcu;

import common.CommonStatic;
import common.battle.BasisLU;
import common.battle.BasisSet;
import common.battle.data.AtkDataModel;
import common.battle.data.CustomEnemy;
import common.battle.data.CustomEntity;
import common.battle.data.CustomUnit;
import common.battle.data.MaskEntity;
import common.pack.Identifier;
import common.pack.PackData.UserPack;
import common.pack.Source;
import common.pack.Source.ResourceLocation;
import common.pack.Source.Workspace;
import common.pack.UserProfile;
import common.system.VImg;
import common.system.fake.FakeImage;
import common.util.Data;
import common.util.anim.AnimCE;
import common.util.anim.AnimU;
import common.util.anim.ImgCut;
import common.util.anim.MaAnim;
import common.util.anim.MaModel;
import common.util.anim.Part;
import common.util.stage.CastleImg;
import common.util.stage.SCDef;
import common.util.stage.Stage;
import common.util.stage.StageMap;
import common.util.unit.AbEnemy;
import common.util.unit.Enemy;
import common.util.unit.Form;
import common.battle.data.Orb;
import common.util.unit.Unit;
import common.util.unit.UnitLevel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 패드에서 만드는 커스텀 적, 아군, 스테이지. 화면과 상관없는 부분만 모음 */
public final class PadCustom {
    private PadCustom() {}

    /** 지금 고치는 팩의 번호. 비어 있으면 첫 팩 */
    public static String current = "";

    public static List<UserPack> packs() {
        List<UserPack> l = new ArrayList<>();
        for (UserPack p : UserProfile.getUserPacks())
            if (p.editable && p.source instanceof Workspace && !PadDuel.isDuelPack(p))
                l.add(p);
        return l;
    }

    public static UserPack newPack(String name) throws Exception {
        UserPack p = UserProfile.initJsonPack(Workspace.generatePackID());
        p.desc.names.put(name);
        p.desc.author = "";
        current = p.getSID();
        save();
        return p;
    }

    /** 다른 팩이 이 팩의 것을 쓰고 있으면 그 팩 이름을 돌려줌 */
    public static String usedBy(UserPack p) {
        for (UserPack q : UserProfile.getUserPacks())
            if (q != p && q.desc.dependency.contains(p.getSID()))
                return q.desc.names.toString();
        return null;
    }

    /** 팩을 통째로 지움. 편성에 있던 아군도 빠짐 */
    public static void deletePack(UserPack p) {
        for (Unit u : p.units.getList())
            delete(p, u);
        p.delete();
        current = "";
    }

    /** 편집할 수 있는 내 팩. 없으면 새로 만듦 */
    public static UserPack pack() throws Exception {
        for (UserPack p : packs())
            if (p.getSID().equals(current))
                return p;
        for (UserPack p : UserProfile.getUserPacks())
            if (p.editable && p.source instanceof Workspace)
                return p;
        UserPack p = UserProfile.initJsonPack(Workspace.generatePackID());
        p.desc.names.put("내 커스텀");
        p.desc.author = "";
        save();
        return p;
    }

    public static void save() {
        Workspace.saveWorkspace();
    }

    private static AnimCE copyAnim(UserPack p, AnimU<?> src, String name) {
        src.check();
        ResourceLocation rl = new ResourceLocation(p.getSID(), name, Source.BasePath.ANIM);
        Workspace.validate(rl);
        return new AnimCE(rl, src);
    }

    private static void minPos(CustomEntity de, AnimCE a) {
        if (de instanceof CustomEnemy)
            ((CustomEnemy) de).limit = CommonStatic.customEnemyMinPos(a.mamodel);
        else
            ((CustomUnit) de).limit = CommonStatic.customFormMinPos(a.mamodel);
    }

    /** 적이나 아군을 바탕으로 새 적을 만듦 */
    public static Enemy newEnemy(UserPack p, MaskEntity de, AnimU<?> anim, String name, boolean flip) {
        Identifier<AbEnemy> id = p.getNextID(Enemy.class);
        AnimCE a = copyAnim(p, anim, "enemy_" + id.id);
        if (flip)
            flip(a);
        CustomEnemy ce = new CustomEnemy();
        Enemy e = new Enemy(id, a, ce);
        ce.importData(de);
        if (!(de instanceof common.battle.data.MaskEnemy))
            ce.drop = 1;
        minPos(ce, a);
        e.names.put(name);
        p.enemies.add(e);
        return e;
    }

    /** 고른 형태들을 바탕으로 새 아군을 만듦. icon은 출격 칸 그림이 없을 때 사용 */
    public static Unit newUnit(UserPack p, List<? extends MaskEntity> des, List<? extends AnimU<?>> anims, List<String> names,
            Unit src, boolean flip, FakeImage icon) {
        Identifier<Unit> id = p.getNextID(Unit.class);
        Unit u = null;
        for (int i = 0; i < des.size(); i++) {
            AnimCE a = copyAnim(p, anims.get(i), "unit_" + id.id + "_" + i);
            if (flip)
                flip(a);
            CustomUnit cu = new CustomUnit();
            if (u == null)
                u = new Unit(id, a, cu);
            else {
                u.forms = Arrays.copyOf(u.forms, i + 1);
                u.forms[i] = new Form(u, i, "", a, cu);
            }
            cu.importData(des.get(i));
            minPos(cu, a);
            u.forms[i].names.put(names.get(i));
            if (icon != null)
                setIcon(a, icon, null);
        }
        if (src != null) {
            u.rarity = src.rarity;
            u.max = src.max;
            u.maxp = src.maxp;
            CommonStatic.getBCAssets().defLv.units.remove(u);
            UnitLevel lv = new UnitLevel(p.getNextID(UnitLevel.class), src.lv);
            p.unitLevels.add(lv);
            lv.units.add(u);
            u.lv = lv;
            for (Orb o : src.orbs)
                u.orbs.add(new Orb(o.minForm, o.minLv));
        }
        p.units.add(u);
        return u;
    }

    public static StageMap map(UserPack p) {
        if (p.mc.maps.getList().isEmpty()) {
            StageMap sm = new StageMap(p.mc.getNextID());
            sm.names.put("내 스테이지");
            p.mc.maps.add(sm);
        }
        return p.mc.maps.getList().get(0);
    }

    /** src가 null이면 빈 스테이지 */
    public static Stage newStage(UserPack p, Stage src, int star, String name) {
        StageMap sm = map(p);
        Stage st;
        if (src == null) {
            st = new Stage(sm);
            st.castle = defaultCastle();
            st.bg = UserProfile.getBCData().bgs.get(0).id;
            st.non_con = false;
        } else {
            st = src.copy(sm);
            float m = src.getCont().stars.length > star ? src.getCont().stars[star] / 100f : 1f;
            for (SCDef.Line l : st.data.datas) {
                int hp = l.multiple == 0 ? 100 : l.multiple;
                l.mult_atk = Math.round((l.multiple == 0 ? 100 : l.mult_atk) * m);
                l.multiple = Math.round(hp * m);
                // 원본 스테이지는 성 체력 조건이 있으면 첫 등장 시간을 0으로 봄
                if (src.id.pack.equals(Identifier.DEF) && l.castle_0 < 100 && l.spawn_0 > 0 && !src.trail)
                    l.spawn_0 = l.spawn_1 = 0;
            }
            // 엔진의 복사는 금지 목록을 원본과 같이 쓰므로 따로 가짐
            if (st.lim != null && st.lim.stageLimit != null) {
                st.lim.stageLimit.bannedCatCombo = new java.util.HashSet<>(st.lim.stageLimit.bannedCatCombo);
                st.lim.stageLimit.bannedOrb = new java.util.HashSet<>(st.lim.stageLimit.bannedOrb);
            }
        }
        st.names.put(name);
        sm.add(st);
        return st;
    }

    private static Identifier<CastleImg> defaultCastle() {
        for (Stage s : common.util.stage.MapColc.get("000003").maps.getList().get(0).list.getList())
            if (s.castle != null)
                return s.castle;
        return null;
    }

    /** 등장 줄 추가 */
    public static SCDef.Line addLine(Stage st, AbEnemy e) {
        SCDef.Line l = new SCDef.Line();
        l.enemy = e.getID();
        l.number = 1;
        l.multiple = 100;
        l.mult_atk = 100;
        l.castle_0 = 100;
        l.respawn_0 = l.respawn_1 = 60;
        l.layer_1 = 9;
        SCDef.Line[] d = Arrays.copyOf(st.data.datas, st.data.datas.length + 1);
        d[d.length - 1] = l;
        st.data.datas = d;
        return l;
    }

    public static void removeLine(Stage st, SCDef.Line l) {
        List<SCDef.Line> ls = new ArrayList<>(Arrays.asList(st.data.datas));
        ls.remove(l);
        st.data.datas = ls.toArray(new SCDef.Line[0]);
    }

    public static void addAttack(CustomEntity ce) {
        AtkDataModel last = ce.atks[ce.atks.length - 1];
        AtkDataModel n = last.clone();
        n.pre = 10;
        ce.atks = Arrays.copyOf(ce.atks, ce.atks.length + 1);
        ce.atks[ce.atks.length - 1] = n;
    }

    public static void removeAttack(CustomEntity ce, int i) {
        if (ce.atks.length < 2)
            return;
        List<AtkDataModel> ls = new ArrayList<>(Arrays.asList(ce.atks));
        ls.remove(i);
        ce.atks = ls.toArray(new AtkDataModel[0]);
    }

    public static void delete(UserPack p, Enemy e) {
        for (StageMap sm : p.mc.maps.getList())
            for (Stage st : sm.list.getList())
                for (SCDef.Line l : st.data.datas)
                    if (l.enemy != null && l.enemy.equals(e.id))
                        removeLine(st, l);
        p.enemies.remove(e);
        ((AnimCE) e.anim).delete();
    }

    public static void delete(UserPack p, Unit u) {
        for (BasisSet b : BasisSet.list())
            for (BasisLU lu : b.lb) {
                boolean hit = false;
                for (Form[] row : lu.lu.fs)
                    for (int i = 0; i < row.length; i++)
                        if (row[i] != null && row[i].unit == u) {
                            row[i] = null;
                            hit = true;
                        }
                lu.lu.map.remove(u.id);
                if (hit)
                    lu.lu.renew();
            }
        p.units.remove(u);
        if (u.lv != null) {
            u.lv.units.remove(u);
            if (p.unitLevels.contains(u.lv))
                p.unitLevels.remove(u.lv);
        }
        for (Form f : u.forms)
            ((AnimCE) f.anim).delete();
    }

    public static void flip(AnimCE a) {
        a.check();
        a.mamodel.parts[0][8] *= -1;
        a.unSave("flip");
        a.save();
    }

    public static void refreshLimit(CustomEntity de, AnimCE a) {
        minPos(de, a);
    }

    /** deploy: 출격 칸 그림, display: 목록 그림. null이면 그대로 둠 */
    public static void setIcon(AnimCE a, FakeImage deploy, FakeImage display) {
        if (deploy != null) {
            VImg v = new VImg(deploy);
            v.setCut(CommonStatic.getBCAssets().unicut);
            a.setUni(v);
        }
        if (display != null)
            a.setEdi(new VImg(display));
        a.unSave("icon");
        a.save();
    }

    /** 그림 한 장을 통째로 캐릭터로 씀. 걷기, 공격, 밀려나기 움직임은 자동으로 붙임. height는 게임 속 키 */
    public static void setPicture(CustomEntity de, AnimCE a, FakeImage img, int height) {
        a.check();
        int atk = Math.max(20, a.anims[2].max);
        int w = img.getWidth(), h = img.getHeight();
        a.setNum(img);
        ImgCut ic = new ImgCut();
        ic.n = 2;
        ic.cuts = new int[][] { { 0, 0, 1, 1 }, { 0, 0, w, h } };
        ic.strs = new String[] { "root", "picture" };
        a.imgcut = ic;
        int s = Math.max(1, height * 1000 / h);
        MaModel mm = new MaModel();
        mm.n = 2;
        mm.parts = new int[][] { { -1, 0, 0, 0, 0, 0, 0, 0, 1000, 1000, 0, 1000, 0, 0 },
                { 0, 0, 1, 1, 0, 0, w / 2, h, s, s, 0, 1000, 0, 0 } };
        mm.strs0 = new String[] { "root", "picture" };
        a.mamodel = mm;
        int up = -Math.max(2, height / 25);
        a.anims = new MaAnim[7];
        a.anims[0] = anim(move(11, -1, 0, -30, 10, 30, 20, -30), move(5, -1, 0, 0, 5, up, 10, 0, 15, up, 20, 0));
        a.anims[1] = anim(move(10, -1, 0, 1000, 15, 1030, 30, 1000));
        a.anims[2] = anim(move(11, 1, 0, 0, atk / 3, 150, atk / 2, -300, atk, 0));
        a.anims[3] = anim(move(11, 1, 0, 150, 20, 150));
        for (int i = 4; i < 7; i++)
            a.anims[i] = anim(move(12, 1, 0, 1000, 20, i == 5 ? 1000 : 300));
        a.anims[6] = anim(move(12, 1, 0, 300, 20, 1000));
        a.ICedited();
        a.unSave("picture");
        a.save();
        minPos(de, a);
    }

    private static MaAnim anim(Part... ps) {
        MaAnim m = new MaAnim();
        m.n = ps.length;
        m.parts = ps;
        m.validate();
        return m;
    }

    private static Part move(int modif, int loop, int... fv) {
        Part p = new Part(1, modif);
        p.ints[2] = loop;
        p.n = fv.length / 2;
        p.moves = new int[p.n][];
        for (int i = 0; i < p.n; i++)
            p.moves[i] = new int[] { fv[i * 2], fv[i * 2 + 1], 0, 0 };
        p.validate();
        return p;
    }

    /** 특수능력을 공격마다 따로 둘지 바꿈. 이미 정한 능력은 잃지 않게 옮겨 줌 */
    public static void setCommon(CustomEntity ce, boolean common) {
        if (ce.common == common)
            return;
        for (int i = 0; i < Data.PROC_TOT; i++) {
            if (ce.rep.proc.sharable(i))
                continue;
            if (common)
                ce.rep.proc.getArr(i).set(ce.atks[0].proc.getArr(i));
            else
                for (AtkDataModel a : ce.atks)
                    a.proc.getArr(i).set(ce.rep.proc.getArr(i));
        }
        ce.common = common;
        ce.updateAllProc();
    }

    /** i번째 특수능력이 실제로 저장되는 곳 */
    public static Data.Proc.ProcItem proc(CustomEntity ce, int atk, int i) {
        return (ce.common || ce.rep.proc.sharable(i) ? ce.rep : ce.atks[atk]).proc.getArr(i);
    }

    private static final java.util.Map<String, Integer> DEFAULTS = new java.util.HashMap<>();

    static {
        String[] all = ("prob=100 time=60 maxtime=60 lv=1 maxlv=1 dis_0=200 dis_1=200 count=1 mult=100 multi=20"
                + " health=50 itv=10 cd=150 dmg=1000 reduction=50 speed=10 hp=1000 regen=100 active=1 interval=30"
                + " amount=100 damage=100 width=200 KB.time=0 KB.dis=0 WEAK.mult=50 ARMOR.mult=50 SPEED.speed=50 BARRIER.health=10000 CRIT.mult=200"
                + " SATK.mult=200 POIATK.mult=3 REVIVE.dis_0=0 REVIVE.dis_1=0 POISON.damage=100 BURROW.dis=1000 SUMMON.time=0 METALKILL.mult=10 STRONG.mult=100 MOVEWAVE.speed=20"
                + " MOVEWAVE.dis=0").split(" ");
        for (String s : all)
            DEFAULTS.put(s.substring(0, s.indexOf('=')), Integer.parseInt(s.substring(s.indexOf('=') + 1)));
    }

    /** 특수능력을 처음 켤 때 바로 효과가 보이도록 기본값을 넣음 */
    public static void enable(CustomEntity ce, Data.Proc.ProcItem item, String key) throws IllegalAccessException {
        for (java.lang.reflect.Field f : common.io.json.FieldOrder.getDeclaredFields(item.getClass()))
            if (f.getType() == int.class) {
                f.setAccessible(true);
                Integer v = DEFAULTS.get(key + "." + f.getName());
                if (v == null)
                    v = DEFAULTS.get(f.getName());
                f.setInt(item, v == null ? 0 : v);
            }
        boolean enemy = ce instanceof CustomEnemy;
        if (item instanceof Data.Proc.SUMMON) {
            Data.Proc.SUMMON s = (Data.Proc.SUMMON) item;
            s.id = enemy ? UserProfile.getBCData().enemies.get(0).id : UserProfile.getBCData().units.get(0).id;
            s.form = 1;
            s.type.layer_type = CommonStatic.LayerType.ORIG;
        } else if (item instanceof Data.Proc.SPIRIT)
            ((Data.Proc.SPIRIT) item).id = UserProfile.getBCData().units.get(0).id;
        else if (item instanceof Data.Proc.THEME)
            ((Data.Proc.THEME) item).id = UserProfile.getBCData().bgs.get(1).id;
        ce.updateAllProc();
    }

    /** 엔진의 clear()는 켜고 끄는 값이 있으면 중간에 멈추므로 직접 모두 지움 */
    public static void disable(CustomEntity ce, Data.Proc.ProcItem item) throws Exception {
        for (java.lang.reflect.Field f : common.io.json.FieldOrder.getDeclaredFields(item.getClass())) {
            f.setAccessible(true);
            if (f.getType() == int.class)
                f.setInt(item, 0);
            else if (f.getType() == boolean.class)
                f.setBoolean(item, false);
            else if (Data.Proc.IntType.class.isAssignableFrom(f.getType()))
                f.set(item, f.getType().getDeclaredConstructor().newInstance());
            else if (f.getType() == Identifier.class)
                f.set(item, null);
        }
        ce.updateAllProc();
    }

    // ---- 모습 바꾸기

    /** 모델을 고친 뒤 저장 */
    public static void lookSaved(CustomEntity de, AnimCE a) {
        a.ICedited();
        a.unSave("look");
        a.save();
        minPos(de, a);
    }

    /** axis 8은 가로, 9는 세로. 좌우 방향(음수)은 그대로 둠 */
    public static int bodyScale(AnimCE a, int axis) {
        a.check();
        return Math.round(Math.abs(a.mamodel.parts[0][axis]) * 100f / a.mamodel.ints[0]);
    }

    public static void setBodyScale(AnimCE a, int axis, int percent) {
        a.check();
        int[] p = a.mamodel.parts[0];
        p[axis] = (p[axis] < 0 ? -1 : 1) * Math.max(1, Math.round(percent * a.mamodel.ints[0] / 100f));
    }

    /** 그림이 있는 부위 번호들 */
    public static List<Integer> visibleParts(AnimCE a) {
        a.check();
        List<Integer> ans = new ArrayList<>();
        for (int i = 1; i < a.mamodel.parts.length; i++) {
            int[] p = a.mamodel.parts[i];
            if (p[1] >= 0 && p[2] >= 0 && p[2] < a.imgcut.n && a.imgcut.cuts[p[2]][2] > 3 && a.imgcut.cuts[p[2]][3] > 3)
                ans.add(i);
        }
        return ans;
    }

    /** 부모까지 곱한 실제 크기 (1이 그림 크기 그대로) */
    private static float realScale(MaModel mm, int i) {
        float s = 1;
        for (int k = 0; i > 0 && k < 100; k++) {
            s *= Math.abs(mm.parts[i][8]) * 1f / mm.ints[0];
            i = mm.parts[i][0];
        }
        return s;
    }

    /** 장식을 붙이기 좋은 부위: 보이는 부위 가운데 가장 큰 것 */
    public static int mainPart(AnimCE a) {
        int ans = 0;
        float best = -1;
        for (int i : visibleParts(a)) {
            int[] p = a.mamodel.parts[i], c = a.imgcut.cuts[p[2]];
            float s = realScale(a.mamodel, i), v = c[2] * c[3] * s * s;
            if (p[11] > a.mamodel.ints[2] / 4 && p[12] == 0 && v > best) {
                best = v;
                ans = i;
            }
        }
        return ans;
    }

    /** sheet의 (x, y, w, h)에 그려 둔 장식을 parent 부위에 붙임. at: 0 머리 위, 1 얼굴, 2 등 뒤, 3 손. dir: 앞쪽 방향(적 1, 아군 -1) */
    public static int addDeco(AnimCE a, FakeImage sheet, int x, int y, int w, int h, String name, int parent, int at, float size, int dir) {
        a.check();
        ImgCut ic = a.imgcut;
        ic.cuts = Arrays.copyOf(ic.cuts, ic.n + 1);
        ic.strs = Arrays.copyOf(ic.strs, ic.n + 1);
        ic.cuts[ic.n] = new int[] { x, y, w, h };
        ic.strs[ic.n] = name;
        ic.n++;
        a.setNum(sheet);
        MaModel mm = a.mamodel;
        int[] c = ic.cuts[mm.parts[parent][2]];
        int unit = mm.ints[0], s = Math.max(1, Math.round(c[2] * size * unit / w));
        int[] n = { parent, mm.parts[parent][1], ic.n - 1, 0, 0, 0, w / 2, h / 2, s, s, 0, mm.ints[2], 0, 0 };
        mm.parts = Arrays.copyOf(mm.parts, mm.n + 1);
        mm.strs0 = Arrays.copyOf(mm.strs0, mm.n + 1);
        mm.parts[mm.n] = n;
        mm.strs0[mm.n] = name;
        mm.n++;
        placeDeco(a, mm.n - 1, parent, at, dir);
        return mm.n - 1;
    }

    /** 붙인 부위를 바꾸고 알맞은 자리로 옮김 */
    public static void placeDeco(AnimCE a, int i, int parent, int at, int dir) {
        if (a.mamodel.parts[0][8] < 0)
            dir = -dir;
        int[] n = a.mamodel.parts[i], p = a.mamodel.parts[parent], c = a.imgcut.cuts[p[2]], d = a.imgcut.cuts[n[2]];
        int h = Math.round(d[3] * n[9] * 1f / a.mamodel.ints[0]);
        n[0] = parent;
        n[1] = p[1];
        n[4] = c[2] / 2 - p[6];
        n[5] = -p[7] + (at == 0 ? -h * 3 / 10 : at == 1 ? c[3] * 45 / 100 : at == 2 ? c[3] / 2 : c[3] * 55 / 100);
        if (at == 1)
            n[4] += dir * c[2] / 10;
        if (at == 3)
            n[4] += dir * c[2] * 45 / 100;
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int k = 1; k < a.mamodel.n; k++)
            if (k != i) {
                lo = Math.min(lo, a.mamodel.parts[k][3]);
                hi = Math.max(hi, a.mamodel.parts[k][3]);
            }
        n[3] = at == 2 ? lo - 1 : hi + 1;
    }

    public static void hidePart(AnimCE a, int i, boolean hide) {
        a.mamodel.parts[i][11] = hide ? 0 : a.mamodel.ints[2];
    }

    /** 돌리기와 크기의 중심을 그림 가운데로 옮김. 보이는 모습은 그대로. 관절처럼 돌아가는 부위는 건드리지 않음 */
    public static void centerPivot(AnimCE a, int i) {
        if (i <= 0)
            return;
        for (MaAnim m : a.anims)
            for (Part p : m.parts)
                if (p.ints[0] == i && (p.ints[1] >= 6 && p.ints[1] <= 14 && p.ints[1] != 12 || p.ints[1] >= 50 || p.ints[1] == 0) || p.ints[1] == 0)
                    return;
        int[] q = a.mamodel.parts[i], c = a.imgcut.cuts[q[2]];
        int dx = c[2] / 2 - q[6], dy = c[3] / 2 - q[7];
        if (dx == 0 && dy == 0)
            return;
        double r = Math.PI * 2 * q[10] / a.mamodel.ints[1];
        double x = dx * 1.0 * q[8] / a.mamodel.ints[0], y = dy * 1.0 * q[9] / a.mamodel.ints[0];
        // 부모가 가로세로로 다르게 늘어나 있으면 회전 방향도 그만큼 달라짐
        double fx = 1, fy = 1;
        for (int k = Math.max(0, q[0]), n = 0; n < 100; n++, k = a.mamodel.parts[k][0]) {
            fx *= a.mamodel.parts[k][8] * 1.0 / a.mamodel.ints[0];
            fy *= a.mamodel.parts[k][9] * 1.0 / a.mamodel.ints[0];
            if (a.mamodel.parts[k][0] < 0)
                break;
        }
        if (fx == 0 || fy == 0)
            return;
        q[4] += (int) Math.round((fx * x * Math.cos(r) - fy * y * Math.sin(r)) / fx);
        q[5] += (int) Math.round((fx * x * Math.sin(r) + fy * y * Math.cos(r)) / fy);
        q[6] += dx;
        q[7] += dy;
        for (int k = 1; k < a.mamodel.n; k++)
            if (a.mamodel.parts[k][0] == i) {
                a.mamodel.parts[k][4] -= dx;
                a.mamodel.parts[k][5] -= dy;
            }
    }

    /** 새로 붙인 n 부위를 src 그림의 (x, y) 자리에 딱 맞게 놓고 src를 따라다니게 함 */
    public static void seat(AnimCE a, int n, int src, int x, int y) {
        MaModel mm = a.mamodel;
        int[] q = mm.parts[n], s = mm.parts[src], c = a.imgcut.cuts[q[2]];
        q[0] = src;
        q[1] = s[1];
        q[3] = s[3];
        q[6] = c[2] / 2;
        q[7] = c[3] / 2;
        q[4] = x + q[6] - s[6];
        q[5] = y + q[7] - s[7];
        q[8] = q[9] = mm.ints[0];
        q[10] = 0;
        q[11] = mm.ints[2];
    }

    // ---- 진화 형태

    public static final int MAX_FORMS = 4;

    /** 고른 캐릭터를 바탕으로 다음 형태를 붙임 */
    public static Form addForm(UserPack p, Unit u, MaskEntity de, AnimU<?> anim, String name, boolean flip, FakeImage icon) {
        int n = u.forms.length, k = n;
        java.util.Set<String> used = new java.util.HashSet<>();
        for (Form f : u.forms)
            used.add(((AnimCE) f.anim).id.id);
        while (used.contains("unit_" + u.id.id + "_" + k))
            k++;
        AnimCE a = copyAnim(p, anim, "unit_" + u.id.id + "_" + k);
        if (flip)
            flip(a);
        CustomUnit cu = new CustomUnit();
        Form f = new Form(u, n, "", a, cu);
        cu.importData(de);
        minPos(cu, a);
        f.names.put(name);
        if (icon != null)
            setIcon(a, icon, null);
        u.forms = Arrays.copyOf(u.forms, n + 1);
        u.forms[n] = f;
        return f;
    }

    /** 형태 하나를 지움. 편성에 있던 것은 첫 형태로 바꿈 */
    public static void removeForm(Unit u, Form f) {
        if (u.forms.length < 2)
            return;
        List<Form> ls = new ArrayList<>(Arrays.asList(u.forms));
        ls.remove(f);
        u.forms = ls.toArray(new Form[0]);
        for (int i = 0; i < u.forms.length; i++)
            u.forms[i].fid = i;
        for (BasisSet b : BasisSet.list())
            for (BasisLU lu : b.lb) {
                boolean hit = false;
                for (Form[] row : lu.lu.fs)
                    for (int i = 0; i < row.length; i++)
                        if (row[i] == f) {
                            row[i] = u.forms[0];
                            hit = true;
                        }
                if (hit)
                    lu.lu.renew();
            }
        ((AnimCE) f.anim).delete();
    }

    // ---- 시험장

    public static final String TRIAL = "시험장";

    public static boolean isTrial(Stage s) {
        return TRIAL.equals(s.names.toString());
    }

    /** 만든 것을 바로 싸워 보는 스테이지. e가 있으면 그 적이, 없으면 level에 맞는 원래 적이 나옴. 하나만 만들어 계속 다시 씀 */
    public static Stage trial(UserPack p, Enemy e, int level) {
        Stage st = null;
        for (Stage s : map(p).list.getList())
            if (isTrial(s))
                st = s;
        if (st == null)
            st = newStage(p, null, 0, TRIAL);
        st.data.datas = new SCDef.Line[0];
        st.health = 1000000;
        st.len = 4000;
        st.max = 12;
        if (e != null) {
            SCDef.Line l = addLine(st, e);
            l.number = 0;
            l.spawn_0 = 30;
            l.respawn_0 = l.respawn_1 = 300;
        } else {
            for (int i = 0; i < 2; i++) {
                SCDef.Line l = addLine(st, UserProfile.getBCData().enemies.get(SMALL[level][i]));
                l.number = 0;
                l.multiple = l.mult_atk = TIMES[level];
                l.spawn_0 = 60 + i * 120;
                l.respawn_0 = l.respawn_1 = 200;
            }
            SCDef.Line l = addLine(st, UserProfile.getBCData().enemies.get(BOSS[level][0]));
            l.multiple = l.mult_atk = TIMES[level];
            l.spawn_0 = 600;
        }
        return st;
    }

    // ---- 빠른 스테이지

    private static final int[][] SMALL = { { 0, 1, 2 }, { 0, 1, 2, 3, 4 }, { 3, 4, 5, 7, 10 }, { 4, 5, 8, 10, 13 } };
    private static final int[][] BOSS = { { 3, 4 }, { 6, 7, 9 }, { 8, 11, 12 }, { 11, 12, 17, 18 } };
    private static final int[] TIMES = { 100, 200, 400, 1000 };
    private static final int[] CASTLES = { 5000, 50000, 300000, 1500000 };
    public static final String[] LEVELS = { "쉬움", "보통", "어려움", "지옥" };

    /** 난이도에 맞춰 적과 보스를 자동으로 채운 스테이지. mine이면 내가 만든 적도 섞음 */
    public static Stage quickStage(UserPack p, int level, boolean mine, java.util.Random r, String name) {
        Stage st = newStage(p, null, 0, name);
        List<Enemy> own = new ArrayList<>(mine ? p.enemies.getList() : new ArrayList<>());
        java.util.Collections.shuffle(own, r);
        st.health = CASTLES[level];
        st.len = 3600 + level * 500 + r.nextInt(5) * 100;
        st.max = 8 + level * 3;
        st.bg = UserProfile.getBCData().bgs.get(r.nextInt(10)).id;
        int kinds = 2 + level / 2;
        for (int i = 0; i < kinds; i++) {
            Enemy e = !own.isEmpty() && i > 0 ? own.remove(0) : UserProfile.getBCData().enemies.get(SMALL[level][r.nextInt(SMALL[level].length)]);
            SCDef.Line l = addLine(st, e);
            l.multiple = l.mult_atk = e.id.pack.equals(Identifier.DEF) ? TIMES[level] : 100;
            l.number = i == 0 ? 0 : 5 + level * 3;
            l.spawn_0 = 60 + i * 240;
            l.respawn_0 = Math.max(60, 240 - level * 45);
            l.respawn_1 = l.respawn_0 * 2;
        }
        Enemy b = own.isEmpty() ? UserProfile.getBCData().enemies.get(BOSS[level][r.nextInt(BOSS[level].length)]) : own.remove(0);
        SCDef.Line l = addLine(st, b);
        l.multiple = l.mult_atk = b.id.pack.equals(Identifier.DEF) ? TIMES[level] : 200;
        l.castle_0 = 95;
        l.boss = 1;
        return st;
    }
}
