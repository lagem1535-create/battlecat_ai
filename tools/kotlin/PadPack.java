package com.mandarin.bcu;

import common.battle.BasisLU;
import common.battle.BasisSet;
import common.battle.data.AtkDataModel;
import common.battle.data.CustomEntity;
import common.battle.data.CustomUnit;
import common.battle.data.DataEntity;
import common.battle.data.PCoin;
import common.pack.Identifier;
import common.pack.PackData.UserPack;
import common.pack.Source;
import common.pack.Source.ResourceLocation;
import common.pack.Source.Workspace;
import common.pack.UserProfile;
import common.system.VImg;
import common.util.Data;
import common.util.EREnt;
import common.util.anim.AnimCE;
import common.util.anim.AnimD;
import common.util.anim.AnimU;
import common.util.pack.Background;
import common.util.pack.Soul;
import common.util.stage.CastleImg;
import common.util.stage.CharaGroup;
import common.util.stage.Limit;
import common.util.stage.LvRestrict;
import common.util.stage.MapColc;
import common.util.stage.Music;
import common.util.stage.SCDef;
import common.util.stage.SCGroup;
import common.util.stage.Stage;
import common.util.stage.StageLimit;
import common.util.stage.StageMap;
import common.util.unit.AbEnemy;
import common.util.unit.Combo;
import common.util.unit.EneRand;
import common.util.unit.Enemy;
import common.util.unit.Form;
import common.util.unit.Trait;
import common.util.unit.Unit;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** 팩에 넣는 재료: 배경, 성, 음악, 영혼, 속성, 무작위 적, 냥콤보, 묶음, 레벨 제한, 맵 */
public class PadPack {

    // ---- 팩 안을 모두 도는 도우미

    public static List<Stage> stages(UserPack p) {
        List<Stage> l = new ArrayList<>();
        for (StageMap m : p.mc.maps.getList())
            l.addAll(m.list.getList());
        return l;
    }

    public static List<CustomEntity> entities(UserPack p) {
        List<CustomEntity> l = new ArrayList<>();
        for (Enemy e : p.enemies.getList())
            l.add((CustomEntity) e.de);
        for (Unit u : p.units.getList())
            for (Form f : u.forms)
                l.add((CustomEntity) f.du);
        return l;
    }

    /** 능력치에 들어 있는 모든 공격 */
    public static List<AtkDataModel> attacks(CustomEntity d) {
        List<AtkDataModel> l = new ArrayList<>();
        l.add(d.rep);
        for (AtkDataModel a : d.atks)
            l.add(a);
        for (int i = 0; i < SPECIAL; i++)
            l.add(special(d, i));
        l.removeIf(a -> a == null);
        return l;
    }

    /** 지운 재료를 가리키는 특수능력 값을 비움 */
    private static void dropFromProcs(UserPack p, Identifier<?> id) throws IllegalAccessException {
        for (CustomEntity d : entities(p))
            for (AtkDataModel a : attacks(d))
                for (int i = 0; i < Data.PROC_TOT; i++) {
                    Object it = a.proc.getArr(i);
                    for (Field f : it.getClass().getDeclaredFields())
                        if (f.getType() == Identifier.class) {
                            f.setAccessible(true);
                            if (id.equals(f.get(it)))
                                f.set(it, null);
                        }
                }
    }

    // ---- 특별 공격

    public static final int SPECIAL = 7;
    public static final String[] SPECIALS = { "넉백할 때", "쓰러질 때", "반격할 때", "땅속에 들어갈 때", "땅속에서 나올 때", "되살아날 때", "자폭할 때" };

    public static AtkDataModel special(CustomEntity d, int i) {
        return new AtkDataModel[] { d.rev, d.res, d.cntr, d.bur, d.resu, d.revi, d.glas }[i];
    }

    public static AtkDataModel setSpecial(CustomEntity d, int i, boolean on) {
        AtkDataModel a = on ? new AtkDataModel(d) : null;
        if (on) {
            a.atk = d.atks[0].atk;
            a.ld0 = d.atks[0].ld0;
            a.ld1 = d.atks[0].ld1;
            a.range = true;
        }
        if (i == 0) d.rev = a;
        if (i == 1) d.res = a;
        if (i == 2) d.cntr = a;
        if (i == 3) d.bur = a;
        if (i == 4) d.resu = a;
        if (i == 5) d.revi = a;
        if (i == 6) d.glas = a;
        return a;
    }

    // ---- 배경, 성, 음악

    private static void write(UserPack p, Source.BasePath b, Identifier<?> id, byte[] png) throws IOException {
        try (OutputStream o = ((Workspace) p.source).writeFile(b, id)) {
            o.write(png);
        }
    }

    private static VImg read(UserPack p, Source.BasePath b, Identifier<?> id) {
        return p.source.readImage(b.toString(), id.id);
    }

    /** 그림은 768x512 배경 한 장. 위에 덧붙이는 하늘 그림은 PC판처럼 큰 그림에서 읽음 */
    public static Background addBg(UserPack p, byte[] png, boolean top) throws IOException {
        Identifier<Background> id = p.getNextID(Background.class);
        write(p, Source.BasePath.BG, id, png);
        Background b = new Background(id, read(p, Source.BasePath.BG, id));
        b.top = top;
        p.bgs.add(b);
        return b;
    }

    public static void delete(UserPack p, Background b) throws Exception {
        for (Stage s : stages(p)) {
            if (b.id.equals(s.bg))
                s.bg = UserProfile.getBCData().bgs.get(0).id;
            if (b.id.equals(s.bg1))
                s.bg1 = null;
        }
        dropFromProcs(p, b.id);
        p.bgs.remove(b);
        ((Workspace) p.source).getBGFile(b.id).delete();
    }

    public static CastleImg addCastle(UserPack p, byte[] png) throws IOException {
        Identifier<CastleImg> id = p.castles.getNextID(CastleImg.class);
        write(p, Source.BasePath.CASTLE, id, png);
        CastleImg c = new CastleImg(id, read(p, Source.BasePath.CASTLE, id));
        c.boss_spawn = 828.5f;
        p.castles.add(c);
        return c;
    }

    public static void delete(UserPack p, CastleImg c, Identifier<CastleImg> instead) {
        for (Stage s : stages(p))
            if (c.id.equals(s.castle))
                s.castle = instead;
        p.castles.remove(c);
        ((Workspace) p.source).getCasFile(c.id).delete();
    }

    /** 소리 파일(ogg)을 복사해 넣음 */
    public static Music addMusic(UserPack p, InputStream in) throws IOException {
        Identifier<Music> id = p.getNextID(Music.class);
        File f = ((Workspace) p.source).getMusFile(id);
        f.getParentFile().mkdirs();
        byte[] b = new byte[65536];
        boolean first = true;
        try (OutputStream o = new java.io.FileOutputStream(f)) {
            int n;
            while ((n = in.read(b)) > 0) {
                if (first && (n < 4 || b[0] != 'O' || b[1] != 'g' || b[2] != 'g' || b[3] != 'S')) {
                    o.close();
                    f.delete();
                    throw new IOException("ogg 소리 파일만 넣을 수 있어요");
                }
                first = false;
                o.write(b, 0, n);
            }
        }
        if (first) {
            f.delete();
            throw new IOException("빈 파일이에요");
        }
        p.loadMusics();
        return p.musics.get(id.id);
    }

    public static void delete(UserPack p, Music m) throws Exception {
        for (Stage s : stages(p)) {
            if (m.id.equals(s.mus0))
                s.mus0 = null;
            if (m.id.equals(s.mus1))
                s.mus1 = null;
        }
        dropFromProcs(p, m.id);
        p.musics.remove(m);
        ((Workspace) p.source).getMusFile(m.id).delete();
    }

    // ---- 영혼

    /** 원래 영혼을 복사해 새 영혼을 만듦 */
    public static Soul addSoul(UserPack p, Soul from, String name) {
        AnimU<?> src = from.anim;
        src.check();
        ResourceLocation rl = new ResourceLocation(p.getSID(), "soul", Source.BasePath.SOUL);
        Workspace.validate(rl);
        AnimCE a = new AnimCE(rl, (AnimD<?, ?>) src);
        a.save();
        Soul s = new Soul(p.getNextID(Soul.class), a);
        s.name = name;
        p.souls.add(s);
        return s;
    }

    public static void delete(UserPack p, Soul s) {
        for (CustomEntity d : entities(p))
            if (s.getID().equals(d.death))
                d.death = new Identifier<>(Identifier.DEF, Soul.class, 0);
        p.souls.remove(s);
        ((AnimCE) s.anim).delete();
    }

    // ---- 속성

    public static Trait addTrait(UserPack p, String name) {
        Trait t = new Trait(p.getNextID(Trait.class));
        t.name = name;
        p.traits.add(t);
        return t;
    }

    public static void setIcon(UserPack p, Trait t, byte[] png) throws IOException {
        write(p, Source.BasePath.TRAIT, t.id, png);
        t.icon = read(p, Source.BasePath.TRAIT, t.id);
    }

    public static void delete(UserPack p, Trait t) {
        for (CustomEntity d : entities(p)) {
            ((DataEntity) d).traits.remove(t);
            if (d instanceof CustomUnit && ((CustomUnit) d).pcoin != null) {
                ((CustomUnit) d).pcoin.trait.remove(t);
                ((CustomUnit) d).pcoin.update();
            }
        }
        p.traits.remove(t);
        ((Workspace) p.source).getTraitIconFile(t.id).delete();
    }

    // ---- 무작위 적

    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static EneRand addRand(UserPack p, String name) {
        EneRand r = new EneRand((Identifier<AbEnemy>) (Identifier) p.getNextID(EneRand.class));
        r.name = name;
        p.randEnemies.add(r);
        return r;
    }

    /** 자기 자신을 넣거나 서로 돌려 넣으면 전투가 멈추므로 막음 */
    public static boolean put(EneRand r, AbEnemy e) {
        if (e == r || e instanceof EneRand && reaches((EneRand) e, r, 0))
            return false;
        EREnt<Identifier<AbEnemy>> x = new EREnt<>();
        x.ent = e.getID();
        r.list.add(x);
        return true;
    }

    private static boolean reaches(EneRand from, EneRand to, int deep) {
        if (from == to || deep > 20)
            return true;
        for (EREnt<Identifier<AbEnemy>> x : from.list) {
            AbEnemy a = Identifier.get(x.ent);
            if (a instanceof EneRand && reaches((EneRand) a, to, deep + 1))
                return true;
        }
        return false;
    }

    public static void delete(UserPack p, EneRand r) throws Exception {
        dropEnemy(p, r.id);
        p.randEnemies.remove(r);
        ((Workspace) p.source).getEneRandFile(r.id).delete();
    }

    /** 지운 적을 등장 줄, 무작위 적, 소환 능력에서 모두 뺌 */
    public static void dropEnemy(UserPack p, Identifier<AbEnemy> id) throws Exception {
        for (Stage s : stages(p)) {
            for (SCDef.Line l : s.data.datas)
                if (id.equals(l.enemy))
                    PadCustom.removeLine(s, l);
            s.data.smap.remove(id);
        }
        for (EneRand o : p.randEnemies.getList())
            o.list.removeIf(x -> id.equals(x.ent));
        dropFromProcs(p, id);
    }

    /** 지운 아군을 묶음, 콤보, 소환 능력, 속성에서 모두 뺌 */
    public static void dropUnit(UserPack p, Unit u) throws Exception {
        for (CharaGroup g : p.groups.getList())
            g.set.remove(u);
        for (Combo c : p.combos.getList())
            for (int i = c.forms.length - 1; i >= 0; i--)
                if (c.forms[i].unit == u)
                    c.removeForm(i);
        for (Combo c : p.combos.getList())
            if (c.forms.length == 0)
                p.combos.remove(c);
        for (Trait t : p.traits.getList())
            t.targetForms.removeIf(f -> f != null && f.unit == u);
        dropFromProcs(p, u.id);
    }

    /** 무작위 적에 넣을 것이 하나라도 있는지 */
    public static boolean usable(EneRand r) {
        int n = 0;
        for (EREnt<Identifier<AbEnemy>> x : r.list) {
            AbEnemy a = Identifier.get(x.ent);
            if (a == null || a instanceof EneRand && !usable((EneRand) a))
                return false;
            n += Math.max(0, x.share);
        }
        return n > 0;
    }

    // ---- 묶음, 레벨 제한, 콤보

    public static CharaGroup addGroup(UserPack p, String name) {
        CharaGroup g = new CharaGroup(p.getNextID(CharaGroup.class));
        g.name = name;
        p.groups.add(g);
        return g;
    }

    public static void delete(UserPack p, CharaGroup g) {
        eachLimit(p, l -> {
            if (l.group == g)
                l.group = null;
        });
        for (LvRestrict r : p.lvrs.getList())
            r.groups.remove(g);
        for (Combo c : p.combos.getList())
            if (c.group == g)
                c.group = null;
        p.groups.remove(g);
    }

    public static LvRestrict addLvr(UserPack p, String name) {
        LvRestrict r = new LvRestrict(p.getNextID(LvRestrict.class));
        r.name = name;
        p.lvrs.add(r);
        return r;
    }

    public static void delete(UserPack p, LvRestrict r) {
        eachLimit(p, l -> {
            if (l.lvr == r)
                l.lvr = null;
        });
        p.lvrs.remove(r);
    }

    private static void eachLimit(UserPack p, Consumer<Limit> f) {
        for (StageMap m : p.mc.maps.getList())
            m.lim.forEach(f);
        for (Stage s : stages(p))
            if (s.lim != null)
                f.accept(s.lim);
    }

    public static Combo addCombo(UserPack p, String name, Form f) {
        Combo c = new Combo(p.getNextID(Combo.class), name, 0, 0, 1, f);
        p.combos.add(c);
        renew();
        return c;
    }

    public static void delete(UserPack p, Combo c) {
        p.combos.remove(c);
        for (Stage s : stages(p))
            if (s.lim != null && s.lim.stageLimit != null)
                s.lim.stageLimit.bannedCatCombo.remove(c.id.id);
        renew();
    }

    /** 편성에 바뀐 콤보를 다시 적용 */
    public static void renew() {
        for (BasisSet b : BasisSet.list())
            for (BasisLU l : b.lb)
                l.lu.renew();
    }

    // ---- 맵과 스테이지

    public static StageMap addMap(UserPack p, String name) {
        StageMap m = new StageMap(p.mc.getNextID());
        m.names.put(name);
        p.mc.maps.add(m);
        return m;
    }

    /** 스테이지를 다른 맵으로 옮김. 번호가 바뀌므로 복사한 뒤 지움 */
    public static Stage move(Stage s, StageMap to) {
        StageMap from = s.getCont();
        Stage n = s.copy(to);
        n.names.put(s.names.toString());
        to.add(n);
        from.list.remove(s);
        return n;
    }

    public static StageLimit rules(Stage s) {
        if (s.lim == null)
            s.lim = new Limit();
        if (s.lim.stageLimit == null)
            s.lim.stageLimit = new StageLimit();
        return s.lim.stageLimit;
    }

    /** 원래 게임의 맵이 가진 제한은 읽기 전용이라 복사본을 따로 가짐 */
    public static Limit limit(Stage s) {
        if (s.lim == null)
            s.lim = new Limit();
        return s.lim;
    }

    public static SCGroup addSub(Stage s) {
        SCGroup g = new SCGroup(Math.max(1, s.data.sub.nextInd()), s.max, s.max, s.max, s.max);
        s.data.sub.set(g.id, g);
        return g;
    }

    public static void removeSub(Stage s, SCGroup g) {
        for (SCDef.Line l : s.data.datas)
            if (l.group == g.id)
                l.group = 0;
        s.data.sub.remove(g);
    }

    // ---- 본능

    public static final int MAX_TALENT = 11;

    public static PCoin coin(CustomUnit d) {
        if (d.pcoin == null)
            new PCoin(d);
        return d.pcoin;
    }

    /** 이 아군에게 새로 줄 수 있는 본능 번호들 */
    public static List<Integer> talents(CustomUnit d) {
        List<Integer> l = new ArrayList<>();
        for (int i = 1; i < Data.PC_CORRES.length; i++) {
            int[] t = Data.PC_CORRES[i];
            int k = i;
            if (t[0] < 0 || d.pcoin != null && d.pcoin.info.stream().anyMatch(v -> v[0] == k))
                continue;
            if (t[0] == Data.PC_AB && (d.abi & t[1]) != 0)
                continue;
            if (t[0] == Data.PC_TRAIT && d.traits.stream().anyMatch(x -> x.id.pack.equals(Identifier.DEF) && x.id.id == t[1]))
                continue;
            l.add(i);
        }
        return l;
    }

    public static int[] addTalent(CustomUnit d, int k) {
        PCoin c = coin(d);
        int n = Data.PC_CORRES[k][2] > 0 ? 10 : 1;
        int[] v = { k, n, 0, 0, 0, 0, 0, 0, 0, 0, 1, 8, -1, 0 };
        if (Data.PC_CORRES[k][0] != Data.PC_AB && Data.PC_CORRES[k][0] != Data.PC_TRAIT)
            for (int i = 0; i < Data.PC_CORRES[k][2] && i < 4; i++) {
                v[2 + i * 2] = 10;
                v[3 + i * 2] = 30;
            }
        c.info.add(v);
        fix(c);
        return v;
    }

    /** 값을 바꾼 뒤 최대 레벨과 완성 능력치를 다시 계산 */
    public static void fix(PCoin c) {
        c.max = new int[c.info.size()];
        for (int i = 0; i < c.max.length; i++)
            c.max[i] = Math.max(1, c.info.get(i)[1]);
        c.verify();
        c.update();
    }

    public static void removeTalent(CustomUnit d, int[] v) {
        d.pcoin.info.remove(v);
        if (d.pcoin.info.isEmpty())
            d.pcoin = null;
        else
            fix(d.pcoin);
    }

    // ---- 애니메이션 원본 글자

    /** 원본 파일 이름. 0은 그림 자르기, 1은 부위, 2부터 동작 */
    public static final String[] RAW = { "그림 자르기 (imgcut)", "부위 (mamodel)", "걷기 (maanim)", "대기 (maanim)", "공격 (maanim)", "넉백 (maanim)", "땅속 들어가기 (maanim)", "땅속 이동 (maanim)", "땅속 나오기 (maanim)" };

    public static String rawText(AnimCE a, int i) {
        a.check();
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        java.io.PrintStream p = new java.io.PrintStream(o);
        if (i == 0)
            a.imgcut.write(p);
        else if (i == 1)
            a.mamodel.write(p);
        else
            a.anims[i - 2].write(p);
        p.flush();
        return new String(o.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
    }

    /** 잘못된 곳이 있으면 이유를, 없으면 빈 글을 돌려줌. go면 실제로 바꿈 */
    public static String rawSet(AnimCE a, int i, String text, boolean go) {
        a.check();
        common.system.files.FDByte f = new common.system.files.FDByte(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (i == 0) {
            common.util.anim.ImgCut c = common.util.anim.ImgCut.newIns(f);
            if (c == null || c.n <= 0 || c.cuts.length < c.n)
                return "읽지 못했어요. 줄 수와 쉼표를 확인해 주세요";
            int w = a.getNum().getWidth(), h = a.getNum().getHeight();
            for (int k = 0; k < c.n; k++) {
                int[] r = c.cuts[k];
                if (r.length < 4 || r[0] < 0 || r[1] < 0 || r[2] < 1 || r[3] < 1 || r[0] + r[2] > w || r[1] + r[3] > h)
                    return k + "번 조각이 그림(" + w + "x" + h + ") 밖으로 나가요";
            }
            for (int[] p : a.mamodel.parts)
                if (p[2] >= c.n)
                    return "부위가 " + p[2] + "번 조각을 쓰고 있어서 조각이 더 필요해요";
            if (go) {
                a.imgcut = c;
                a.ICedited();
            }
        } else if (i == 1) {
            common.util.anim.MaModel m = common.util.anim.MaModel.newIns(f);
            if (m == null || m.n <= 0 || m.parts.length < m.n)
                return "읽지 못했어요. 줄 수와 쉼표를 확인해 주세요";
            for (int k = 0; k < m.n; k++) {
                int[] p = m.parts[k];
                if (p.length < 13)
                    return k + "번 부위의 값이 모자라요";
                if (p[2] >= a.imgcut.n)
                    return k + "번 부위가 쓰는 " + p[2] + "번 조각이 없어요";
                int up = k, n = 0;
                while (up >= 0 && up < m.n && n++ <= m.n)
                    up = m.parts[up][0];
                if (up >= m.n || n > m.n)
                    return k + "번 부위의 부모가 잘못됐어요";
            }
            for (common.util.anim.MaAnim q : a.anims)
                for (common.util.anim.Part p : q.parts)
                    if (p.ints[0] >= m.n)
                        return "동작이 " + p.ints[0] + "번 부위를 쓰고 있어서 부위가 더 필요해요";
            if (go)
                a.mamodel = m;
        } else {
            common.util.anim.MaAnim m = common.util.anim.MaAnim.newIns(f, false);
            if (m == null || m.parts == null || m.parts.length < m.n || m.n == 0 && !text.trim().endsWith("0"))
                return "읽지 못했어요. 줄 수와 쉼표를 확인해 주세요";
            for (common.util.anim.Part p : m.parts)
                if (p.ints[0] < 0 || p.ints[0] >= a.mamodel.n)
                    return p.ints[0] + "번 부위가 없어요. 0부터 " + (a.mamodel.n - 1) + "까지 쓸 수 있어요";
            if (go) {
                m.validate();
                a.anims[i - 2] = m;
            }
        }
        if (go) {
            a.unSave("raw");
            a.save();
        }
        return "";
    }
}
